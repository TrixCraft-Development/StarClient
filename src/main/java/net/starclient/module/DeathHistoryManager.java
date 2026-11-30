package net.starclient.module;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.objects.Object2IntMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.DeathScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.starclient.StarClient;
import net.starclient.gui.DeathHistoryScreen;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.NumberSetting;
import net.starclient.setting.Setting;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Persistent Death History & Dropped-Loot Log ("Death History" PLAYER module):
 * Continuously keeps a lightweight rolling snapshot of your inventory/armor while alive
 * so even on multiplayer servers that clear inventory on the death packet, every death
 * entry records exact killer/cause, coordinates, dimension, lost XP, and dropped gear.
 */
public final class DeathHistoryManager {

    private static final DateTimeFormatter DATE_FMT =
            DateTimeFormatter.ofPattern("MMM dd HH:mm", Locale.US).withZone(ZoneId.systemDefault());

    public record LootItem(
            String itemId,
            String displayName,
            int count,
            String enchantSummary
    ) {
    }

    public record DeathEntry(
            String id,
            String worldKey,
            String dimension,
            long timestampMs,
            String cause,
            String killerName,
            String killerWeapon,
            int x,
            int y,
            int z,
            int xpLevels,
            List<LootItem> armor,
            LootItem offhand,
            List<LootItem> items
    ) {
        public String formattedTime() {
            return DATE_FMT.format(Instant.ofEpochMilli(timestampMs));
        }

        public int totalItemCount() {
            int n = items != null ? items.size() : 0;
            if (armor != null) {
                for (LootItem a : armor) {
                    if (a != null) n++;
                }
            }
            if (offhand != null) n++;
            return n;
        }
    }

    private static Module module;
    private static final List<DeathEntry> ENTRIES = new ArrayList<>();
    private static boolean loaded = false;
    private static DeathScreen lastRecordedScreen = null;

    // Rolling alive snapshot (updated periodically while alive so server death-clears never lose loot info)
    private static List<LootItem> lastAliveArmor = List.of();
    private static LootItem lastAliveOffhand = null;
    private static List<LootItem> lastAliveItems = List.of();
    private static int lastAliveXp = 0;
    private static long lastSnapshotMs = 0L;

    private DeathHistoryManager() {
    }

    public static void setModule(Module mod) {
        module = mod;
    }

    public static Module getModule() {
        return module;
    }

    public static boolean isEnabled() {
        return module != null && module.isEnabled() && module.canUse();
    }

    public static void onClientTick(Minecraft client) {
        if (module == null) return;

        if (module.getSetting("Open Death History") instanceof BooleanSetting openBtn && openBtn.getValue()) {
            openBtn.setValue(false);
            if (client != null) {
                client.gui.setScreen(new DeathHistoryScreen(client.gui.screen()));
            }
        }
        if (module.getSetting("Clear History") instanceof BooleanSetting clearBtn && clearBtn.getValue()) {
            clearBtn.setValue(false);
            clearAll();
        }

        if (!isEnabled() || client == null || client.player == null || client.level == null) return;
        Player player = client.player;
        if (player.isAlive() && player.getHealth() > 0.0f && !(client.gui.screen() instanceof DeathScreen)) {
            long now = System.currentTimeMillis();
            if (now - lastSnapshotMs >= 450L) {
                lastSnapshotMs = now;
                captureAliveSnapshot(player);
            }
        }
    }

    private static void captureAliveSnapshot(Player player) {
        List<LootItem> armor = new ArrayList<>(4);
        EquipmentSlot[] armorSlots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (EquipmentSlot slot : armorSlots) {
            ItemStack st = player.getItemBySlot(slot);
            armor.add(st.isEmpty() ? null : toLootItem(st));
        }
        ItemStack off = player.getOffhandItem();
        LootItem offItem = off.isEmpty() ? null : toLootItem(off);

        List<LootItem> invItems = new ArrayList<>();
        Inventory inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty()) {
                invItems.add(toLootItem(st));
            }
        }

        lastAliveArmor = armor;
        lastAliveOffhand = offItem;
        lastAliveItems = invItems;
        lastAliveXp = player.experienceLevel;
    }

    public static synchronized void onDeathScreenOpened(DeathScreen screen, Minecraft client) {
        if (!isEnabled() || screen == null || client == null || client.player == null) return;
        if (screen == lastRecordedScreen) return;
        lastRecordedScreen = screen;
        ensureLoaded();

        Player player = client.player;
        String worldKey = WaypointsState.getCurrentWorldKey(client);
        if (worldKey == null) worldKey = "local";
        String dimension = WaypointsState.getCurrentDimension(client);

        int x = (int) Math.floor(player.getX());
        int y = (int) Math.floor(player.getY());
        int z = (int) Math.floor(player.getZ());

        LivingEntity killer = player.getKillCredit();
        if (killer == null) {
            killer = player.getLastHurtByMob();
        }
        String killerName = "";
        String killerWeapon = "";
        String cause = "Died";
        if (killer instanceof Player pKiller) {
            killerName = pKiller.getGameProfile().name();
            if (killerName == null || killerName.isBlank()) {
                killerName = pKiller.getName().getString();
            }
            if (!pKiller.getMainHandItem().isEmpty()) {
                killerWeapon = stripFormatting(pKiller.getMainHandItem().getHoverName().getString());
            }
            cause = killerWeapon.isEmpty()
                    ? ("Slain by " + killerName)
                    : ("Slain by " + killerName + " (" + killerWeapon + ")");
        } else if (killer != null) {
            killerName = stripFormatting(killer.getName().getString());
            if (!killer.getMainHandItem().isEmpty()) {
                killerWeapon = stripFormatting(killer.getMainHandItem().getHoverName().getString());
            }
            cause = "Slain by " + killerName;
        } else {
            cause = "Environmental / Accident";
        }

        // Snapshot current inventory; if already emptied by server death packet, use rolling alive snapshot!
        List<LootItem> armor = new ArrayList<>(4);
        boolean anyCurrent = false;
        EquipmentSlot[] armorSlots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
        for (EquipmentSlot slot : armorSlots) {
            ItemStack st = player.getItemBySlot(slot);
            if (!st.isEmpty()) {
                armor.add(toLootItem(st));
                anyCurrent = true;
            } else {
                armor.add(null);
            }
        }
        ItemStack off = player.getOffhandItem();
        LootItem offItem = off.isEmpty() ? null : toLootItem(off);
        if (offItem != null) anyCurrent = true;

        List<LootItem> items = new ArrayList<>();
        Inventory inv = player.getInventory();
        for (int i = 0; i < 36; i++) {
            ItemStack st = inv.getItem(i);
            if (!st.isEmpty()) {
                items.add(toLootItem(st));
                anyCurrent = true;
            }
        }

        int xp = player.experienceLevel;
        boolean recordLoot = getBool("Record Dropped Loot", true);
        if (!recordLoot) {
            armor = List.of();
            offItem = null;
            items = List.of();
        } else if (!anyCurrent && (!lastAliveItems.isEmpty() || lastAliveOffhand != null || hasAnyArmor(lastAliveArmor))) {
            armor = new ArrayList<>(lastAliveArmor);
            offItem = lastAliveOffhand;
            items = new ArrayList<>(lastAliveItems);
            if (xp == 0 && lastAliveXp > 0) xp = lastAliveXp;
        }

        DeathEntry entry = new DeathEntry(
                UUID.randomUUID().toString(),
                worldKey,
                dimension,
                System.currentTimeMillis(),
                cause,
                killerName,
                killerWeapon,
                x, y, z,
                xp,
                armor,
                offItem,
                items
        );
        ENTRIES.add(0, entry);

        int maxSaved = (int) Math.round(getNum("Max Saved Deaths", 50.0));
        while (ENTRIES.size() > Math.max(5, maxSaved)) {
            ENTRIES.remove(ENTRIES.size() - 1);
        }
        saveAsync();
    }

    private static boolean hasAnyArmor(List<LootItem> armor) {
        if (armor == null) return false;
        for (LootItem item : armor) {
            if (item != null) return true;
        }
        return false;
    }

    private static LootItem toLootItem(ItemStack stack) {
        String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        String name = stripFormatting(stack.getHoverName().getString());
        StringBuilder ench = new StringBuilder();
        appendEnchants(ench, stack.get(DataComponents.ENCHANTMENTS));
        appendEnchants(ench, stack.get(DataComponents.STORED_ENCHANTMENTS));
        return new LootItem(id, name, stack.getCount(), ench.toString());
    }

    private static void appendEnchants(StringBuilder sb, ItemEnchantments enchs) {
        if (enchs == null || enchs.isEmpty()) return;
        for (Object2IntMap.Entry<Holder<Enchantment>> e : enchs.entrySet()) {
            if (!sb.isEmpty()) sb.append(", ");
            String desc = e.getKey().value().description().getString();
            int lvl = e.getIntValue();
            sb.append(desc);
            if (lvl > 1 || e.getKey().value().getMaxLevel() > 1) {
                sb.append(' ').append(roman(lvl));
            }
        }
    }

    public static synchronized List<DeathEntry> getEntries(Minecraft client, boolean currentWorldOnly) {
        ensureLoaded();
        if (!currentWorldOnly || client == null || client.level == null) {
            return new ArrayList<>(ENTRIES);
        }
        String wk = WaypointsState.getCurrentWorldKey(client);
        if (wk == null) return new ArrayList<>(ENTRIES);
        List<DeathEntry> out = new ArrayList<>();
        for (DeathEntry e : ENTRIES) {
            if (wk.equalsIgnoreCase(e.worldKey())) {
                out.add(e);
            }
        }
        return out;
    }

    public static synchronized void deleteEntry(String id) {
        ensureLoaded();
        if (ENTRIES.removeIf(e -> e.id().equals(id))) {
            saveAsync();
        }
    }

    public static synchronized void clearAll() {
        ensureLoaded();
        ENTRIES.clear();
        saveAsync();
    }

    public static ItemStack resolveIcon(String itemId) {
        if (itemId == null || itemId.isBlank()) return new ItemStack(Items.BARRIER);
        Identifier id = Identifier.tryParse(itemId);
        if (id == null) return new ItemStack(Items.BARRIER);
        Item item = BuiltInRegistries.ITEM.getValue(id);
        return item != Items.AIR ? new ItemStack(item) : new ItemStack(Items.BARRIER);
    }

    // -------------------------------------------------------------------------
    // Persistence (.minecraft/config/starclient/death_history.json)
    // -------------------------------------------------------------------------

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        File file = getStorageFile();
        if (file == null || !file.isFile()) return;
        try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
            JsonElement parsed = JsonParser.parseReader(reader);
            if (!parsed.isJsonArray()) return;
            ENTRIES.clear();
            for (JsonElement elem : parsed.getAsJsonArray()) {
                if (!elem.isJsonObject()) continue;
                JsonObject o = elem.getAsJsonObject();
                List<LootItem> armor = new ArrayList<>(4);
                if (o.has("armor") && o.get("armor").isJsonArray()) {
                    for (JsonElement ae : o.getAsJsonArray("armor")) {
                        armor.add(ae.isJsonObject() ? parseLoot(ae.getAsJsonObject()) : null);
                    }
                }
                LootItem off = (o.has("offhand") && o.get("offhand").isJsonObject())
                        ? parseLoot(o.getAsJsonObject("offhand"))
                        : null;
                List<LootItem> items = new ArrayList<>();
                if (o.has("items") && o.get("items").isJsonArray()) {
                    for (JsonElement ie : o.getAsJsonArray("items")) {
                        if (ie.isJsonObject()) items.add(parseLoot(ie.getAsJsonObject()));
                    }
                }
                ENTRIES.add(new DeathEntry(
                        o.has("id") ? o.get("id").getAsString() : UUID.randomUUID().toString(),
                        o.has("wk") ? o.get("wk").getAsString() : "local",
                        o.has("dim") ? o.get("dim").getAsString() : WaypointsState.DIM_OVERWORLD,
                        o.has("ts") ? o.get("ts").getAsLong() : System.currentTimeMillis(),
                        o.has("cause") ? o.get("cause").getAsString() : "Died",
                        o.has("killer") ? o.get("killer").getAsString() : "",
                        o.has("weapon") ? o.get("weapon").getAsString() : "",
                        o.has("x") ? o.get("x").getAsInt() : 0,
                        o.has("y") ? o.get("y").getAsInt() : 64,
                        o.has("z") ? o.get("z").getAsInt() : 0,
                        o.has("xp") ? o.get("xp").getAsInt() : 0,
                        armor,
                        off,
                        items
                ));
            }
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed to load death_history.json", t);
        }
    }

    public static void saveAsync() {
        Thread t = new Thread(DeathHistoryManager::saveSync, "StarClient-DeathHistory-Save");
        t.setDaemon(true);
        t.start();
    }

    public static synchronized void saveSync() {
        if (!loaded) return;
        File file = getStorageFile();
        if (file == null) return;
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists()) parent.mkdirs();
            JsonArray root = new JsonArray();
            for (DeathEntry e : ENTRIES) {
                JsonObject o = new JsonObject();
                o.addProperty("id", e.id());
                o.addProperty("wk", e.worldKey());
                o.addProperty("dim", e.dimension());
                o.addProperty("ts", e.timestampMs());
                o.addProperty("cause", e.cause());
                o.addProperty("killer", e.killerName());
                o.addProperty("weapon", e.killerWeapon());
                o.addProperty("x", e.x());
                o.addProperty("y", e.y());
                o.addProperty("z", e.z());
                o.addProperty("xp", e.xpLevels());
                JsonArray armorArr = new JsonArray();
                for (LootItem a : e.armor()) {
                    if (a == null) armorArr.add(com.google.gson.JsonNull.INSTANCE);
                    else armorArr.add(serializeLoot(a));
                }
                o.add("armor", armorArr);
                if (e.offhand() != null) o.add("offhand", serializeLoot(e.offhand()));
                JsonArray itemsArr = new JsonArray();
                for (LootItem li : e.items()) {
                    itemsArr.add(serializeLoot(li));
                }
                o.add("items", itemsArr);
                root.add(o);
            }
            Gson gson = new GsonBuilder().setPrettyPrinting().create();
            File tmp = new File(parent, file.getName() + ".tmp");
            try (FileWriter writer = new FileWriter(tmp, StandardCharsets.UTF_8)) {
                gson.toJson(root, writer);
            }
            if (file.exists()) file.delete();
            tmp.renameTo(file);
        } catch (Throwable t) {
            StarClient.LOGGER.warn("Failed to save death_history.json", t);
        }
    }

    private static JsonObject serializeLoot(LootItem li) {
        JsonObject o = new JsonObject();
        o.addProperty("id", li.itemId());
        o.addProperty("n", li.displayName());
        o.addProperty("c", li.count());
        if (li.enchantSummary() != null && !li.enchantSummary().isEmpty()) {
            o.addProperty("e", li.enchantSummary());
        }
        return o;
    }

    private static LootItem parseLoot(JsonObject o) {
        return new LootItem(
                o.has("id") ? o.get("id").getAsString() : "minecraft:stone",
                o.has("n") ? o.get("n").getAsString() : "Item",
                o.has("c") ? o.get("c").getAsInt() : 1,
                o.has("e") ? o.get("e").getAsString() : ""
        );
    }

    private static File getStorageFile() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameDirectory == null) return null;
        return new File(new File(mc.gameDirectory, StarClient.CONFIG_FOLDER), "death_history.json");
    }

    private static String stripFormatting(String s) {
        return s == null ? "" : s.replaceAll("§[0-9a-fk-orxA-FK-ORX]", "");
    }

    private static String roman(int n) {
        return switch (n) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            case 5 -> "V";
            default -> String.valueOf(n);
        };
    }

    private static boolean getBool(String name, boolean def) {
        if (module == null) return def;
        Setting<?> s = module.getSetting(name);
        return s instanceof BooleanSetting bs ? bs.getValue() : def;
    }

    private static double getNum(String name, double def) {
        if (module == null) return def;
        Setting<?> s = module.getSetting(name);
        return s instanceof NumberSetting ns ? ns.getValue() : def;
    }
}
