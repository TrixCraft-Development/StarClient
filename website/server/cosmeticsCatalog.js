// Complete Star Client Cosmetics, Ranks & Store Catalog (1:1 synced with CosmeticManager.java)

export const RANKS_META = {
  USER: { id: 'USER', name: 'Normal User', color: '#E2E8F0', order: 0 },
  PREMIUM: { id: 'PREMIUM', name: 'Premium / Plus', color: '#EC4899', order: 1 },
  PARTNER: { id: 'PARTNER', name: 'Partner / VIP', color: '#A855F7', order: 2 },
  QA: { id: 'QA', name: 'QA', color: '#FACC15', order: 3 },
  MODERATOR: { id: 'MODERATOR', name: 'Moderator', color: '#14B8A6', order: 4 },
  DEVELOPER: { id: 'DEVELOPER', name: 'Developer', color: '#38BDF8', order: 5 },
  ADMIN: { id: 'ADMIN', name: 'Admin', color: '#EF4444', order: 6 },
  OWNER: { id: 'OWNER', name: 'Owner', color: '#DC2626', order: 7 },
};

export const RARITY_META = {
  STARTER: { label: 'STARTER', color: '#34D399' },
  COMMON: { label: 'COMMON', color: '#94A3B8' },
  RARE: { label: 'RARE', color: '#60A5FA' },
  EPIC: { label: 'EPIC', color: '#A78BFA' },
  LEGENDARY: { label: 'LEGENDARY', color: '#FBBF24' },
  MYTHIC: { label: 'MYTHIC', color: '#F472B6' },
};

const LEGENDARY_OFFICIAL = new Set([
  '1mill', '2011', '2012', '2013', '2015', '2016',
  'alpha', 'mojangstudios', 'newmojang', 'oldmojang',
  'blue_new_developer', 'lazuli_developer', 'bugtracker',
  'unused2011_1', 'unused2011_2', 'unused2011_3',
]);

const EPIC_OFFICIAL = new Set([
  '8bit_blood_lunar', 'calvin_blue_lunar', 'speedsilverpurplunar',
  'aurora_cape', 'black_optfine_cape', 'jckt_optifine_cape',
  'jiingys_custom_of', 'standard_optfine_cape',
  'black_sword', 'sword_cape', 'hero', 'hypixel',
  'galaxy', 'galaxy_migrator', 'moonlight_trail', 'starry_sunset',
  'omega', 'omega_cape_recolor', 'red_omega',
  'dark_gold', 'dark_purple', 'mcd_sinister_cape',
  'migratorplus_cape', 'purple_migration_v2', 'veteran_cape_grass',
  'byjoes_minecon_cape', 'cubed_cape_2025', 'cubedcon',
  'rainbow_creeper', 'prismarine', 'notnico_sunset_cape', 'xnestorio1',
]);

const RARE_OFFICIAL = new Set([
  'bacon', 'cobalt', 'cookie_cape', 'coppercape', 'dannybstyle',
  'forest_dusk', 'frogcape', 'gr8_escape', 'halloween',
  'julianclark', 'minecraftexperiencevillagerrescue', 'minecraftmarketplace',
  'mrmessiah', 'newyears', 'oxeye', 'pastel_aesthetic', 'pi',
  'pride_cape', 'progresspridecape', 'pumpkin_cape', 'realms',
  'scrolls', 'snailcape', 'sniffercape', 'translator_chinese',
  'translator_crowdin', 'translator_japan', 'turk_bayragi',
  'turtle', 'twisted', 'valentinecape', 'xboxbirthday',
  'xmas', 'zombie_horse',
]);

function officialCape(id, displayName, description, icon) {
  let rarity = 'COMMON';
  let basePrice = 300;
  if (LEGENDARY_OFFICIAL.has(id)) {
    rarity = 'LEGENDARY';
    basePrice = id === '2011' || id === 'mojangstudios' || id === '1mill' ? 1500 : 1250;
  } else if (EPIC_OFFICIAL.has(id)) {
    rarity = 'EPIC';
    basePrice = 800;
  } else if (RARE_OFFICIAL.has(id)) {
    rarity = 'RARE';
    basePrice = 500;
  }
  return {
    id,
    displayName,
    type: 'CAPE',
    rarity,
    basePrice,
    requiresPremium: false,
    isAnimated: false,
    description,
    icon,
    capeTexture: `/assets/capes/${id}.png`,
  };
}

export const COSMETICS_CATALOG = [
  // Starter & Star Client Originals
  { id: 'starclient_official', displayName: 'Celestial Star', type: 'CAPE', rarity: 'STARTER', basePrice: 0, requiresPremium: false, isAnimated: false, description: 'Official Star Client starter celestial star cape', icon: '✦', gradient: 'linear-gradient(135deg, #0ea5e9, #1e1b4b)' },
  { id: 'galaxy_nebula', displayName: 'Galaxy Nebula', type: 'CAPE', rarity: 'EPIC', basePrice: 950, requiresPremium: false, isAnimated: false, description: 'Deep space nebula cloud with twinkling stars', icon: '🌌', gradient: 'linear-gradient(135deg, #7c3aed, #0f172a)' },
  { id: 'cyber_neon', displayName: 'Cyber Neon', type: 'CAPE', rarity: 'EPIC', basePrice: 900, requiresPremium: false, isAnimated: false, description: 'Futuristic neon cyan & magenta cyber grid', icon: '⚡', gradient: 'linear-gradient(135deg, #06b6d4, #ec4899)' },
  { id: 'crimson_flame', displayName: 'Crimson Flame', type: 'CAPE', rarity: 'EPIC', basePrice: 850, requiresPremium: false, isAnimated: false, description: 'Rising fiery embers and magma plumes', icon: '🔥', gradient: 'linear-gradient(135deg, #ef4444, #f59e0b)' },
  { id: 'sakura_blossom', displayName: 'Sakura Blossom', type: 'CAPE', rarity: 'EPIC', basePrice: 850, requiresPremium: false, isAnimated: false, description: 'Delicate Japanese cherry blossom petals', icon: '🌸', gradient: 'linear-gradient(135deg, #f472b6, #fda4af)' },
  { id: 'void_abyssal', displayName: 'Void Abyssal', type: 'CAPE', rarity: 'EPIC', basePrice: 1000, requiresPremium: false, isAnimated: false, description: 'Mystic Ender void rift with teal energy', icon: '👁', gradient: 'linear-gradient(135deg, #14b8a6, #020617)' },
  { id: 'emerald_matrix', displayName: 'Emerald Matrix', type: 'CAPE', rarity: 'EPIC', basePrice: 800, requiresPremium: false, isAnimated: false, description: 'Cascading digital green cyber code', icon: '🟩', gradient: 'linear-gradient(135deg, #10b981, #064e3b)' },

  // 82 Official Capes
  officialCape('1mill', '1 Million', 'Official 1 Million cape', '🎟'),
  officialCape('2011', 'Minecon 2011', 'Official Minecon 2011 cape', '🎟'),
  officialCape('2012', 'Minecon 2012', 'Official Minecon 2012 cape', '🎟'),
  officialCape('2013', 'Minecon 2013', 'Official Minecon 2013 cape', '🎟'),
  officialCape('2015', 'Minecon 2015', 'Official Minecon 2015 cape', '🎟'),
  officialCape('2016', 'Minecon 2016', 'Official Minecon 2016 cape', '🎟'),
  officialCape('8bit_blood_lunar', '8-Bit Blood Lunar', 'Official 8-Bit Blood Lunar cape', '🌙'),
  officialCape('alpha', 'Alpha', 'Official Alpha cape', '✦'),
  officialCape('aurora_cape', 'Aurora Cape', 'Official Aurora Cape', '✦'),
  officialCape('bacon', 'Bacon Cape', 'Official Bacon Cape', '🍪'),
  officialCape('black_optfine_cape', 'Black OptiFine', 'Official Black OptiFine cape', '⚡'),
  officialCape('black_sword', 'Black Sword', 'Official Black Sword cape', '⚔'),
  officialCape('blue_new_developer', 'Blue Developer', 'Official Blue Developer cape', '🛠'),
  officialCape('bugtracker', 'Bug Tracker', 'Official Bug Tracker cape', '🛠'),
  officialCape('byjoes_minecon_cape', 'ByJoes Minecon', 'Official ByJoes Minecon cape', '🎟'),
  officialCape('calvin_blue_lunar', 'Calvin Blue Lunar', 'Official Calvin Blue Lunar cape', '🌙'),
  officialCape('cobalt', 'Cobalt Cape', 'Official Cobalt Cape', '✦'),
  officialCape('cookie_cape', 'Cookie Cape', 'Official Cookie Cape', '🍪'),
  officialCape('coppercape', 'Copper Cape', 'Official Copper Cape', '✦'),
  officialCape('cubed_cape_2025', 'Cubed 2025', 'Official Cubed 2025 cape', '✦'),
  officialCape('cubedcon', 'CubedCon', 'Official CubedCon cape', '✦'),
  officialCape('dannybstyle', 'DannyBstyle', 'Official DannyBstyle cape', '✦'),
  officialCape('dark_gold', 'Dark Gold', 'Official Dark Gold cape', '✦'),
  officialCape('dark_purple', 'Dark Purple', 'Official Dark Purple cape', '✦'),
  officialCape('forest_dusk', 'Forest Dusk', 'Official Forest Dusk cape', '✦'),
  officialCape('frogcape', 'Frog Cape', 'Official Frog Cape', '🐢'),
  officialCape('galaxy_migrator', 'Galaxy Migrator', 'Official Galaxy Migrator cape', '🌌'),
  officialCape('galaxy', 'Galaxy Cape', 'Official Galaxy Cape', '🌌'),
  officialCape('gr8_escape', 'Great Escape', 'Official Great Escape cape', '✦'),
  officialCape('halloween', 'Halloween', 'Official Halloween cape', '🎉'),
  officialCape('hero', 'Hero Cape', 'Official Hero Cape', '⚔'),
  officialCape('hypixel', 'Hypixel Cape', 'Official Hypixel Cape', '✦'),
  officialCape('jckt_optifine_cape', 'Jckt OptiFine', 'Official Jckt OptiFine cape', '⚡'),
  officialCape('jiingys_custom_of', 'Jiingy Custom OF', 'Official Jiingy Custom OF cape', '⚡'),
  officialCape('julianclark', 'Julian Clark', 'Official Julian Clark cape', '✦'),
  officialCape('lazuli_developer', 'Lazuli Developer', 'Official Lazuli Developer cape', '🛠'),
  officialCape('mcd_sinister_cape', 'MCD Sinister', 'Official MCD Sinister cape', '✦'),
  officialCape('migratorplus_cape', 'Migrator Plus', 'Official Migrator Plus cape', '✦'),
  officialCape('minecraftexperiencevillagerrescue', 'Villager Rescue', 'Official Villager Rescue cape', '⚔'),
  officialCape('minecraftmarketplace', 'Marketplace Cape', 'Official Marketplace Cape', '✦'),
  officialCape('mojangstudios', 'Mojang Studios', 'Official Mojang Studios cape', '🛠'),
  officialCape('moonlight_trail', 'Moonlight Trail', 'Official Moonlight Trail cape', '🌌'),
  officialCape('mrmessiah', 'MrMessiah', 'Official MrMessiah cape', '✦'),
  officialCape('newmojang', 'New Mojang', 'Official New Mojang cape', '🛠'),
  officialCape('newyears', 'New Years', 'Official New Years cape', '🎉'),
  officialCape('notnico_sunset_cape', 'NotNico Sunset', 'Official NotNico Sunset cape', '✦'),
  officialCape('oldmojang', 'Old Mojang', 'Official Old Mojang cape', '🛠'),
  officialCape('omega_cape_recolor', 'Omega Recolor', 'Official Omega Recolor cape', '✦'),
  officialCape('omega', 'Omega Cape', 'Official Omega Cape', '✦'),
  officialCape('oxeye', 'Oxeye Daisy', 'Official Oxeye Daisy cape', '✦'),
  officialCape('pastel_aesthetic', 'Pastel Aesthetic', 'Official Pastel Aesthetic cape', '✦'),
  officialCape('pi', 'Pi Cape', 'Official Pi Cape', '✦'),
  officialCape('pride_cape', 'Pride Cape', 'Official Pride Cape', '🌈'),
  officialCape('prismarine', 'Prismarine Cape', 'Official Prismarine Cape', '✦'),
  officialCape('progresspridecape', 'Progress Pride', 'Official Progress Pride cape', '🌈'),
  officialCape('pumpkin_cape', 'Pumpkin Cape', 'Official Pumpkin Cape', '🍪'),
  officialCape('purple_migration_v2', 'Purple Migration V2', 'Official Purple Migration V2 cape', '✦'),
  officialCape('rainbow_creeper', 'Rainbow Creeper', 'Official Rainbow Creeper cape', '🌈'),
  officialCape('realms', 'Realms Cape', 'Official Realms Cape', '✦'),
  officialCape('red_omega', 'Red Omega', 'Official Red Omega cape', '✦'),
  officialCape('scrolls', 'Scrolls Cape', 'Official Scrolls Cape', '✦'),
  officialCape('snailcape', 'Snail Cape', 'Official Snail Cape', '🐢'),
  officialCape('sniffercape', 'Sniffer Cape', 'Official Sniffer Cape', '🐢'),
  officialCape('speedsilverpurplunar', 'SpeedSilver Purple', 'Official SpeedSilver Purple cape', '🌙'),
  officialCape('standard_optfine_cape', 'Standard OptiFine', 'Official Standard OptiFine cape', '⚡'),
  officialCape('starry_sunset', 'Starry Sunset', 'Official Starry Sunset cape', '🌌'),
  officialCape('sword_cape', 'Sword Cape', 'Official Sword Cape', '⚔'),
  officialCape('translator_chinese', 'Chinese Translator', 'Official Chinese Translator cape', '🛠'),
  officialCape('translator_crowdin', 'Crowdin Translator', 'Official Crowdin Translator cape', '🛠'),
  officialCape('translator_japan', 'Japanese Translator', 'Official Japanese Translator cape', '🛠'),
  officialCape('turk_bayragi', 'Turk Bayragi', 'Official Turk Bayragi cape', '✦'),
  officialCape('turtle', 'Turtle Cape', 'Official Turtle Cape', '🐢'),
  officialCape('twisted', 'Twisted Cape', 'Official Twisted Cape', '✦'),
  officialCape('unused2011_1', 'Unused Minecon 2011 #1', 'Official Unused Minecon 2011 #1 cape', '🎟'),
  officialCape('unused2011_2', 'Unused Minecon 2011 #2', 'Official Unused Minecon 2011 #2 cape', '🎟'),
  officialCape('unused2011_3', 'Unused Minecon 2011 #3', 'Official Unused Minecon 2011 #3 cape', '🎟'),
  officialCape('valentinecape', 'Valentine Cape', 'Official Valentine Cape', '🎉'),
  officialCape('veteran_cape_grass', 'Veteran Grass', 'Official Veteran Grass cape', '✦'),
  officialCape('xboxbirthday', 'Xbox Birthday', 'Official Xbox Birthday cape', '🎉'),
  officialCape('xmas', 'Christmas Cape', 'Official Christmas Cape', '🎉'),
  officialCape('xnestorio1', 'xNestorio Cape', 'Official xNestorio Cape', '✦'),
  officialCape('zombie_horse', 'Zombie Horse', 'Official Zombie Horse cape', '🐢'),

  // Mythic Animated Capes (Requires Premium+)
  { id: 'animated_chroma', displayName: 'Animated Chroma', type: 'CAPE', rarity: 'MYTHIC', basePrice: 2500, requiresPremium: true, isAnimated: true, description: 'Flowing smooth RGB rainbow spectrum', icon: '🌈', gradient: 'linear-gradient(135deg, #ec4899, #8b5cf6, #06b6d4)' },
  { id: 'animated_cosmic', displayName: 'Animated Cosmic', type: 'CAPE', rarity: 'MYTHIC', basePrice: 2500, requiresPremium: true, isAnimated: true, description: 'Pulsing star shimmer and celestial core', icon: '✨', gradient: 'linear-gradient(135deg, #f59e0b, #6366f1, #0f172a)' },

  // 3D Wings
  { id: 'dragon_void', displayName: 'Dragon Void', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1800, requiresPremium: false, isAnimated: false, description: 'Massive dark obsidian wings with violet energy', icon: '🐉', gradient: 'linear-gradient(135deg, #7c3aed, #1e1b4b)' },
  { id: 'angel_light', displayName: 'Archangel Light', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1500, requiresPremium: false, isAnimated: false, description: 'Radiant feathery white wings with celestial glow', icon: '🪽', gradient: 'linear-gradient(135deg, #fde68a, #38bdf8)' },
  { id: 'demon_flame', displayName: 'Demonic Flame', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1500, requiresPremium: false, isAnimated: false, description: 'Charcoal bat wings with crackling molten lava', icon: '🦇', gradient: 'linear-gradient(135deg, #ef4444, #450a0a)' },
  { id: 'fairy_prismatic', displayName: 'Prismatic Fairy', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1600, requiresPremium: false, isAnimated: false, description: 'Delicate iridescent wings with shifting pastel hue', icon: '🧚', gradient: 'linear-gradient(135deg, #f472b6, #67e8f9)' },

  // 3D Headwear
  { id: 'angel_halo', displayName: 'Golden Halo', type: 'HEADWEAR', rarity: 'LEGENDARY', basePrice: 1200, requiresPremium: false, isAnimated: false, description: 'Floating radiant divine halo ring above head', icon: '👑', gradient: 'linear-gradient(135deg, #fbbf24, #b45309)' },
  { id: 'demon_horns', displayName: 'Infernal Horns', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 1100, requiresPremium: false, isAnimated: false, description: 'Curved obsidian & crimson demonic horns', icon: '😈', gradient: 'linear-gradient(135deg, #dc2626, #18181b)' },
  { id: 'ninja_bandana', displayName: 'Shinobi Bandana', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 850, requiresPremium: false, isAnimated: false, description: 'Sleek midnight headband with fluttering sash tails', icon: '🥷', gradient: 'linear-gradient(135deg, #38bdf8, #0f172a)' },
  { id: 'cat_ears', displayName: 'Neko Ears', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 950, requiresPremium: false, isAnimated: false, description: 'Cute stylish cat ears perched on top of head', icon: '🐱', gradient: 'linear-gradient(135deg, #f472b6, #7e22ce)' },

  // Particle Trails
  { id: 'stardust', displayName: 'Stardust Sparkles', type: 'TRAIL', rarity: 'EPIC', basePrice: 750, requiresPremium: false, isAnimated: false, description: 'Drifting celestial end rod sparkles', icon: '⭐', gradient: 'linear-gradient(135deg, #fde047, #38bdf8)' },
  { id: 'flame', displayName: 'Blazing Flame', type: 'TRAIL', rarity: 'RARE', basePrice: 650, requiresPremium: false, isAnimated: false, description: 'Fiery sparks and embers left in your wake', icon: '🔥', gradient: 'linear-gradient(135deg, #fb923c, #dc2626)' },
  { id: 'hearts', displayName: 'Love Aura', type: 'TRAIL', rarity: 'RARE', basePrice: 550, requiresPremium: false, isAnimated: false, description: 'Floating passionate hearts fluttering around you', icon: '💖', gradient: 'linear-gradient(135deg, #fb7185, #be123c)' },
  { id: 'portal', displayName: 'Void Rift', type: 'TRAIL', rarity: 'EPIC', basePrice: 850, requiresPremium: false, isAnimated: false, description: 'Mystic purple portal rift particles swirling behind', icon: '🌀', gradient: 'linear-gradient(135deg, #a855f7, #3b0764)' },
  { id: 'chroma', displayName: 'Runic Chroma', type: 'TRAIL', rarity: 'EPIC', basePrice: 950, requiresPremium: false, isAnimated: false, description: 'Enchanted galactic magic runes emitting softly', icon: '🔮', gradient: 'linear-gradient(135deg, #818cf8, #2dd4bf)' },
  { id: 'snow', displayName: 'Winter Snowflake', type: 'TRAIL', rarity: 'RARE', basePrice: 450, requiresPremium: false, isAnimated: false, description: 'Crisp arctic snowflakes gently drifting down', icon: '❄', gradient: 'linear-gradient(135deg, #bae6fd, #0284c7)' },
];

export const COSMETICS_BY_ID = Object.fromEntries(COSMETICS_CATALOG.map((c) => [c.id, c]));

export function computeEffectiveCoinPrice(cosmetic, rank = 'USER') {
  if (!cosmetic || cosmetic.basePrice <= 0 || cosmetic.rarity === 'STARTER') return 0;
  const rankMeta = RANKS_META[rank] || RANKS_META.USER;
  if (rankMeta.order >= RANKS_META.DEVELOPER.order) return 0; // Staff free
  if (rankMeta.order >= RANKS_META.PREMIUM.order) {
    const disc = Math.round(cosmetic.basePrice * 0.75);
    return Math.max(5, Math.round(disc / 5) * 5);
  }
  return cosmetic.basePrice;
}
