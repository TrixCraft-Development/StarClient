use std::collections::{BTreeMap, BTreeSet, HashMap, HashSet};
use std::fs;
use std::io::Read;
use std::path::{Path, PathBuf};

use base64::engine::general_purpose::STANDARD;
use base64::Engine;
use chrono::{Duration, Local};
use reqwest::multipart::{Form, Part};
use reqwest::Client;
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};
use uuid::Uuid;

use crate::auth::{load_account_secrets, refresh_microsoft_account};
use crate::models::{
    AccountStored, DailyClaimResponse, FetchedPlayerSkin, MojangCape, StarAccountCosmetics,
    StarCoinsBundlePurchaseResponse, StarCosmeticPreset, StarCosmeticsBundle, StarWalletInfo,
    WardrobeSkin,
};
use crate::storage::find_all_dev_starclient_jars;

#[derive(Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
struct WardrobeEntryMeta {
    id: String,
    name: String,
    variant: String,
    created_at: String,
}

fn skins_dir(data_dir: &Path) -> PathBuf {
    data_dir.join("skins")
}

fn decode_png_data_url(raw: &str) -> Result<Vec<u8>, String> {
    let trimmed = raw.trim();
    let b64 = match trimmed.split_once("base64,") {
        Some((_, right)) => right,
        None => trimmed,
    };
    STANDARD
        .decode(b64.trim())
        .map_err(|e| format!("Invalid PNG base64 data: {e}"))
}

pub fn list_wardrobe_skins(data_dir: &Path) -> Result<Vec<WardrobeSkin>, String> {
    let dir = skins_dir(data_dir);
    let idx = dir.join("wardrobe.json");
    if !idx.is_file() {
        return Ok(Vec::new());
    }
    let raw = fs::read_to_string(&idx).map_err(|e| format!("Failed reading wardrobe.json: {e}"))?;
    let metas: Vec<WardrobeEntryMeta> =
        serde_json::from_str(&raw).map_err(|e| format!("Invalid wardrobe.json: {e}"))?;

    let mut out = Vec::new();
    for m in metas {
        let png_path = dir.join(format!("{}.png", m.id));
        if let Ok(bytes) = fs::read(&png_path) {
            out.push(WardrobeSkin {
                id: m.id,
                name: m.name,
                variant: m.variant,
                created_at: m.created_at,
                data_url: format!("data:image/png;base64,{}", STANDARD.encode(bytes)),
            });
        }
    }
    Ok(out)
}

pub fn save_wardrobe_skin(
    data_dir: &Path,
    name: String,
    variant: String,
    png_base64: String,
    existing_id: Option<String>,
) -> Result<WardrobeSkin, String> {
    let dir = skins_dir(data_dir);
    fs::create_dir_all(&dir).map_err(|e| format!("Failed creating skins dir: {e}"))?;
    let bytes = decode_png_data_url(&png_base64)?;

    let idx = dir.join("wardrobe.json");
    let mut metas: Vec<WardrobeEntryMeta> = if idx.is_file() {
        fs::read_to_string(&idx)
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default()
    } else {
        Vec::new()
    };

    let clean_name = if name.trim().is_empty() {
        "Custom Skin".to_string()
    } else {
        name.trim().to_string()
    };
    let clean_variant = if variant.eq_ignore_ascii_case("slim") {
        "slim".to_string()
    } else {
        "classic".to_string()
    };

    let id = existing_id
        .filter(|s| !s.trim().is_empty())
        .unwrap_or_else(|| Uuid::new_v4().to_string());
    let created_at = chrono::Utc::now().to_rfc3339();

    fs::write(dir.join(format!("{id}.png")), &bytes)
        .map_err(|e| format!("Failed writing skin PNG: {e}"))?;

    if let Some(slot) = metas.iter_mut().find(|m| m.id == id) {
        slot.name = clean_name.clone();
        slot.variant = clean_variant.clone();
    } else {
        metas.insert(
            0,
            WardrobeEntryMeta {
                id: id.clone(),
                name: clean_name.clone(),
                variant: clean_variant.clone(),
                created_at: created_at.clone(),
            },
        );
    }

    let json = serde_json::to_string_pretty(&metas).map_err(|e| e.to_string())?;
    fs::write(&idx, json).map_err(|e| format!("Failed saving wardrobe.json: {e}"))?;

    Ok(WardrobeSkin {
        id,
        name: clean_name,
        variant: clean_variant,
        created_at,
        data_url: format!("data:image/png;base64,{}", STANDARD.encode(bytes)),
    })
}

pub fn delete_wardrobe_skin(data_dir: &Path, skin_id: &str) -> Result<(), String> {
    let dir = skins_dir(data_dir);
    let idx = dir.join("wardrobe.json");
    if idx.is_file() {
        let mut metas: Vec<WardrobeEntryMeta> = fs::read_to_string(&idx)
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_default();
        metas.retain(|m| m.id != skin_id);
        let json = serde_json::to_string_pretty(&metas).map_err(|e| e.to_string())?;
        let _ = fs::write(&idx, json);
    }
    let png = dir.join(format!("{skin_id}.png"));
    if png.is_file() {
        let _ = fs::remove_file(png);
    }
    Ok(())
}

pub async fn fetch_player_skin(
    client: &Client,
    username: &str,
) -> Result<FetchedPlayerSkin, String> {
    let clean = username.trim();
    if clean.is_empty() {
        return Err("Enter a Minecraft username".to_string());
    }

    let lookup_url = format!("https://api.mojang.com/users/profiles/minecraft/{clean}");
    let lookup_json: Value = client
        .get(&lookup_url)
        .send()
        .await
        .map_err(|e| format!("Failed looking up player '{clean}': {e}"))?
        .error_for_status()
        .map_err(|_| format!("Player '{clean}' not found"))?
        .json()
        .await
        .map_err(|e| format!("Invalid Mojang lookup JSON: {e}"))?;

    let uuid = lookup_json
        .get("id")
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Missing UUID in Mojang profile".to_string())?
        .to_string();
    let exact_name = lookup_json
        .get("name")
        .and_then(|v| v.as_str())
        .unwrap_or(clean)
        .to_string();

    let session_url = format!("https://sessionserver.mojang.com/session/minecraft/profile/{uuid}");
    let session_json: Value = client
        .get(&session_url)
        .send()
        .await
        .map_err(|e| format!("Failed fetching session profile: {e}"))?
        .error_for_status()
        .map_err(|e| format!("Mojang sessionserver error: {e}"))?
        .json()
        .await
        .map_err(|e| format!("Invalid sessionserver JSON: {e}"))?;

    let tex_b64 = session_json
        .get("properties")
        .and_then(|p| p.as_array())
        .and_then(|arr| {
            arr.iter()
                .find(|p| p.get("name").and_then(|n| n.as_str()) == Some("textures"))
        })
        .and_then(|p| p.get("value"))
        .and_then(|v| v.as_str())
        .ok_or_else(|| "Player profile has no textures property".to_string())?;

    let tex_raw = STANDARD
        .decode(tex_b64)
        .map_err(|e| format!("Failed decoding texture property: {e}"))?;
    let tex_json: Value =
        serde_json::from_slice(&tex_raw).map_err(|e| format!("Invalid texture payload: {e}"))?;

    let skin_obj = tex_json
        .get("textures")
        .and_then(|t| t.get("SKIN"))
        .ok_or_else(|| "Player is using default Steve/Alex skin".to_string())?;
    let skin_url = skin_obj
        .get("url")
        .and_then(|u| u.as_str())
        .ok_or_else(|| "Missing skin URL".to_string())?;
    let variant = skin_obj
        .get("metadata")
        .and_then(|m| m.get("model"))
        .and_then(|m| m.as_str())
        .map(|s| if s == "slim" { "slim" } else { "classic" })
        .unwrap_or("classic")
        .to_string();

    let skin_bytes = client
        .get(skin_url)
        .send()
        .await
        .map_err(|e| format!("Failed downloading skin PNG: {e}"))?
        .bytes()
        .await
        .map_err(|e| format!("Failed reading skin PNG bytes: {e}"))?;
    let skin_data_url = format!("data:image/png;base64,{}", STANDARD.encode(skin_bytes));

    let cape_data_url = if let Some(cape_url) = tex_json
        .get("textures")
        .and_then(|t| t.get("CAPE"))
        .and_then(|c| c.get("url"))
        .and_then(|u| u.as_str())
    {
        match client.get(cape_url).send().await {
            Ok(resp) if resp.status().is_success() => resp
                .bytes()
                .await
                .ok()
                .map(|b| format!("data:image/png;base64,{}", STANDARD.encode(b))),
            _ => None,
        }
    } else {
        None
    };

    Ok(FetchedPlayerSkin {
        username: exact_name,
        uuid,
        variant,
        skin_data_url,
        cape_data_url,
    })
}

pub async fn upload_skin_to_mojang(
    client: &Client,
    account: &AccountStored,
    variant: &str,
    png_base64: &str,
) -> Result<(), String> {
    let png_bytes = decode_png_data_url(png_base64)?;
    let clean_variant = if variant.eq_ignore_ascii_case("slim") {
        "slim"
    } else {
        "classic"
    };

    let mut token = load_account_secrets(&account.uuid)?.access_token;

    for attempt in 0..2 {
        let part = Part::bytes(png_bytes.clone())
            .file_name("skin.png")
            .mime_str("image/png")
            .map_err(|e| e.to_string())?;
        let form = Form::new()
            .text("variant", clean_variant.to_string())
            .part("file", part);

        let resp = client
            .post("https://api.minecraftservices.com/minecraft/profile/skins")
            .bearer_auth(&token)
            .multipart(form)
            .send()
            .await
            .map_err(|e| format!("Failed uploading skin to Mojang: {e}"))?;

        if resp.status().is_success() {
            return Ok(());
        }
        if resp.status().as_u16() == 401 && attempt == 0 {
            let (_, secrets) = refresh_microsoft_account(client, account).await?;
            token = secrets.access_token;
            continue;
        }
        let status = resp.status();
        let body = resp.text().await.unwrap_or_default();
        return Err(format!("Mojang skin upload failed (HTTP {status}): {body}"));
    }
    Err("Mojang skin upload failed after token refresh".to_string())
}

pub async fn get_mojang_capes(
    client: &Client,
    account: &AccountStored,
) -> Result<Vec<MojangCape>, String> {
    let mut token = load_account_secrets(&account.uuid)?.access_token;

    let profile_json: Value = loop {
        let resp = client
            .get("https://api.minecraftservices.com/minecraft/profile")
            .bearer_auth(&token)
            .send()
            .await
            .map_err(|e| format!("Failed fetching Mojang capes: {e}"))?;

        if resp.status().as_u16() == 401 {
            let (_, secrets) = refresh_microsoft_account(client, account).await?;
            token = secrets.access_token;
            continue;
        }
        if !resp.status().is_success() {
            return Err(format!("Mojang profile API returned HTTP {}", resp.status()));
        }
        break resp
            .json()
            .await
            .map_err(|e| format!("Invalid Mojang profile JSON: {e}"))?;
    };

    let mut capes = Vec::new();
    if let Some(arr) = profile_json.get("capes").and_then(|v| v.as_array()) {
        for c in arr {
            let id = c.get("id").and_then(|v| v.as_str()).unwrap_or("").to_string();
            let state = c
                .get("state")
                .and_then(|v| v.as_str())
                .unwrap_or("INACTIVE")
                .to_string();
            let url = c.get("url").and_then(|v| v.as_str()).unwrap_or("").to_string();
            let alias = c.get("alias").and_then(|v| v.as_str()).unwrap_or("Cape").to_string();
            let data_url = if !url.is_empty() {
                match client.get(&url).send().await {
                    Ok(r) if r.status().is_success() => r
                        .bytes()
                        .await
                        .ok()
                        .map(|b| format!("data:image/png;base64,{}", STANDARD.encode(b))),
                    _ => None,
                }
            } else {
                None
            };
            capes.push(MojangCape {
                id,
                state,
                url,
                alias,
                data_url,
            });
        }
    }
    Ok(capes)
}

pub async fn set_mojang_cape(
    client: &Client,
    account: &AccountStored,
    cape_id: Option<String>,
) -> Result<(), String> {
    let token = load_account_secrets(&account.uuid)?.access_token;
    let url = "https://api.minecraftservices.com/minecraft/profile/capes/active";

    let resp = match cape_id {
        Some(id) if !id.trim().is_empty() => client
            .put(url)
            .bearer_auth(&token)
            .json(&json!({ "capeId": id }))
            .send()
            .await
            .map_err(|e| format!("Failed updating active cape: {e}"))?,
        _ => client
            .delete(url)
            .bearer_auth(&token)
            .send()
            .await
            .map_err(|e| format!("Failed hiding cape: {e}"))?,
    };

    if !resp.status().is_success() {
        return Err(format!("Mojang cape update failed (HTTP {})", resp.status()));
    }
    Ok(())
}

// --- Star Client Cosmetics Integration, Ranks & Economy ---

const FREE_STARTER_CAPE_ID: &str = "starclient_official";

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Default)]
pub(crate) enum StarRank {
    #[default]
    User = 0,
    Premium = 1,
    Partner = 2,
    Qa = 3,
    Moderator = 4,
    Developer = 5,
    Admin = 6,
    Owner = 7,
}

impl StarRank {
    fn from_str_alias(raw: &str) -> Option<Self> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "user" | "normal" | "normal user" | "normal_user" | "default" => Some(Self::User),
            "premium" | "plus" | "premium / plus" | "premium_plus" => Some(Self::Premium),
            "partner" | "vip" | "partner / vip" | "partner_vip" => Some(Self::Partner),
            "qa" => Some(Self::Qa),
            "moderator" | "mod" => Some(Self::Moderator),
            "developer" | "dev" => Some(Self::Developer),
            "admin" => Some(Self::Admin),
            "owner" => Some(Self::Owner),
            _ => None,
        }
    }

    fn as_str(self) -> &'static str {
        match self {
            Self::User => "USER",
            Self::Premium => "PREMIUM",
            Self::Partner => "PARTNER",
            Self::Qa => "QA",
            Self::Moderator => "MODERATOR",
            Self::Developer => "DEVELOPER",
            Self::Admin => "ADMIN",
            Self::Owner => "OWNER",
        }
    }

    pub(crate) fn has_staff_free_unlock(self) -> bool {
        self >= Self::Developer
    }

    pub(crate) fn has_premium_access(self) -> bool {
        self >= Self::Premium
    }

    fn has_premium_discount(self) -> bool {
        self.has_premium_access() && !self.has_staff_free_unlock()
    }

    fn effective_price(self, base_price: u64, is_starter: bool) -> u64 {
        if is_starter || self.has_staff_free_unlock() {
            return 0;
        }
        if self.has_premium_discount() {
            let discounted = ((base_price as f64) * 0.75).round();
            let rounded_step = ((discounted / 5.0).round() as u64) * 5;
            return rounded_step.max(5);
        }
        base_price
    }
}

fn looks_like_uuid_hex(raw: &str) -> Option<String> {
    let hex: String = raw
        .trim()
        .chars()
        .filter(|c| *c != '-')
        .collect::<String>()
        .to_ascii_lowercase();
    if hex.len() == 32 && hex.chars().all(|c| c.is_ascii_hexdigit()) {
        Some(hex)
    } else {
        None
    }
}

fn merge_rank_json_into(
    raw: &str,
    by_uuid: &mut HashMap<String, StarRank>,
    by_name: &mut HashMap<String, StarRank>,
) {
    let Ok(parsed) = serde_json::from_str::<Value>(raw) else {
        return;
    };
    let Some(root) = parsed.as_object() else {
        return;
    };

    let mut register_identifier = |ident: &str, rank: StarRank| {
        let trimmed = ident.trim();
        if trimmed.is_empty() {
            return;
        }
        if let Some(uuid_hex) = looks_like_uuid_hex(trimmed) {
            by_uuid
                .entry(uuid_hex)
                .and_modify(|cur| {
                    if rank > *cur {
                        *cur = rank;
                    }
                })
                .or_insert(rank);
        } else {
            by_name
                .entry(trimmed.to_ascii_lowercase())
                .and_modify(|cur| {
                    if rank > *cur {
                        *cur = rank;
                    }
                })
                .or_insert(rank);
        }
    };

    if let Some(ranks_obj) = root.get("ranks").and_then(|v| v.as_object()) {
        for (rank_key, val) in ranks_obj {
            let Some(rank) = StarRank::from_str_alias(rank_key) else {
                continue;
            };
            if let Some(arr) = val.as_array() {
                for el in arr {
                    if let Some(s) = el.as_str() {
                        register_identifier(s, rank);
                    } else if let Some(obj) = el.as_object() {
                        if let Some(u) = obj.get("uuid").and_then(|v| v.as_str()) {
                            register_identifier(u, rank);
                        }
                        if let Some(n) = obj.get("name").and_then(|v| v.as_str()) {
                            register_identifier(n, rank);
                        }
                    }
                }
            }
        }
    }

    if let Some(players_obj) = root.get("players").and_then(|v| v.as_object()) {
        for (ident, val) in players_obj {
            if let Some(rank_str) = val.as_str() {
                if let Some(rank) = StarRank::from_str_alias(rank_str) {
                    register_identifier(ident, rank);
                }
            }
        }
    }
}

pub(crate) fn resolve_account_rank(
    profile_dir: Option<&Path>,
    settings: &crate::models::LauncherSettings,
    account_uuid: &str,
    account_username: Option<&str>,
) -> StarRank {
    let mut by_uuid: HashMap<String, StarRank> = HashMap::new();
    let mut by_name: HashMap<String, StarRank> = HashMap::new();

    // 1. Inspect Star Client JARs (profile mods and latest dev jar) matching RankManager.openResourceStream()
    let mut jar_candidates: Vec<PathBuf> = Vec::new();
    if let Some(dir) = profile_dir {
        let mods_dir = dir.join("mods");
        if let Ok(read) = fs::read_dir(&mods_dir) {
            for entry in read.flatten() {
                let name = entry.file_name().to_string_lossy().to_ascii_lowercase();
                if name.starts_with("starclient-") && name.ends_with(".jar") {
                    jar_candidates.push(entry.path());
                }
            }
        }
    }
    for dev_jar in find_all_dev_starclient_jars(settings) {
        jar_candidates.push(PathBuf::from(dev_jar.path));
    }
    for jar_path in jar_candidates {
        if let Ok(f) = fs::File::open(&jar_path) {
            if let Ok(mut zip) = zip::ZipArchive::new(f) {
                if let Ok(mut entry) = zip.by_name("assets/starclient/ranks.json") {
                    let mut s = String::new();
                    if entry.read_to_string(&mut s).is_ok() {
                        merge_rank_json_into(&s, &mut by_uuid, &mut by_name);
                    }
                }
            }
        }
    }

    // 2. Inspect workspace / profile ranks.json if present
    let mut file_candidates: Vec<PathBuf> = Vec::new();
    if let Some(dir) = profile_dir {
        file_candidates.push(dir.join("config").join("starclient").join("ranks.json"));
    }
    file_candidates.extend([
        PathBuf::from(r"src\main\resources\assets\starclient\ranks.json"),
        PathBuf::from(r"..\src\main\resources\assets\starclient\ranks.json"),
        PathBuf::from(
            r"c:\Users\Administrator\Desktop\Coding\MC_Client\src\main\resources\assets\starclient\ranks.json",
        ),
    ]);
    for p in file_candidates {
        if p.is_file() {
            if let Ok(raw) = fs::read_to_string(&p) {
                merge_rank_json_into(&raw, &mut by_uuid, &mut by_name);
            }
        }
    }

    let mut best = StarRank::User;
    if let Some(hex_uuid) = looks_like_uuid_hex(account_uuid) {
        if let Some(r) = by_uuid.get(&hex_uuid) {
            best = best.max(*r);
        }
    }
    if let Some(name) = account_username {
        let norm = name.trim().to_ascii_lowercase();
        if !norm.is_empty() {
            if let Some(r) = by_name.get(&norm) {
                best = best.max(*r);
            }
        }
    }
    best
}

pub fn resolve_account_rank_name(
    profile_dir: Option<&Path>,
    settings: &crate::models::LauncherSettings,
    account_uuid: &str,
    account_username: Option<&str>,
) -> String {
    resolve_account_rank(profile_dir, settings, account_uuid, account_username)
        .as_str()
        .to_string()
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub(crate) struct StoredWallet {
    #[serde(default)]
    pub star_coins: u64,
    #[serde(default)]
    pub lifetime_earned: u64,
    #[serde(default)]
    pub lifetime_spent: u64,
    #[serde(default)]
    pub last_daily_claim_date: String,
    #[serde(default)]
    pub daily_streak: i32,
    #[serde(default)]
    pub best_daily_streak: i32,
    #[serde(default)]
    pub last_web_sync_epoch_ms: u64,
    #[serde(default)]
    pub unlocked_cosmetics: BTreeSet<String>,
}

impl StoredWallet {
    pub(crate) fn ensure_starter(&mut self) {
        self.unlocked_cosmetics
            .insert(FREE_STARTER_CAPE_ID.to_string());
    }
}

pub(crate) fn normalize_account_key(account_uuid: &str) -> String {
    let trimmed = account_uuid.trim().to_ascii_lowercase();
    if let Ok(parsed) = Uuid::parse_str(&trimmed) {
        return parsed.to_string();
    }
    let hex_only: String = trimmed.chars().filter(|c| c.is_ascii_hexdigit()).collect();
    if hex_only.len() == 32 {
        return format!(
            "{}-{}-{}-{}-{}",
            &hex_only[0..8],
            &hex_only[8..12],
            &hex_only[12..16],
            &hex_only[16..20],
            &hex_only[20..32]
        );
    }
    trimmed
}

fn reward_for_streak_day(day: i32) -> u64 {
    match day {
        d if d <= 1 => 100,
        2 => 125,
        3 => 150,
        4 => 175,
        5 => 200,
        6 => 250,
        _ => 350,
    }
}

fn cosmetic_accounts_path(profile_dir: &Path) -> PathBuf {
    profile_dir
        .join("config")
        .join("starclient")
        .join("cosmetic_accounts.json")
}

pub(crate) fn load_all_wallets(profile_dir: &Path) -> BTreeMap<String, StoredWallet> {
    let path = cosmetic_accounts_path(profile_dir);
    let mut map = BTreeMap::new();
    let Ok(raw) = fs::read_to_string(&path) else {
        return map;
    };
    let Ok(parsed) = serde_json::from_str::<Value>(&raw) else {
        return map;
    };
    let Some(root_obj) = parsed.as_object() else {
        return map;
    };
    let accounts_obj = root_obj
        .get("accounts")
        .and_then(|v| v.as_object())
        .unwrap_or(root_obj);

    for (key, val) in accounts_obj {
        if let Ok(mut w) = serde_json::from_value::<StoredWallet>(val.clone()) {
            w.ensure_starter();
            map.insert(key.clone(), w);
        }
    }
    map
}

pub(crate) fn save_all_wallets(
    profile_dir: &Path,
    wallets: &mut BTreeMap<String, StoredWallet>,
) -> Result<(), String> {
    let cfg_dir = profile_dir.join("config").join("starclient");
    fs::create_dir_all(&cfg_dir)
        .map_err(|e| format!("Failed creating config/starclient dir: {e}"))?;
    let path = cfg_dir.join("cosmetic_accounts.json");

    let mut accounts_json = serde_json::Map::new();
    for (k, w) in wallets.iter_mut() {
        w.ensure_starter();
        let unlocked: Vec<String> = w.unlocked_cosmetics.iter().cloned().collect();
        accounts_json.insert(
            k.clone(),
            json!({
                "starCoins": w.star_coins,
                "lifetimeEarned": w.lifetime_earned,
                "lifetimeSpent": w.lifetime_spent,
                "lastDailyClaimDate": w.last_daily_claim_date,
                "dailyStreak": w.daily_streak,
                "bestDailyStreak": w.best_daily_streak,
                "lastWebSyncEpochMs": w.last_web_sync_epoch_ms,
                "unlockedCosmetics": unlocked,
            }),
        );
    }

    let root = json!({
        "schemaVersion": 1,
        "accounts": accounts_json,
    });
    let out = serde_json::to_string_pretty(&root).map_err(|e| e.to_string())?;
    let tmp = cfg_dir.join("cosmetic_accounts.json.tmp");
    fs::write(&tmp, &out).map_err(|e| format!("Failed writing temp cosmetic_accounts.json: {e}"))?;
    if path.exists() {
        let _ = fs::remove_file(&path);
    }
    fs::rename(&tmp, &path)
        .map_err(|e| format!("Failed saving cosmetic_accounts.json: {e}"))?;
    Ok(())
}

pub(crate) fn resolve_account_wallet(
    wallets: &BTreeMap<String, StoredWallet>,
    account_uuid: &str,
) -> (String, StoredWallet) {
    let norm = normalize_account_key(account_uuid);
    if let Some(w) = wallets.get(&norm) {
        let mut copy = w.clone();
        copy.ensure_starter();
        return (norm, copy);
    }
    if let Some(w) = wallets.get(account_uuid) {
        let mut copy = w.clone();
        copy.ensure_starter();
        return (norm, copy);
    }
    let mut fresh = StoredWallet::default();
    fresh.ensure_starter();
    (norm, fresh)
}

fn to_wallet_info(w: &StoredWallet, rank: StarRank) -> StarWalletInfo {
    let today = Local::now().date_naive();
    let today_str = today.format("%Y-%m-%d").to_string();
    let yesterday_str = (today - Duration::days(1)).format("%Y-%m-%d").to_string();

    let can_claim_daily = w.last_daily_claim_date != today_str;
    let next_streak = if w.last_daily_claim_date == today_str {
        w.daily_streak.max(1)
    } else if w.last_daily_claim_date == yesterday_str {
        (w.daily_streak + 1).max(1)
    } else {
        1
    };
    let display_streak = if w.last_daily_claim_date == today_str
        || w.last_daily_claim_date == yesterday_str
    {
        w.daily_streak.max(0)
    } else {
        0
    };

    StarWalletInfo {
        star_coins: w.star_coins,
        lifetime_earned: w.lifetime_earned,
        lifetime_spent: w.lifetime_spent,
        daily_streak: display_streak,
        best_daily_streak: w.best_daily_streak.max(0),
        can_claim_daily,
        next_daily_reward: reward_for_streak_day(next_streak),
        unlocked_ids: w.unlocked_cosmetics.iter().cloned().collect(),
        account_rank: rank.as_str().to_string(),
        has_staff_free_unlock: rank.has_staff_free_unlock(),
        has_premium_access: rank.has_premium_access(),
        has_premium_discount: rank.has_premium_discount(),
    }
}

fn official_cape_tier(id: &str) -> (&'static str, u64) {
    match id {
        "2011" | "mojangstudios" | "1mill" => ("LEGENDARY", 1500),
        "2012" | "2013" | "2015" | "2016" | "alpha" | "newmojang" | "oldmojang"
        | "blue_new_developer" | "lazuli_developer" | "bugtracker" | "unused2011_1"
        | "unused2011_2" | "unused2011_3" => ("LEGENDARY", 1250),
        "8bit_blood_lunar"
        | "aurora_cape"
        | "black_optfine_cape"
        | "black_sword"
        | "byjoes_minecon_cape"
        | "calvin_blue_lunar"
        | "cubed_cape_2025"
        | "cubedcon"
        | "dark_gold"
        | "dark_purple"
        | "forest_dusk"
        | "galaxy"
        | "galaxy_migrator"
        | "hero"
        | "hypixel"
        | "jckt_optifine_cape"
        | "jiingys_custom_of"
        | "mcd_sinister_cape"
        | "migratorplus_cape"
        | "moonlight_trail"
        | "notnico_sunset_cape"
        | "omega"
        | "omega_cape_recolor"
        | "pastel_aesthetic"
        | "prismarine"
        | "purple_migration_v2"
        | "rainbow_creeper"
        | "red_omega"
        | "speedsilverpurplunar"
        | "standard_optfine_cape"
        | "starry_sunset"
        | "sword_cape"
        | "twisted"
        | "xnestorio1" => ("EPIC", 800),
        "bacon"
        | "cobalt"
        | "cookie_cape"
        | "coppercape"
        | "dannybstyle"
        | "frogcape"
        | "gr8_escape"
        | "halloween"
        | "julianclark"
        | "minecraftexperiencevillagerrescue"
        | "minecraftmarketplace"
        | "mrmessiah"
        | "newyears"
        | "oxeye"
        | "pi"
        | "pride_cape"
        | "progresspridecape"
        | "pumpkin_cape"
        | "realms"
        | "scrolls"
        | "snailcape"
        | "sniffercape"
        | "translator_chinese"
        | "translator_crowdin"
        | "translator_japan"
        | "turk_bayragi"
        | "turtle"
        | "valentinecape"
        | "veteran_cape_grass"
        | "xboxbirthday"
        | "xmas"
        | "zombie_horse" => ("RARE", 500),
        _ => ("COMMON", 300),
    }
}

fn format_cape_display_name(id: &str) -> String {
    id.split('_')
        .map(|w| match w {
            "1mill" => "1 Million".to_string(),
            "2011" => "Minecon 2011".to_string(),
            "2012" => "Minecon 2012".to_string(),
            "2013" => "Minecon 2013".to_string(),
            "2015" => "Minecon 2015".to_string(),
            "2016" => "Minecon 2016".to_string(),
            "optfine" | "of" => "OptiFine".to_string(),
            "mcd" => "Dungeons".to_string(),
            "mojangstudios" => "Mojang Studios".to_string(),
            "newmojang" => "New Mojang".to_string(),
            "oldmojang" => "Old Mojang".to_string(),
            "frogcape" => "Frog".to_string(),
            "coppercape" => "Copper".to_string(),
            "snailcape" => "Snail".to_string(),
            "sniffercape" => "Sniffer".to_string(),
            "valentinecape" => "Valentine".to_string(),
            "progresspridecape" => "Progress Pride".to_string(),
            "xboxbirthday" => "Xbox Birthday".to_string(),
            "newyears" => "New Years".to_string(),
            "cubedcon" => "CubedCon".to_string(),
            "dannybstyle" => "dannyBstyle".to_string(),
            "julianclark" => "JulianClark".to_string(),
            "mrmessiah" => "MrMessiah".to_string(),
            "minecraftmarketplace" => "Marketplace".to_string(),
            "minecraftexperiencevillagerrescue" => "Villager Rescue".to_string(),
            _ => {
                let mut ch = w.chars();
                match ch.next() {
                    Some(first) => format!("{}{}", first.to_ascii_uppercase(), ch.as_str()),
                    None => String::new(),
                }
            }
        })
        .collect::<Vec<_>>()
        .join(" ")
}

fn build_star_cosmetic_presets(
    profile_dir: &Path,
    settings: &crate::models::LauncherSettings,
    unlocked: &HashSet<String>,
    rank: StarRank,
) -> Vec<StarCosmeticPreset> {
    let mut texture_cache: std::collections::HashMap<String, String> =
        std::collections::HashMap::new();

    // Load bundled cape PNGs from workspace assets if present
    let dev_capes_dirs = [
        PathBuf::from(r"src\main\resources\assets\starclient\textures\capes"),
        PathBuf::from(r"..\src\main\resources\assets\starclient\textures\capes"),
        PathBuf::from(
            r"c:\Users\Administrator\Desktop\Coding\MC_Client\src\main\resources\assets\starclient\textures\capes",
        ),
    ];
    for dir in dev_capes_dirs {
        if dir.is_dir() {
            if let Ok(read) = fs::read_dir(&dir) {
                for entry in read.flatten() {
                    let p = entry.path();
                    if p.is_file() {
                        if let Some(stem) = p.file_stem().and_then(|s| s.to_str()) {
                            if let Ok(bytes) = fs::read(&p) {
                                texture_cache.entry(stem.to_string()).or_insert_with(|| {
                                    format!("data:image/png;base64,{}", STANDARD.encode(bytes))
                                });
                            }
                        }
                    }
                }
            }
        }
    }

    // Also inspect any StarClient-*.jar in profile/mods or dev build/libs for bundled capes
    let mut jar_candidates: Vec<PathBuf> = Vec::new();
    for dev_jar in find_all_dev_starclient_jars(settings) {
        jar_candidates.push(PathBuf::from(dev_jar.path));
    }
    let mods_dir = profile_dir.join("mods");
    if let Ok(read) = fs::read_dir(mods_dir) {
        for entry in read.flatten() {
            let name = entry.file_name().to_string_lossy().to_ascii_lowercase();
            if name.starts_with("starclient-") && name.ends_with(".jar") {
                jar_candidates.push(entry.path());
            }
        }
    }
    for jar_path in jar_candidates {
        if let Ok(f) = fs::File::open(&jar_path) {
            if let Ok(mut zip) = zip::ZipArchive::new(f) {
                for i in 0..zip.len() {
                    if let Ok(mut entry) = zip.by_index(i) {
                        let name = entry.name().to_string();
                        if let Some(rest) = name.strip_prefix("assets/starclient/textures/capes/") {
                            if let Some(stem) = rest.strip_suffix(".png") {
                                if !texture_cache.contains_key(stem) {
                                    let mut buf = Vec::new();
                                    if entry.read_to_end(&mut buf).is_ok() {
                                        texture_cache.insert(
                                            stem.to_string(),
                                            format!(
                                                "data:image/png;base64,{}",
                                                STANDARD.encode(buf)
                                            ),
                                        );
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    let is_owned = |id: &str| {
        id == FREE_STARTER_CAPE_ID || rank.has_staff_free_unlock() || unlocked.contains(id)
    };
    let eff_price = |id: &str, base: u64| rank.effective_price(base, id == FREE_STARTER_CAPE_ID);

    let curated_capes = [
        (
            "starclient_official",
            "Celestial Star",
            "STARTER",
            0u64,
            false,
            "Official Star Client starter celestial star cape",
        ),
        (
            "animated_chroma",
            "Rainbow Chroma",
            "MYTHIC",
            2500u64,
            true,
            "Flowing animated rainbow spectrum cape",
        ),
        (
            "animated_cosmic",
            "Cosmic Pulse",
            "MYTHIC",
            2500u64,
            true,
            "Animated deep-space cosmic pulse cape",
        ),
        (
            "pass_frostfall_mythic",
            "Frostfall Aurora",
            "MYTHIC",
            2500u64,
            true,
            "Seasonal Star Pass Mythic animated winter aurora cape",
        ),
        (
            "pass_astral_nova",
            "Astral Nova",
            "MYTHIC",
            2500u64,
            true,
            "Seasonal Star Pass Mythic animated astral nebula cape",
        ),
        (
            "pass_solstice_flare",
            "Solstice Flare",
            "MYTHIC",
            2500u64,
            true,
            "Seasonal Star Pass Mythic animated solar flare cape",
        ),
        (
            "pass_phantom_eclipse",
            "Phantom Eclipse",
            "MYTHIC",
            2500u64,
            true,
            "Seasonal Star Pass Mythic animated crimson eclipse cape",
        ),
        (
            "galaxy_nebula",
            "Galaxy Nebula",
            "EPIC",
            950u64,
            false,
            "Deep space nebula cloud with twinkling stars",
        ),
        (
            "cyber_neon",
            "Cyber Neon",
            "EPIC",
            900u64,
            false,
            "Futuristic neon cyan & magenta cyber grid",
        ),
        (
            "crimson_flame",
            "Crimson Flame",
            "EPIC",
            850u64,
            false,
            "Rising fiery embers and magma plumes",
        ),
        (
            "sakura_blossom",
            "Sakura Blossom",
            "EPIC",
            850u64,
            false,
            "Delicate Japanese cherry blossom petals",
        ),
        (
            "void_abyssal",
            "Void Abyssal",
            "EPIC",
            1000u64,
            false,
            "Mystic Ender void rift with teal energy",
        ),
        (
            "emerald_matrix",
            "Emerald Matrix",
            "EPIC",
            800u64,
            false,
            "Cascading digital green cyber code",
        ),
        ("1mill", "1 Million", "LEGENDARY", 1500u64, false, "Official 1 Million cape"),
        ("2011", "Minecon 2011", "LEGENDARY", 1500u64, false, "Official Minecon 2011 cape"),
        (
            "mojangstudios",
            "Mojang Studios",
            "LEGENDARY",
            1500u64,
            false,
            "Official Mojang Studios cape",
        ),
        ("2012", "Minecon 2012", "LEGENDARY", 1250u64, false, "Official Minecon 2012 cape"),
        ("2013", "Minecon 2013", "LEGENDARY", 1250u64, false, "Official Minecon 2013 cape"),
        ("2015", "Minecon 2015", "LEGENDARY", 1250u64, false, "Official Minecon 2015 cape"),
        ("2016", "Minecon 2016", "LEGENDARY", 1250u64, false, "Official Minecon 2016 cape"),
        ("aurora_cape", "Aurora Cape", "EPIC", 800u64, false, "Official Aurora Shimmer cape"),
        ("hypixel", "Hypixel Cape", "EPIC", 800u64, false, "Classic Hypixel emblem cape"),
        ("galaxy", "Galaxy Cape", "EPIC", 800u64, false, "Starlight cosmos cape"),
        (
            "black_optfine_cape",
            "Black OptiFine",
            "EPIC",
            800u64,
            false,
            "Sleek dark OptiFine cape",
        ),
    ];

    let mut out = Vec::new();
    for (id, name, rarity, base_price, animated, desc) in curated_capes {
        out.push(StarCosmeticPreset {
            id: id.to_string(),
            name: name.to_string(),
            category: "CAPE".to_string(),
            rarity: rarity.to_string(),
            description: desc.to_string(),
            texture_data_url: texture_cache.get(id).cloned(),
            price: eff_price(id, base_price),
            owned: is_owned(id),
            animated,
        });
    }

    // Add remaining textures discovered on disk/jar not in curated top list
    let mut extras: Vec<String> = texture_cache
        .keys()
        .filter(|k| !out.iter().any(|p| p.id == **k))
        .cloned()
        .collect();
    extras.sort();
    for id in extras {
        let (rarity, base_price) = official_cape_tier(&id);
        out.push(StarCosmeticPreset {
            id: id.clone(),
            name: format_cape_display_name(&id),
            category: "CAPE".to_string(),
            rarity: rarity.to_string(),
            description: "Official Star Client collection cape".to_string(),
            texture_data_url: texture_cache.get(&id).cloned(),
            price: eff_price(&id, base_price),
            owned: is_owned(&id),
            animated: false,
        });
    }

    let wings = [
        (
            "dragon_void",
            "Dragon Void",
            "LEGENDARY",
            1800u64,
            "Massive dark obsidian wings with violet energy",
        ),
        (
            "angel_light",
            "Archangel Light",
            "LEGENDARY",
            1500u64,
            "Radiant feathery white wings with celestial glow",
        ),
        (
            "demon_flame",
            "Demonic Flame",
            "LEGENDARY",
            1500u64,
            "Charcoal bat wings with crackling molten lava",
        ),
        (
            "fairy_prismatic",
            "Prismatic Fairy",
            "LEGENDARY",
            1600u64,
            "Delicate iridescent wings with shifting pastel hue",
        ),
        (
            "cyber_mecha",
            "Cyber Mecha Thrusters",
            "LEGENDARY",
            1700u64,
            "Sleek neon cyan thruster blades with glowing plasma vents",
        ),
        (
            "phoenix_solar",
            "Phoenix Solar Wings",
            "LEGENDARY",
            1900u64,
            "Layered fiery gold and crimson solar feather plumes",
        ),
        (
            "frost_crystal",
            "Frostfall Crystal Wings",
            "LEGENDARY",
            1750u64,
            "Translucent sculpted glacier shards with frost core",
        ),
        (
            "celestial_starlight",
            "Celestial Starlight",
            "MYTHIC",
            2600u64,
            "Floating detached starlight ribbon wing segments",
        ),
        (
            "monarch_butterfly",
            "Monarch Butterfly",
            "EPIC",
            1200u64,
            "Vibrant orange, gold and obsidian 4-lobe butterfly wings",
        ),
        (
            "bone_wither",
            "Wither Bone Wings",
            "EPIC",
            1350u64,
            "Skeletal obsidian and pale bone-rib dragon frame",
        ),
        (
            "sakura_petals",
            "Sakura Blossom Wings",
            "EPIC",
            1250u64,
            "Delicate layered pink cherry blossom petal fans",
        ),
        (
            "steampunk_clockwork",
            "Clockwork Brass Wings",
            "LEGENDARY",
            1850u64,
            "Articulated brass mechanical wings with spinning cogs",
        ),
    ];
    for (id, name, rarity, base_price, desc) in wings {
        out.push(StarCosmeticPreset {
            id: id.to_string(),
            name: name.to_string(),
            category: "WINGS".to_string(),
            rarity: rarity.to_string(),
            description: desc.to_string(),
            texture_data_url: None,
            price: eff_price(id, base_price),
            owned: is_owned(id),
            animated: false,
        });
    }

    let headwear = [
        (
            "angel_halo",
            "Golden Halo",
            "LEGENDARY",
            1200u64,
            "Floating radiant divine halo ring above head",
        ),
        (
            "demon_horns",
            "Infernal Horns",
            "EPIC",
            1100u64,
            "Curved obsidian & crimson demonic horns",
        ),
        (
            "ninja_bandana",
            "Shinobi Bandana",
            "EPIC",
            850u64,
            "Sleek midnight headband with fluttering sash tails",
        ),
        (
            "cat_ears",
            "Neko Ears",
            "EPIC",
            950u64,
            "Cute stylish cat ears perched on top of head",
        ),
        (
            "royal_crown",
            "Royal Golden Crown",
            "LEGENDARY",
            1500u64,
            "3D crenellated gold crown inset with ruby & sapphire gems",
        ),
        (
            "gaming_headset",
            "Neon Gaming Headset",
            "EPIC",
            1050u64,
            "3D glowing RGB earcups, headband & curved boom mic",
        ),
        (
            "wizard_hat",
            "Arcane Wizard Hat",
            "EPIC",
            1150u64,
            "Tall starry violet pointed hat with golden buckle",
        ),
        (
            "samurai_kabuto",
            "Shogun Kabuto",
            "LEGENDARY",
            1450u64,
            "Crimson & obsidian samurai crest with golden crescent",
        ),
        (
            "cyber_visor",
            "Cyberpunk Visor",
            "EPIC",
            1000u64,
            "Glowing wraparound neon HUD combat visor",
        ),
        (
            "straw_hat",
            "Sunweaver Straw Hat",
            "RARE",
            750u64,
            "Wide woven golden straw hat with crimson ribbon band",
        ),
        (
            "bunny_ears",
            "Floppy Bunny Ears",
            "RARE",
            850u64,
            "Tall animated 3D bunny ears with soft bounce & twitch",
        ),
        (
            "astral_orbit",
            "Astral Star Crown",
            "MYTHIC",
            2400u64,
            "Orbiting radiant mini-stars and lunar crescents",
        ),
    ];
    for (id, name, rarity, base_price, desc) in headwear {
        out.push(StarCosmeticPreset {
            id: id.to_string(),
            name: name.to_string(),
            category: "HEADWEAR".to_string(),
            rarity: rarity.to_string(),
            description: desc.to_string(),
            texture_data_url: None,
            price: eff_price(id, base_price),
            owned: is_owned(id),
            animated: false,
        });
    }

    let pets = [
        (
            "pet_star_wisp",
            "Celestial Star Wisp",
            "MYTHIC",
            2500u64,
            "Radiant celestial star spirit with rotating orbital ring",
        ),
        (
            "pet_mini_dragon",
            "Baby Ender Dragon",
            "LEGENDARY",
            1900u64,
            "Flapping miniature Ender Dragon with glowing violet eyes",
        ),
        (
            "pet_cyber_drone",
            "Scout Cyber Drone",
            "EPIC",
            1300u64,
            "Hovering quad-rotor cyber drone with scanning cyan optics",
        ),
        (
            "pet_phoenix_chick",
            "Ember Phoenix Chick",
            "LEGENDARY",
            1750u64,
            "Fiery golden-crimson phoenix chick with flapping wings",
        ),
        (
            "pet_mini_wolf",
            "Loyal Mini Wolf",
            "RARE",
            950u64,
            "Blocky mini wolf with crimson collar & wagging tail",
        ),
        (
            "pet_arctic_fox",
            "Arctic Snow Fox",
            "EPIC",
            1150u64,
            "Fluffy snow fox that curls up for naps when you're AFK",
        ),
        (
            "pet_calico_cat",
            "Lucky Calico Cat",
            "RARE",
            900u64,
            "Playful calico kitten with swishing tail & head tilt",
        ),
        (
            "pet_mini_golem",
            "Pocket Iron Golem",
            "LEGENDARY",
            1600u64,
            "Tiny stalwart iron golem carrying a bright red poppy",
        ),
    ];
    for (id, name, rarity, base_price, desc) in pets {
        out.push(StarCosmeticPreset {
            id: id.to_string(),
            name: name.to_string(),
            category: "PET".to_string(),
            rarity: rarity.to_string(),
            description: desc.to_string(),
            texture_data_url: None,
            price: eff_price(id, base_price),
            owned: is_owned(id),
            animated: false,
        });
    }

    let auras = [
        (
            "stardust",
            "Stardust Orbit",
            "RARE",
            500u64,
            "Orbiting golden-white 3D star crystals with twinkling stardust",
        ),
        (
            "hearts",
            "Heartbeat Halo",
            "RARE",
            550u64,
            "Floating rose-pink 3D heart orbs pulsing in a warm halo",
        ),
        (
            "flame",
            "Inferno Helix",
            "RARE",
            600u64,
            "Twin rising molten fire ribbons with crackling ember sparks",
        ),
        (
            "snow",
            "Frostfall Flurry",
            "RARE",
            650u64,
            "Rotating icy snowflake shards drifting in arctic mist",
        ),
        (
            "portal",
            "Void Vortex",
            "EPIC",
            800u64,
            "Tilted obsidian-violet rift ring swirling with dark ender wisps",
        ),
        (
            "chroma",
            "Arcane Chroma Runes",
            "EPIC",
            950u64,
            "Orbiting RGB-shifting floating rune glyphs & arcane dust",
        ),
        (
            "sakura_swirl",
            "Sakura Blossom Swirl",
            "EPIC",
            1150u64,
            "Swirling 3D cherry blossom petals in a soft spring vortex",
        ),
        (
            "emerald_wisps",
            "Emerald Spirit Wisps",
            "EPIC",
            1250u64,
            "Three bobbing luminescent jade spirit lanterns with leaf sparks",
        ),
        (
            "cyber_matrix",
            "Cyber Matrix Grid",
            "LEGENDARY",
            1650u64,
            "Rotating neon cyan & green holographic data cubes with ground ring",
        ),
        (
            "lightning_storm",
            "Lightning Storm",
            "LEGENDARY",
            1800u64,
            "Orbiting storm cloudlets with crackling electric cyan bolts",
        ),
        (
            "solar_eclipse",
            "Solar Eclipse Rings",
            "LEGENDARY",
            1950u64,
            "Interlocking tilted golden corona & dark eclipse rings",
        ),
        (
            "celestial_nova",
            "Celestial Galaxy Nova",
            "MYTHIC",
            2600u64,
            "Multi-ring tilted starfield with orbiting planets & cosmic dust",
        ),
    ];
    for (id, name, rarity, base_price, desc) in auras {
        out.push(StarCosmeticPreset {
            id: id.to_string(),
            name: name.to_string(),
            category: "AURA".to_string(),
            rarity: rarity.to_string(),
            description: desc.to_string(),
            texture_data_url: None,
            price: eff_price(id, base_price),
            owned: is_owned(id),
            animated: false,
        });
    }

    let badges = [
        ("badge_star", "Star Signet", "STARTER", 0u64, "Classic golden Star Client emblem displayed behind your name."),
        ("badge_shield", "Fair-Play Aegis", "STARTER", 0u64, "Clean silver-and-cyan shield representing fair play."),
        ("badge_heart", "Crimson Heart", "COMMON", 250u64, "Ruby-red heart badge for loyal friends and allies."),
        ("badge_sword", "Duelist Blade", "COMMON", 250u64, "Crossed steel sword crest honoring arena duelists."),
        ("badge_emerald", "Fortune Emerald", "COMMON", 250u64, "Vibrant emerald jewel badge."),
        ("badge_lightning", "Storm Bolt", "RARE", 500u64, "High-voltage cyan bolt forged in thunderstorm clouds."),
        ("badge_flame", "Blaze Ember", "RARE", 500u64, "Flickering nether flame emblem for aggressive PvPers."),
        ("badge_sun", "Solar Flare", "RARE", 500u64, "Radiant solar sunburst badge."),
        ("badge_moon", "Lunar Crescent", "RARE", 500u64, "Midnight crescent moon badge."),
        ("badge_diamond", "Prism Diamond", "EPIC", 850u64, "Faceted aqua diamond reflecting crisp pixel highlights."),
        ("badge_snowflake", "Frostfall Crystal", "EPIC", 850u64, "Intricate winter crystal unlocked from the Frostfall Star Pass."),
        ("badge_verified", "Verified Seal", "EPIC", 850u64, "Signature sky-blue verified seal badge."),
        ("badge_crown", "Royal Crown", "LEGENDARY", 1500u64, "Jeweled sovereign crown badge for top champions."),
        ("badge_og", "Founders OG", "LEGENDARY", 1500u64, "Golden veteran emblem for early Star Client players."),
        ("badge_cosmic", "Astral Nova", "MYTHIC", 2500u64, "Radiant cosmic singularity emblem pulsing with violet energy."),
        ("badge_staff", "Staff Crest", "MYTHIC", 2500u64, "Crimson-and-gold Star Client Staff & Creator crest."),
    ];
    for (id, name, rarity, base_price, desc) in badges {
        let is_starter = base_price == 0 || rarity == "STARTER";
        let badge_owned = is_starter || rank.has_staff_free_unlock() || unlocked.contains(id);
        let badge_price = rank.effective_price(base_price, is_starter);
        out.push(StarCosmeticPreset {
            id: id.to_string(),
            name: name.to_string(),
            category: "BADGE".to_string(),
            rarity: rarity.to_string(),
            description: desc.to_string(),
            texture_data_url: None,
            price: badge_price,
            owned: badge_owned,
            animated: false,
        });
    }

    out
}

fn non_empty_opt(v: Option<&Value>) -> Option<String> {
    v.and_then(|s| s.as_str())
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
}

fn read_cosmetics_from_state_obj(
    src: &Value,
    norm_key: &str,
    raw_key: &str,
) -> Option<StarAccountCosmetics> {
    let acc_entry = src.get("accountCosmetics").and_then(|ac| {
        ac.get(norm_key)
            .or_else(|| ac.get(raw_key))
            .or_else(|| {
                looks_like_uuid_hex(raw_key).and_then(|hex| ac.get(&hex))
            })
    });
    let target = acc_entry.unwrap_or(src);

    let has_any = target.get("equippedCape").is_some()
        || target.get("equippedWings").is_some()
        || target.get("equippedHeadwear").is_some()
        || target.get("equippedPet").is_some()
        || target.get("equippedAura").is_some()
        || target.get("equippedTrail").is_some()
        || target.get("equippedBadge").is_some()
        || target.get("auraMode").is_some()
        || target.get("trailMode").is_some();
    if !has_any {
        return None;
    }

    let raw_mode = non_empty_opt(target.get("auraMode"))
        .or_else(|| non_empty_opt(target.get("trailMode")))
        .unwrap_or_else(|| "Always".to_string());
    let aura_mode = if raw_mode == "Only Airborne" {
        "Only Moving".to_string()
    } else if raw_mode == "Only Moving" || raw_mode == "Only Sprinting" {
        raw_mode
    } else {
        "Always".to_string()
    };
    let aura_intensity = match non_empty_opt(target.get("auraIntensity")).as_deref() {
        Some("Low") => "Low".to_string(),
        Some("High") => "High".to_string(),
        _ => "Normal".to_string(),
    };

    Some(StarAccountCosmetics {
        equipped_cape: non_empty_opt(target.get("equippedCape")),
        equipped_wings: non_empty_opt(target.get("equippedWings")),
        equipped_headwear: non_empty_opt(target.get("equippedHeadwear")),
        equipped_pet: non_empty_opt(target.get("equippedPet")),
        equipped_aura: non_empty_opt(target.get("equippedAura"))
            .or_else(|| non_empty_opt(target.get("equippedTrail"))),
        equipped_badge: non_empty_opt(target.get("equippedBadge")),
        aura_mode,
        aura_intensity,
        hide_aura_in_first_person: target
            .get("hideAuraInFirstPerson")
            .and_then(|v| v.as_bool())
            .unwrap_or(false),
        cape_wave_speed: target
            .get("capeWaveSpeed")
            .and_then(|v| v.as_f64())
            .map(|v| v as f32)
            .unwrap_or(1.0),
        cape_wave_amplitude: target
            .get("capeWaveAmplitude")
            .and_then(|v| v.as_f64())
            .map(|v| v as f32)
            .unwrap_or(1.0),
        cape_wind_sway: target
            .get("capeWindSway")
            .and_then(|v| v.as_bool())
            .unwrap_or(true),
        auto_hide_helmet_headwear: target
            .get("autoHideHelmetHeadwear")
            .and_then(|v| v.as_bool())
            .unwrap_or(false),
        auto_hide_elytra_wings: target
            .get("autoHideElytraWings")
            .and_then(|v| v.as_bool())
            .unwrap_or(true),
    })
}

fn find_active_profile_data<'a>(root: &'a Value) -> Option<&'a Value> {
    let profiles = root.get("profiles")?.as_array()?;
    if profiles.is_empty() {
        return None;
    }
    let active_id = root.get("activeProfileId").and_then(|v| v.as_str());
    let matched = active_id
        .and_then(|aid| {
            profiles
                .iter()
                .find(|p| p.get("id").and_then(|v| v.as_str()) == Some(aid))
        })
        .unwrap_or(&profiles[0]);
    matched.get("data").filter(|d| d.is_object())
}

fn find_active_profile_data_mut<'a>(root: &'a mut Value) -> Option<&'a mut serde_json::Map<String, Value>> {
    let active_id = root
        .get("activeProfileId")
        .and_then(|v| v.as_str())
        .map(str::to_string);
    let profiles = root.get_mut("profiles")?.as_array_mut()?;
    if profiles.is_empty() {
        return None;
    }
    let idx = active_id
        .as_deref()
        .and_then(|aid| {
            profiles
                .iter()
                .position(|p| p.get("id").and_then(|v| v.as_str()) == Some(aid))
        })
        .unwrap_or(0);
    profiles[idx]
        .as_object_mut()?
        .entry("data".to_string())
        .or_insert_with(|| json!({}))
        .as_object_mut()
}

fn apply_cosmetics_to_state_map(
    map: &mut serde_json::Map<String, Value>,
    norm_key: &str,
    raw_key: &str,
    acc_obj: &Value,
    cosmetics: &StarAccountCosmetics,
) {
    map.insert(
        "equippedCape".to_string(),
        Value::String(cosmetics.equipped_cape.clone().unwrap_or_default()),
    );
    map.insert(
        "equippedWings".to_string(),
        Value::String(cosmetics.equipped_wings.clone().unwrap_or_default()),
    );
    map.insert(
        "equippedHeadwear".to_string(),
        Value::String(cosmetics.equipped_headwear.clone().unwrap_or_default()),
    );
    map.insert(
        "equippedPet".to_string(),
        Value::String(cosmetics.equipped_pet.clone().unwrap_or_default()),
    );
    map.insert(
        "equippedAura".to_string(),
        Value::String(cosmetics.equipped_aura.clone().unwrap_or_default()),
    );
    map.insert(
        "equippedBadge".to_string(),
        Value::String(cosmetics.equipped_badge.clone().unwrap_or_default()),
    );
    map.insert(
        "auraMode".to_string(),
        Value::String(if cosmetics.aura_mode.is_empty() {
            "Always".to_string()
        } else {
            cosmetics.aura_mode.clone()
        }),
    );
    map.insert(
        "auraIntensity".to_string(),
        Value::String(if cosmetics.aura_intensity.is_empty() {
            "Normal".to_string()
        } else {
            cosmetics.aura_intensity.clone()
        }),
    );
    map.insert(
        "hideAuraInFirstPerson".to_string(),
        json!(cosmetics.hide_aura_in_first_person),
    );
    map.insert("capeWaveSpeed".to_string(), json!(cosmetics.cape_wave_speed));
    map.insert(
        "capeWaveAmplitude".to_string(),
        json!(cosmetics.cape_wave_amplitude),
    );
    map.insert("capeWindSway".to_string(), json!(cosmetics.cape_wind_sway));
    map.insert(
        "autoHideHelmetHeadwear".to_string(),
        json!(cosmetics.auto_hide_helmet_headwear),
    );
    map.insert(
        "autoHideElytraWings".to_string(),
        json!(cosmetics.auto_hide_elytra_wings),
    );

    let ac = map
        .entry("accountCosmetics".to_string())
        .or_insert_with(|| json!({}));
    if let Some(ac_map) = ac.as_object_mut() {
        if raw_key != norm_key {
            ac_map.remove(raw_key);
        }
        ac_map.insert(norm_key.to_string(), acc_obj.clone());
    }
}

pub fn get_starclient_cosmetics(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    settings: &crate::models::LauncherSettings,
) -> StarCosmeticsBundle {
    let rank = resolve_account_rank(Some(profile_dir), settings, account_uuid, account_username);
    let wallets = load_all_wallets(profile_dir);
    let (norm_key, stored_wallet) = resolve_account_wallet(&wallets, account_uuid);
    let unlocked_set: HashSet<String> = stored_wallet.unlocked_cosmetics.iter().cloned().collect();
    let wallet = to_wallet_info(&stored_wallet, rank);
    let presets = build_star_cosmetic_presets(profile_dir, settings, &unlocked_set, rank);
    let primary = profile_dir
        .join("config")
        .join("starclient")
        .join("client_config.json");

    let mut cos = StarAccountCosmetics {
        aura_mode: "Always".to_string(),
        aura_intensity: "Normal".to_string(),
        hide_aura_in_first_person: false,
        cape_wave_speed: 1.0,
        cape_wave_amplitude: 1.0,
        cape_wind_sway: true,
        auto_hide_helmet_headwear: false,
        auto_hide_elytra_wings: true,
        ..Default::default()
    };

    if let Ok(raw) = fs::read_to_string(&primary) {
        if let Ok(root) = serde_json::from_str::<Value>(&raw) {
            if let Some(active_cos) = find_active_profile_data(&root)
                .and_then(|pdata| read_cosmetics_from_state_obj(pdata, &norm_key, account_uuid))
            {
                cos = active_cos;
            } else if let Some(root_cos) = read_cosmetics_from_state_obj(&root, &norm_key, account_uuid) {
                cos = root_cos;
            }
        }
    }

    StarCosmeticsBundle {
        account_cosmetics: cos,
        wallet,
        presets,
    }
}

pub fn save_starclient_cosmetics(
    profile_dir: &Path,
    account_uuid: &str,
    cosmetics: &StarAccountCosmetics,
) -> Result<(), String> {
    let norm_key = normalize_account_key(account_uuid);
    let cfg_dir = profile_dir.join("config").join("starclient");
    fs::create_dir_all(&cfg_dir)
        .map_err(|e| format!("Failed creating config/starclient dir: {e}"))?;
    let primary = cfg_dir.join("client_config.json");

    let mut root: Value = if primary.is_file() {
        fs::read_to_string(&primary)
            .ok()
            .and_then(|s| serde_json::from_str(&s).ok())
            .unwrap_or_else(|| json!({}))
    } else {
        json!({})
    };

    let acc_obj = json!({
        "equippedCape": cosmetics.equipped_cape.as_deref().unwrap_or(""),
        "equippedWings": cosmetics.equipped_wings.as_deref().unwrap_or(""),
        "equippedHeadwear": cosmetics.equipped_headwear.as_deref().unwrap_or(""),
        "equippedPet": cosmetics.equipped_pet.as_deref().unwrap_or(""),
        "equippedAura": cosmetics.equipped_aura.as_deref().unwrap_or(""),
        "equippedBadge": cosmetics.equipped_badge.as_deref().unwrap_or(""),
        "auraMode": if cosmetics.aura_mode.is_empty() { "Always" } else { &cosmetics.aura_mode },
        "auraIntensity": if cosmetics.aura_intensity.is_empty() { "Normal" } else { &cosmetics.aura_intensity },
        "hideAuraInFirstPerson": cosmetics.hide_aura_in_first_person,
        "capeWaveSpeed": cosmetics.cape_wave_speed,
        "capeWaveAmplitude": cosmetics.cape_wave_amplitude,
        "capeWindSway": cosmetics.cape_wind_sway,
        "autoHideHelmetHeadwear": cosmetics.auto_hide_helmet_headwear,
        "autoHideElytraWings": cosmetics.auto_hide_elytra_wings,
    });

    if let Some(root_map) = root.as_object_mut() {
        // Ensure ConfigManager.isValidConfigRoot() accepts launcher-created files prior to first launch
        let modules_empty = root_map
            .get("modules")
            .and_then(|v| v.as_object())
            .map(|m| m.is_empty())
            .unwrap_or(true);
        if modules_empty {
            root_map.insert("modules".to_string(), json!({ "_launcherInit": {} }));
        }
        apply_cosmetics_to_state_map(root_map, &norm_key, account_uuid, &acc_obj, cosmetics);
    }

    if let Some(profile_data_map) = find_active_profile_data_mut(&mut root) {
        apply_cosmetics_to_state_map(profile_data_map, &norm_key, account_uuid, &acc_obj, cosmetics);
    }

    let out = serde_json::to_string_pretty(&root).map_err(|e| e.to_string())?;
    let tmp = cfg_dir.join("client_config.json.tmp");
    fs::write(&tmp, &out).map_err(|e| format!("Failed writing temp config: {e}"))?;
    if primary.exists() {
        let _ = fs::remove_file(&primary);
    }
    fs::rename(&tmp, &primary).map_err(|e| format!("Failed saving client_config.json: {e}"))?;
    Ok(())
}

pub fn buy_starclient_cosmetic(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    cosmetic_id: &str,
    settings: &crate::models::LauncherSettings,
) -> Result<StarCosmeticsBundle, String> {
    let rank = resolve_account_rank(Some(profile_dir), settings, account_uuid, account_username);
    let mut wallets = load_all_wallets(profile_dir);
    let (norm_key, mut wallet) = resolve_account_wallet(&wallets, account_uuid);
    let unlocked_set: HashSet<String> = wallet.unlocked_cosmetics.iter().cloned().collect();
    let presets = build_star_cosmetic_presets(profile_dir, settings, &unlocked_set, rank);

    let preset = presets
        .iter()
        .find(|p| p.id == cosmetic_id)
        .ok_or_else(|| format!("Unknown cosmetic '{cosmetic_id}'"))?;

    if preset.owned {
        return Err(format!("You already own '{}'.", preset.name));
    }
    if wallet.star_coins < preset.price {
        return Err(format!(
            "Not enough Star Coins for '{}' (need {}, have {}).",
            preset.name, preset.price, wallet.star_coins
        ));
    }

    wallet.star_coins -= preset.price;
    wallet.lifetime_spent += preset.price;
    wallet.unlocked_cosmetics.insert(preset.id.clone());
    wallet.ensure_starter();

    if norm_key != account_uuid {
        wallets.remove(account_uuid);
    }
    wallets.insert(norm_key, wallet);
    save_all_wallets(profile_dir, &mut wallets)?;

    Ok(get_starclient_cosmetics(
        profile_dir,
        account_uuid,
        account_username,
        settings,
    ))
}

pub fn claim_daily_star_coins(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    settings: &crate::models::LauncherSettings,
) -> Result<DailyClaimResponse, String> {
    let mut wallets = load_all_wallets(profile_dir);
    let (norm_key, mut wallet) = resolve_account_wallet(&wallets, account_uuid);
    let today = Local::now().date_naive();
    let today_str = today.format("%Y-%m-%d").to_string();

    if wallet.last_daily_claim_date == today_str {
        let streak = wallet.daily_streak.max(0);
        let bundle =
            get_starclient_cosmetics(profile_dir, account_uuid, account_username, settings);
        return Ok(DailyClaimResponse {
            claimed: false,
            coins_awarded: 0,
            new_streak: streak,
            bundle,
        });
    }

    let yesterday_str = (today - Duration::days(1)).format("%Y-%m-%d").to_string();
    let next_streak = if wallet.last_daily_claim_date == yesterday_str {
        (wallet.daily_streak + 1).max(1)
    } else {
        1
    };
    let reward = reward_for_streak_day(next_streak);

    wallet.last_daily_claim_date = today_str;
    wallet.daily_streak = next_streak;
    if next_streak > wallet.best_daily_streak {
        wallet.best_daily_streak = next_streak;
    }
    wallet.star_coins += reward;
    wallet.lifetime_earned += reward;
    wallet.ensure_starter();

    if norm_key != account_uuid {
        wallets.remove(account_uuid);
    }
    wallets.insert(norm_key, wallet);
    save_all_wallets(profile_dir, &mut wallets)?;

    let bundle = get_starclient_cosmetics(profile_dir, account_uuid, account_username, settings);
    Ok(DailyClaimResponse {
        claimed: true,
        coins_awarded: reward,
        new_streak: next_streak,
        bundle,
    })
}

pub fn purchase_star_coins_bundle(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    sku: &str,
    settings: &crate::models::LauncherSettings,
) -> Result<StarCoinsBundlePurchaseResponse, String> {
    let (product_name, coins_added, bonus_cosmetics): (&str, u64, Vec<&str>) = match sku {
        "coins_500" => ("500 Star Coins", 500, vec![]),
        "coins_1200" => ("1,200 Star Coins", 1200, vec![]),
        "coins_2800" => ("2,800 Star Coins", 2800, vec![]),
        "coins_6500" => ("6,500 Star Coins", 6500, vec![]),
        "bundle_celestial_origins" => (
            "Celestial Origins Bundle",
            500,
            vec!["galaxy_nebula", "cyber_neon", "angel_light", "angel_halo"],
        ),
        "rank_premium_monthly" => ("Premium / Plus (30 Days)", 250, vec![]),
        "rank_premium_lifetime" => ("Premium / Plus (Lifetime)", 1000, vec![]),
        _ => return Err(format!("Unknown store bundle '{sku}'")),
    };

    let mut wallets = load_all_wallets(profile_dir);
    let (norm_key, mut wallet) = resolve_account_wallet(&wallets, account_uuid);

    wallet.star_coins += coins_added;
    wallet.lifetime_earned += coins_added;

    let mut newly_unlocked = Vec::new();
    for cid in bonus_cosmetics {
        if wallet.unlocked_cosmetics.insert(cid.to_string()) {
            newly_unlocked.push(cid.to_string());
        }
    }
    wallet.ensure_starter();

    if norm_key != account_uuid {
        wallets.remove(account_uuid);
    }
    wallets.insert(norm_key, wallet);
    save_all_wallets(profile_dir, &mut wallets)?;

    let uid = Uuid::new_v4().simple().to_string().to_ascii_uppercase();
    let order_number = format!("SC-{}-{}", &uid[0..4], &uid[4..8]);
    let bundle = get_starclient_cosmetics(profile_dir, account_uuid, account_username, settings);

    Ok(StarCoinsBundlePurchaseResponse {
        sku: sku.to_string(),
        product_name: product_name.to_string(),
        coins_added,
        unlocked_cosmetics: newly_unlocked,
        order_number,
        bundle,
    })
}

pub fn get_starclient_store_url(profile_dir: &Path) -> String {
    let backend_file = profile_dir
        .join("config")
        .join("starclient")
        .join("backend.json");
    let mut base = "http://localhost:3001".to_string();
    if let Ok(raw) = fs::read_to_string(&backend_file) {
        if let Ok(val) = serde_json::from_str::<Value>(&raw) {
            if let Some(url) = val.get("apiBaseUrl").and_then(|v| v.as_str()) {
                let clean = url.trim().trim_end_matches('/');
                if !clean.is_empty() {
                    base = clean.to_string();
                }
            }
        }
    }
    format!("{base}/store")
}
