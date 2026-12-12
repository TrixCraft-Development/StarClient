package net.starclient.module;

import net.starclient.util.SoundCompat;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
//? if >=26.3 {
/*
import net.minecraft.world.level.block.entity.SignTextSlot;
*/
//?}
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.starclient.StarClient;
import net.starclient.gui.ToastNotificationManager;
import net.starclient.setting.BooleanSetting;
import net.starclient.setting.Setting;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Manages the Sign Clipboard & reusable Sign Templates for the "Sign Templates" WORLD module.
 * Supports quick-copying any placed Sign under your crosshair (front or back) via hotkey,
 * copying/pasting inside the Sign Editor, and saving/applying reusable 4-line sign templates.
 */
public final class SignTemplatesManager {

    public record SignTemplate(String id, String name, String[] lines) {
    }

    private static Module module;
    private static String[] clipboardLines = null;
    private static final List<SignTemplate> TEMPLATES = new ArrayList<>();
    private static boolean loaded = false;

    private SignTemplatesManager() {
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

    public static boolean isShowEditorBar() {
        return isEnabled() && getBool("Show Sign Editor Bar", true);
    }

    public static boolean hasClipboard() {
        return clipboardLines != null;
    }

    public static String[] getClipboardLines() {
        return clipboardLines != null ? Arrays.copyOf(clipboardLines, 4) : null;
    }

    public static void setClipboardLines(String[] lines, boolean syncSystemClipboard) {
        String[] copy = normalizeLines(lines);
        clipboardLines = copy;
        if (syncSystemClipboard) {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.keyboardHandler != null) {
                mc.keyboardHandler.setClipboard(String.join("\n", copy));
            }
        }
    }

    /**
     * Triggered by the module's hotkey (default '[') while looking at any placed Sign in the world:
     * copies the 4 lines from the side you're facing (front or back) straight to the Sign Clipboard.
     */
    public static void copyLookedAtSign(Minecraft client) {
        if (!isEnabled() || client == null || client.level == null || client.player == null) return;
        if (!(client.hitResult instanceof BlockHitResult bhr) || bhr.getType() != HitResult.Type.BLOCK) {
            notifyHud(client, "§eAim at a placed Sign to copy its text");
            return;
        }
        BlockPos pos = bhr.getBlockPos();
        BlockEntity be = client.level.getBlockEntity(pos);
        if (!(be instanceof SignBlockEntity signBe)) {
            notifyHud(client, "§eTarget block is not a Sign");
            return;
        }

        //? if >=26.3 {
        /*
        SignTextSlot slot = signBe.getSlotPlayerIsFacing(client.player);
        boolean front = slot == SignTextSlot.FRONT;
        SignText signText = signBe.getText(slot);
        List<Component> msgList = signText.getMessages(false);
        String[] lines = new String[4];
        boolean anyNonEmpty = false;
        for (int i = 0; i < 4; i++) {
            Component comp = i < msgList.size() ? msgList.get(i) : null;
            String txt = comp != null ? comp.getString() : "";
            lines[i] = txt;
            if (!txt.isBlank()) anyNonEmpty = true;
        }
        */
        //?} else {
        boolean front = signBe.isFacingFrontText(client.player);
        SignText signText = signBe.getText(front);
        String[] lines = new String[4];
        boolean anyNonEmpty = false;
        for (int i = 0; i < 4; i++) {
            Component comp = signText.getMessage(i, false);
            String txt = comp != null ? comp.getString() : "";
            lines[i] = txt;
            if (!txt.isBlank()) anyNonEmpty = true;
        }
        //?}

        if (!anyNonEmpty) {
            notifyHud(client, "§7That side of the Sign is blank");
            return;
        }

        setClipboardLines(lines, getBool("Sync OS Clipboard", true));
        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15F));

        String preview = firstNonEmpty(lines);
        int accent = StarClient.getInstance().getClientSettings().getMenuAccentColor();
        ToastNotificationManager.pushToast("sign_copy",
                "Copied Sign (" + (front ? "Front" : "Back") + ")",
                preview,
                "SIGN",
                accent);
    }

    public static synchronized List<SignTemplate> getTemplates() {
        ensureLoaded();
        return new ArrayList<>(TEMPLATES);
    }

    public static synchronized SignTemplate saveTemplate(String[] lines) {
        ensureLoaded();
        String[] norm = normalizeLines(lines);
        String first = firstNonEmpty(norm).replaceAll("[&§][0-9a-fk-orxA-FK-ORX]", "").trim();
        if (first.isEmpty()) first = "Sign Template #" + (TEMPLATES.size() + 1);
        if (first.length() > 22) first = first.substring(0, 22).trim();

        SignTemplate tpl = new SignTemplate(UUID.randomUUID().toString(), first, norm);
        TEMPLATES.add(0, tpl);
        saveAsync();
        return tpl;
    }

    public static synchronized void deleteTemplate(String id) {
        ensureLoaded();
        if (TEMPLATES.removeIf(t -> t.id().equals(id))) {
            saveAsync();
        }
    }

    // -------------------------------------------------------------------------
    // Persistence (.minecraft/config/starclient/sign_templates.json)
    // -------------------------------------------------------------------------

    public static synchronized void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        File file = getStorageFile();
        if (file != null && file.isFile()) {
            try (FileReader reader = new FileReader(file, StandardCharsets.UTF_8)) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (parsed.isJsonArray()) {
                    TEMPLATES.clear();
                    for (JsonElement elem : parsed.getAsJsonArray()) {
                        if (!elem.isJsonObject()) continue;
                        JsonObject o = elem.getAsJsonObject();
                        String id = o.has("id") ? o.get("id").getAsString() : UUID.randomUUID().toString();
                        String name = o.has("name") ? o.get("name").getAsString() : "Template";
                        String[] lines = new String[]{"", "", "", ""};
                        if (o.has("lines") && o.get("lines").isJsonArray()) {
                            JsonArray arr = o.getAsJsonArray("lines");
                            for (int i = 0; i < 4 && i < arr.size(); i++) {
                                lines[i] = arr.get(i).getAsString();
                            }
                        }
                        TEMPLATES.add(new SignTemplate(id, name, lines));
                    }
                    return;
                }
            } catch (Throwable t) {
                StarClient.LOGGER.warn("Failed to load sign_templates.json", t);
            }
        }
        // Seed helpful starter templates on first use
        TEMPLATES.add(new SignTemplate(UUID.randomUUID().toString(), "Storage Label",
                new String[]{"══ [ITEM] ══", "", "Sorted Storage", ""}));
        TEMPLATES.add(new SignTemplate(UUID.randomUUID().toString(), "Farm Control",
                new String[]{"▲ ON / OFF", "Lever Below", "", "Do Not Break"}));
        TEMPLATES.add(new SignTemplate(UUID.randomUUID().toString(), "Portal Hub",
                new String[]{"✦ Nether Link", "X: 0  Z: 0", "Safe Tunnel", ""}));
        TEMPLATES.add(new SignTemplate(UUID.randomUUID().toString(), "Warning",
                new String[]{"⚠ WARNING ⚠", "Private Area", "", ""}));
    }

    public static void saveAsync() {
        Thread t = new Thread(SignTemplatesManager::saveSync, "StarClient-SignTemplates-Save");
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
            for (SignTemplate tpl : TEMPLATES) {
                JsonObject o = new JsonObject();
                o.addProperty("id", tpl.id());
                o.addProperty("name", tpl.name());
                JsonArray arr = new JsonArray();
                for (String line : normalizeLines(tpl.lines())) {
                    arr.add(line);
                }
                o.add("lines", arr);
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
            StarClient.LOGGER.warn("Failed to save sign_templates.json", t);
        }
    }

    private static File getStorageFile() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.gameDirectory == null) return null;
        return new File(new File(mc.gameDirectory, StarClient.CONFIG_FOLDER), "sign_templates.json");
    }

    private static String[] normalizeLines(String[] lines) {
        String[] out = new String[]{"", "", "", ""};
        if (lines != null) {
            for (int i = 0; i < 4 && i < lines.length; i++) {
                out[i] = lines[i] != null ? lines[i] : "";
            }
        }
        return out;
    }

    private static String firstNonEmpty(String[] lines) {
        for (String l : lines) {
            if (l != null && !l.isBlank()) return l.trim();
        }
        return "(Empty Sign)";
    }

    private static void notifyHud(Minecraft client, String msg) {
        if (client.gui != null && client.gui.hud != null) {
            client.gui.hud.setOverlayMessage(Component.literal(msg), false);
        }
    }

    public static boolean getBool(String name, boolean def) {
        if (module == null) return def;
        Setting<?> s = module.getSetting(name);
        return s instanceof BooleanSetting bs ? bs.getValue() : def;
    }
}
