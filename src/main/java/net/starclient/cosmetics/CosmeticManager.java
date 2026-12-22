package net.starclient.cosmetics;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.Identifier;
import net.starclient.StarClient;
import net.starclient.rank.Rank;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class CosmeticManager {
    private static final Set<String> LEGENDARY_OFFICIAL_CAPES = Set.of(
            "1mill", "2011", "2012", "2013", "2015", "2016",
            "alpha", "mojangstudios", "newmojang", "oldmojang",
            "blue_new_developer", "lazuli_developer", "bugtracker",
            "unused2011_1", "unused2011_2", "unused2011_3"
    );

    private static final Set<String> EPIC_OFFICIAL_CAPES = Set.of(
            "8bit_blood_lunar", "calvin_blue_lunar", "speedsilverpurplunar",
            "aurora_cape", "black_optfine_cape", "jckt_optifine_cape",
            "jiingys_custom_of", "standard_optfine_cape",
            "black_sword", "sword_cape", "hero", "hypixel",
            "galaxy", "galaxy_migrator", "moonlight_trail", "starry_sunset",
            "omega", "omega_cape_recolor", "red_omega",
            "dark_gold", "dark_purple", "mcd_sinister_cape",
            "migratorplus_cape", "purple_migration_v2", "veteran_cape_grass",
            "byjoes_minecon_cape", "cubed_cape_2025", "cubedcon",
            "rainbow_creeper", "prismarine", "notnico_sunset_cape", "xnestorio1"
    );

    private static final Set<String> RARE_OFFICIAL_CAPES = Set.of(
            "bacon", "cobalt", "cookie_cape", "coppercape", "dannybstyle",
            "forest_dusk", "frogcape", "gr8_escape", "halloween",
            "julianclark", "minecraftexperiencevillagerrescue", "minecraftmarketplace",
            "mrmessiah", "newyears", "oxeye", "pastel_aesthetic", "pi",
            "pride_cape", "progresspridecape", "pumpkin_cape", "realms",
            "scrolls", "snailcape", "sniffercape", "translator_chinese",
            "translator_crowdin", "translator_japan", "turk_bayragi",
            "turtle", "twisted", "valentinecape", "xboxbirthday",
            "xmas", "zombie_horse"
    );

    private final Map<String, CosmeticItem> presetItems = new LinkedHashMap<>();

    // Temporary studio preview overrides (ONLY used in CosmeticsScreen 3D preview, never in-world)
    private volatile String previewCape;
    private volatile String previewWings;
    private volatile String previewHeadwear;
    private volatile String previewPet;
    private volatile String previewAura;
    private volatile String previewBadge;
    private final Map<String, String> remoteEquippedBadges = new ConcurrentHashMap<>();
    private final Map<String, RemoteLoadout> remoteLoadouts = new ConcurrentHashMap<>();

    public record RemoteLoadout(
            String capeId,
            String wingsId,
            String headwearId,
            String petId,
            String auraId,
            String badgeId,
            String rank
    ) {}

    public static class AccountCosmetics {
        public String equippedCape;
        public String equippedWings;
        public String equippedHeadwear;
        public String equippedPet;
        public String equippedAura;
        public String equippedBadge;
        public String auraMode = "Always";
        public String auraIntensity = "Normal";
        public boolean hideAuraInFirstPerson = false;
        public float capeWaveSpeed = 1.0f;
        public float capeWaveAmplitude = 1.0f;
        public boolean capeWindSway = true;
        public boolean autoHideHelmetHeadwear = false;
        public boolean autoHideElytraWings = true;

        public AccountCosmetics() {}

        public AccountCosmetics(AccountCosmetics other) {
            if (other != null) {
                this.equippedCape = other.equippedCape;
                this.equippedWings = other.equippedWings;
                this.equippedHeadwear = other.equippedHeadwear;
                this.equippedPet = other.equippedPet;
                this.equippedAura = other.equippedAura;
                this.equippedBadge = other.equippedBadge;
                this.auraMode = other.auraMode;
                this.auraIntensity = other.auraIntensity;
                this.hideAuraInFirstPerson = other.hideAuraInFirstPerson;
                this.capeWaveSpeed = other.capeWaveSpeed;
                this.capeWaveAmplitude = other.capeWaveAmplitude;
                this.capeWindSway = other.capeWindSway;
                this.autoHideHelmetHeadwear = other.autoHideHelmetHeadwear;
                this.autoHideElytraWings = other.autoHideElytraWings;
            }
        }
    }

    private final Map<String, AccountCosmetics> accountCosmetics = new ConcurrentHashMap<>();

    public CosmeticManager() {
        initPresets();
    }

    public static CosmeticManager getInstance() {
        StarClient client = StarClient.getInstance();
        return client != null ? client.getCosmeticManager() : null;
    }

    private void initPresets() {
        presetItems.clear();

        // 1. Capes (Official Star Client collection)
        // Free starter cape unlocked for every account
        registerPreset(new CosmeticItem("starclient_official", "Celestial Star", CosmeticType.CAPE,
                Rank.USER, false, "Official Star Client starter celestial star cape", "✦",
                null, null, true, CosmeticRarity.STARTER, 0));

        // Star Client Originals (Epic)
        registerPreset(new CosmeticItem("galaxy_nebula", "Galaxy Nebula", CosmeticType.CAPE,
                Rank.USER, false, "Deep space nebula cloud with twinkling stars", "🌌",
                null, null, true, CosmeticRarity.EPIC, 950));
        registerPreset(new CosmeticItem("cyber_neon", "Cyber Neon", CosmeticType.CAPE,
                Rank.USER, false, "Futuristic neon cyan & magenta cyber grid", "⚡",
                null, null, true, CosmeticRarity.EPIC, 900));
        registerPreset(new CosmeticItem("crimson_flame", "Crimson Flame", CosmeticType.CAPE,
                Rank.USER, false, "Rising fiery embers and magma plumes", "🔥",
                null, null, true, CosmeticRarity.EPIC, 850));
        registerPreset(new CosmeticItem("sakura_blossom", "Sakura Blossom", CosmeticType.CAPE,
                Rank.USER, false, "Delicate Japanese cherry blossom petals", "🌸",
                null, null, true, CosmeticRarity.EPIC, 850));
        registerPreset(new CosmeticItem("void_abyssal", "Void Abyssal", CosmeticType.CAPE,
                Rank.USER, false, "Mystic Ender void rift with teal energy", "👁",
                null, null, true, CosmeticRarity.EPIC, 1000));
        registerPreset(new CosmeticItem("emerald_matrix", "Emerald Matrix", CosmeticType.CAPE,
                Rank.USER, false, "Cascading digital green cyber code", "🟩",
                null, null, true, CosmeticRarity.EPIC, 800));

        // --- Official Capes Collection (82 capes, tiered by prestige) ---
        registerOfficialCape("1mill", "1 Million", "Official 1 Million cape", "🎟");
        registerOfficialCape("2011", "Minecon 2011", "Official Minecon 2011 cape", "🎟");
        registerOfficialCape("2012", "Minecon 2012", "Official Minecon 2012 cape", "🎟");
        registerOfficialCape("2013", "Minecon 2013", "Official Minecon 2013 cape", "🎟");
        registerOfficialCape("2015", "Minecon 2015", "Official Minecon 2015 cape", "🎟");
        registerOfficialCape("2016", "Minecon 2016", "Official Minecon 2016 cape", "🎟");
        registerOfficialCape("8bit_blood_lunar", "8-Bit Blood Lunar", "Official 8-Bit Blood Lunar cape", "🌙");
        registerOfficialCape("alpha", "Alpha", "Official Alpha cape", "✦");
        registerOfficialCape("aurora_cape", "Aurora Cape", "Official Aurora Cape cape", "✦");
        registerOfficialCape("bacon", "Bacon Cape", "Official Bacon Cape cape", "🍪");
        registerOfficialCape("black_optfine_cape", "Black OptiFine", "Official Black OptiFine cape", "⚡");
        registerOfficialCape("black_sword", "Black Sword", "Official Black Sword cape", "⚔");
        registerOfficialCape("blue_new_developer", "Blue Developer", "Official Blue Developer cape", "🛠");
        registerOfficialCape("bugtracker", "Bug Tracker", "Official Bug Tracker cape", "🛠");
        registerOfficialCape("byjoes_minecon_cape", "ByJoes Minecon", "Official ByJoes Minecon cape", "🎟");
        registerOfficialCape("calvin_blue_lunar", "Calvin Blue Lunar", "Official Calvin Blue Lunar cape", "🌙");
        registerOfficialCape("cobalt", "Cobalt Cape", "Official Cobalt Cape cape", "✦");
        registerOfficialCape("cookie_cape", "Cookie Cape", "Official Cookie Cape cape", "🍪");
        registerOfficialCape("coppercape", "Copper Cape", "Official Copper Cape cape", "✦");
        registerOfficialCape("cubed_cape_2025", "Cubed 2025", "Official Cubed 2025 cape", "✦");
        registerOfficialCape("cubedcon", "CubedCon", "Official CubedCon cape", "✦");
        registerOfficialCape("dannybstyle", "DannyBstyle", "Official DannyBstyle cape", "✦");
        registerOfficialCape("dark_gold", "Dark Gold", "Official Dark Gold cape", "✦");
        registerOfficialCape("dark_purple", "Dark Purple", "Official Dark Purple cape", "✦");
        registerOfficialCape("forest_dusk", "Forest Dusk", "Official Forest Dusk cape", "✦");
        registerOfficialCape("frogcape", "Frog Cape", "Official Frog Cape cape", "🐢");
        registerOfficialCape("galaxy_migrator", "Galaxy Migrator", "Official Galaxy Migrator cape", "🌌");
        registerOfficialCape("galaxy", "Galaxy Cape", "Official Galaxy Cape cape", "🌌");
        registerOfficialCape("gr8_escape", "Great Escape", "Official Great Escape cape", "✦");
        registerOfficialCape("halloween", "Halloween", "Official Halloween cape", "🎉");
        registerOfficialCape("hero", "Hero Cape", "Official Hero Cape cape", "⚔");
        registerOfficialCape("hypixel", "Hypixel Cape", "Official Hypixel Cape cape", "✦");
        registerOfficialCape("jckt_optifine_cape", "Jckt OptiFine", "Official Jckt OptiFine cape", "⚡");
        registerOfficialCape("jiingys_custom_of", "Jiingy Custom OF", "Official Jiingy Custom OF cape", "⚡");
        registerOfficialCape("julianclark", "Julian Clark", "Official Julian Clark cape", "✦");
        registerOfficialCape("lazuli_developer", "Lazuli Developer", "Official Lazuli Developer cape", "🛠");
        registerOfficialCape("mcd_sinister_cape", "MCD Sinister", "Official MCD Sinister cape", "✦");
        registerOfficialCape("migratorplus_cape", "Migrator Plus", "Official Migrator Plus cape", "✦");
        registerOfficialCape("minecraftexperiencevillagerrescue", "Villager Rescue", "Official Villager Rescue cape", "⚔");
        registerOfficialCape("minecraftmarketplace", "Marketplace Cape", "Official Marketplace Cape cape", "✦");
        registerOfficialCape("mojangstudios", "Mojang Studios", "Official Mojang Studios cape", "🛠");
        registerOfficialCape("moonlight_trail", "Moonlight Trail", "Official Moonlight Trail cape", "🌌");
        registerOfficialCape("mrmessiah", "MrMessiah", "Official MrMessiah cape", "✦");
        registerOfficialCape("newmojang", "New Mojang", "Official New Mojang cape", "🛠");
        registerOfficialCape("newyears", "New Years", "Official New Years cape", "🎉");
        registerOfficialCape("notnico_sunset_cape", "NotNico Sunset", "Official NotNico Sunset cape", "✦");
        registerOfficialCape("oldmojang", "Old Mojang", "Official Old Mojang cape", "🛠");
        registerOfficialCape("omega_cape_recolor", "Omega Recolor", "Official Omega Recolor cape", "✦");
        registerOfficialCape("omega", "Omega Cape", "Official Omega Cape cape", "✦");
        registerOfficialCape("oxeye", "Oxeye Daisy", "Official Oxeye Daisy cape", "✦");
        registerOfficialCape("pastel_aesthetic", "Pastel Aesthetic", "Official Pastel Aesthetic cape", "✦");
        registerOfficialCape("pi", "Pi Cape", "Official Pi Cape cape", "✦");
        registerOfficialCape("pride_cape", "Pride Cape", "Official Pride Cape cape", "🌈");
        registerOfficialCape("prismarine", "Prismarine Cape", "Official Prismarine Cape cape", "✦");
        registerOfficialCape("progresspridecape", "Progress Pride", "Official Progress Pride cape", "🌈");
        registerOfficialCape("pumpkin_cape", "Pumpkin Cape", "Official Pumpkin Cape cape", "🍪");
        registerOfficialCape("purple_migration_v2", "Purple Migration V2", "Official Purple Migration V2 cape", "✦");
        registerOfficialCape("rainbow_creeper", "Rainbow Creeper", "Official Rainbow Creeper cape", "🌈");
        registerOfficialCape("realms", "Realms Cape", "Official Realms Cape cape", "✦");
        registerOfficialCape("red_omega", "Red Omega", "Official Red Omega cape", "✦");
        registerOfficialCape("scrolls", "Scrolls Cape", "Official Scrolls Cape cape", "✦");
        registerOfficialCape("snailcape", "Snail Cape", "Official Snail Cape cape", "🐢");
        registerOfficialCape("sniffercape", "Sniffer Cape", "Official Sniffer Cape cape", "🐢");
        registerOfficialCape("speedsilverpurplunar", "SpeedSilver Purple", "Official SpeedSilver Purple cape", "🌙");
        registerOfficialCape("standard_optfine_cape", "Standard OptiFine", "Official Standard OptiFine cape", "⚡");
        registerOfficialCape("starry_sunset", "Starry Sunset", "Official Starry Sunset cape", "🌌");
        registerOfficialCape("sword_cape", "Sword Cape", "Official Sword Cape cape", "⚔");
        registerOfficialCape("translator_chinese", "Chinese Translator", "Official Chinese Translator cape", "🛠");
        registerOfficialCape("translator_crowdin", "Crowdin Translator", "Official Crowdin Translator cape", "🛠");
        registerOfficialCape("translator_japan", "Japanese Translator", "Official Japanese Translator cape", "🛠");
        registerOfficialCape("turk_bayragi", "Turk Bayragi", "Official Turk Bayragi cape", "✦");
        registerOfficialCape("turtle", "Turtle Cape", "Official Turtle Cape cape", "🐢");
        registerOfficialCape("twisted", "Twisted Cape", "Official Twisted Cape cape", "✦");
        registerOfficialCape("unused2011_1", "Unused Minecon 2011 #1", "Official Unused Minecon 2011 #1 cape", "🎟");
        registerOfficialCape("unused2011_2", "Unused Minecon 2011 #2", "Official Unused Minecon 2011 #2 cape", "🎟");
        registerOfficialCape("unused2011_3", "Unused Minecon 2011 #3", "Official Unused Minecon 2011 #3 cape", "🎟");
        registerOfficialCape("valentinecape", "Valentine Cape", "Official Valentine Cape cape", "🎉");
        registerOfficialCape("veteran_cape_grass", "Veteran Grass", "Official Veteran Grass cape", "✦");
        registerOfficialCape("xboxbirthday", "Xbox Birthday", "Official Xbox Birthday cape", "🎉");
        registerOfficialCape("xmas", "Christmas Cape", "Official Christmas Cape cape", "🎉");
        registerOfficialCape("xnestorio1", "xNestorio Cape", "Official xNestorio Cape cape", "✦");
        registerOfficialCape("zombie_horse", "Zombie Horse", "Official Zombie Horse cape", "🐢");

        // Animated Capes (Mythic — Requires Rank.PREMIUM or higher; free for Dev/Admin/Owner)
        registerPreset(new CosmeticItem("animated_chroma", "Animated Chroma", CosmeticType.CAPE,
                Rank.PREMIUM, true, "Flowing smooth RGB rainbow spectrum", "🌈",
                null, null, true, CosmeticRarity.MYTHIC, 2500));
        registerPreset(new CosmeticItem("animated_cosmic", "Animated Cosmic", CosmeticType.CAPE,
                Rank.PREMIUM, true, "Pulsing star shimmer and celestial core", "✨",
                null, null, true, CosmeticRarity.MYTHIC, 2500));
        registerPreset(new CosmeticItem("pass_frostfall_mythic", "Frostfall Aurora", CosmeticType.CAPE,
                Rank.USER, true, "Seasonal Star Pass Mythic animated winter aurora cape", "❄",
                null, null, true, CosmeticRarity.MYTHIC, 2500));
        registerPreset(new CosmeticItem("pass_astral_nova", "Astral Nova", CosmeticType.CAPE,
                Rank.USER, true, "Seasonal Star Pass Mythic animated astral nebula cape", "🌌",
                null, null, true, CosmeticRarity.MYTHIC, 2500));
        registerPreset(new CosmeticItem("pass_solstice_flare", "Solstice Flare", CosmeticType.CAPE,
                Rank.USER, true, "Seasonal Star Pass Mythic animated solar flare cape", "☀",
                null, null, true, CosmeticRarity.MYTHIC, 2500));
        registerPreset(new CosmeticItem("pass_phantom_eclipse", "Phantom Eclipse", CosmeticType.CAPE,
                Rank.USER, true, "Seasonal Star Pass Mythic animated crimson eclipse cape", "🌒",
                null, null, true, CosmeticRarity.MYTHIC, 2500));

        // 2. Wings (Epic – Mythic)
        registerPreset(new CosmeticItem("dragon_void", "Dragon Void", CosmeticType.WINGS,
                Rank.USER, false, "Massive dark obsidian wings with violet energy", "🐉",
                null, null, true, CosmeticRarity.LEGENDARY, 1800));
        registerPreset(new CosmeticItem("angel_light", "Archangel Light", CosmeticType.WINGS,
                Rank.USER, false, "Radiant feathery white wings with celestial glow", "🪽",
                null, null, true, CosmeticRarity.LEGENDARY, 1500));
        registerPreset(new CosmeticItem("demon_flame", "Demonic Flame", CosmeticType.WINGS,
                Rank.USER, false, "Charcoal bat wings with crackling molten lava", "🦇",
                null, null, true, CosmeticRarity.LEGENDARY, 1500));
        registerPreset(new CosmeticItem("fairy_prismatic", "Prismatic Fairy", CosmeticType.WINGS,
                Rank.USER, false, "Delicate iridescent wings with shifting pastel hue", "🧚",
                null, null, true, CosmeticRarity.LEGENDARY, 1600));
        registerPreset(new CosmeticItem("cyber_mecha", "Cyber Mecha Thrusters", CosmeticType.WINGS,
                Rank.USER, false, "Sleek neon cyan thruster blades with glowing plasma vents", "⚡",
                null, null, true, CosmeticRarity.LEGENDARY, 1700));
        registerPreset(new CosmeticItem("phoenix_solar", "Phoenix Solar Wings", CosmeticType.WINGS,
                Rank.USER, false, "Layered fiery gold and crimson solar feather plumes", "🔥",
                null, null, true, CosmeticRarity.LEGENDARY, 1900));
        registerPreset(new CosmeticItem("frost_crystal", "Frostfall Crystal Wings", CosmeticType.WINGS,
                Rank.USER, false, "Translucent sculpted glacier shards with frost core", "❄",
                null, null, true, CosmeticRarity.LEGENDARY, 1750));
        registerPreset(new CosmeticItem("celestial_starlight", "Celestial Starlight", CosmeticType.WINGS,
                Rank.USER, false, "Floating detached starlight ribbon wing segments", "✦",
                null, null, true, CosmeticRarity.MYTHIC, 2600));
        registerPreset(new CosmeticItem("monarch_butterfly", "Monarch Butterfly", CosmeticType.WINGS,
                Rank.USER, false, "Vibrant orange, gold and obsidian 4-lobe butterfly wings", "🦋",
                null, null, true, CosmeticRarity.EPIC, 1200));
        registerPreset(new CosmeticItem("bone_wither", "Wither Bone Wings", CosmeticType.WINGS,
                Rank.USER, false, "Skeletal obsidian and pale bone-rib dragon frame", "☠",
                null, null, true, CosmeticRarity.EPIC, 1350));
        registerPreset(new CosmeticItem("sakura_petals", "Sakura Blossom Wings", CosmeticType.WINGS,
                Rank.USER, false, "Delicate layered pink cherry blossom petal fans", "🌸",
                null, null, true, CosmeticRarity.EPIC, 1250));
        registerPreset(new CosmeticItem("steampunk_clockwork", "Clockwork Brass Wings", CosmeticType.WINGS,
                Rank.USER, false, "Articulated brass mechanical wings with spinning cogs", "⚙",
                null, null, true, CosmeticRarity.LEGENDARY, 1850));

        // 3. Headwear (Rare – Mythic)
        registerPreset(new CosmeticItem("angel_halo", "Golden Halo", CosmeticType.HEADWEAR,
                Rank.USER, false, "Floating radiant divine halo ring above head", "👑",
                null, null, true, CosmeticRarity.LEGENDARY, 1200));
        registerPreset(new CosmeticItem("demon_horns", "Infernal Horns", CosmeticType.HEADWEAR,
                Rank.USER, false, "Curved obsidian & crimson demonic horns", "😈",
                null, null, true, CosmeticRarity.EPIC, 1100));
        registerPreset(new CosmeticItem("ninja_bandana", "Shinobi Bandana", CosmeticType.HEADWEAR,
                Rank.USER, false, "Sleek midnight headband with fluttering sash tails", "🥷",
                null, null, true, CosmeticRarity.EPIC, 850));
        registerPreset(new CosmeticItem("cat_ears", "Neko Ears", CosmeticType.HEADWEAR,
                Rank.USER, false, "Cute stylish cat ears perched on top of head", "🐱",
                null, null, true, CosmeticRarity.EPIC, 950));
        registerPreset(new CosmeticItem("royal_crown", "Royal Golden Crown", CosmeticType.HEADWEAR,
                Rank.USER, false, "3D crenellated gold crown inset with ruby & sapphire gems", "👑",
                null, null, true, CosmeticRarity.LEGENDARY, 1500));
        registerPreset(new CosmeticItem("gaming_headset", "Neon Gaming Headset", CosmeticType.HEADWEAR,
                Rank.USER, false, "3D glowing RGB earcups, headband & curved boom mic", "🎧",
                null, null, true, CosmeticRarity.EPIC, 1050));
        registerPreset(new CosmeticItem("wizard_hat", "Arcane Wizard Hat", CosmeticType.HEADWEAR,
                Rank.USER, false, "Tall starry violet pointed hat with golden buckle", "🧙",
                null, null, true, CosmeticRarity.EPIC, 1150));
        registerPreset(new CosmeticItem("samurai_kabuto", "Shogun Kabuto", CosmeticType.HEADWEAR,
                Rank.USER, false, "Crimson & obsidian samurai crest with golden crescent", "⚔",
                null, null, true, CosmeticRarity.LEGENDARY, 1450));
        registerPreset(new CosmeticItem("cyber_visor", "Cyberpunk Visor", CosmeticType.HEADWEAR,
                Rank.USER, false, "Glowing wraparound neon HUD combat visor", "🕶",
                null, null, true, CosmeticRarity.EPIC, 1000));
        registerPreset(new CosmeticItem("straw_hat", "Sunweaver Straw Hat", CosmeticType.HEADWEAR,
                Rank.USER, false, "Wide woven golden straw hat with crimson ribbon band", "👒",
                null, null, true, CosmeticRarity.RARE, 750));
        registerPreset(new CosmeticItem("bunny_ears", "Floppy Bunny Ears", CosmeticType.HEADWEAR,
                Rank.USER, false, "Tall animated 3D bunny ears with soft bounce & twitch", "🐰",
                null, null, true, CosmeticRarity.RARE, 850));
        registerPreset(new CosmeticItem("astral_orbit", "Astral Star Crown", CosmeticType.HEADWEAR,
                Rank.USER, false, "Orbiting radiant mini-stars and lunar crescents", "✦",
                null, null, true, CosmeticRarity.MYTHIC, 2400));

        // 4. Companion Pets (4 Aerial + 4 Ground, Rare – Mythic)
        registerPreset(new CosmeticItem("pet_star_wisp", "Celestial Star Wisp", CosmeticType.PET,
                Rank.USER, false, "Radiant celestial star spirit with rotating orbital ring", "✦",
                null, null, true, CosmeticRarity.MYTHIC, 2500));
        registerPreset(new CosmeticItem("pet_mini_dragon", "Baby Ender Dragon", CosmeticType.PET,
                Rank.USER, false, "Flapping miniature Ender Dragon with glowing violet eyes", "🐉",
                null, null, true, CosmeticRarity.LEGENDARY, 1900));
        registerPreset(new CosmeticItem("pet_cyber_drone", "Scout Cyber Drone", CosmeticType.PET,
                Rank.USER, false, "Hovering quad-rotor cyber drone with scanning cyan optics", "🤖",
                null, null, true, CosmeticRarity.EPIC, 1300));
        registerPreset(new CosmeticItem("pet_phoenix_chick", "Ember Phoenix Chick", CosmeticType.PET,
                Rank.USER, false, "Fiery golden-crimson phoenix chick with flapping wings", "🔥",
                null, null, true, CosmeticRarity.LEGENDARY, 1750));
        registerPreset(new CosmeticItem("pet_mini_wolf", "Loyal Mini Wolf", CosmeticType.PET,
                Rank.USER, false, "Blocky mini wolf with crimson collar & wagging tail", "🐺",
                null, null, true, CosmeticRarity.RARE, 950));
        registerPreset(new CosmeticItem("pet_arctic_fox", "Arctic Snow Fox", CosmeticType.PET,
                Rank.USER, false, "Fluffy snow fox that curls up for naps when you're AFK", "🦊",
                null, null, true, CosmeticRarity.EPIC, 1150));
        registerPreset(new CosmeticItem("pet_calico_cat", "Lucky Calico Cat", CosmeticType.PET,
                Rank.USER, false, "Playful calico kitten with swishing tail & head tilt", "🐱",
                null, null, true, CosmeticRarity.RARE, 900));
        registerPreset(new CosmeticItem("pet_mini_golem", "Pocket Iron Golem", CosmeticType.PET,
                Rank.USER, false, "Tiny stalwart iron golem carrying a bright red poppy", "🛡",
                null, null, true, CosmeticRarity.LEGENDARY, 1600));

        // 4. Custom 3D Hybrid Auras (Rare – Mythic)
        registerPreset(new CosmeticItem("stardust", "Stardust Orbit", CosmeticType.AURA,
                Rank.USER, false, "Orbiting golden-white 3D star crystals with twinkling stardust", "⭐",
                null, null, true, CosmeticRarity.RARE, 500));
        registerPreset(new CosmeticItem("hearts", "Heartbeat Halo", CosmeticType.AURA,
                Rank.USER, false, "Floating rose-pink 3D heart orbs pulsing in a warm halo", "💖",
                null, null, true, CosmeticRarity.RARE, 550));
        registerPreset(new CosmeticItem("flame", "Inferno Helix", CosmeticType.AURA,
                Rank.USER, false, "Twin rising molten fire ribbons with crackling ember sparks", "🔥",
                null, null, true, CosmeticRarity.RARE, 600));
        registerPreset(new CosmeticItem("snow", "Frostfall Flurry", CosmeticType.AURA,
                Rank.USER, false, "Rotating icy snowflake shards drifting in arctic mist", "❄",
                null, null, true, CosmeticRarity.RARE, 650));
        registerPreset(new CosmeticItem("portal", "Void Vortex", CosmeticType.AURA,
                Rank.USER, false, "Tilted obsidian-violet rift ring swirling with dark ender wisps", "🌀",
                null, null, true, CosmeticRarity.EPIC, 800));
        registerPreset(new CosmeticItem("chroma", "Arcane Chroma Runes", CosmeticType.AURA,
                Rank.USER, false, "Orbiting RGB-shifting floating rune glyphs & arcane dust", "🔮",
                null, null, true, CosmeticRarity.EPIC, 950));
        registerPreset(new CosmeticItem("sakura_swirl", "Sakura Blossom Swirl", CosmeticType.AURA,
                Rank.USER, false, "Swirling 3D cherry blossom petals in a soft spring vortex", "🌸",
                null, null, true, CosmeticRarity.EPIC, 1150));
        registerPreset(new CosmeticItem("emerald_wisps", "Emerald Spirit Wisps", CosmeticType.AURA,
                Rank.USER, false, "Three bobbing luminescent jade spirit lanterns with leaf sparks", "💚",
                null, null, true, CosmeticRarity.EPIC, 1250));
        registerPreset(new CosmeticItem("cyber_matrix", "Cyber Matrix Grid", CosmeticType.AURA,
                Rank.USER, false, "Rotating neon cyan & green holographic data cubes with ground ring", "⚡",
                null, null, true, CosmeticRarity.LEGENDARY, 1650));
        registerPreset(new CosmeticItem("lightning_storm", "Lightning Storm", CosmeticType.AURA,
                Rank.USER, false, "Orbiting storm cloudlets with crackling electric cyan bolts", "🌩",
                null, null, true, CosmeticRarity.LEGENDARY, 1800));
        registerPreset(new CosmeticItem("solar_eclipse", "Solar Eclipse Rings", CosmeticType.AURA,
                Rank.USER, false, "Interlocking tilted golden corona & dark eclipse rings", "☀",
                null, null, true, CosmeticRarity.LEGENDARY, 1950));
        registerPreset(new CosmeticItem("celestial_nova", "Celestial Galaxy Nova", CosmeticType.AURA,
                Rank.USER, false, "Multi-ring tilted starfield with orbiting planets & cosmic dust", "🌌",
                null, null, true, CosmeticRarity.MYTHIC, 2600));

        // 5. Name & TAB Badges (Pixel-art bitmap icons displayed behind player names)
        for (BadgeRegistry.BadgeSpec spec : BadgeRegistry.all().values()) {
            Rank minRank = switch (spec.id()) {
                case "badge_staff" -> Rank.MODERATOR;
                case "badge_cosmic" -> Rank.PREMIUM;
                default -> Rank.USER;
            };
            int price = spec.rarity() == CosmeticRarity.STARTER ? 0 : spec.rarity().getDefaultPrice();
            registerPreset(new CosmeticItem(
                    spec.id(),
                    spec.displayName(),
                    CosmeticType.BADGE,
                    minRank,
                    false,
                    spec.description(),
                    spec.fallbackSymbol(),
                    null,
                    null,
                    true,
                    spec.rarity(),
                    price
            ));
        }
    }

    private void registerOfficialCape(String id, String displayName, String desc, String icon) {
        CosmeticRarity rarity;
        int price;
        if (LEGENDARY_OFFICIAL_CAPES.contains(id)) {
            rarity = CosmeticRarity.LEGENDARY;
            price = ("2011".equals(id) || "mojangstudios".equals(id) || "1mill".equals(id)) ? 1500 : 1250;
        } else if (EPIC_OFFICIAL_CAPES.contains(id)) {
            rarity = CosmeticRarity.EPIC;
            price = 800;
        } else if (RARE_OFFICIAL_CAPES.contains(id)) {
            rarity = CosmeticRarity.RARE;
            price = 500;
        } else {
            rarity = CosmeticRarity.COMMON;
            price = 300;
        }
        registerPreset(new CosmeticItem(id, displayName, CosmeticType.CAPE,
                Rank.USER, false, desc, icon, null, null, true, rarity, price));
    }

    private void registerPreset(CosmeticItem item) {
        presetItems.put(item.id(), item);
    }

    public CosmeticItem getCosmeticById(String id) {
        if (id == null) return null;
        return presetItems.get(id);
    }

    public List<CosmeticItem> getPresetsByType(CosmeticType type) {
        List<CosmeticItem> list = new ArrayList<>();
        for (CosmeticItem item : presetItems.values()) {
            if (item.type() == type) {
                list.add(item);
            }
        }
        return list;
    }

    // --- RANK PERKS, OWNERSHIP & PRICING ---

    private Rank getSelfRank() {
        StarClient sc = StarClient.getInstance();
        return (sc != null && sc.getRankManager() != null) ? sc.getRankManager().getSelfRank() : Rank.USER;
    }

    /** Developer, Admin, and Owner unlock all cosmetics for free. */
    public boolean hasStaffFreeUnlock() {
        Rank r = getSelfRank();
        return r != null && r.hasAtLeast(Rank.DEVELOPER);
    }

    /** Premium and higher unlock access to animated cosmetics and Wavey Cape Physics. */
    public boolean hasPremiumAccess() {
        Rank r = getSelfRank();
        return r != null && r.hasAtLeast(Rank.PREMIUM);
    }

    /** Premium (below Dev/Admin/Owner) receives a 25% Star Coin shop discount. */
    public boolean hasPremiumDiscount() {
        return hasPremiumAccess() && !hasStaffFreeUnlock();
    }

    public boolean hasRankRequirement(CosmeticItem item) {
        if (item == null) return false;
        Rank self = getSelfRank();
        if (item.minRank() != null && !self.hasAtLeast(item.minRank())) {
            return false;
        }
        if (item.isAnimated() && !item.id().startsWith("pass_") && !hasPremiumAccess()) {
            return false;
        }
        return true;
    }

    /** Returns true if the active account owns this cosmetic (Starter, Staff Free, or Purchased). */
    public boolean isOwned(CosmeticItem item) {
        if (item == null) return false;
        if (item.isFreeStarter() || hasStaffFreeUnlock()) {
            return true;
        }
        return CosmeticEconomyManager.getInstance().isUnlocked(getActiveAccountKey(), item.id());
    }

    /** Returns the Star Coin price for the active account after Staff/Premium perks. */
    public int getEffectivePrice(CosmeticItem item) {
        if (item == null || item.isFreeStarter() || hasStaffFreeUnlock()) {
            return 0;
        }
        int base = Math.max(0, item.basePrice());
        if (hasPremiumDiscount()) {
            int discounted = (int) Math.round(base * CosmeticEconomyManager.PREMIUM_DISCOUNT_MULTIPLIER);
            return Math.max(5, Math.round(discounted / 5.0f) * 5);
        }
        return base;
    }

    /** Returns true if the active account can equip this item right now. */
    public boolean canEquip(CosmeticItem item) {
        return item != null && isOwned(item) && hasRankRequirement(item);
    }

    /** Returns true if the item is currently locked and eligible to be bought by the active account. */
    public boolean canPurchase(CosmeticItem item) {
        return item != null && !isOwned(item) && hasRankRequirement(item);
    }

    public CosmeticEconomyManager.PurchaseResult purchase(CosmeticItem item) {
        if (item == null) {
            return new CosmeticEconomyManager.PurchaseResult(false, "Invalid cosmetic.", CosmeticEconomyManager.getInstance().getActiveBalance());
        }
        if (!hasRankRequirement(item)) {
            return new CosmeticEconomyManager.PurchaseResult(false, "Premium Rank required!", CosmeticEconomyManager.getInstance().getActiveBalance());
        }
        if (isOwned(item)) {
            return new CosmeticEconomyManager.PurchaseResult(true, "Already owned!", CosmeticEconomyManager.getInstance().getActiveBalance());
        }
        return CosmeticEconomyManager.getInstance().purchaseCosmetic(getActiveAccountKey(), item, getEffectivePrice(item));
    }

    public boolean hasWavePhysicsPermission() {
        return hasPremiumAccess();
    }

    // --- STUDIO 3D PREVIEW OVERRIDES (GUI ONLY) ---

    public void setPreviewOverride(CosmeticType type, String id) {
        if (type == null) return;
        String clean = (id == null || id.isBlank() || "none".equals(id)) ? null : id;
        switch (type) {
            case CAPE -> this.previewCape = clean;
            case WINGS -> this.previewWings = clean;
            case HEADWEAR -> this.previewHeadwear = clean;
            case PET -> this.previewPet = clean;
            case AURA -> this.previewAura = clean;
            case BADGE -> this.previewBadge = clean;
            default -> {}
        }
    }

    public String getPreviewOverride(CosmeticType type) {
        if (type == null) return null;
        return switch (type) {
            case CAPE -> this.previewCape;
            case WINGS -> this.previewWings;
            case HEADWEAR -> this.previewHeadwear;
            case PET -> this.previewPet;
            case AURA -> this.previewAura;
            case BADGE -> this.previewBadge;
            default -> null;
        };
    }

    public boolean hasAnyPreviewOverride() {
        return previewCape != null || previewWings != null || previewHeadwear != null || previewPet != null || previewAura != null || previewBadge != null;
    }

    public void clearPreviewOverrides() {
        this.previewCape = null;
        this.previewWings = null;
        this.previewHeadwear = null;
        this.previewPet = null;
        this.previewAura = null;
        this.previewBadge = null;
    }

    public CapeCosmetic getPreviewOrEquippedCapeCosmetic() {
        String id = this.previewCape != null ? this.previewCape : getEquippedCape();
        return buildCapeCosmetic(id);
    }

    public String getPreviewOrEquippedWings() {
        return this.previewWings != null ? this.previewWings : getEquippedWings();
    }

    public String getPreviewOrEquippedHeadwear() {
        return this.previewHeadwear != null ? this.previewHeadwear : getEquippedHeadwear();
    }

    public String getPreviewOrEquippedPet() {
        return this.previewPet != null ? this.previewPet : getEquippedPet();
    }

    public String getPreviewOrEquippedAura() {
        return this.previewAura != null ? this.previewAura : getEquippedAura();
    }

    public String getPreviewOrEquippedBadge() {
        return this.previewBadge != null ? this.previewBadge : getEquippedBadge();
    }

    public CapeCosmetic buildCapeCosmetic(String capeId) {
        if (capeId == null || capeId.isEmpty() || "none".equals(capeId)) return null;
        CosmeticItem preset = getCosmeticById(capeId);
        if (preset != null && preset.type() == CosmeticType.CAPE) {
            Identifier tex = PresetCosmetics.getOrRegisterCape(preset.id());
            Identifier asset = Identifier.fromNamespaceAndPath(StarClient.MOD_ID, "capes/preset_" + preset.id());
            return new CapeCosmetic(preset.displayName(), preset.id(), asset, tex);
        }
        return null;
    }

    // --- PER-ACCOUNT COSMETICS ---

    public static String getActiveAccountKey() {
        net.minecraft.client.Minecraft client = net.minecraft.client.Minecraft.getInstance();
        java.util.UUID uuid = client.getUser().getProfileId();
        return uuid.toString();
    }

    public synchronized AccountCosmetics getActiveCosmetics() {
        String key = getActiveAccountKey();
        return accountCosmetics.computeIfAbsent(key, k -> new AccountCosmetics());
    }

    public synchronized AccountCosmetics getCosmeticsForAccount(String accountKey) {
        if (accountKey == null || accountKey.isBlank()) return getActiveCosmetics();
        return accountCosmetics.computeIfAbsent(accountKey, k -> new AccountCosmetics());
    }

    public synchronized Map<String, AccountCosmetics> getAllAccountCosmetics() {
        return java.util.Collections.unmodifiableMap(new LinkedHashMap<>(accountCosmetics));
    }

    public synchronized void setAccountCosmetics(String key, AccountCosmetics cosmetics) {
        if (key != null && cosmetics != null) {
            accountCosmetics.put(key, cosmetics);
        }
    }

    public synchronized void clearAllAccountCosmetics() {
        accountCosmetics.clear();
    }

    public synchronized CapeCosmetic getEquippedCapeCosmetic() {
        return buildCapeCosmetic(getEquippedCape());
    }

    // --- OWNERSHIP-ENFORCED GETTERS & SETTERS (PER ACTIVE ACCOUNT) ---

    public String getEquippedCape() {
        String cape = getActiveCosmetics().equippedCape;
        if (cape == null || cape.isEmpty() || "none".equals(cape)) return null;
        CosmeticItem item = getCosmeticById(cape);
        return (item != null && item.type() == CosmeticType.CAPE && canEquip(item)) ? cape : null;
    }

    public synchronized void setEquippedCape(String capeId) {
        if (capeId == null || capeId.isEmpty() || "none".equals(capeId)) {
            getActiveCosmetics().equippedCape = null;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
            return;
        }
        CosmeticItem item = getCosmeticById(capeId);
        if (item != null && item.type() == CosmeticType.CAPE && canEquip(item)) {
            getActiveCosmetics().equippedCape = capeId;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
        }
    }

    public String getEquippedWings() {
        String wings = getActiveCosmetics().equippedWings;
        if (wings == null || wings.isEmpty() || "none".equals(wings)) return null;
        CosmeticItem item = getCosmeticById(wings);
        return (item != null && item.type() == CosmeticType.WINGS && canEquip(item)) ? wings : null;
    }

    public synchronized void setEquippedWings(String wingsId) {
        if (wingsId == null || wingsId.isEmpty() || "none".equals(wingsId)) {
            getActiveCosmetics().equippedWings = null;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
            return;
        }
        CosmeticItem item = getCosmeticById(wingsId);
        if (item != null && item.type() == CosmeticType.WINGS && canEquip(item)) {
            getActiveCosmetics().equippedWings = wingsId;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
        }
    }

    public String getEquippedHeadwear() {
        String hw = getActiveCosmetics().equippedHeadwear;
        if (hw == null || hw.isEmpty() || "none".equals(hw)) return null;
        CosmeticItem item = getCosmeticById(hw);
        return (item != null && item.type() == CosmeticType.HEADWEAR && canEquip(item)) ? hw : null;
    }

    public synchronized void setEquippedHeadwear(String headwearId) {
        if (headwearId == null || headwearId.isEmpty() || "none".equals(headwearId)) {
            getActiveCosmetics().equippedHeadwear = null;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
            return;
        }
        CosmeticItem item = getCosmeticById(headwearId);
        if (item != null && item.type() == CosmeticType.HEADWEAR && canEquip(item)) {
            getActiveCosmetics().equippedHeadwear = headwearId;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
        }
    }

    public String getEquippedPet() {
        String pet = getActiveCosmetics().equippedPet;
        if (pet == null || pet.isEmpty() || "none".equals(pet)) return null;
        CosmeticItem item = getCosmeticById(pet);
        return (item != null && item.type() == CosmeticType.PET && canEquip(item)) ? pet : null;
    }

    public synchronized void setEquippedPet(String petId) {
        if (petId == null || petId.isEmpty() || "none".equals(petId)) {
            getActiveCosmetics().equippedPet = null;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
            return;
        }
        CosmeticItem item = getCosmeticById(petId);
        if (item != null && item.type() == CosmeticType.PET && canEquip(item)) {
            getActiveCosmetics().equippedPet = petId;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
        }
    }

    public boolean isAutoHideHelmetHeadwear() {
        return getActiveCosmetics().autoHideHelmetHeadwear;
    }

    public synchronized void setAutoHideHelmetHeadwear(boolean hide) {
        getActiveCosmetics().autoHideHelmetHeadwear = hide;
    }

    public boolean isAutoHideElytraWings() {
        return getActiveCosmetics().autoHideElytraWings;
    }

    public synchronized void setAutoHideElytraWings(boolean hide) {
        getActiveCosmetics().autoHideElytraWings = hide;
    }

    public String getEquippedAura() {
        String aura = getActiveCosmetics().equippedAura;
        if (aura == null || aura.isEmpty() || "none".equals(aura)) return null;
        CosmeticItem item = getCosmeticById(aura);
        return (item != null && item.type() == CosmeticType.AURA && canEquip(item)) ? aura : null;
    }

    public synchronized void setEquippedAura(String auraId) {
        if (auraId == null || auraId.isEmpty() || "none".equals(auraId)) {
            getActiveCosmetics().equippedAura = null;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
            return;
        }
        CosmeticItem item = getCosmeticById(auraId);
        if (item != null && item.type() == CosmeticType.AURA && canEquip(item)) {
            getActiveCosmetics().equippedAura = auraId;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
        }
    }

    public String getEquippedBadge() {
        String badge = getActiveCosmetics().equippedBadge;
        if (badge == null || badge.isEmpty() || "none".equals(badge)) return null;
        CosmeticItem item = getCosmeticById(badge);
        return (item != null && item.type() == CosmeticType.BADGE && canEquip(item)) ? badge : null;
    }

    public synchronized void setEquippedBadge(String badgeId) {
        if (badgeId == null || badgeId.isEmpty() || "none".equals(badgeId)) {
            getActiveCosmetics().equippedBadge = null;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
            return;
        }
        CosmeticItem item = getCosmeticById(badgeId);
        if (item != null && item.type() == CosmeticType.BADGE && canEquip(item)) {
            getActiveCosmetics().equippedBadge = badgeId;
            net.starclient.social.StarSocialClient.getInstance().broadcastCosmetics();
        }
    }

    public void updateRemoteLoadout(String uuid, String username, RemoteLoadout loadout) {
        if (loadout == null) return;
        if (uuid != null && !uuid.isBlank()) {
            String raw = uuid.trim().toLowerCase(Locale.ROOT);
            remoteLoadouts.put(raw, loadout);
            remoteLoadouts.put(raw.replace("-", ""), loadout);
            if (loadout.badgeId() != null && BadgeRegistry.get(loadout.badgeId()) != null) {
                remoteEquippedBadges.put(raw, loadout.badgeId());
                remoteEquippedBadges.put(raw.replace("-", ""), loadout.badgeId());
            }
        }
        if (username != null && !username.isBlank()) {
            String lower = username.trim().toLowerCase(Locale.ROOT);
            remoteLoadouts.put(lower, loadout);
            if (loadout.badgeId() != null && BadgeRegistry.get(loadout.badgeId()) != null) {
                remoteEquippedBadges.put(lower, loadout.badgeId());
            }
        }
    }

    public void removeRemoteLoadout(String uuid, String username) {
        if (uuid != null && !uuid.isBlank()) {
            String raw = uuid.trim().toLowerCase(Locale.ROOT);
            remoteLoadouts.remove(raw);
            remoteLoadouts.remove(raw.replace("-", ""));
        }
        if (username != null && !username.isBlank()) {
            remoteLoadouts.remove(username.trim().toLowerCase(Locale.ROOT));
        }
    }

    public void clearRemoteLoadouts() {
        remoteLoadouts.clear();
    }

    public RemoteLoadout getRemoteLoadout(UUID uuid, String username) {
        if (uuid != null) {
            RemoteLoadout byRaw = remoteLoadouts.get(uuid.toString().toLowerCase(Locale.ROOT));
            if (byRaw != null) return byRaw;
            RemoteLoadout byCompact = remoteLoadouts.get(uuid.toString().replace("-", "").toLowerCase(Locale.ROOT));
            if (byCompact != null) return byCompact;
        }
        if (username != null && !username.isBlank()) {
            return remoteLoadouts.get(username.trim().toLowerCase(Locale.ROOT));
        }
        return null;
    }

    public void mergeRemoteBadges(JsonObject map) {
        if (map == null) return;
        for (Map.Entry<String, JsonElement> entry : map.entrySet()) {
            if (!entry.getValue().isJsonPrimitive()) continue;
            String key = entry.getKey() != null ? entry.getKey().trim().toLowerCase(Locale.ROOT) : "";
            String badgeId = entry.getValue().getAsString().trim();
            if (key.isEmpty()) continue;
            if (badgeId.isEmpty() || "none".equalsIgnoreCase(badgeId)) {
                remoteEquippedBadges.remove(key);
            } else if (BadgeRegistry.get(badgeId) != null) {
                remoteEquippedBadges.put(key, badgeId);
            }
        }
    }

    public String getEffectiveBadge(UUID uuid, String username, boolean isSelf) {
        if (isSelf) {
            return getEquippedBadge();
        }
        if (uuid != null) {
            String byRaw = remoteEquippedBadges.get(uuid.toString().toLowerCase(Locale.ROOT));
            if (byRaw != null) return byRaw;
            String byCompact = remoteEquippedBadges.get(uuid.toString().replace("-", "").toLowerCase(Locale.ROOT));
            if (byCompact != null) return byCompact;
        }
        if (username != null && !username.isBlank()) {
            return remoteEquippedBadges.get(username.trim().toLowerCase(Locale.ROOT));
        }
        return null;
    }

    public static String normalizeAuraMode(String mode) {
        if (mode == null || mode.isEmpty()) return "Always";
        if ("Only Airborne".equals(mode) || "Only Moving".equals(mode)) return "Only Moving";
        if ("Only Sprinting".equals(mode)) return "Only Sprinting";
        return "Always";
    }

    public String getAuraMode() {
        return normalizeAuraMode(getActiveCosmetics().auraMode);
    }

    public synchronized void setAuraMode(String mode) {
        getActiveCosmetics().auraMode = normalizeAuraMode(mode);
    }

    public static String normalizeAuraIntensity(String intensity) {
        if ("Low".equals(intensity) || "High".equals(intensity)) return intensity;
        return "Normal";
    }

    public String getAuraIntensity() {
        return normalizeAuraIntensity(getActiveCosmetics().auraIntensity);
    }

    public synchronized void setAuraIntensity(String intensity) {
        getActiveCosmetics().auraIntensity = normalizeAuraIntensity(intensity);
    }

    public boolean isHideAuraInFirstPerson() {
        return getActiveCosmetics().hideAuraInFirstPerson;
    }

    public synchronized void setHideAuraInFirstPerson(boolean hide) {
        getActiveCosmetics().hideAuraInFirstPerson = hide;
    }

    public float getCapeWaveSpeed() {
        return getActiveCosmetics().capeWaveSpeed;
    }

    public synchronized void setCapeWaveSpeed(float speed) {
        getActiveCosmetics().capeWaveSpeed = Math.clamp(speed, 0.5f, 2.5f);
    }

    public float getCapeWaveAmplitude() {
        return getActiveCosmetics().capeWaveAmplitude;
    }

    public synchronized void setCapeWaveAmplitude(float amplitude) {
        getActiveCosmetics().capeWaveAmplitude = Math.clamp(amplitude, 0.5f, 2.5f);
    }

    public boolean isCapeWindSway() {
        return getActiveCosmetics().capeWindSway;
    }

    public synchronized void setCapeWindSway(boolean capeWindSway) {
        getActiveCosmetics().capeWindSway = capeWindSway;
    }
}
