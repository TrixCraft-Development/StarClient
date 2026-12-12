use std::collections::{BTreeMap, BTreeSet};
use std::fs;
use std::path::{Path, PathBuf};

use chrono::{Datelike, Local, NaiveDate, NaiveDateTime};
use serde::{Deserialize, Serialize};
use serde_json::{json, Value};

use crate::models::LauncherSettings;
use crate::studio::{
    load_all_wallets, normalize_account_key, resolve_account_rank, resolve_account_wallet,
    save_all_wallets, StoredWallet,
};

pub const MAX_TIER: u32 = 50;
pub const XP_PER_TIER: u64 = 500;
pub const PREMIUM_COST_COINS: u64 = 1000;
pub const TIER_SKIP_COST_COINS: u64 = 150;

#[derive(Debug, Clone)]
struct PassThemeMeta {
    name: &'static str,
    subtitle: &'static str,
    primary_hex: &'static str,
    secondary_hex: &'static str,
    mythic_cape_id: &'static str,
    mythic_cape_name: &'static str,
    featured_badge_id: &'static str,
    featured_badge_name: &'static str,
}

fn theme_for_month(month: u32) -> PassThemeMeta {
    match month {
        1 => PassThemeMeta {
            name: "Astral Dawn",
            subtitle: "Celestial new-year alignment & violet starlight",
            primary_hex: "#818cf8",
            secondary_hex: "#22d3ee",
            mythic_cape_id: "pass_astral_nova",
            mythic_cape_name: "Astral Nova",
            featured_badge_id: "badge_cosmic",
            featured_badge_name: "Astral Nova",
        },
        2 => PassThemeMeta {
            name: "Crimson Bloom",
            subtitle: "Ruby rose petals & fiery heartforge",
            primary_hex: "#f43f5e",
            secondary_hex: "#fda4af",
            mythic_cape_id: "pass_phantom_eclipse",
            mythic_cape_name: "Phantom Eclipse",
            featured_badge_id: "badge_heart",
            featured_badge_name: "Crimson Heart",
        },
        3 => PassThemeMeta {
            name: "Verdant Gale",
            subtitle: "Spring equinox winds & emerald monoliths",
            primary_hex: "#10b981",
            secondary_hex: "#6ee7b7",
            mythic_cape_id: "pass_astral_nova",
            mythic_cape_name: "Astral Nova",
            featured_badge_id: "badge_emerald",
            featured_badge_name: "Fortune Emerald",
        },
        4 => PassThemeMeta {
            name: "Sakura Drift",
            subtitle: "Drifting cherry blossoms under sunlit skies",
            primary_hex: "#f472b6",
            secondary_hex: "#fbcfe8",
            mythic_cape_id: "pass_solstice_flare",
            mythic_cape_name: "Solstice Flare",
            featured_badge_id: "badge_sun",
            featured_badge_name: "Solar Flare",
        },
        5 => PassThemeMeta {
            name: "Sunspire",
            subtitle: "Golden sky citadel & radiant solar crests",
            primary_hex: "#fbbf24",
            secondary_hex: "#fef08a",
            mythic_cape_id: "pass_solstice_flare",
            mythic_cape_name: "Solstice Flare",
            featured_badge_id: "badge_crown",
            featured_badge_name: "Royal Crown",
        },
        6 => PassThemeMeta {
            name: "Solstice Blaze",
            subtitle: "Longest daylight firestorm & amber trails",
            primary_hex: "#f97316",
            secondary_hex: "#fde047",
            mythic_cape_id: "pass_solstice_flare",
            mythic_cape_name: "Solstice Flare",
            featured_badge_id: "badge_flame",
            featured_badge_name: "Blaze Ember",
        },
        7 => PassThemeMeta {
            name: "Tidal Rift",
            subtitle: "Deep ocean prism waves & thunderbolts",
            primary_hex: "#0ea5e9",
            secondary_hex: "#67e8f9",
            mythic_cape_id: "pass_astral_nova",
            mythic_cape_name: "Astral Nova",
            featured_badge_id: "badge_diamond",
            featured_badge_name: "Prism Diamond",
        },
        8 => PassThemeMeta {
            name: "Solar Eclipse",
            subtitle: "Midnight totality & golden corona",
            primary_hex: "#a855f7",
            secondary_hex: "#fbbf24",
            mythic_cape_id: "pass_phantom_eclipse",
            mythic_cape_name: "Phantom Eclipse",
            featured_badge_id: "badge_moon",
            featured_badge_name: "Lunar Crescent",
        },
        9 => PassThemeMeta {
            name: "Amber Harvest",
            subtitle: "Autumn twilight & forged gold sigils",
            primary_hex: "#d97706",
            secondary_hex: "#fcd34d",
            mythic_cape_id: "pass_solstice_flare",
            mythic_cape_name: "Solstice Flare",
            featured_badge_id: "badge_og",
            featured_badge_name: "Founders OG",
        },
        10 => PassThemeMeta {
            name: "Phantom Hollow",
            subtitle: "Spectral dread moon & midnight blades",
            primary_hex: "#dc2626",
            secondary_hex: "#9333ea",
            mythic_cape_id: "pass_phantom_eclipse",
            mythic_cape_name: "Phantom Eclipse",
            featured_badge_id: "badge_sword",
            featured_badge_name: "Duelist Blade",
        },
        11 => PassThemeMeta {
            name: "Iron Ember",
            subtitle: "Frosted steel foundry & glowing embers",
            primary_hex: "#ea580c",
            secondary_hex: "#94a3b8",
            mythic_cape_id: "pass_frostfall_mythic",
            mythic_cape_name: "Frostfall Aurora",
            featured_badge_id: "badge_shield",
            featured_badge_name: "Fair-Play Aegis",
        },
        _ => PassThemeMeta {
            name: "Frostfall",
            subtitle: "Winter solstice aurora & crystal frost",
            primary_hex: "#38bdf8",
            secondary_hex: "#e0f2fe",
            mythic_cape_id: "pass_frostfall_mythic",
            mythic_cape_name: "Frostfall Aurora",
            featured_badge_id: "badge_snowflake",
            featured_badge_name: "Frostfall Crystal",
        },
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarPassRewardDto {
    pub reward_type: String,
    pub coins: u64,
    pub cosmetic_id: Option<String>,
    pub label: String,
    pub icon: String,
}

impl StarPassRewardDto {
    fn coins(amount: u64) -> Self {
        Self {
            reward_type: "COINS".to_string(),
            coins: amount,
            cosmetic_id: None,
            label: format!("{amount} Star Coins"),
            icon: "🪙".to_string(),
        }
    }

    fn cosmetic(id: &str, label: &str, icon: &str) -> Self {
        Self {
            reward_type: "COSMETIC".to_string(),
            coins: 0,
            cosmetic_id: Some(id.to_string()),
            label: label.to_string(),
            icon: icon.to_string(),
        }
    }

    fn badge(id: &str, label: &str, icon: &str) -> Self {
        Self {
            reward_type: "BADGE".to_string(),
            coins: 0,
            cosmetic_id: Some(id.to_string()),
            label: label.to_string(),
            icon: icon.to_string(),
        }
    }
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarPassTierDto {
    pub tier: u32,
    pub free_reward: Option<StarPassRewardDto>,
    pub premium_reward: Option<StarPassRewardDto>,
    pub free_claimed: bool,
    pub premium_claimed: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
pub struct StoredPassQuest {
    #[serde(default)]
    pub id: String,
    #[serde(default)]
    pub cadence: String,
    #[serde(default)]
    pub title: String,
    #[serde(default)]
    pub stat_key: String,
    #[serde(default)]
    pub target_delta: u64,
    #[serde(default)]
    pub baseline_value: u64,
    #[serde(default)]
    pub last_observed_value: u64,
    #[serde(default)]
    pub xp_reward: u64,
    #[serde(default)]
    pub completed: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarPassQuestDto {
    pub id: String,
    pub cadence: String,
    pub title: String,
    pub stat_key: String,
    pub progress: u64,
    pub target_delta: u64,
    pub xp_reward: u64,
    pub completed: bool,
}

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct StarPassStateDto {
    pub season_id: String,
    pub theme_name: String,
    pub theme_subtitle: String,
    pub primary_color: String,
    pub secondary_color: String,
    pub date_range: String,
    pub countdown: String,
    pub xp: u64,
    pub current_tier: u32,
    pub max_tier: u32,
    pub xp_per_tier: u64,
    pub xp_into_tier: u64,
    pub premium_cost: u64,
    pub tier_skip_cost: u64,
    pub premium_active: bool,
    pub rank_free_premium: bool,
    pub star_coins: u64,
    pub claimable_count: u32,
    pub last_rollover_summary: String,
    pub status_message: Option<String>,
    pub tiers: Vec<StarPassTierDto>,
    pub quests: Vec<StarPassQuestDto>,
}

#[derive(Debug, Clone, Serialize, Deserialize, Default)]
#[serde(rename_all = "camelCase")]
struct StoredPassAccount {
    #[serde(default)]
    season_id: String,
    #[serde(default)]
    xp: u64,
    #[serde(default)]
    premium_purchased: bool,
    #[serde(default)]
    claimed_free_tiers: BTreeSet<u32>,
    #[serde(default)]
    claimed_premium_tiers: BTreeSet<u32>,
    #[serde(default)]
    daily_date: String,
    #[serde(default)]
    weekly_key: String,
    #[serde(default)]
    quests: Vec<StoredPassQuest>,
    #[serde(default)]
    last_rollover_summary: String,
}

#[derive(Debug, Default)]
struct StatsTotals {
    blocks_mined: u64,
    blocks_placed: u64,
    items_crafted: u64,
    mob_kills: u64,
    player_kills: u64,
    critical_hits: u64,
    blocks_traveled: u64,
    multiplayer_time_sec: u64,
    playtime_sec: u64,
}

impl StatsTotals {
    fn get(&self, key: &str) -> u64 {
        match key {
            "blocksMined" => self.blocks_mined,
            "blocksPlaced" => self.blocks_placed,
            "itemsCrafted" => self.items_crafted,
            "mobKills" => self.mob_kills,
            "playerKills" => self.player_kills,
            "criticalHits" => self.critical_hits,
            "blocksTraveled" => self.blocks_traveled,
            "multiplayerTimeSec" => self.multiplayer_time_sec,
            "playtimeSec" => self.playtime_sec,
            _ => 0,
        }
    }
}

fn end_of_month_day(year: i32, month: u32) -> u32 {
    let (ny, nm) = if month == 12 {
        (year + 1, 1)
    } else {
        (year, month + 1)
    };
    let next_first = NaiveDate::from_ymd_opt(ny, nm, 1).unwrap_or_else(|| Local::now().date_naive());
    (next_first - chrono::Duration::days(1)).day()
}

fn format_date_range(year: i32, month: u32) -> String {
    let end_day = end_of_month_day(year, month);
    format!("01.{month:02}.{year} - {end_day:02}.{month:02}.{year}")
}

fn countdown_label(now: NaiveDateTime) -> String {
    let y = now.year();
    let m = now.month();
    let (ny, nm) = if m == 12 { (y + 1, 1) } else { (y, m + 1) };
    let Some(next_start) = NaiveDate::from_ymd_opt(ny, nm, 1).and_then(|d| d.and_hms_opt(0, 0, 0))
    else {
        return "Ending soon".to_string();
    };
    let diff = next_start.signed_duration_since(now);
    let total_hours = diff.num_hours();
    if total_hours <= 0 {
        return "Ending soon".to_string();
    }
    let days = total_hours / 24;
    let hours = total_hours % 24;
    format!("{days}d {hours}h left")
}

fn tier_from_xp(xp: u64) -> u32 {
    ((xp / XP_PER_TIER) as u32 + 1).clamp(1, MAX_TIER)
}

fn xp_into_tier(xp: u64) -> u64 {
    let cap_base = ((MAX_TIER - 1) as u64) * XP_PER_TIER;
    if tier_from_xp(xp) >= MAX_TIER && xp >= cap_base {
        (xp - cap_base).min(XP_PER_TIER)
    } else {
        xp % XP_PER_TIER
    }
}

fn build_tiers_for_month(month: u32) -> Vec<(u32, Option<StarPassRewardDto>, Option<StarPassRewardDto>)> {
    let theme = theme_for_month(month);
    let mut out = Vec::with_capacity(MAX_TIER as usize);
    for t in 1..=MAX_TIER {
        let free = match t {
            5 => Some(StarPassRewardDto::cosmetic("sakura_blossom", "Sakura Blossom", "🌸")),
            10 => Some(StarPassRewardDto::badge("badge_heart", "Crimson Heart Badge", "❤")),
            15 => Some(StarPassRewardDto::cosmetic("snow", "Winter Snowflake Trail", "❄")),
            20 => Some(StarPassRewardDto::coins(250)),
            25 => Some(StarPassRewardDto::badge(
                theme.featured_badge_id,
                &format!("{} Badge", theme.featured_badge_name),
                "🏅",
            )),
            30 => Some(StarPassRewardDto::cosmetic("emerald_matrix", "Emerald Matrix", "❇")),
            35 => Some(StarPassRewardDto::coins(350)),
            40 => Some(StarPassRewardDto::badge("badge_lightning", "Storm Bolt Badge", "⚡")),
            45 => Some(StarPassRewardDto::coins(500)),
            50 => Some(StarPassRewardDto::cosmetic("galaxy_nebula", "Galaxy Nebula Cape", "🌌")),
            _ if t % 2 == 1 => Some(StarPassRewardDto::coins(if t >= 30 { 125 } else { 75 })),
            _ => None,
        };
        let prem = match t {
            1 => Some(StarPassRewardDto::badge("badge_verified", "Verified Seal Badge", "✔")),
            5 => Some(StarPassRewardDto::cosmetic("cyber_neon", "Cyber Neon Cape", "⚡")),
            10 => Some(StarPassRewardDto::cosmetic("ninja_bandana", "Shinobi Bandana", "🥷")),
            15 => Some(StarPassRewardDto::cosmetic("crimson_flame", "Crimson Flame Cape", "🔥")),
            20 => Some(StarPassRewardDto::badge("badge_diamond", "Prism Diamond Badge", "◆")),
            25 => Some(StarPassRewardDto::cosmetic("angel_halo", "Golden Halo", "👑")),
            30 => Some(StarPassRewardDto::cosmetic("dragon_void", "Dragon Void Wings", "🐉")),
            35 => Some(StarPassRewardDto::badge("badge_crown", "Royal Crown Badge", "♛")),
            40 => Some(StarPassRewardDto::cosmetic("angel_light", "Archangel Light Wings", "🪽")),
            45 => Some(StarPassRewardDto::cosmetic("animated_cosmic", "Animated Cosmic Cape", "✨")),
            48 => Some(StarPassRewardDto::badge("badge_cosmic", "Astral Nova Badge", "✦")),
            50 => Some(StarPassRewardDto::cosmetic(
                theme.mythic_cape_id,
                &format!("{} (Mythic)", theme.mythic_cape_name),
                "👑",
            )),
            _ => Some(StarPassRewardDto::coins(if t >= 35 {
                250
            } else if t >= 15 {
                175
            } else {
                100
            })),
        };
        out.push((t, free, prem));
    }
    out
}

fn star_pass_path(profile_dir: &Path) -> PathBuf {
    profile_dir
        .join("config")
        .join("starclient")
        .join("star_pass.json")
}

fn read_stats_totals(profile_dir: &Path) -> StatsTotals {
    let path = profile_dir
        .join("config")
        .join("starclient")
        .join("stats.json");
    let mut totals = StatsTotals::default();
    let Ok(raw) = fs::read_to_string(path) else {
        return totals;
    };
    let Ok(parsed) = serde_json::from_str::<Value>(&raw) else {
        return totals;
    };
    let read_side = |key: &str| parsed.get(key).and_then(|v| v.as_object());
    let sp = read_side("singleplayer");
    let mp = read_side("multiplayer");

    let sum_u64 = |field: &str| -> u64 {
        let a = sp.and_then(|o| o.get(field)).and_then(|v| v.as_u64()).unwrap_or(0);
        let b = mp.and_then(|o| o.get(field)).and_then(|v| v.as_u64()).unwrap_or(0);
        a.saturating_add(b)
    };
    let sum_f64_u64 = |field: &str| -> u64 {
        let a = sp.and_then(|o| o.get(field)).and_then(|v| v.as_f64()).unwrap_or(0.0);
        let b = mp.and_then(|o| o.get(field)).and_then(|v| v.as_f64()).unwrap_or(0.0);
        (a + b).round().max(0.0) as u64
    };

    totals.blocks_mined = sum_u64("blocksMined");
    totals.blocks_placed = sum_u64("blocksPlaced");
    totals.items_crafted = sum_u64("itemsCrafted");
    totals.mob_kills = sum_u64("mobKills");
    totals.player_kills = sum_u64("playerKills");
    totals.critical_hits = sum_u64("criticalHits");
    totals.blocks_traveled = sum_f64_u64("blocksTraveled");
    let mp_time = mp.and_then(|o| o.get("playtimeSeconds")).and_then(|v| v.as_u64()).unwrap_or(0);
    let sp_time = sp.and_then(|o| o.get("playtimeSeconds")).and_then(|v| v.as_u64()).unwrap_or(0);
    let menu_time = parsed
        .get("menuPlaytimeSeconds")
        .and_then(|v| v.as_u64())
        .unwrap_or(0);
    totals.multiplayer_time_sec = mp_time;
    totals.playtime_sec = sp_time.saturating_add(mp_time).saturating_add(menu_time);
    totals
}

fn load_all_pass_states(profile_dir: &Path) -> BTreeMap<String, StoredPassAccount> {
    let path = star_pass_path(profile_dir);
    let mut map = BTreeMap::new();
    let Ok(raw) = fs::read_to_string(path) else {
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

    for (k, val) in accounts_obj {
        if let Ok(acc) = serde_json::from_value::<StoredPassAccount>(val.clone()) {
            map.insert(k.clone(), acc);
        }
    }
    map
}

fn save_all_pass_states(
    profile_dir: &Path,
    states: &BTreeMap<String, StoredPassAccount>,
) -> Result<(), String> {
    let cfg_dir = profile_dir.join("config").join("starclient");
    fs::create_dir_all(&cfg_dir)
        .map_err(|e| format!("Failed creating config/starclient dir: {e}"))?;
    let path = cfg_dir.join("star_pass.json");
    let root = json!({
        "schemaVersion": 1,
        "accounts": states,
    });
    let out = serde_json::to_string_pretty(&root).map_err(|e| e.to_string())?;
    let tmp = cfg_dir.join("star_pass.json.tmp");
    fs::write(&tmp, &out).map_err(|e| format!("Failed writing star_pass.json.tmp: {e}"))?;
    if path.exists() {
        let _ = fs::remove_file(&path);
    }
    fs::rename(&tmp, &path).map_err(|e| format!("Failed saving star_pass.json: {e}"))?;
    Ok(())
}

fn grant_reward_to_wallet(wallet: &mut StoredWallet, reward: &StarPassRewardDto) {
    match reward.reward_type.as_str() {
        "COINS" => {
            wallet.star_coins = wallet.star_coins.saturating_add(reward.coins);
            wallet.lifetime_earned = wallet.lifetime_earned.saturating_add(reward.coins);
        }
        "COSMETIC" | "BADGE" => {
            if let Some(id) = &reward.cosmetic_id {
                if !id.trim().is_empty() {
                    wallet.unlocked_cosmetics.insert(id.clone());
                }
            }
        }
        _ => {}
    }
}

fn parse_season_month(season_id: &str, fallback: u32) -> u32 {
    season_id
        .split('-')
        .nth(1)
        .and_then(|m| m.parse::<u32>().ok())
        .filter(|m| (1..=12).contains(m))
        .unwrap_or(fallback)
}

fn add_daily_quests(quests: &mut Vec<StoredPassQuest>, today: NaiveDate, stats: &StatsTotals) {
    let pool = [
        ("d_mine", "Mine 120 blocks", "blocksMined", 120u64, 200u64),
        ("d_place", "Place 90 blocks", "blocksPlaced", 90, 175),
        ("d_crit", "Land 15 critical hits", "criticalHits", 15, 225),
        ("d_mobs", "Defeat 25 mobs", "mobKills", 25, 200),
        ("d_craft", "Craft 30 items", "itemsCrafted", 30, 175),
        ("d_travel", "Travel 600 blocks", "blocksTraveled", 600, 175),
        ("d_mp", "Play 20 min in Multiplayer", "multiplayerTimeSec", 1200, 250),
    ];
    let seed = (today.ordinal() as usize).wrapping_add(today.year().unsigned_abs() as usize);
    let date_str = today.format("%Y-%m-%d").to_string();
    for i in 0..3 {
        let (id, title, stat_key, target, xp) = pool[(seed + i * 2) % pool.len()];
        let base = stats.get(stat_key);
        quests.push(StoredPassQuest {
            id: format!("{id}_{date_str}"),
            cadence: "DAILY".to_string(),
            title: title.to_string(),
            stat_key: stat_key.to_string(),
            target_delta: target,
            baseline_value: base,
            last_observed_value: base,
            xp_reward: xp,
            completed: false,
        });
    }
}

fn add_weekly_quests(quests: &mut Vec<StoredPassQuest>, today: NaiveDate, stats: &StatsTotals) {
    let w = today.iso_week().week();
    let specs = [
        ("w_mine", "Mine 1,000 blocks", "blocksMined", 1000u64, 750u64),
        ("w_mp", "Play 60 min in Multiplayer", "multiplayerTimeSec", 3600, 900),
        ("w_crit", "Land 75 critical hits", "criticalHits", 75, 800),
        ("w_craft", "Craft 120 items", "itemsCrafted", 120, 700),
    ];
    for (id, title, stat_key, target, xp) in specs {
        let base = stats.get(stat_key);
        quests.push(StoredPassQuest {
            id: format!("{id}_{w}"),
            cadence: "WEEKLY".to_string(),
            title: title.to_string(),
            stat_key: stat_key.to_string(),
            target_delta: target,
            baseline_value: base,
            last_observed_value: base,
            xp_reward: xp,
            completed: false,
        });
    }
}

fn add_monthly_quests(quests: &mut Vec<StoredPassQuest>, season_id: &str, stats: &StatsTotals) {
    let specs = [
        ("m_mine", "Mine 3,500 blocks this month", "blocksMined", 3500u64, 2000u64),
        ("m_mp", "Play 5 hours in Multiplayer", "multiplayerTimeSec", 18000, 2500),
        ("m_crit", "Land 250 critical hits", "criticalHits", 250, 2000),
        ("m_travel", "Travel 15,000 blocks", "blocksTraveled", 15000, 1800),
    ];
    for (id, title, stat_key, target, xp) in specs {
        let base = stats.get(stat_key);
        quests.push(StoredPassQuest {
            id: format!("{id}_{season_id}"),
            cadence: "MONTHLY".to_string(),
            title: title.to_string(),
            stat_key: stat_key.to_string(),
            target_delta: target,
            baseline_value: base,
            last_observed_value: base,
            xp_reward: xp,
            completed: false,
        });
    }
}

fn refresh_account_and_wallet(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    settings: &LauncherSettings,
) -> (
    String,
    BTreeMap<String, StoredPassAccount>,
    BTreeMap<String, StoredWallet>,
    bool,
    bool,
) {
    let now = Local::now().naive_local();
    let cur_season = format!("{:04}-{:02}", now.year(), now.month());
    let today = now.date();
    let cur_daily = today.format("%Y-%m-%d").to_string();
    let iso_w = today.iso_week();
    let cur_weekly = format!("{}-W{}", iso_w.year(), iso_w.week());

    let rank = resolve_account_rank(Some(profile_dir), settings, account_uuid, account_username);
    let rank_free_premium = rank.has_premium_access();

    let norm_key = normalize_account_key(account_uuid);
    let mut pass_states = load_all_pass_states(profile_dir);
    let mut wallets = load_all_wallets(profile_dir);
    let (_, mut wallet) = resolve_account_wallet(&wallets, account_uuid);
    let mut state = pass_states
        .get(&norm_key)
        .or_else(|| pass_states.get(account_uuid))
        .cloned()
        .unwrap_or_default();

    let mut dirty = false;
    let mut wallet_dirty = false;
    let stats = read_stats_totals(profile_dir);

    if state.season_id.trim().is_empty() {
        state.season_id = cur_season.clone();
        dirty = true;
    } else if state.season_id != cur_season {
        let prev_month = parse_season_month(&state.season_id, if now.month() == 1 { 12 } else { now.month() - 1 });
        let earned_tier = tier_from_xp(state.xp);
        let prem = state.premium_purchased || rank_free_premium;
        let prev_tiers = build_tiers_for_month(prev_month);
        let mut granted = 0u32;
        for (tier_num, free_r, prem_r) in prev_tiers {
            if tier_num > earned_tier {
                break;
            }
            if let Some(r) = free_r {
                if !state.claimed_free_tiers.contains(&tier_num) {
                    grant_reward_to_wallet(&mut wallet, &r);
                    granted += 1;
                    wallet_dirty = true;
                }
            }
            if prem {
                if let Some(r) = prem_r {
                    if !state.claimed_premium_tiers.contains(&tier_num) {
                        grant_reward_to_wallet(&mut wallet, &r);
                        granted += 1;
                        wallet_dirty = true;
                    }
                }
            }
        }
        let prev_theme = theme_for_month(prev_month);
        state.last_rollover_summary = if granted > 0 {
            format!(
                "Auto-granted {granted} unclaimed reward(s) from {} ({}).",
                prev_theme.name, state.season_id
            )
        } else {
            String::new()
        };
        state.season_id = cur_season.clone();
        state.xp = 0;
        state.premium_purchased = false;
        state.claimed_free_tiers.clear();
        state.claimed_premium_tiers.clear();
        state.quests.clear();
        state.daily_date.clear();
        state.weekly_key.clear();
        dirty = true;
    }

    if state.daily_date != cur_daily {
        state.quests.retain(|q| q.cadence != "DAILY");
        add_daily_quests(&mut state.quests, today, &stats);
        state.daily_date = cur_daily;
        dirty = true;
    }
    if state.weekly_key != cur_weekly {
        state.quests.retain(|q| q.cadence != "WEEKLY");
        add_weekly_quests(&mut state.quests, today, &stats);
        state.weekly_key = cur_weekly;
        dirty = true;
    }
    if !state.quests.iter().any(|q| q.cadence == "MONTHLY") {
        add_monthly_quests(&mut state.quests, &cur_season, &stats);
        dirty = true;
    }

    for q in &mut state.quests {
        let cur_val = stats.get(&q.stat_key);
        if cur_val < q.baseline_value {
            q.baseline_value = cur_val;
            dirty = true;
        }
        if q.last_observed_value != cur_val {
            q.last_observed_value = cur_val;
            dirty = true;
        }
        if !q.completed && cur_val.saturating_sub(q.baseline_value) >= q.target_delta.max(1) {
            q.completed = true;
            state.xp = state.xp.saturating_add(q.xp_reward);
            dirty = true;
        }
    }

    if norm_key != account_uuid {
        pass_states.remove(account_uuid);
        wallets.remove(account_uuid);
    }
    pass_states.insert(norm_key.clone(), state);
    wallets.insert(norm_key.clone(), wallet);

    if dirty {
        let _ = save_all_pass_states(profile_dir, &pass_states);
    }
    if wallet_dirty {
        let _ = save_all_wallets(profile_dir, &mut wallets);
    }

    (
        norm_key,
        pass_states,
        wallets,
        rank_free_premium,
        dirty || wallet_dirty,
    )
}

fn to_dto(
    norm_key: &str,
    pass_states: &BTreeMap<String, StoredPassAccount>,
    wallets: &BTreeMap<String, StoredWallet>,
    rank_free_premium: bool,
    status_message: Option<String>,
) -> StarPassStateDto {
    let now = Local::now().naive_local();
    let y = now.year();
    let m = now.month();
    let theme = theme_for_month(m);
    let state = pass_states.get(norm_key).cloned().unwrap_or_default();
    let wallet = wallets.get(norm_key).cloned().unwrap_or_default();
    let cur_tier = tier_from_xp(state.xp);
    let prem_active = state.premium_purchased || rank_free_premium;
    let raw_tiers = build_tiers_for_month(m);

    let mut claimable = 0u32;
    let mut tiers_dto = Vec::with_capacity(MAX_TIER as usize);
    for (tier_num, free_r, prem_r) in raw_tiers {
        let free_claimed = state.claimed_free_tiers.contains(&tier_num);
        let premium_claimed = state.claimed_premium_tiers.contains(&tier_num);
        if tier_num <= cur_tier {
            if free_r.is_some() && !free_claimed {
                claimable += 1;
            }
            if prem_active && prem_r.is_some() && !premium_claimed {
                claimable += 1;
            }
        }
        tiers_dto.push(StarPassTierDto {
            tier: tier_num,
            free_reward: free_r,
            premium_reward: prem_r,
            free_claimed,
            premium_claimed,
        });
    }

    let quests_dto = state
        .quests
        .iter()
        .map(|q| StarPassQuestDto {
            id: q.id.clone(),
            cadence: q.cadence.clone(),
            title: q.title.clone(),
            stat_key: q.stat_key.clone(),
            progress: if q.completed {
                q.target_delta
            } else {
                q.last_observed_value
                    .saturating_sub(q.baseline_value)
                    .min(q.target_delta)
            },
            target_delta: q.target_delta.max(1),
            xp_reward: q.xp_reward,
            completed: q.completed,
        })
        .collect();

    StarPassStateDto {
        season_id: state.season_id,
        theme_name: theme.name.to_string(),
        theme_subtitle: theme.subtitle.to_string(),
        primary_color: theme.primary_hex.to_string(),
        secondary_color: theme.secondary_hex.to_string(),
        date_range: format_date_range(y, m),
        countdown: countdown_label(now),
        xp: state.xp,
        current_tier: cur_tier,
        max_tier: MAX_TIER,
        xp_per_tier: XP_PER_TIER,
        xp_into_tier: xp_into_tier(state.xp),
        premium_cost: PREMIUM_COST_COINS,
        tier_skip_cost: TIER_SKIP_COST_COINS,
        premium_active: prem_active,
        rank_free_premium,
        star_coins: wallet.star_coins,
        claimable_count: claimable,
        last_rollover_summary: state.last_rollover_summary,
        status_message,
        tiers: tiers_dto,
        quests: quests_dto,
    }
}

pub fn get_star_pass_state(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    settings: &LauncherSettings,
) -> StarPassStateDto {
    let (norm_key, pass_states, wallets, rank_free_prem, _) =
        refresh_account_and_wallet(profile_dir, account_uuid, account_username, settings);
    to_dto(&norm_key, &pass_states, &wallets, rank_free_prem, None)
}

pub fn claim_star_pass_reward(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    tier_number: u32,
    premium_track: bool,
    settings: &LauncherSettings,
) -> Result<StarPassStateDto, String> {
    let (norm_key, mut pass_states, mut wallets, rank_free_prem, _) =
        refresh_account_and_wallet(profile_dir, account_uuid, account_username, settings);
    let state = pass_states
        .get_mut(&norm_key)
        .ok_or_else(|| "Account state missing".to_string())?;
    let wallet = wallets
        .get_mut(&norm_key)
        .ok_or_else(|| "Account wallet missing".to_string())?;

    let cur_tier = tier_from_xp(state.xp);
    if tier_number == 0 || tier_number > MAX_TIER {
        return Err("Invalid tier number.".to_string());
    }
    if tier_number > cur_tier {
        return Err(format!("Reach Tier {tier_number} first!"));
    }
    let prem_active = state.premium_purchased || rank_free_prem;
    if premium_track && !prem_active {
        return Err("Unlock Star Pass Premium to claim Premium rewards!".to_string());
    }
    if (premium_track && state.claimed_premium_tiers.contains(&tier_number))
        || (!premium_track && state.claimed_free_tiers.contains(&tier_number))
    {
        return Err("Reward already claimed!".to_string());
    }

    let now = Local::now().naive_local();
    let tiers = build_tiers_for_month(now.month());
    let (_, free_r, prem_r) = &tiers[(tier_number - 1) as usize];
    let reward = if premium_track { prem_r } else { free_r }
        .as_ref()
        .ok_or_else(|| "No reward on this tier slot.".to_string())?;

    grant_reward_to_wallet(wallet, reward);
    if premium_track {
        state.claimed_premium_tiers.insert(tier_number);
    } else {
        state.claimed_free_tiers.insert(tier_number);
    }
    let label = reward.label.clone();
    save_all_pass_states(profile_dir, &pass_states)?;
    save_all_wallets(profile_dir, &mut wallets)?;

    Ok(to_dto(
        &norm_key,
        &pass_states,
        &wallets,
        rank_free_prem,
        Some(format!("Claimed {label}!")),
    ))
}

pub fn claim_all_star_pass_rewards(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    settings: &LauncherSettings,
) -> Result<StarPassStateDto, String> {
    let (norm_key, mut pass_states, mut wallets, rank_free_prem, _) =
        refresh_account_and_wallet(profile_dir, account_uuid, account_username, settings);
    let state = pass_states
        .get_mut(&norm_key)
        .ok_or_else(|| "Account state missing".to_string())?;
    let wallet = wallets
        .get_mut(&norm_key)
        .ok_or_else(|| "Account wallet missing".to_string())?;

    let cur_tier = tier_from_xp(state.xp);
    let prem_active = state.premium_purchased || rank_free_prem;
    let now = Local::now().naive_local();
    let tiers = build_tiers_for_month(now.month());
    let mut count = 0u32;

    for (tier_num, free_r, prem_r) in tiers {
        if tier_num > cur_tier {
            break;
        }
        if let Some(r) = free_r {
            if !state.claimed_free_tiers.contains(&tier_num) {
                grant_reward_to_wallet(wallet, &r);
                state.claimed_free_tiers.insert(tier_num);
                count += 1;
            }
        }
        if prem_active {
            if let Some(r) = prem_r {
                if !state.claimed_premium_tiers.contains(&tier_num) {
                    grant_reward_to_wallet(wallet, &r);
                    state.claimed_premium_tiers.insert(tier_num);
                    count += 1;
                }
            }
        }
    }

    if count > 0 {
        save_all_pass_states(profile_dir, &pass_states)?;
        save_all_wallets(profile_dir, &mut wallets)?;
    }

    let msg = if count > 0 {
        format!("Claimed {count} Star Pass reward(s)!")
    } else {
        "No unlocked rewards ready to claim yet.".to_string()
    };
    Ok(to_dto(
        &norm_key,
        &pass_states,
        &wallets,
        rank_free_prem,
        Some(msg),
    ))
}

pub fn buy_star_pass_premium(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    settings: &LauncherSettings,
) -> Result<StarPassStateDto, String> {
    let (norm_key, mut pass_states, mut wallets, rank_free_prem, _) =
        refresh_account_and_wallet(profile_dir, account_uuid, account_username, settings);
    let state = pass_states
        .get_mut(&norm_key)
        .ok_or_else(|| "Account state missing".to_string())?;
    let wallet = wallets
        .get_mut(&norm_key)
        .ok_or_else(|| "Account wallet missing".to_string())?;

    if state.premium_purchased || rank_free_prem {
        return Err("Star Pass Premium is already active this month!".to_string());
    }
    if wallet.star_coins < PREMIUM_COST_COINS {
        return Err(format!(
            "Need {PREMIUM_COST_COINS} Star Coins (you have {}).",
            wallet.star_coins
        ));
    }

    wallet.star_coins -= PREMIUM_COST_COINS;
    wallet.lifetime_spent = wallet.lifetime_spent.saturating_add(PREMIUM_COST_COINS);
    state.premium_purchased = true;
    save_all_wallets(profile_dir, &mut wallets)?;
    save_all_pass_states(profile_dir, &pass_states)?;

    let theme = theme_for_month(Local::now().month());
    Ok(to_dto(
        &norm_key,
        &pass_states,
        &wallets,
        rank_free_prem,
        Some(format!("Unlocked {} Premium Pass!", theme.name)),
    ))
}

pub fn buy_star_pass_tier_skip(
    profile_dir: &Path,
    account_uuid: &str,
    account_username: Option<&str>,
    settings: &LauncherSettings,
) -> Result<StarPassStateDto, String> {
    let (norm_key, mut pass_states, mut wallets, rank_free_prem, _) =
        refresh_account_and_wallet(profile_dir, account_uuid, account_username, settings);
    let state = pass_states
        .get_mut(&norm_key)
        .ok_or_else(|| "Account state missing".to_string())?;
    let wallet = wallets
        .get_mut(&norm_key)
        .ok_or_else(|| "Account wallet missing".to_string())?;

    if tier_from_xp(state.xp) >= MAX_TIER {
        return Err("You are already at Tier 50!".to_string());
    }
    if wallet.star_coins < TIER_SKIP_COST_COINS {
        return Err(format!(
            "Need {TIER_SKIP_COST_COINS} Star Coins for +1 Tier Skip (you have {}).",
            wallet.star_coins
        ));
    }

    wallet.star_coins -= TIER_SKIP_COST_COINS;
    wallet.lifetime_spent = wallet.lifetime_spent.saturating_add(TIER_SKIP_COST_COINS);
    state.xp = state.xp.saturating_add(XP_PER_TIER);
    let new_tier = tier_from_xp(state.xp);
    save_all_wallets(profile_dir, &mut wallets)?;
    save_all_pass_states(profile_dir, &pass_states)?;

    Ok(to_dto(
        &norm_key,
        &pass_states,
        &wallets,
        rank_free_prem,
        Some(format!("Skipped to Tier {new_tier}!")),
    ))
}
