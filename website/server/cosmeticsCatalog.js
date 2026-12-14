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
  { id: 'cyber_mecha', displayName: 'Cyber Mecha Thrusters', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1700, requiresPremium: false, isAnimated: false, description: 'Sleek neon cyan thruster blades with glowing plasma vents', icon: '⚡', gradient: 'linear-gradient(135deg, #22d3ee, #0f172a)' },
  { id: 'phoenix_solar', displayName: 'Phoenix Solar Wings', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1900, requiresPremium: false, isAnimated: false, description: 'Layered fiery gold and crimson solar feather plumes', icon: '🔥', gradient: 'linear-gradient(135deg, #f97316, #991b1b)' },
  { id: 'frost_crystal', displayName: 'Frostfall Crystal Wings', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1750, requiresPremium: false, isAnimated: false, description: 'Translucent sculpted glacier shards with frost core', icon: '❄', gradient: 'linear-gradient(135deg, #38bdf8, #0c4a6e)' },
  { id: 'celestial_starlight', displayName: 'Celestial Starlight', type: 'WINGS', rarity: 'MYTHIC', basePrice: 2600, requiresPremium: false, isAnimated: false, description: 'Floating detached starlight ribbon wing segments', icon: '✦', gradient: 'linear-gradient(135deg, #a855f7, #38bdf8)' },
  { id: 'monarch_butterfly', displayName: 'Monarch Butterfly', type: 'WINGS', rarity: 'EPIC', basePrice: 1200, requiresPremium: false, isAnimated: false, description: 'Vibrant orange, gold and obsidian 4-lobe butterfly wings', icon: '🦋', gradient: 'linear-gradient(135deg, #f97316, #18181b)' },
  { id: 'bone_wither', displayName: 'Wither Bone Wings', type: 'WINGS', rarity: 'EPIC', basePrice: 1350, requiresPremium: false, isAnimated: false, description: 'Skeletal obsidian and pale bone-rib dragon frame', icon: '☠', gradient: 'linear-gradient(135deg, #d6d3d1, #18181b)' },
  { id: 'sakura_petals', displayName: 'Sakura Blossom Wings', type: 'WINGS', rarity: 'EPIC', basePrice: 1250, requiresPremium: false, isAnimated: false, description: 'Delicate layered pink cherry blossom petal fans', icon: '🌸', gradient: 'linear-gradient(135deg, #f472b6, #831843)' },
  { id: 'steampunk_clockwork', displayName: 'Clockwork Brass Wings', type: 'WINGS', rarity: 'LEGENDARY', basePrice: 1850, requiresPremium: false, isAnimated: false, description: 'Articulated brass mechanical wings with spinning cogs', icon: '⚙', gradient: 'linear-gradient(135deg, #fbbf24, #451a03)' },

  // 3D Headwear
  { id: 'angel_halo', displayName: 'Golden Halo', type: 'HEADWEAR', rarity: 'LEGENDARY', basePrice: 1200, requiresPremium: false, isAnimated: false, description: 'Floating radiant divine halo ring above head', icon: '👑', gradient: 'linear-gradient(135deg, #fbbf24, #b45309)' },
  { id: 'demon_horns', displayName: 'Infernal Horns', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 1100, requiresPremium: false, isAnimated: false, description: 'Curved obsidian & crimson demonic horns', icon: '😈', gradient: 'linear-gradient(135deg, #dc2626, #18181b)' },
  { id: 'ninja_bandana', displayName: 'Shinobi Bandana', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 850, requiresPremium: false, isAnimated: false, description: 'Sleek midnight headband with fluttering sash tails', icon: '🥷', gradient: 'linear-gradient(135deg, #38bdf8, #0f172a)' },
  { id: 'cat_ears', displayName: 'Neko Ears', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 950, requiresPremium: false, isAnimated: false, description: 'Cute stylish cat ears perched on top of head', icon: '🐱', gradient: 'linear-gradient(135deg, #f472b6, #7e22ce)' },
  { id: 'royal_crown', displayName: 'Royal Golden Crown', type: 'HEADWEAR', rarity: 'LEGENDARY', basePrice: 1500, requiresPremium: false, isAnimated: false, description: '3D crenellated gold crown inset with ruby & sapphire gems', icon: '👑', gradient: 'linear-gradient(135deg, #facc15, #991b1b)' },
  { id: 'gaming_headset', displayName: 'Neon Gaming Headset', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 1050, requiresPremium: false, isAnimated: false, description: '3D glowing RGB earcups, headband & curved boom mic', icon: '🎧', gradient: 'linear-gradient(135deg, #22d3ee, #0f172a)' },
  { id: 'wizard_hat', displayName: 'Arcane Wizard Hat', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 1150, requiresPremium: false, isAnimated: false, description: 'Tall starry violet pointed hat with golden buckle', icon: '🧙', gradient: 'linear-gradient(135deg, #7c3aed, #1e1b4b)' },
  { id: 'samurai_kabuto', displayName: 'Shogun Kabuto', type: 'HEADWEAR', rarity: 'LEGENDARY', basePrice: 1450, requiresPremium: false, isAnimated: false, description: 'Crimson & obsidian samurai crest with golden crescent', icon: '⚔', gradient: 'linear-gradient(135deg, #facc15, #7f1d1d)' },
  { id: 'cyber_visor', displayName: 'Cyberpunk Visor', type: 'HEADWEAR', rarity: 'EPIC', basePrice: 1000, requiresPremium: false, isAnimated: false, description: 'Glowing wraparound neon HUD combat visor', icon: '🕶', gradient: 'linear-gradient(135deg, #06b6d4, #090d16)' },
  { id: 'straw_hat', displayName: 'Sunweaver Straw Hat', type: 'HEADWEAR', rarity: 'RARE', basePrice: 750, requiresPremium: false, isAnimated: false, description: 'Wide woven golden straw hat with crimson ribbon band', icon: '👒', gradient: 'linear-gradient(135deg, #fde047, #dc2626)' },
  { id: 'bunny_ears', displayName: 'Floppy Bunny Ears', type: 'HEADWEAR', rarity: 'RARE', basePrice: 850, requiresPremium: false, isAnimated: false, description: 'Tall animated 3D bunny ears with soft bounce & twitch', icon: '🐰', gradient: 'linear-gradient(135deg, #f472b6, #312e81)' },
  { id: 'astral_orbit', displayName: 'Astral Star Crown', type: 'HEADWEAR', rarity: 'MYTHIC', basePrice: 2400, requiresPremium: false, isAnimated: false, description: 'Orbiting radiant mini-stars and lunar crescents', icon: '✦', gradient: 'linear-gradient(135deg, #38bdf8, #a855f7)' },

  // 3D Companion Pets (Aerial & Ground)
  { id: 'pet_star_wisp', displayName: 'Celestial Star Wisp', type: 'PET', rarity: 'MYTHIC', basePrice: 2500, requiresPremium: false, isAnimated: false, description: 'Radiant celestial star spirit with rotating orbital ring', icon: '✦', gradient: 'linear-gradient(135deg, #fde047, #0ea5e9)' },
  { id: 'pet_mini_dragon', displayName: 'Baby Ender Dragon', type: 'PET', rarity: 'LEGENDARY', basePrice: 1900, requiresPremium: false, isAnimated: false, description: 'Flapping miniature Ender Dragon with glowing violet eyes', icon: '🐉', gradient: 'linear-gradient(135deg, #c084fc, #18181b)' },
  { id: 'pet_cyber_drone', displayName: 'Scout Cyber Drone', type: 'PET', rarity: 'EPIC', basePrice: 1300, requiresPremium: false, isAnimated: false, description: 'Hovering quad-rotor cyber drone with scanning cyan optics', icon: '🤖', gradient: 'linear-gradient(135deg, #22d3ee, #0f172a)' },
  { id: 'pet_phoenix_chick', displayName: 'Ember Phoenix Chick', type: 'PET', rarity: 'LEGENDARY', basePrice: 1750, requiresPremium: false, isAnimated: false, description: 'Fiery golden-crimson phoenix chick with flapping wings', icon: '🔥', gradient: 'linear-gradient(135deg, #f97316, #7c2d12)' },
  { id: 'pet_mini_wolf', displayName: 'Loyal Mini Wolf', type: 'PET', rarity: 'RARE', basePrice: 950, requiresPremium: false, isAnimated: false, description: 'Blocky mini wolf with crimson collar & wagging tail', icon: '🐺', gradient: 'linear-gradient(135deg, #e2e8f0, #991b1b)' },
  { id: 'pet_arctic_fox', displayName: 'Arctic Snow Fox', type: 'PET', rarity: 'EPIC', basePrice: 1150, requiresPremium: false, isAnimated: false, description: 'Fluffy snow fox that curls up for naps when you are AFK', icon: '🦊', gradient: 'linear-gradient(135deg, #bae6fd, #0f172a)' },
  { id: 'pet_calico_cat', displayName: 'Lucky Calico Cat', type: 'PET', rarity: 'RARE', basePrice: 900, requiresPremium: false, isAnimated: false, description: 'Playful calico kitten with swishing tail & head tilt', icon: '🐱', gradient: 'linear-gradient(135deg, #fb923c, #292524)' },
  { id: 'pet_mini_golem', displayName: 'Pocket Iron Golem', type: 'PET', rarity: 'LEGENDARY', basePrice: 1600, requiresPremium: false, isAnimated: false, description: 'Tiny stalwart iron golem carrying a bright red poppy', icon: '🛡', gradient: 'linear-gradient(135deg, #cbd5e1, #15803d)' },

  // Custom 3D Hybrid Auras
  { id: 'stardust', displayName: 'Stardust Orbit', type: 'AURA', rarity: 'RARE', basePrice: 500, requiresPremium: false, isAnimated: false, description: 'Orbiting golden-white 3D star crystals with twinkling stardust', icon: '⭐', gradient: 'linear-gradient(135deg, #fde047, #38bdf8)' },
  { id: 'hearts', displayName: 'Heartbeat Halo', type: 'AURA', rarity: 'RARE', basePrice: 550, requiresPremium: false, isAnimated: false, description: 'Floating rose-pink 3D heart orbs pulsing in a warm halo', icon: '💖', gradient: 'linear-gradient(135deg, #fb7185, #be123c)' },
  { id: 'flame', displayName: 'Inferno Helix', type: 'AURA', rarity: 'RARE', basePrice: 600, requiresPremium: false, isAnimated: false, description: 'Twin rising molten fire ribbons with crackling ember sparks', icon: '🔥', gradient: 'linear-gradient(135deg, #fb923c, #dc2626)' },
  { id: 'snow', displayName: 'Frostfall Flurry', type: 'AURA', rarity: 'RARE', basePrice: 650, requiresPremium: false, isAnimated: false, description: 'Rotating icy snowflake shards drifting in arctic mist', icon: '❄', gradient: 'linear-gradient(135deg, #bae6fd, #0284c7)' },
  { id: 'portal', displayName: 'Void Vortex', type: 'AURA', rarity: 'EPIC', basePrice: 800, requiresPremium: false, isAnimated: false, description: 'Tilted obsidian-violet rift ring swirling with dark ender wisps', icon: '🌀', gradient: 'linear-gradient(135deg, #a855f7, #3b0764)' },
  { id: 'chroma', displayName: 'Arcane Chroma Runes', type: 'AURA', rarity: 'EPIC', basePrice: 950, requiresPremium: false, isAnimated: false, description: 'Orbiting RGB-shifting floating rune glyphs & arcane dust', icon: '🔮', gradient: 'linear-gradient(135deg, #818cf8, #2dd4bf)' },
  { id: 'sakura_swirl', displayName: 'Sakura Blossom Swirl', type: 'AURA', rarity: 'EPIC', basePrice: 1150, requiresPremium: false, isAnimated: false, description: 'Swirling 3D cherry blossom petals in a soft spring vortex', icon: '🌸', gradient: 'linear-gradient(135deg, #f472b6, #831843)' },
  { id: 'emerald_wisps', displayName: 'Emerald Spirit Wisps', type: 'AURA', rarity: 'EPIC', basePrice: 1250, requiresPremium: false, isAnimated: false, description: 'Three bobbing luminescent jade spirit lanterns with leaf sparks', icon: '💚', gradient: 'linear-gradient(135deg, #34d399, #064e3b)' },
  { id: 'cyber_matrix', displayName: 'Cyber Matrix Grid', type: 'AURA', rarity: 'LEGENDARY', basePrice: 1650, requiresPremium: false, isAnimated: false, description: 'Rotating neon cyan & green holographic data cubes with ground ring', icon: '⚡', gradient: 'linear-gradient(135deg, #22d3ee, #065f46)' },
  { id: 'lightning_storm', displayName: 'Lightning Storm', type: 'AURA', rarity: 'LEGENDARY', basePrice: 1800, requiresPremium: false, isAnimated: false, description: 'Orbiting storm cloudlets with crackling electric cyan bolts', icon: '🌩', gradient: 'linear-gradient(135deg, #38bdf8, #1e293b)' },
  { id: 'solar_eclipse', displayName: 'Solar Eclipse Rings', type: 'AURA', rarity: 'LEGENDARY', basePrice: 1950, requiresPremium: false, isAnimated: false, description: 'Interlocking tilted golden corona & dark eclipse rings', icon: '☀', gradient: 'linear-gradient(135deg, #fbbf24, #18181b)' },
  { id: 'celestial_nova', displayName: 'Celestial Galaxy Nova', type: 'AURA', rarity: 'MYTHIC', basePrice: 2600, requiresPremium: false, isAnimated: false, description: 'Multi-ring tilted starfield with orbiting planets & cosmic dust', icon: '🌌', gradient: 'linear-gradient(135deg, #818cf8, #1e1b4b)' },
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
