use std::collections::{BTreeMap, HashMap, HashSet};
use std::fs;
use std::io::{Cursor, Read, Write};
use std::path::{Path, PathBuf};

use base64::engine::general_purpose::STANDARD;
use base64::Engine;
use fastnbt::Value;
use flate2::read::{GzDecoder, ZlibDecoder};
use flate2::write::GzEncoder;
use flate2::Compression;
use image::{ImageFormat, Rgba, RgbaImage};
use rayon::prelude::*;
use zip::write::SimpleFileOptions;

use crate::models::{
    InventorySlotItem, PlayerEditData, RegionFileInfo, RegionMapData, WorldDetails, WorldSummary,
};
use crate::storage::sanitize_id_slug;

fn saves_dir(profile_dir: &Path) -> PathBuf {
    profile_dir.join("saves")
}

fn resolve_world_dir(profile_dir: &Path, world_folder: &str) -> Result<PathBuf, String> {
    let base = saves_dir(profile_dir);
    let target = base.join(world_folder);
    if !target.starts_with(&base) || !target.is_dir() {
        return Err(format!("World folder '{world_folder}' not found"));
    }
    Ok(target)
}

fn dir_size_bytes(path: &Path) -> u64 {
    let Ok(entries) = fs::read_dir(path) else {
        return 0;
    };
    let mut sum = 0u64;
    for entry in entries.flatten() {
        let p = entry.path();
        if p.is_dir() {
            sum += dir_size_bytes(&p);
        } else if let Ok(meta) = entry.metadata() {
            sum += meta.len();
        }
    }
    sum
}

fn read_gzip_nbt(path: &Path) -> Result<Value, String> {
    let raw = fs::read(path).map_err(|e| format!("Failed reading {}: {e}", path.display()))?;
    let mut decoder = GzDecoder::new(&raw[..]);
    let mut decompressed = Vec::new();
    decoder
        .read_to_end(&mut decompressed)
        .map_err(|e| format!("Failed decompressing {}: {e}", path.display()))?;
    fastnbt::from_bytes(&decompressed)
        .map_err(|e| format!("Failed decoding NBT in {}: {e}", path.display()))
}

fn write_gzip_nbt_atomic(path: &Path, val: &Value) -> Result<(), String> {
    let nbt_bytes =
        fastnbt::to_bytes(val).map_err(|e| format!("Failed encoding NBT: {e}"))?;
    let mut encoder = GzEncoder::new(Vec::new(), Compression::default());
    encoder
        .write_all(&nbt_bytes)
        .map_err(|e| format!("Failed compressing NBT: {e}"))?;
    let gz = encoder
        .finish()
        .map_err(|e| format!("Failed finishing gzip stream: {e}"))?;

    let tmp = path.with_extension("dat.tmp");
    fs::write(&tmp, &gz).map_err(|e| format!("Failed writing temp NBT: {e}"))?;
    if path.is_file() {
        let _ = fs::copy(path, path.with_extension("dat_old"));
        let _ = fs::remove_file(path);
    }
    fs::rename(&tmp, path).map_err(|e| format!("Failed replacing {}: {e}", path.display()))?;
    Ok(())
}

fn nbt_i32(map: &HashMap<String, Value>, key: &str, default: i32) -> i32 {
    match map.get(key) {
        Some(Value::Int(v)) => *v,
        Some(Value::Byte(v)) => *v as i32,
        Some(Value::Short(v)) => *v as i32,
        Some(Value::Long(v)) => *v as i32,
        _ => default,
    }
}

fn nbt_i64(map: &HashMap<String, Value>, key: &str, default: i64) -> i64 {
    match map.get(key) {
        Some(Value::Long(v)) => *v,
        Some(Value::Int(v)) => *v as i64,
        _ => default,
    }
}

fn nbt_f32(map: &HashMap<String, Value>, key: &str, default: f32) -> f32 {
    match map.get(key) {
        Some(Value::Float(v)) => *v,
        Some(Value::Double(v)) => *v as f32,
        _ => default,
    }
}

fn nbt_f64(map: &HashMap<String, Value>, key: &str, default: f64) -> f64 {
    match map.get(key) {
        Some(Value::Double(v)) => *v,
        Some(Value::Float(v)) => *v as f64,
        _ => default,
    }
}

fn nbt_bool(map: &HashMap<String, Value>, key: &str, default: bool) -> bool {
    match map.get(key) {
        Some(Value::Byte(v)) => *v != 0,
        Some(Value::Int(v)) => *v != 0,
        _ => default,
    }
}

fn nbt_str(map: &HashMap<String, Value>, key: &str, default: &str) -> String {
    match map.get(key) {
        Some(Value::String(s)) => s.clone(),
        _ => default.to_string(),
    }
}

pub fn list_worlds(profile_dir: &Path) -> Result<Vec<WorldSummary>, String> {
    let dir = saves_dir(profile_dir);
    if !dir.is_dir() {
        return Ok(Vec::new());
    }
    let mut out = Vec::new();
    for entry in fs::read_dir(&dir)
        .map_err(|e| format!("Failed reading saves dir: {e}"))?
        .flatten()
    {
        let p = entry.path();
        if !p.is_dir() {
            continue;
        }
        let level_dat = p.join("level.dat");
        if !level_dat.is_file() {
            continue;
        }
        let folder_name = entry.file_name().to_string_lossy().to_string();
        let Ok(Value::Compound(root)) = read_gzip_nbt(&level_dat) else {
            continue;
        };
        let Some(Value::Compound(data)) = root.get("Data") else {
            continue;
        };

        let icon_data_url = fs::read(p.join("icon.png"))
            .ok()
            .map(|b| format!("data:image/png;base64,{}", STANDARD.encode(b)));

        out.push(WorldSummary {
            level_name: nbt_str(data, "LevelName", &folder_name),
            folder_name,
            game_type: nbt_i32(data, "GameType", 0),
            difficulty: nbt_i32(data, "Difficulty", 2),
            hardcore: nbt_bool(data, "hardcore", false),
            allow_commands: nbt_bool(data, "allowCommands", false),
            last_played_ms: nbt_i64(data, "LastPlayed", 0),
            size_bytes: dir_size_bytes(&p),
            icon_data_url,
        });
    }
    out.sort_by(|a, b| b.last_played_ms.cmp(&a.last_played_ms));
    Ok(out)
}

fn parse_inventory_list(val: Option<&Value>) -> Vec<InventorySlotItem> {
    let mut out = Vec::new();
    let Some(Value::List(items)) = val else {
        return out;
    };
    for entry in items {
        if let Value::Compound(m) = entry {
            let slot = nbt_i32(m, "Slot", -1);
            let item_id = nbt_str(m, "id", "");
            let count = if m.contains_key("count") {
                nbt_i32(m, "count", 1)
            } else {
                nbt_i32(m, "Count", 1)
            };
            if slot >= 0 && !item_id.is_empty() {
                out.push(InventorySlotItem { slot, item_id, count });
            }
        }
    }
    out.sort_by_key(|i| i.slot);
    out
}

fn parse_player_compound(p: &HashMap<String, Value>, player_file: Option<String>) -> PlayerEditData {
    let (pos_x, pos_y, pos_z) = match p.get("Pos") {
        Some(Value::List(coords)) if coords.len() >= 3 => {
            let get_d = |idx: usize| match coords.get(idx) {
                Some(Value::Double(d)) => *d,
                Some(Value::Float(f)) => *f as f64,
                _ => 0.0,
            };
            (get_d(0), get_d(1), get_d(2))
        }
        _ => (0.0, 64.0, 0.0),
    };

    let dimension = match p.get("Dimension") {
        Some(Value::String(s)) => s.clone(),
        Some(Value::Int(-1)) => "minecraft:the_nether".to_string(),
        Some(Value::Int(1)) => "minecraft:the_end".to_string(),
        _ => "minecraft:overworld".to_string(),
    };

    let game_mode = p.get("playerGameType").map(|v| match v {
        Value::Int(n) => *n,
        Value::Byte(b) => *b as i32,
        _ => 0,
    });

    PlayerEditData {
        player_file,
        pos_x,
        pos_y,
        pos_z,
        dimension,
        health: nbt_f32(p, "Health", 20.0),
        food_level: nbt_i32(p, "foodLevel", 20),
        xp_level: nbt_i32(p, "XpLevel", 0),
        game_mode,
        inventory: parse_inventory_list(p.get("Inventory")),
        ender_items: parse_inventory_list(p.get("EnderItems")),
    }
}

pub fn load_world_details(profile_dir: &Path, world_folder: &str) -> Result<WorldDetails, String> {
    let world_dir = resolve_world_dir(profile_dir, world_folder)?;
    let Value::Compound(root) = read_gzip_nbt(&world_dir.join("level.dat"))? else {
        return Err("Invalid level.dat root compound".to_string());
    };
    let Some(Value::Compound(data)) = root.get("Data") else {
        return Err("Missing Data compound in level.dat".to_string());
    };

    let seed = data
        .get("WorldGenSettings")
        .and_then(|v| match v {
            Value::Compound(wgs) => Some(nbt_i64(wgs, "seed", 0).to_string()),
            _ => None,
        })
        .unwrap_or_else(|| nbt_i64(data, "RandomSeed", 0).to_string());

    let mut game_rules = BTreeMap::new();
    let gr_compound = data.get("GameRules").or_else(|| data.get("game_rules"));
    if let Some(Value::Compound(gr)) = gr_compound {
        for (k, v) in gr {
            let s = match v {
                Value::String(s) => s.clone(),
                Value::Byte(b) => (if *b != 0 { "true" } else { "false" }).to_string(),
                Value::Int(i) => i.to_string(),
                _ => continue,
            };
            game_rules.insert(k.clone(), s);
        }
    }

    // Spawn coordinates (1.21.9+ / 26.2 may use `spawn` compound or legacy `SpawnX/Y/Z`)
    let (spawn_x, spawn_y, spawn_z) = if let Some(Value::Compound(sp)) = data.get("spawn") {
        match sp.get("pos") {
            Some(Value::IntArray(arr)) if arr.len() >= 3 => (arr[0], arr[1], arr[2]),
            _ => (nbt_i32(data, "SpawnX", 0), nbt_i32(data, "SpawnY", 64), nbt_i32(data, "SpawnZ", 0)),
        }
    } else {
        (
            nbt_i32(data, "SpawnX", 0),
            nbt_i32(data, "SpawnY", 64),
            nbt_i32(data, "SpawnZ", 0),
        )
    };

    // Player data: prefer Data.Player (singleplayer), else first playerdata/*.dat
    let player = if let Some(Value::Compound(p_map)) = data.get("Player") {
        parse_player_compound(p_map, None)
    } else {
        let mut found = None;
        let pd_dir = world_dir.join("playerdata");
        if pd_dir.is_dir() {
            if let Ok(entries) = fs::read_dir(&pd_dir) {
                for entry in entries.flatten() {
                    let name = entry.file_name().to_string_lossy().to_string();
                    if name.ends_with(".dat") && !name.ends_with(".dat_old") {
                        if let Ok(Value::Compound(p_map)) = read_gzip_nbt(&entry.path()) {
                            found = Some(parse_player_compound(&p_map, Some(name)));
                            break;
                        }
                    }
                }
            }
        }
        found.unwrap_or_else(|| parse_player_compound(&HashMap::new(), None))
    };

    Ok(WorldDetails {
        folder_name: world_folder.to_string(),
        level_name: nbt_str(data, "LevelName", world_folder),
        seed,
        game_type: nbt_i32(data, "GameType", 0),
        difficulty: nbt_i32(data, "Difficulty", 2),
        difficulty_locked: nbt_bool(data, "DifficultyLocked", false),
        hardcore: nbt_bool(data, "hardcore", false),
        allow_commands: nbt_bool(data, "allowCommands", false),
        day_time: nbt_i64(data, "DayTime", 0),
        raining: nbt_bool(data, "raining", false),
        thundering: nbt_bool(data, "thundering", false),
        border_size: nbt_f64(data, "BorderSize", 59_999_968.0),
        spawn_x,
        spawn_y,
        spawn_z,
        game_rules,
        player,
    })
}

fn update_inventory_tag(list_opt: Option<&mut Value>, edited: &[InventorySlotItem]) {
    let edited_map: HashMap<i32, &InventorySlotItem> =
        edited.iter().map(|i| (i.slot, i)).collect();

    let mut existing = match list_opt {
        Some(Value::List(l)) => std::mem::take(l),
        _ => Vec::new(),
    };

    // Retain slots not touched or update touched ones cleanly while preserving components
    let mut updated_slots: HashSet<i32> = HashSet::new();
    let mut next = Vec::new();
    for entry in existing.drain(..) {
        if let Value::Compound(mut m) = entry {
            let slot = nbt_i32(&m, "Slot", -1);
            if let Some(item) = edited_map.get(&slot) {
                if item.count > 0 && !item.item_id.trim().is_empty() {
                    m.insert("id".to_string(), Value::String(item.item_id.trim().to_string()));
                    if m.contains_key("count") || !m.contains_key("Count") {
                        m.insert("count".to_string(), Value::Int(item.count.clamp(1, 99)));
                    } else {
                        m.insert("Count".to_string(), Value::Byte(item.count.clamp(1, 99) as i8));
                    }
                    next.push(Value::Compound(m));
                }
                updated_slots.insert(slot);
            } else if edited_map.is_empty() {
                next.push(Value::Compound(m));
            }
        }
    }

    for item in edited {
        if !updated_slots.contains(&item.slot) && item.count > 0 && !item.item_id.trim().is_empty() {
            let mut m = HashMap::new();
            m.insert("Slot".to_string(), Value::Byte(item.slot as i8));
            m.insert("id".to_string(), Value::String(item.item_id.trim().to_string()));
            m.insert("count".to_string(), Value::Int(item.count.clamp(1, 99)));
            next.push(Value::Compound(m));
        }
    }

    if let Some(Value::List(l)) = list_opt {
        *l = next;
    }
}

fn apply_player_edits(p: &mut HashMap<String, Value>, pl: &PlayerEditData) {
    p.insert(
        "Pos".to_string(),
        Value::List(vec![
            Value::Double(pl.pos_x),
            Value::Double(pl.pos_y),
            Value::Double(pl.pos_z),
        ]),
    );
    p.insert("Dimension".to_string(), Value::String(pl.dimension.clone()));
    p.insert("Health".to_string(), Value::Float(pl.health.max(1.0)));
    p.insert("foodLevel".to_string(), Value::Int(pl.food_level.clamp(0, 20)));
    p.insert("XpLevel".to_string(), Value::Int(pl.xp_level.max(0)));
    if let Some(gm) = pl.game_mode {
        p.insert("playerGameType".to_string(), Value::Int(gm));
    }

    if !p.contains_key("Inventory") {
        p.insert("Inventory".to_string(), Value::List(Vec::new()));
    }
    update_inventory_tag(p.get_mut("Inventory"), &pl.inventory);

    if !p.contains_key("EnderItems") {
        p.insert("EnderItems".to_string(), Value::List(Vec::new()));
    }
    update_inventory_tag(p.get_mut("EnderItems"), &pl.ender_items);
}

pub fn save_world_details(
    profile_dir: &Path,
    world_folder: &str,
    details: &WorldDetails,
) -> Result<(), String> {
    let world_dir = resolve_world_dir(profile_dir, world_folder)?;
    let level_path = world_dir.join("level.dat");
    let Value::Compound(mut root) = read_gzip_nbt(&level_path)? else {
        return Err("Invalid level.dat root".to_string());
    };
    let Some(Value::Compound(data)) = root.get_mut("Data") else {
        return Err("Missing Data compound in level.dat".to_string());
    };

    data.insert("LevelName".to_string(), Value::String(details.level_name.clone()));
    data.insert("GameType".to_string(), Value::Int(details.game_type));
    data.insert("Difficulty".to_string(), Value::Byte(details.difficulty.clamp(0, 3) as i8));
    data.insert("DifficultyLocked".to_string(), Value::Byte(if details.difficulty_locked { 1 } else { 0 }));
    data.insert("hardcore".to_string(), Value::Byte(if details.hardcore { 1 } else { 0 }));
    data.insert("allowCommands".to_string(), Value::Byte(if details.allow_commands { 1 } else { 0 }));
    data.insert("DayTime".to_string(), Value::Long(details.day_time));
    data.insert("raining".to_string(), Value::Byte(if details.raining { 1 } else { 0 }));
    data.insert("thundering".to_string(), Value::Byte(if details.thundering { 1 } else { 0 }));
    data.insert("BorderSize".to_string(), Value::Double(details.border_size.max(1.0)));
    data.insert("SpawnX".to_string(), Value::Int(details.spawn_x));
    data.insert("SpawnY".to_string(), Value::Int(details.spawn_y));
    data.insert("SpawnZ".to_string(), Value::Int(details.spawn_z));

    if let Some(Value::Compound(sp)) = data.get_mut("spawn") {
        sp.insert(
            "pos".to_string(),
            Value::IntArray(fastnbt::IntArray::new(vec![
                details.spawn_x,
                details.spawn_y,
                details.spawn_z,
            ])),
        );
    }

    if let Ok(parsed_seed) = details.seed.trim().parse::<i64>() {
        if let Some(Value::Compound(wgs)) = data.get_mut("WorldGenSettings") {
            wgs.insert("seed".to_string(), Value::Long(parsed_seed));
        } else {
            data.insert("RandomSeed".to_string(), Value::Long(parsed_seed));
        }
    }

    let gr_key = if data.contains_key("game_rules") {
        "game_rules"
    } else {
        "GameRules"
    };
    if let Some(Value::Compound(gr)) = data.get_mut(gr_key) {
        for (k, v) in &details.game_rules {
            if gr_key == "game_rules" {
                match v.as_str() {
                    "true" => {
                        gr.insert(k.clone(), Value::Byte(1));
                    }
                    "false" => {
                        gr.insert(k.clone(), Value::Byte(0));
                    }
                    other => {
                        if let Ok(num) = other.parse::<i32>() {
                            gr.insert(k.clone(), Value::Int(num));
                        } else {
                            gr.insert(k.clone(), Value::String(v.clone()));
                        }
                    }
                }
            } else {
                gr.insert(k.clone(), Value::String(v.clone()));
            }
        }
    }

    if let Some(Value::Compound(p_map)) = data.get_mut("Player") {
        apply_player_edits(p_map, &details.player);
    }

    write_gzip_nbt_atomic(&level_path, &Value::Compound(root))?;

    if let Some(pf) = &details.player.player_file {
        let p_path = world_dir.join("playerdata").join(pf);
        if p_path.is_file() {
            if let Ok(Value::Compound(mut p_map)) = read_gzip_nbt(&p_path) {
                apply_player_edits(&mut p_map, &details.player);
                write_gzip_nbt_atomic(&p_path, &Value::Compound(p_map))?;
            }
        }
    }

    Ok(())
}

fn copy_dir_recursive(src: &Path, dst: &Path) -> Result<(), String> {
    fs::create_dir_all(dst).map_err(|e| e.to_string())?;
    for entry in fs::read_dir(src).map_err(|e| e.to_string())?.flatten() {
        let p = entry.path();
        let target = dst.join(entry.file_name());
        if p.is_dir() {
            copy_dir_recursive(&p, &target)?;
        } else if p.is_file() {
            fs::copy(&p, &target).map_err(|e| e.to_string())?;
        }
    }
    Ok(())
}

fn add_dir_to_zip<W: Write + std::io::Seek>(
    zip: &mut zip::ZipWriter<W>,
    base_dir: &Path,
    cur_dir: &Path,
) -> Result<(), String> {
    let options = SimpleFileOptions::default().compression_method(zip::CompressionMethod::Deflated);
    for entry in fs::read_dir(cur_dir).map_err(|e| e.to_string())?.flatten() {
        let p = entry.path();
        let rel = p
            .strip_prefix(base_dir)
            .map_err(|e| e.to_string())?
            .to_string_lossy()
            .replace('\\', "/");
        if p.is_dir() {
            zip.add_directory(format!("{rel}/"), options).map_err(|e| e.to_string())?;
            add_dir_to_zip(zip, base_dir, &p)?;
        } else if p.is_file() {
            zip.start_file(rel, options).map_err(|e| e.to_string())?;
            let bytes = fs::read(&p).map_err(|e| e.to_string())?;
            zip.write_all(&bytes).map_err(|e| e.to_string())?;
        }
    }
    Ok(())
}

pub fn backup_world(profile_dir: &Path, world_folder: &str) -> Result<String, String> {
    let world_dir = resolve_world_dir(profile_dir, world_folder)?;
    let backups_dir = profile_dir.join("world-backups");
    fs::create_dir_all(&backups_dir).map_err(|e| format!("Failed creating world-backups dir: {e}"))?;

    let ts = chrono::Local::now().format("%Y-%m-%d_%H-%M-%S");
    let slug = sanitize_id_slug(world_folder);
    let zip_path = backups_dir.join(format!("{slug}_{ts}.zip"));
    let file = fs::File::create(&zip_path).map_err(|e| format!("Failed creating backup zip: {e}"))?;
    let mut zip = zip::ZipWriter::new(file);
    add_dir_to_zip(&mut zip, &world_dir, &world_dir)?;
    zip.finish().map_err(|e| format!("Failed finalizing zip: {e}"))?;
    Ok(zip_path.to_string_lossy().to_string())
}

pub fn clone_world(profile_dir: &Path, world_folder: &str, new_name: &str) -> Result<String, String> {
    let src = resolve_world_dir(profile_dir, world_folder)?;
    let clean = new_name.trim();
    let folder_slug = if clean.is_empty() {
        format!("{world_folder}-copy")
    } else {
        sanitize_id_slug(clean)
    };
    let saves = saves_dir(profile_dir);
    let mut dest_name = folder_slug.clone();
    let mut idx = 2usize;
    while saves.join(&dest_name).exists() {
        dest_name = format!("{folder_slug}-{idx}");
        idx += 1;
    }
    let dst = saves.join(&dest_name);
    copy_dir_recursive(&src, &dst)?;

    // Update LevelName inside cloned level.dat
    let lvl = dst.join("level.dat");
    if let Ok(Value::Compound(mut root)) = read_gzip_nbt(&lvl) {
        if let Some(Value::Compound(data)) = root.get_mut("Data") {
            let display = if clean.is_empty() {
                format!("{world_folder} (Copy)")
            } else {
                clean.to_string()
            };
            data.insert("LevelName".to_string(), Value::String(display));
        }
        let _ = write_gzip_nbt_atomic(&lvl, &Value::Compound(root));
    }

    Ok(dest_name)
}

pub fn delete_world(profile_dir: &Path, world_folder: &str) -> Result<(), String> {
    let dir = resolve_world_dir(profile_dir, world_folder)?;
    fs::remove_dir_all(&dir).map_err(|e| format!("Failed deleting world: {e}"))
}

pub fn import_world_zip(profile_dir: &Path, zip_path: &Path) -> Result<String, String> {
    if !zip_path.is_file() {
        return Err("Selected ZIP file does not exist".to_string());
    }
    let file = fs::File::open(zip_path).map_err(|e| format!("Failed opening ZIP: {e}"))?;
    let mut archive = zip::ZipArchive::new(file).map_err(|e| format!("Invalid ZIP archive: {e}"))?;

    // Check if level.dat is at root or inside a single top-level directory
    let mut level_prefix = String::new();
    for i in 0..archive.len() {
        if let Ok(entry) = archive.by_index(i) {
            let n = entry.name().replace('\\', "/");
            if n == "level.dat" {
                level_prefix.clear();
                break;
            }
            if n.ends_with("/level.dat") && n.matches('/').count() == 1 {
                if let Some((dir, _)) = n.split_once('/') {
                    level_prefix = format!("{dir}/");
                    break;
                }
            }
        }
    }

    let stem = zip_path
        .file_stem()
        .and_then(|s| s.to_str())
        .unwrap_or("imported-world");
    let base_slug = sanitize_id_slug(stem);
    let saves = saves_dir(profile_dir);
    fs::create_dir_all(&saves).map_err(|e| e.to_string())?;
    let mut dest_name = base_slug.clone();
    let mut idx = 2usize;
    while saves.join(&dest_name).exists() {
        dest_name = format!("{base_slug}-{idx}");
        idx += 1;
    }
    let target_dir = saves.join(&dest_name);
    fs::create_dir_all(&target_dir).map_err(|e| e.to_string())?;

    for i in 0..archive.len() {
        let mut entry = archive.by_index(i).map_err(|e| e.to_string())?;
        let raw_name = entry.name().replace('\\', "/");
        let rel_str = if !level_prefix.is_empty() {
            let Some(stripped) = raw_name.strip_prefix(&level_prefix) else {
                continue;
            };
            stripped
        } else {
            raw_name.as_str()
        };
        if rel_str.is_empty() {
            continue;
        }
        let rel_path = Path::new(rel_str);
        if rel_path
            .components()
            .any(|c| matches!(c, std::path::Component::ParentDir | std::path::Component::RootDir))
        {
            continue;
        }
        let out_path = target_dir.join(rel_path);
        if entry.is_dir() {
            fs::create_dir_all(&out_path).map_err(|e| e.to_string())?;
        } else {
            if let Some(parent) = out_path.parent() {
                fs::create_dir_all(parent).map_err(|e| e.to_string())?;
            }
            let mut out = fs::File::create(&out_path).map_err(|e| e.to_string())?;
            std::io::copy(&mut entry, &mut out).map_err(|e| e.to_string())?;
        }
    }

    Ok(dest_name)
}

// --- Multi-Threaded 2D Overhead .mca Region Decoder & Chunk Pruner ---

fn region_dir(world_dir: &Path, dimension: &str) -> PathBuf {
    match dimension {
        "nether" | "minecraft:the_nether" => world_dir.join("DIM-1").join("region"),
        "end" | "minecraft:the_end" => world_dir.join("DIM1").join("region"),
        _ => world_dir.join("region"),
    }
}

pub fn list_world_regions(
    profile_dir: &Path,
    world_folder: &str,
    dimension: &str,
) -> Result<Vec<RegionFileInfo>, String> {
    let world_dir = resolve_world_dir(profile_dir, world_folder)?;
    let rdir = region_dir(&world_dir, dimension);
    if !rdir.is_dir() {
        return Ok(Vec::new());
    }

    let mut out = Vec::new();
    for entry in fs::read_dir(&rdir)
        .map_err(|e| format!("Failed reading region dir: {e}"))?
        .flatten()
    {
        let p = entry.path();
        if !p.is_file() {
            continue;
        }
        let name = entry.file_name().to_string_lossy().to_string();
        if let Some(rest) = name.strip_prefix("r.").and_then(|s| s.strip_suffix(".mca")) {
            let parts: Vec<&str> = rest.split('.').collect();
            if parts.len() == 2 {
                if let (Ok(rx), Ok(rz)) = (parts[0].parse::<i32>(), parts[1].parse::<i32>()) {
                    let size_bytes = entry.metadata().map(|m| m.len()).unwrap_or(0);
                    if size_bytes >= 8192 {
                        out.push(RegionFileInfo {
                            file_name: name,
                            rx,
                            rz,
                            size_bytes,
                        });
                    }
                }
            }
        }
    }

    out.sort_by_key(|r| (r.rx * r.rx + r.rz * r.rz, r.rx, r.rz));
    Ok(out)
}

fn is_transparent_air(name: &str) -> bool {
    matches!(
        name,
        "minecraft:air"
            | "minecraft:cave_air"
            | "minecraft:void_air"
            | "minecraft:structure_void"
            | "minecraft:barrier"
            | "minecraft:light"
    )
}

fn block_name_to_rgb(name: &str) -> [u8; 3] {
    let n = name.strip_prefix("minecraft:").unwrap_or(name);
    if n == "water" || n == "bubble_column" || n == "kelp" || n == "seagrass" || n == "tall_seagrass" {
        return [42, 98, 185];
    }
    if n == "lava" {
        return [226, 94, 24];
    }
    if n.contains("ice") {
        return [142, 198, 245];
    }
    if n.contains("snow") {
        return [240, 246, 252];
    }
    if n == "grass_block" || n == "moss_block" || n == "short_grass" || n == "tall_grass" || n == "fern" {
        return [96, 158, 66];
    }
    if n.contains("leaves") || n.contains("azalea") {
        return [60, 120, 46];
    }
    if n == "sand" || n == "sandstone" || n.contains("red_sand") {
        return if n.contains("red") { [186, 98, 44] } else { [218, 206, 156] };
    }
    if n == "dirt" || n == "coarse_dirt" || n == "podzol" || n == "mud" {
        return [126, 90, 58];
    }
    if n.contains("terracotta") {
        return [168, 102, 74];
    }
    if n.contains("log") || n.contains("wood") || n.contains("planks") {
        return [132, 98, 60];
    }
    if n.contains("deepslate") || n.contains("basalt") || n.contains("obsidian") || n.contains("blackstone") {
        return [64, 68, 76];
    }
    if n.contains("netherrack") || n.contains("nylium") || n.contains("nether_bricks") {
        return if n.contains("warped") { [48, 134, 126] } else { [132, 52, 52] };
    }
    if n.contains("end_stone") || n.contains("purpur") {
        return [218, 214, 152];
    }
    if n.contains("cherry") {
        return [226, 148, 184];
    }
    if n.contains("copper") {
        return [182, 108, 72];
    }
    [136, 142, 152] // stone / gravel / default
}

fn decode_chunk_top_pixels(compressed: &[u8], comp_type: u8) -> Option<[[u8; 3]; 256]> {
    let decompressed = match comp_type {
        1 => {
            let mut dec = GzDecoder::new(compressed);
            let mut buf = Vec::with_capacity(65536);
            dec.read_to_end(&mut buf).ok()?;
            buf
        }
        2 => {
            let mut dec = ZlibDecoder::new(compressed);
            let mut buf = Vec::with_capacity(65536);
            dec.read_to_end(&mut buf).ok()?;
            buf
        }
        3 => compressed.to_vec(),
        _ => return None,
    };

    let Value::Compound(root) = fastnbt::from_bytes(&decompressed).ok()? else {
        return None;
    };

    // Locate sections list (modern top-level `sections`, or pre-1.18 `Level.Sections`)
    let sections_val = root.get("sections").or_else(|| {
        root.get("Level")
            .and_then(|l| match l {
                Value::Compound(lm) => lm.get("Sections"),
                _ => None,
            })
    });
    let Some(Value::List(sections)) = sections_val else {
        return None;
    };

    let mut parsed_sections: Vec<(i32, Vec<String>, Option<Vec<i64>>)> = Vec::new();
    for sec in sections {
        let Value::Compound(sm) = sec else {
            continue;
        };
        let sec_y = nbt_i32(sm, "Y", 0);
        let Some(Value::Compound(bs)) = sm.get("block_states") else {
            continue;
        };
        let Some(Value::List(pal_list)) = bs.get("palette") else {
            continue;
        };
        let mut palette = Vec::with_capacity(pal_list.len());
        for entry in pal_list {
            if let Value::Compound(em) = entry {
                palette.push(nbt_str(em, "Name", "minecraft:air"));
            }
        }
        if palette.is_empty() {
            continue;
        }
        // Quick skip if single palette entry is air
        if palette.len() == 1 && is_transparent_air(&palette[0]) {
            continue;
        }
        let data = match bs.get("data") {
            Some(Value::LongArray(la)) => Some(la.to_vec()),
            _ => None,
        };
        parsed_sections.push((sec_y, palette, data));
    }

    parsed_sections.sort_by(|a, b| b.0.cmp(&a.0));

    let mut pixels = [[18u8, 24u8, 36u8]; 256];
    let mut filled = [false; 256];
    let mut remaining = 256usize;

    for (sec_y, palette, data_opt) in &parsed_sections {
        if remaining == 0 {
            break;
        }
        if palette.len() == 1 {
            let rgb = block_name_to_rgb(&palette[0]);
            let shade = ((sec_y * 3).clamp(-24, 24)) as i16;
            let shaded = [
                (rgb[0] as i16 + shade).clamp(0, 255) as u8,
                (rgb[1] as i16 + shade).clamp(0, 255) as u8,
                (rgb[2] as i16 + shade).clamp(0, 255) as u8,
            ];
            for idx in 0..256 {
                if !filled[idx] {
                    pixels[idx] = shaded;
                    filled[idx] = true;
                    remaining -= 1;
                }
            }
            continue;
        }

        let Some(longs) = data_opt.as_ref() else {
            continue;
        };
        if longs.is_empty() {
            continue;
        }
        let bits_per_entry = ((palette.len() - 1).ilog2() as usize + 1).max(4);
        let values_per_long = 64 / bits_per_entry;
        if values_per_long == 0 {
            continue;
        }
        let mask = (1u64 << bits_per_entry) - 1;

        for y in (0..16usize).rev() {
            if remaining == 0 {
                break;
            }
            let abs_y = sec_y * 16 + y as i32;
            let shade = ((abs_y - 64) / 4).clamp(-28, 28) as i16;
            for z in 0..16usize {
                for x in 0..16usize {
                    let col_idx = z * 16 + x;
                    if filled[col_idx] {
                        continue;
                    }
                    let block_idx = (y << 8) | (z << 4) | x;
                    let long_idx = block_idx / values_per_long;
                    if long_idx >= longs.len() {
                        continue;
                    }
                    let bit_offset = (block_idx % values_per_long) * bits_per_entry;
                    let pal_idx = ((longs[long_idx] as u64 >> bit_offset) & mask) as usize;
                    if let Some(block_name) = palette.get(pal_idx) {
                        if !is_transparent_air(block_name) {
                            let rgb = block_name_to_rgb(block_name);
                            pixels[col_idx] = [
                                (rgb[0] as i16 + shade).clamp(0, 255) as u8,
                                (rgb[1] as i16 + shade).clamp(0, 255) as u8,
                                (rgb[2] as i16 + shade).clamp(0, 255) as u8,
                            ];
                            filled[col_idx] = true;
                            remaining -= 1;
                        }
                    }
                }
            }
        }
    }

    Some(pixels)
}

pub fn render_region_map(
    profile_dir: &Path,
    world_folder: &str,
    dimension: &str,
    rx: i32,
    rz: i32,
) -> Result<RegionMapData, String> {
    let world_dir = resolve_world_dir(profile_dir, world_folder)?;
    let rpath = region_dir(&world_dir, dimension).join(format!("r.{rx}.{rz}.mca"));
    let bytes = fs::read(&rpath).map_err(|e| format!("Failed reading {}: {e}", rpath.display()))?;
    if bytes.len() < 8192 {
        return Err("Region file header is truncated".to_string());
    }

    let mut populated_chunks = vec![false; 1024];
    let mut jobs: Vec<(usize, u8, &[u8])> = Vec::new();

    for idx in 0..1024usize {
        let off = idx * 4;
        let sector_offset =
            ((bytes[off] as usize) << 16) | ((bytes[off + 1] as usize) << 8) | (bytes[off + 2] as usize);
        let sector_count = bytes[off + 3] as usize;
        if sector_offset < 2 || sector_count == 0 {
            continue;
        }
        let byte_start = sector_offset * 4096;
        if byte_start + 5 > bytes.len() {
            continue;
        }
        let length = u32::from_be_bytes([
            bytes[byte_start],
            bytes[byte_start + 1],
            bytes[byte_start + 2],
            bytes[byte_start + 3],
        ]) as usize;
        let comp_type = bytes[byte_start + 4];
        if length <= 1 || byte_start + 4 + length > bytes.len() {
            continue;
        }
        populated_chunks[idx] = true;
        let payload = &bytes[byte_start + 5..byte_start + 4 + length];
        jobs.push((idx, comp_type, payload));
    }

    let populated_count = jobs.len();
    let decoded: Vec<(usize, Option<[[u8; 3]; 256]>)> = jobs
        .into_par_iter()
        .map(|(idx, comp_type, payload)| (idx, decode_chunk_top_pixels(payload, comp_type)))
        .collect();

    let mut img = RgbaImage::from_pixel(512, 512, Rgba([10, 15, 28, 255]));
    for (idx, pixels_opt) in decoded {
        let cx = (idx % 32) as u32;
        let cz = (idx / 32) as u32;
        if let Some(pixels) = pixels_opt {
            for lz in 0..16u32 {
                for lx in 0..16u32 {
                    let rgb = pixels[(lz * 16 + lx) as usize];
                    img.put_pixel(cx * 16 + lx, cz * 16 + lz, Rgba([rgb[0], rgb[1], rgb[2], 255]));
                }
            }
        } else {
            // Valid chunk header whose compression/format couldn't decode -> tint subtle slate
            for lz in 0..16u32 {
                for lx in 0..16u32 {
                    img.put_pixel(cx * 16 + lx, cz * 16 + lz, Rgba([38, 52, 74, 255]));
                }
            }
        }
    }

    let mut png_buf = Cursor::new(Vec::new());
    img.write_to(&mut png_buf, ImageFormat::Png)
        .map_err(|e| format!("Failed encoding region PNG: {e}"))?;
    let image_data_url = format!("data:image/png;base64,{}", STANDARD.encode(png_buf.into_inner()));

    Ok(RegionMapData {
        rx,
        rz,
        dimension: dimension.to_string(),
        image_data_url,
        populated_chunks,
        populated_count,
    })
}

pub fn prune_region_chunks(
    profile_dir: &Path,
    world_folder: &str,
    dimension: &str,
    rx: i32,
    rz: i32,
    chunks_to_prune: &[(u8, u8)],
) -> Result<usize, String> {
    let world_dir = resolve_world_dir(profile_dir, world_folder)?;
    let rpath = region_dir(&world_dir, dimension).join(format!("r.{rx}.{rz}.mca"));
    let bytes = fs::read(&rpath).map_err(|e| format!("Failed reading {}: {e}", rpath.display()))?;
    if bytes.len() < 8192 {
        return Err("Region file is invalid".to_string());
    }

    let mut prune_set = [false; 1024];
    for &(cx, cz) in chunks_to_prune {
        if cx < 32 && cz < 32 {
            prune_set[cz as usize * 32 + cx as usize] = true;
        }
    }

    // Create .mca.bak safety copy once if not present
    let bak = rpath.with_extension("mca.bak");
    if !bak.exists() {
        let _ = fs::copy(&rpath, &bak);
    }

    let mut new_header = vec![0u8; 8192];
    let mut body: Vec<u8> = Vec::new();
    let mut next_sector: u32 = 2;
    let mut pruned_count = 0usize;

    for idx in 0..1024usize {
        let off = idx * 4;
        let sector_offset =
            ((bytes[off] as usize) << 16) | ((bytes[off + 1] as usize) << 8) | (bytes[off + 2] as usize);
        let sector_count = bytes[off + 3] as usize;
        if sector_offset < 2 || sector_count == 0 {
            continue;
        }
        if prune_set[idx] {
            pruned_count += 1;
            continue;
        }

        let start = sector_offset * 4096;
        let max_len = (sector_count * 4096).min(bytes.len().saturating_sub(start));
        if max_len < 5 {
            continue;
        }
        let chunk_len = u32::from_be_bytes([
            bytes[start],
            bytes[start + 1],
            bytes[start + 2],
            bytes[start + 3],
        ]) as usize;
        let used_bytes = (4 + chunk_len).min(max_len);
        let padded_sectors = ((used_bytes + 4095) / 4096).max(1) as u32;

        // Write location entry
        let loc_bytes = next_sector.to_be_bytes();
        new_header[off] = loc_bytes[1];
        new_header[off + 1] = loc_bytes[2];
        new_header[off + 2] = loc_bytes[3];
        new_header[off + 3] = padded_sectors.min(255) as u8;

        // Copy timestamp
        let ts_off = 4096 + off;
        new_header[ts_off..ts_off + 4].copy_from_slice(&bytes[ts_off..ts_off + 4]);

        body.extend_from_slice(&bytes[start..start + used_bytes]);
        let remainder = (padded_sectors as usize * 4096).saturating_sub(used_bytes);
        if remainder > 0 {
            body.resize(body.len() + remainder, 0);
        }
        next_sector += padded_sectors;
    }

    let tmp = rpath.with_extension("mca.tmp");
    let mut out_file = fs::File::create(&tmp).map_err(|e| format!("Failed creating temp .mca: {e}"))?;
    out_file.write_all(&new_header).map_err(|e| e.to_string())?;
    out_file.write_all(&body).map_err(|e| e.to_string())?;
    out_file.flush().map_err(|e| e.to_string())?;
    drop(out_file);

    fs::remove_file(&rpath).map_err(|e| e.to_string())?;
    fs::rename(&tmp, &rpath).map_err(|e| e.to_string())?;

    Ok(pruned_count)
}
