package net.starclient.gui;

import net.starclient.util.GuiCompat;
import net.starclient.util.SoundCompat;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.ClientAsset;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.starclient.StarClient;
import net.starclient.cosmetics.BadgeRegistry;
import net.starclient.cosmetics.CapeCosmetic;
import net.starclient.cosmetics.CosmeticEconomyManager;
import net.starclient.cosmetics.CosmeticItem;
import net.starclient.cosmetics.CosmeticManager;
import net.starclient.cosmetics.CosmeticRarity;
import net.starclient.cosmetics.CosmeticType;
import net.starclient.cosmetics.PresetCosmetics;
import net.starclient.module.NickToolState;
import net.starclient.network.StarBackendClient;
import net.starclient.rank.Rank;
import net.starclient.rank.RankManager;
import org.jspecify.annotations.NonNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/**
 * Dedicated Star Client Cosmetics Studio & Star Coins Shop.
 * Matches exact dimensions of ClickGUI (580x410).
 * Features per-account Star Coins wallet, Daily Login & Streak rewards,
 * rarity-tiered unlockable cosmetics, live 3D try-on previews for locked items,
 * purchase confirmation & web-store modals, and Wavey Cape physics controls.
 */
public class CosmeticsScreen extends Screen {
    private enum ShopFilter {
        ALL("All"),
        OWNED("Owned"),
        SHOP("Shop");

        final String label;

        ShopFilter(String label) {
            this.label = label;
        }
    }

    private static final int TARGET_WIDTH = 580;
    private static final int TARGET_HEIGHT = 410;
    private static final int HEADER_HEIGHT = 42;
    private static final int WALLET_BAR_HEIGHT = 22;
    private static final int FILTER_ROW_HEIGHT = 18;
    private static final int LIBRARY_HEADER_HEIGHT = WALLET_BAR_HEIGHT + FILTER_ROW_HEIGHT + 6;
    private static final int CARD_HEIGHT = 46;
    private static final int CARD_GAP = 5;
    private static final int COLUMN_GAP = 10;
    private static final float DEFAULT_SCALE = 54.0f;
    private static final Identifier BADGES_TEXTURE = Identifier.fromNamespaceAndPath("starclient", "textures/font/badges.png");

    private final Screen parent;

    // Active Category Tab & Shop Filter
    private CosmeticType activeType = CosmeticType.CAPE;
    private ShopFilter shopFilter = ShopFilter.ALL;

    // Live 3D try-on preview for locked items & Shop Modals
    private CosmeticItem previewedLockedItem = null;
    private CosmeticItem pendingPurchaseItem = null;
    private boolean showStoreModal = false;

    // Website & Store live sync state
    private boolean syncedOnOpen = false;
    private boolean syncingBackend = false;
    private boolean requestingLinkCode = false;
    private String activeLinkCode = null;

    // Search Box
    private EditBox searchBox;
    private String searchQuery = "";

    // Scrolling
    private double scroll = 0.0;
    private double targetScroll = 0.0;

    // 3D Preview Stage state
    private float previewYaw = 0.0f;
    private float previewPitch = 0.0f;
    private float previewScale = DEFAULT_SCALE;
    private boolean isDraggingPlayer = false;
    private boolean autoRotate = false;

    // Physics sliders state
    private boolean draggingSpeed = false;
    private boolean draggingAmp = false;

    // Skin Lookup for Main Menu 3D Live Preview
    private Supplier<PlayerSkin> skinLookup;

    // Toast notifications (reserved for lock warnings only)
    private String toastMessage = null;
    private long toastExpiry = 0L;
    private int toastColor = 0xFFF59E0B;

    public CosmeticsScreen(Screen parent) {
        super(Component.literal("Cosmetics Studio"));
        this.parent = parent;
    }

    public CosmeticsScreen() {
        this(null);
    }

    // Dynamic Client Theme Colors
    private int menuAccent() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return client.getClientSettings().getMenuAccentColor();
        }
        return 0xFF38BDF8;
    }

    private int menuAccentDark() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return client.getClientSettings().getMenuAccentDarkColor();
        }
        return 0xFF0284C7;
    }

    private int menuAccentAlpha(int alpha) {
        return (alpha << 24) | (menuAccent() & 0x00FFFFFF);
    }

    private int menuBg() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return 0xF4000000 | (client.getClientSettings().getMenuBackgroundColor() & 0x00FFFFFF);
        }
        return 0xF40F172A;
    }

    private int menuBgDark() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return client.getClientSettings().getMenuBackgroundDarkColor();
        }
        return 0xFF0B1120;
    }

    private int menuBgLight() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return client.getClientSettings().getMenuBackgroundLightColor();
        }
        return 0xFF1E293B;
    }

    private int menuSurface() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return client.getClientSettings().getMenuSurfaceColor();
        }
        return 0xFF162036;
    }

    private int menuSurfaceHover() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return client.getClientSettings().getMenuSurfaceHoverColor();
        }
        return 0xFF1E293B;
    }

    private int menuBorder() {
        StarClient client = StarClient.getInstance();
        if (client != null && client.getClientSettings() != null) {
            return client.getClientSettings().getMenuBorderColor();
        }
        return 0xFF334155;
    }

    @Override
    protected void init() {
        super.init();

        Minecraft client = Minecraft.getInstance();
        client.getGameProfile();
        try {
            this.skinLookup = client.getSkinManager().createLookup(client.getGameProfile(), true);
        } catch (Exception ignored) {
        }

        int pX = panelX();
        int pY = panelY();
        int pW = panelWidth();

        // Search Bar in top header
        int searchW = pW >= 540 ? 88 : 68;
        int searchH = 20;
        int searchX = pX + pW - searchW - 28;
        int searchY = pY + (HEADER_HEIGHT - searchH) / 2;

        String prev = this.searchQuery;
        this.searchBox = new EditBox(this.font, searchX + 16, searchY + 1, searchW - 26, searchH - 2, Component.literal(""));
        this.searchBox.setValue(prev);
        this.searchBox.setResponder(val -> {
            this.searchQuery = val;
            this.targetScroll = 0;
            this.scroll = 0;
        });
        this.searchBox.setHint(Component.literal("Search..."));
        this.searchBox.setMaxLength(32);
        this.searchBox.setBordered(false);
        this.searchBox.setTextColor(0xFFF8FAFC);
        addWidget(this.searchBox);

        if (!this.syncedOnOpen) {
            this.syncedOnOpen = true;
            StarBackendClient.fetchGlobalRanksAsync();
            StarBackendClient.syncActiveAccountAsync(false, feedback -> {
                if (feedback != null && feedback.ok() && (feedback.coinDelta() > 0L || feedback.newlyUnlocked() > 0 || feedback.rankUpgraded())) {
                    showToast("✦ " + feedback.message(), 0xFF34D399);
                }
            });
        }
    }

    private int panelWidth() {
        return Math.clamp(this.width - 20, 480, TARGET_WIDTH);
    }

    private int panelHeight() {
        return Math.clamp(this.height - 20, 340, TARGET_HEIGHT);
    }

    private int panelX() {
        return (this.width - panelWidth()) / 2;
    }

    private int panelY() {
        return (this.height - panelHeight()) / 2;
    }

    private int stageWidth() {
        return 185;
    }

    private int libraryWidth() {
        return panelWidth() - stageWidth() - 24 - COLUMN_GAP;
    }

    private int contentTop() {
        return panelY() + HEADER_HEIGHT + 8;
    }

    private int contentBottom() {
        return panelY() + panelHeight() - 10;
    }

    @Override
    //? if >=26.4 {
    /*
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor) {
        int mouseX = extractor.mouseX();
        int mouseY = extractor.mouseY();
        float delta = extractor.partialTicks();
    */
    //?} else {
    public void extractRenderState(@NonNull GuiGraphicsExtractor extractor, int mouseX, int mouseY, float delta) {
    //?}
        // 1. Dark semi-transparent blurred backdrop
        extractor.fill(0, 0, this.width, this.height, 0xCC090D16);

        int pX = panelX();
        int pY = panelY();
        int pW = panelWidth();
        int pH = panelHeight();

        // 2. Main Glassmorphic Studio Panel (Dynamic Client Theme Color matching ClickGUI)
        GuiRenderUtils.drawDropShadow(extractor, pX, pY, pW, pH, 8, 4, 100);
        GuiRenderUtils.fillRoundedRect(extractor, pX, pY, pW, pH, 8, menuBg());
        GuiRenderUtils.drawRoundedOutline(extractor, pX, pY, pW, pH, 8, menuBorder());

        // Header Background
        GuiRenderUtils.fillRoundedRect(extractor, pX + 1, pY + 1, pW - 2, HEADER_HEIGHT, 7, menuSurface());
        extractor.fill(pX, pY + HEADER_HEIGHT, pX + pW, pY + HEADER_HEIGHT + 1, menuBorder());

        // 3. Draw Header Contents
        drawHeader(extractor, pX, pY, pW, mouseX, mouseY, delta);

        // 4. Update Auto-rotation
        if (autoRotate && !isDraggingPlayer) {
            previewYaw = (previewYaw + 0.45f) % 360.0f;
        }

        // 5. Draw Left Column (Cosmetic Library Cards or Physics Panel)
        int libX = pX + 12;
        int libW = libraryWidth();
        int topY = contentTop();
        int botY = contentBottom();

        CosmeticManager cosmetics = CosmeticManager.getInstance();
        if (cosmetics != null) {
            if (activeType == CosmeticType.PHYSICS) {
                drawPhysicsPanel(extractor, cosmetics, libX, libW, topY, botY, mouseX, mouseY);
            } else {
                drawCosmeticLibrary(extractor, cosmetics, libX, libW, topY, botY, mouseX, mouseY);
            }
        }

        // 6. Draw Right Column (3D Interactive Player Stage) with 10px spacing
        int stgX = pX + pW - stageWidth() - 12;
        int stgW = stageWidth();
        int stgY = topY;
        int stgH = botY - topY;

        int modalMouseX = (pendingPurchaseItem != null || showStoreModal) ? -1000 : mouseX;
        int modalMouseY = (pendingPurchaseItem != null || showStoreModal) ? -1000 : mouseY;
        drawPreviewStage(extractor, cosmetics, stgX, stgY, stgW, stgH, modalMouseX, modalMouseY);

        // 7. Purchase Confirmation / Star Coins Store Modal (top stratum)
        if (pendingPurchaseItem != null && cosmetics != null) {
            extractor.nextStratum();
            drawPurchaseModal(extractor, cosmetics, pendingPurchaseItem, pX, pY, pW, pH, mouseX, mouseY);
        } else if (showStoreModal && cosmetics != null) {
            extractor.nextStratum();
            drawStoreModal(extractor, cosmetics, pX, pY, pW, pH, mouseX, mouseY);
        }

        // 8. Toast Notification overlay
        extractor.nextStratum();
        drawToast(extractor, pX, pW, pY);
    }

    // --- HEADER RENDERING ---

    private void drawHeader(GuiGraphicsExtractor extractor, int pX, int pY, int pW, int mouseX, int mouseY, float delta) {
        // [← Back] Button on the Left
        int backBtnW = 50;
        int backBtnH = 20;
        int backBtnX = pX + 10;
        int backBtnY = pY + (HEADER_HEIGHT - backBtnH) / 2;
        boolean backHover = isHovered(mouseX, mouseY, backBtnX, backBtnY, backBtnW, backBtnH);

        GuiRenderUtils.fillRoundedRect(extractor, backBtnX, backBtnY, backBtnW, backBtnH, 4, backHover ? menuAccentDark() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, backBtnX, backBtnY, backBtnW, backBtnH, 4, backHover ? menuAccent() : menuBorder());
        GuiRenderUtils.drawCenteredText(extractor, this.font, "← Back", backBtnX + backBtnW / 2, backBtnY + 5, backHover ? 0xFFFFFFFF : 0xFFCBD5E1);

        // Category Tabs Bar
        CosmeticType[] types = CosmeticType.values();
        String[] shortTabNames = {"✦ Capes", "★ Wings", "👑 Head", "🐾 Pets", "✨ Auras", "🏅 Badges", "⚙ Physics"};
        int tabH = 20;
        int[] tabWidths = new int[types.length];
        for (int i = 0; i < types.length; i++) {
            tabWidths[i] = this.font.width(shortTabNames[i]) + 6;
        }

        int searchBoxW = pW >= 540 ? 88 : 68;
        int searchX = pX + pW - searchBoxW - 28;
        int tabStartX = backBtnX + backBtnW + 6;
        int curTabX = tabStartX;
        int tabY = pY + (HEADER_HEIGHT - tabH) / 2;

        for (int i = 0; i < types.length; i++) {
            CosmeticType type = types[i];
            int tw = tabWidths[i];
            boolean selected = (type == activeType);
            boolean hovered = isHovered(mouseX, mouseY, curTabX, tabY, tw, tabH);

            int tabBg = selected ? menuAccentAlpha(0x35) : (hovered ? menuSurfaceHover() : menuSurface());
            int tabBorder = selected ? menuAccent() : (hovered ? menuAccentAlpha(0x80) : menuBorder());

            GuiRenderUtils.fillRoundedRect(extractor, curTabX, tabY, tw, tabH, 4, tabBg);
            GuiRenderUtils.drawRoundedOutline(extractor, curTabX, tabY, tw, tabH, 4, tabBorder);

            if (selected) {
                GuiRenderUtils.fillRoundedRect(extractor, curTabX + 3, tabY + tabH - 2, tw - 6, 2, 1, menuAccent());
            }

            int textColor = selected ? 0xFFFFFFFF : (hovered ? 0xFFF1F5F9 : 0xFF94A3B8);
            GuiRenderUtils.drawCenteredText(extractor, this.font, shortTabNames[i], curTabX + tw / 2, tabY + 5, textColor);

            curTabX += tw + 2;
        }

        // Search Bar container & input
        int searchH = 20;
        int searchY = pY + (HEADER_HEIGHT - searchH) / 2;
        boolean searchFocused = this.searchBox != null && this.searchBox.isFocused();
        boolean searchHover = isHovered(mouseX, mouseY, searchX, searchY, searchBoxW, searchH);

        GuiRenderUtils.fillRoundedRect(extractor, searchX, searchY, searchBoxW, searchH, 4, menuBgDark());
        GuiRenderUtils.drawRoundedOutline(extractor, searchX, searchY, searchBoxW, searchH, 4,
                searchFocused ? menuAccent() : (searchHover ? menuAccentAlpha(0x80) : menuBorder()));

        extractor.text(this.font, "🔍", searchX + 4, searchY + 5, searchFocused ? menuAccent() : 0xFF64748B);

        if (this.searchBox != null) {
            this.searchBox.setX(searchX + 16);
            this.searchBox.setY(searchY + 1);
            this.searchBox.setWidth(searchBoxW - (searchQuery.isEmpty() ? 20 : 30));
            this.searchBox.setHeight(searchH - 2);
            GuiCompat.extractWidget(this.searchBox, extractor, mouseX, mouseY, delta);
        }

        // Search Clear '✕' Button
        if (!searchQuery.isEmpty()) {
            int clearX = searchX + searchBoxW - 14;
            int clearY = searchY + 5;
            boolean clearHover = isHovered(mouseX, mouseY, clearX - 2, clearY - 2, 12, 12);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "✕", clearX + 3, clearY, clearHover ? 0xFFEF4444 : 0xFF94A3B8);
        }

        // Top-Right Screen Close Button '✕'
        int closeX = pX + pW - 22;
        int closeY = pY + (HEADER_HEIGHT - 18) / 2;
        int closeSize = 18;
        boolean closeHover = isHovered(mouseX, mouseY, closeX, closeY, closeSize, closeSize);
        if (closeHover) {
            GuiRenderUtils.fillRoundedRect(extractor, closeX, closeY, closeSize, closeSize, 3, 0x33EF4444);
            GuiRenderUtils.drawRoundedOutline(extractor, closeX, closeY, closeSize, closeSize, 3, 0xFFEF4444);
        }
        GuiRenderUtils.drawCenteredText(extractor, this.font, "✕", closeX + closeSize / 2, closeY + 4, closeHover ? 0xFFEF4444 : 0xFF94A3B8);
    }

    // --- COSMETIC LIBRARY COLUMN ---

    private void drawWalletBar(GuiGraphicsExtractor extractor, CosmeticManager cosmetics,
                               int x, int width, int y, int mouseX, int mouseY) {
        CosmeticEconomyManager economy = CosmeticEconomyManager.getInstance();
        String accountKey = CosmeticManager.getActiveAccountKey();
        long balance = economy.getBalance(accountKey);
        boolean canClaim = economy.canClaimDaily(accountKey);
        int curStreak = economy.getCurrentDisplayStreak(accountKey);
        long nextReward = economy.getNextDailyRewardAmount(accountKey);

        // Background strip
        GuiRenderUtils.fillRoundedRect(extractor, x, y, width, WALLET_BAR_HEIGHT, 5, menuBgDark());
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, width, WALLET_BAR_HEIGHT, 5, menuBorder());

        // Left: Star Coins balance pill + [+] Buy Coins button
        String coinText = String.format(Locale.ROOT, "🪙 %,d", balance);
        int coinPillW = this.font.width(coinText) + 12;
        int coinPillX = x + 4;
        int pillY = y + 3;
        int pillH = 16;
        GuiRenderUtils.fillRoundedRect(extractor, coinPillX, pillY, coinPillW, pillH, 4, 0x28FBBF24);
        GuiRenderUtils.drawRoundedOutline(extractor, coinPillX, pillY, coinPillW, pillH, 4, 0x99FBBF24);
        GuiRenderUtils.drawText(extractor, this.font, coinText, coinPillX + 6, pillY + 4, 0xFFFDE68A, true);

        // [+] Get Star Coins / Web Store button
        int plusX = coinPillX + coinPillW + 3;
        int plusW = 16;
        boolean plusHover = isHovered(mouseX, mouseY, plusX, pillY, plusW, pillH);
        GuiRenderUtils.fillRoundedRect(extractor, plusX, pillY, plusW, pillH, 4, plusHover ? 0x55FBBF24 : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, plusX, pillY, plusW, pillH, 4, plusHover ? 0xFFFBBF24 : menuBorder());
        GuiRenderUtils.drawCenteredText(extractor, this.font, "+", plusX + plusW / 2, pillY + 4, plusHover ? 0xFFFFFFFF : 0xFFFBBF24);

        // [★ Pass] Star Pass button
        int passX = plusX + plusW + 4;
        String passTxt = "★ Pass";
        int passW = this.font.width(passTxt) + 10;
        boolean passHover = isHovered(mouseX, mouseY, passX, pillY, passW, pillH);
        GuiRenderUtils.fillRoundedRect(extractor, passX, pillY, passW, pillH, 4, passHover ? 0x5538BDF8 : 0x2638BDF8);
        GuiRenderUtils.drawRoundedOutline(extractor, passX, pillY, passW, pillH, 4, passHover ? 0xFF7DD3FC : 0xFF38BDF8);
        GuiRenderUtils.drawCenteredText(extractor, this.font, passTxt, passX + passW / 2, pillY + 4, passHover ? 0xFFFFFFFF : 0xFF7DD3FC);

        // Rank Perk badge (right side of wallet strip)
        int rightEdge = x + width - 4;
        if (cosmetics.hasStaffFreeUnlock()) {
            String staffTxt = "★ STAFF";
            int sw = this.font.width(staffTxt) + 8;
            int sx = rightEdge - sw;
            GuiRenderUtils.fillRoundedRect(extractor, sx, pillY, sw, pillH, 4, 0x2634D399);
            GuiRenderUtils.drawRoundedOutline(extractor, sx, pillY, sw, pillH, 4, 0xAA34D399);
            GuiRenderUtils.drawCenteredText(extractor, this.font, staffTxt, sx + sw / 2, pillY + 4, 0xFF34D399);
            rightEdge = sx - 4;
        } else if (cosmetics.hasPremiumDiscount()) {
            String discTxt = "-25%";
            int dw = this.font.width(discTxt) + 8;
            int dx = rightEdge - dw;
            GuiRenderUtils.fillRoundedRect(extractor, dx, pillY, dw, pillH, 4, 0x33A855F7);
            GuiRenderUtils.drawRoundedOutline(extractor, dx, pillY, dw, pillH, 4, 0xFFA855F7);
            GuiRenderUtils.drawCenteredText(extractor, this.font, discTxt, dx + dw / 2, pillY + 4, 0xFFE9D5FF);
            rightEdge = dx - 4;
        }

        // Daily Login / Streak Reward Button
        String dailyLabel = canClaim
                ? String.format(Locale.ROOT, "🎁 +%,d", nextReward)
                : String.format(Locale.ROOT, "🔥 %dd", Math.max(1, curStreak));
        int dailyW = this.font.width(dailyLabel) + 12;
        int dailyX = Math.max(plusX + plusW + 4, rightEdge - dailyW);
        if (dailyX + dailyW <= rightEdge + 1) {
            boolean dailyHover = isHovered(mouseX, mouseY, dailyX, pillY, dailyW, pillH);
            if (canClaim) {
                int bg = dailyHover ? 0x70F59E0B : 0x38F59E0B;
                GuiRenderUtils.fillRoundedRect(extractor, dailyX, pillY, dailyW, pillH, 4, bg);
                GuiRenderUtils.drawRoundedOutline(extractor, dailyX, pillY, dailyW, pillH, 4, 0xFFFBBF24);
                GuiRenderUtils.drawCenteredText(extractor, this.font, dailyLabel, dailyX + dailyW / 2, pillY + 4, 0xFFFFFFFF);
            } else {
                int bg = dailyHover ? menuSurfaceHover() : menuSurface();
                GuiRenderUtils.fillRoundedRect(extractor, dailyX, pillY, dailyW, pillH, 4, bg);
                GuiRenderUtils.drawRoundedOutline(extractor, dailyX, pillY, dailyW, pillH, 4, dailyHover ? menuAccent() : menuBorder());
                GuiRenderUtils.drawCenteredText(extractor, this.font, dailyLabel, dailyX + dailyW / 2, pillY + 4, 0xFFFCD34D);
            }
        }
    }

    private void drawCosmeticLibrary(GuiGraphicsExtractor extractor, CosmeticManager cosmetics,
                                     int x, int width, int topY, int bottomY, int mouseX, int mouseY) {
        int cardMouseX = (pendingPurchaseItem != null || showStoreModal) ? -1000 : mouseX;
        int cardMouseY = (pendingPurchaseItem != null || showStoreModal) ? -1000 : mouseY;

        // 1. Star Coins Wallet & Daily Reward Strip
        drawWalletBar(extractor, cosmetics, x, width, topY, cardMouseX, cardMouseY);

        // 2. Filter Row: [All] [Owned (N)] [Shop] + Right-side Trail Mode / Unequip button
        int filterY = topY + WALLET_BAR_HEIGHT + 4;
        int filterH = FILTER_ROW_HEIGHT;
        int ownedCount = CosmeticEconomyManager.getInstance()
                .getOwnedCountForType(CosmeticManager.getActiveAccountKey(), activeType, cosmetics);
        int totalCatCount = cosmetics.getPresetsByType(activeType).size();
        int shopCount = Math.max(0, totalCatCount - ownedCount);

        int fx = x;
        for (ShopFilter f : ShopFilter.values()) {
            String fText = switch (f) {
                case ALL -> "All (" + totalCatCount + ")";
                case OWNED -> "Owned (" + ownedCount + ")";
                case SHOP -> "Shop (" + shopCount + ")";
            };
            int fw = this.font.width(fText) + 10;
            boolean sel = (f == shopFilter);
            boolean hov = isHovered(cardMouseX, cardMouseY, fx, filterY, fw, filterH);
            int fBg = sel ? menuAccentAlpha(0x38) : (hov ? menuSurfaceHover() : menuSurface());
            int fBorder = sel ? menuAccent() : (hov ? menuAccentAlpha(0x80) : menuBorder());
            GuiRenderUtils.fillRoundedRect(extractor, fx, filterY, fw, filterH, 3, fBg);
            GuiRenderUtils.drawRoundedOutline(extractor, fx, filterY, fw, filterH, 3, fBorder);
            GuiRenderUtils.drawCenteredText(extractor, this.font, fText, fx + fw / 2, filterY + 5, sel ? 0xFFFFFFFF : 0xFF94A3B8);
            fx += fw + 4;
        }

        if (activeType == CosmeticType.AURA) {
            boolean hasEquippedAura = cosmetics.getEquippedAura() != null;
            int unequipW = hasEquippedAura ? 58 : 0;
            int modeW = 92;
            int modeX = hasEquippedAura ? (x + width - modeW - unequipW - 4) : (x + width - modeW);
            String curMode = cosmetics.getAuraMode();
            boolean modeHover = isHovered(cardMouseX, cardMouseY, modeX, filterY, modeW, filterH);
            GuiRenderUtils.fillRoundedRect(extractor, modeX, filterY, modeW, filterH, 3, modeHover ? menuAccentDark() : menuAccentAlpha(0x35));
            GuiRenderUtils.drawRoundedOutline(extractor, modeX, filterY, modeW, filterH, 3, menuAccent());
            GuiRenderUtils.drawCenteredText(extractor, this.font, "⚡ " + curMode, modeX + modeW / 2, filterY + 5, 0xFFFFFFFF);
            if (hasEquippedAura) {
                int unequipX = x + width - unequipW;
                boolean unequipHover = isHovered(cardMouseX, cardMouseY, unequipX, filterY, unequipW, filterH);
                GuiRenderUtils.fillRoundedRect(extractor, unequipX, filterY, unequipW, filterH, 3, unequipHover ? 0x50EF4444 : menuSurface());
                GuiRenderUtils.drawRoundedOutline(extractor, unequipX, filterY, unequipW, filterH, 3, unequipHover ? 0xFFEF4444 : menuBorder());
                GuiRenderUtils.drawCenteredText(extractor, this.font, "✕ Off", unequipX + unequipW / 2, filterY + 5, unequipHover ? 0xFFFFFFFF : 0xFF94A3B8);
            }
        } else {
            boolean hasEquippedInCat = hasEquippedItemInType(cosmetics, activeType);
            if (hasEquippedInCat) {
                int unequipW = 64;
                int unequipH = filterH;
                int unequipX = x + width - unequipW;
                boolean unequipHover = isHovered(cardMouseX, cardMouseY, unequipX, filterY, unequipW, unequipH);
                GuiRenderUtils.fillRoundedRect(extractor, unequipX, filterY, unequipW, unequipH, 3, unequipHover ? 0x50EF4444 : menuSurface());
                GuiRenderUtils.drawRoundedOutline(extractor, unequipX, filterY, unequipW, unequipH, 3, unequipHover ? 0xFFEF4444 : menuBorder());
                GuiRenderUtils.drawCenteredText(extractor, this.font, "✕ Unequip", unequipX + unequipW / 2, filterY + 5, unequipHover ? 0xFFFFFFFF : 0xFF94A3B8);
            }
        }

        List<CosmeticItem> items = getFilteredItems(cosmetics);
        int listTop = topY + LIBRARY_HEADER_HEIGHT;
        int listH = bottomY - listTop;
        int cardW = width - 12; // Leaves room for scrollbar with zero overlap

        int totalContentH = items.size() * (CARD_HEIGHT + CARD_GAP);
        double maxScroll = Math.max(0, totalContentH - listH);
        targetScroll = Math.clamp(targetScroll, 0.0, maxScroll);
        scroll += (targetScroll - scroll) * 0.35;
        if (Math.abs(targetScroll - scroll) < 0.1) scroll = targetScroll;

        extractor.enableScissor(x - 2, listTop, x + cardW + 2, bottomY);

        int renderY = listTop - (int) Math.round(scroll);
        for (CosmeticItem item : items) {
            if (renderY + CARD_HEIGHT >= listTop && renderY <= bottomY) {
                drawCosmeticCard(extractor, cosmetics, item, x, renderY, cardW, cardMouseX, cardMouseY);
            }
            renderY += CARD_HEIGHT + CARD_GAP;
        }

        if (items.isEmpty()) {
            String emptyMsg = shopFilter == ShopFilter.OWNED
                    ? "No owned items in this category yet"
                    : (shopFilter == ShopFilter.SHOP ? "You own everything here!" : "No cosmetics found");
            GuiRenderUtils.drawCenteredText(extractor, this.font, emptyMsg, x + cardW / 2, listTop + listH / 2 - 5, 0xFF64748B);
        }

        extractor.disableScissor();

        // Scrollbar positioned in the gutter with clear separation from the cards
        if (maxScroll > 0) {
            int sbX = x + width - 4;
            int sbW = 3;
            int sbH = Math.max(18, (int) ((double) listH / totalContentH * listH));
            int sbY = listTop + (int) ((scroll / maxScroll) * (listH - sbH));
            GuiRenderUtils.fillRoundedRect(extractor, sbX, listTop, sbW, listH, 1, 0x18FFFFFF);
            GuiRenderUtils.fillRoundedRect(extractor, sbX, sbY, sbW, sbH, 1, menuAccent());
        }
    }

    private boolean hasEquippedItemInType(CosmeticManager cosmetics, CosmeticType type) {
        return switch (type) {
            case CAPE -> cosmetics.getEquippedCape() != null;
            case WINGS -> cosmetics.getEquippedWings() != null;
            case HEADWEAR -> cosmetics.getEquippedHeadwear() != null;
            case PET -> cosmetics.getEquippedPet() != null;
            case AURA -> cosmetics.getEquippedAura() != null;
            case BADGE -> cosmetics.getEquippedBadge() != null;
            default -> false;
        };
    }

    private void drawCosmeticCard(GuiGraphicsExtractor extractor, CosmeticManager cosmetics,
                                  CosmeticItem item, int x, int y, int width, int mouseX, int mouseY) {
        boolean owned = cosmetics.isOwned(item);
        boolean equipped = isItemEquipped(cosmetics, item);
        boolean hasRank = cosmetics.hasRankRequirement(item);
        boolean previewing = previewedLockedItem != null && item.id().equals(previewedLockedItem.id());
        boolean hovered = isHovered(mouseX, mouseY, x, y, width, CARD_HEIGHT);

        CosmeticRarity rarity = item.rarity() != null ? item.rarity() : CosmeticRarity.COMMON;
        int rarityCol = rarity.getColor();

        int bg = equipped ? menuAccentAlpha(0x28)
                : (previewing ? 0x26F59E0B
                : (hovered ? menuSurfaceHover() : menuSurface()));
        int border = equipped ? menuAccent()
                : (previewing ? 0xFFF59E0B
                : (hovered ? menuAccentAlpha(0x80) : menuBorder()));
        GuiRenderUtils.fillRoundedRect(extractor, x, y, width, CARD_HEIGHT, 5, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, width, CARD_HEIGHT, 5, border);

        // Left Rarity Accent Stripe
        GuiRenderUtils.fillRoundedRect(extractor, x + 1, y + 4, 3, CARD_HEIGHT - 8, 1, rarityCol);

        // Visual Display Preview Box on Left of Card
        int previewBoxW = 34;
        int previewBoxH = 36;
        int previewBoxX = x + 7;
        int previewBoxY = y + (CARD_HEIGHT - previewBoxH) / 2;

        GuiRenderUtils.fillRoundedRect(extractor, previewBoxX, previewBoxY, previewBoxW, previewBoxH, 4, menuBgDark());
        GuiRenderUtils.drawRoundedOutline(extractor, previewBoxX, previewBoxY, previewBoxW, previewBoxH, 4,
                equipped ? menuAccent() : (previewing ? 0xFFF59E0B : ((rarityCol & 0x00FFFFFF) | 0x66000000)));

        // Render Miniature Preview by type
        if (item.type() == CosmeticType.CAPE) {
            Identifier capeTex = PresetCosmetics.getOrRegisterCape(item.id());
            int capeW = 18;
            int capeH = 28;
            int capeX = previewBoxX + (previewBoxW - capeW) / 2;
            int capeY = previewBoxY + (previewBoxH - capeH) / 2;
            extractor.blit(capeTex, capeX, capeY, capeX + capeW, capeY + capeH,
                    1.0f / 64.0f, 11.0f / 64.0f, 1.0f / 32.0f, 17.0f / 32.0f);
        } else if (item.type() == CosmeticType.WINGS) {
            Identifier wingTex = PresetCosmetics.getOrRegisterWing(item.id());
            int wHalf = 13;
            int wH = 24;
            int midX = previewBoxX + previewBoxW / 2;
            int topW = previewBoxY + (previewBoxH - wH) / 2;
            extractor.blit(wingTex, midX - wHalf, topW, midX, topW + wH, 0.0f, 0.85f, 0.0f, 0.85f);
            extractor.blit(wingTex, midX, topW, midX + wHalf, topW + wH, 0.85f, 0.0f, 0.0f, 0.85f);
        } else if (item.type() == CosmeticType.HEADWEAR) {
            Identifier headTex = PresetCosmetics.getOrRegisterHeadwear(item.id());
            int hwSize = 22;
            int hwX = previewBoxX + (previewBoxW - hwSize) / 2;
            int hwY = previewBoxY + (previewBoxH - hwSize) / 2;
            extractor.blit(headTex, hwX, hwY, hwX + hwSize, hwY + hwSize, 0.0f, 1.0f, 0.0f, 1.0f);
        } else if (item.type() == CosmeticType.PET) {
            Identifier petTex = PresetCosmetics.getOrRegisterPet(item.id());
            int petSize = 24;
            int px = previewBoxX + (previewBoxW - petSize) / 2;
            int py = previewBoxY + (previewBoxH - petSize) / 2;
            extractor.blit(petTex, px, py, px + petSize, py + petSize, 0.0f, 1.0f, 0.0f, 1.0f);
        } else if (item.type() == CosmeticType.AURA) {
            Identifier auraTex = PresetCosmetics.getOrRegisterAura(item.id());
            int aSize = 24;
            int aX = previewBoxX + (previewBoxW - aSize) / 2;
            int aY = previewBoxY + (previewBoxH - aSize) / 2;
            extractor.blit(auraTex, aX, aY, aX + aSize, aY + aSize, 0.0f, 1.0f, 0.0f, 1.0f);
        } else if (item.type() == CosmeticType.BADGE) {
            int bSize = 22;
            drawBadgeThumbnail(extractor, item.id(),
                    previewBoxX + (previewBoxW - bSize) / 2,
                    previewBoxY + (previewBoxH - bSize) / 2, bSize);
        }

        // Right Action Button geometry
        int btnW = 70;
        int btnH = 22;
        int btnX = x + width - btnW - 6;
        int btnY = y + (CARD_HEIGHT - btnH) / 2;

        // Title + Rarity / Animated Pill
        int textX = previewBoxX + previewBoxW + 8;
        int titleY = y + 7;
        int availTitleW = Math.max(40, btnX - textX - 6);

        String tagText = item.isAnimated() ? "ANIM" : rarity.getLabel();
        int tagW = this.font.width(tagText) + 8;
        int maxNameW = Math.max(36, availTitleW - tagW - 6);
        String displayName = GuiRenderUtils.truncate(this.font, item.displayName(), maxNameW);
        int titleColor = equipped ? menuAccent() : (previewing ? 0xFFFDE68A : (owned ? 0xFFF8FAFC : 0xFFE2E8F0));
        extractor.text(this.font, displayName, textX, titleY, titleColor);

        int tagX = textX + this.font.width(displayName) + 5;
        if (tagX + tagW <= btnX - 4) {
            int tagColor = item.isAnimated() ? 0xFFA855F7 : rarityCol;
            int tagBg = (tagColor & 0x00FFFFFF) | 0x28000000;
            GuiRenderUtils.fillRoundedRect(extractor, tagX, titleY - 1, tagW, 10, 2, tagBg);
            GuiRenderUtils.drawRoundedOutline(extractor, tagX, titleY - 1, tagW, 10, 2, (tagColor & 0x00FFFFFF) | 0x99000000);
            GuiRenderUtils.drawCenteredText(extractor, this.font, tagText, tagX + tagW / 2, titleY, tagColor);
        }

        // Description / Preview hint
        String desc;
        int descColor;
        if (previewing) {
            desc = "👁 Previewing on 3D model • Click price to unlock";
            descColor = 0xFFFBBF24;
        } else {
            desc = item.description() != null ? item.description() : "Cosmetic";
            descColor = 0xFF94A3B8;
        }
        String truncDesc = GuiRenderUtils.truncate(this.font, desc, availTitleW);
        extractor.text(this.font, truncDesc, textX, y + 23, descColor);

        // Status / Action Button on Right
        boolean btnHover = isHovered(mouseX, mouseY, btnX, btnY, btnW, btnH);
        if (!hasRank) {
            int lockBg = btnHover ? 0x55F59E0B : 0x25F59E0B;
            GuiRenderUtils.fillRoundedRect(extractor, btnX, btnY, btnW, btnH, 4, lockBg);
            GuiRenderUtils.drawRoundedOutline(extractor, btnX, btnY, btnW, btnH, 4, 0xFFF59E0B);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "★ PREMIUM", btnX + btnW / 2, btnY + 6, 0xFFFCD34D);
        } else if (owned) {
            if (equipped) {
                int eqBg = btnHover ? 0x50EF4444 : menuAccentDark();
                int eqBorder = btnHover ? 0xFFEF4444 : menuAccent();
                String eqText = btnHover ? "UNEQUIP" : "EQUIPPED";
                GuiRenderUtils.fillRoundedRect(extractor, btnX, btnY, btnW, btnH, 4, eqBg);
                GuiRenderUtils.drawRoundedOutline(extractor, btnX, btnY, btnW, btnH, 4, eqBorder);
                GuiRenderUtils.drawCenteredText(extractor, this.font, eqText, btnX + btnW / 2, btnY + 6, 0xFFFFFFFF);
            } else {
                int eqBg = btnHover ? menuAccentAlpha(0x40) : menuBgDark();
                GuiRenderUtils.fillRoundedRect(extractor, btnX, btnY, btnW, btnH, 4, eqBg);
                GuiRenderUtils.drawRoundedOutline(extractor, btnX, btnY, btnW, btnH, 4, btnHover ? menuAccent() : menuBorder());
                GuiRenderUtils.drawCenteredText(extractor, this.font, "EQUIP", btnX + btnW / 2, btnY + 6, btnHover ? 0xFFFFFFFF : 0xFFCBD5E1);
            }
        } else {
            int price = cosmetics.getEffectivePrice(item);
            long balance = CosmeticEconomyManager.getInstance().getActiveBalance();
            boolean canAfford = balance >= price;
            String priceText = String.format(Locale.ROOT, "🪙 %,d", price);
            int pBg = canAfford
                    ? (btnHover ? 0x60F59E0B : 0x2BFBBF24)
                    : (btnHover ? 0x35EF4444 : menuBgDark());
            int pBorder = canAfford
                    ? 0xFFFBBF24
                    : (btnHover ? 0xFFEF4444 : 0x5564748B);
            int pTextCol = canAfford ? 0xFFFDE68A : (btnHover ? 0xFFFCA5A5 : 0xFF94A3B8);
            GuiRenderUtils.fillRoundedRect(extractor, btnX, btnY, btnW, btnH, 4, pBg);
            GuiRenderUtils.drawRoundedOutline(extractor, btnX, btnY, btnW, btnH, 4, pBorder);
            GuiRenderUtils.drawCenteredText(extractor, this.font, priceText, btnX + btnW / 2, btnY + 6, pTextCol);
        }
    }

    // --- PHYSICS SETTINGS PANEL ---

    private int autoHideSectionY(int contentTopY, boolean hasWavePermission) {
        return hasWavePermission ? (contentTopY + 206) : (contentTopY + 150);
    }

    private int auraControlsSectionY(int contentTopY, boolean hasWavePermission) {
        return autoHideSectionY(contentTopY, hasWavePermission) + 86;
    }

    private void drawPhysicsPanel(GuiGraphicsExtractor extractor, CosmeticManager cosmetics,
                                  int x, int width, int topY, int bottomY, int mouseX, int mouseY) {
        boolean hasPermission = cosmetics.hasWavePhysicsPermission();
        Rank selfRank = StarClient.getInstance().getRankManager().getSelfRank();

        int viewH = Math.max(60, bottomY - topY);
        int totalContentH = auraControlsSectionY(0, hasPermission) + 124;
        double maxScroll = Math.max(0, totalContentH - viewH);
        targetScroll = Math.clamp(targetScroll, 0.0, maxScroll);
        scroll += (targetScroll - scroll) * 0.35;
        if (Math.abs(targetScroll - scroll) < 0.1) scroll = targetScroll;

        int scrollOff = (int) Math.round(scroll);
        int cardW = maxScroll > 0 ? (width - 10) : width;
        int effTopY = topY - scrollOff;
        boolean insidePanel = mouseX >= x && mouseX <= x + cardW && mouseY >= topY && mouseY <= bottomY;
        int effMouseX = insidePanel ? mouseX : -1000;
        int effMouseY = insidePanel ? mouseY : -1000;

        extractor.enableScissor(x - 2, topY, x + cardW + 2, bottomY);

        if (!hasPermission) {
            int cardH = 136;
            GuiRenderUtils.fillRoundedRect(extractor, x, effTopY + 4, cardW, cardH, 8, menuSurface());
            GuiRenderUtils.drawRoundedOutline(extractor, x, effTopY + 4, cardW, cardH, 8, 0x60F59E0B);

            GuiRenderUtils.drawCenteredText(extractor, this.font, "★ PREMIUM SUPPORTER FEATURE", x + cardW / 2, effTopY + 14, 0xFFF59E0B);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Multi-Segment Wavey Cape Physics", x + cardW / 2, effTopY + 29, 0xFFF8FAFC);

            String d1 = "Fine-tune 16-segment aerodynamic wave speed,";
            String d2 = "running flap amplitude, and wind sway in real time.";
            String d3 = "Exclusively reserved for Star Client Premium supporters.";
            GuiRenderUtils.drawCenteredText(extractor, this.font, d1, x + cardW / 2, effTopY + 49, 0xFF94A3B8);
            GuiRenderUtils.drawCenteredText(extractor, this.font, d2, x + cardW / 2, effTopY + 61, 0xFF94A3B8);
            GuiRenderUtils.drawCenteredText(extractor, this.font, d3, x + cardW / 2, effTopY + 75, 0xFFFCD34D);

            int rankBadgeW = 120;
            int rankBadgeX = x + (cardW - rankBadgeW) / 2;
            int rankBadgeY = effTopY + 98;
            GuiRenderUtils.fillRoundedRect(extractor, rankBadgeX, rankBadgeY, rankBadgeW, 22, 4, menuBgDark());
            GuiRenderUtils.drawRoundedOutline(extractor, rankBadgeX, rankBadgeY, rankBadgeW, 22, 4, menuBorder());
            String rName = selfRank != null ? selfRank.getDisplayName() : "User";
            int rCol = selfRank != null ? (0xFF000000 | selfRank.getArgb()) : 0xFF38BDF8;
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Your Rank: " + rName, rankBadgeX + rankBadgeW / 2, rankBadgeY + 6, rCol);
        } else {
            int curY = effTopY + 4;
            extractor.text(this.font, "WAVEY CAPE PHYSICS CONTROLS", x + 4, curY, menuAccent());
            extractor.text(this.font, "Aerodynamic wave equations & atmospheric sway", x + 4, curY + 11, 0xFF94A3B8);
            curY += 28;

            // 1. Wave Speed Slider
            float speed = cosmetics.getCapeWaveSpeed();
            drawSlider(extractor, "Wave Flap Speed", String.format(Locale.ROOT, "%.1fx", speed),
                    x, curY, cardW, (speed - 0.5f) / 2.0f);
            curY += 42;

            // 2. Wave Amplitude Slider
            float amp = cosmetics.getCapeWaveAmplitude();
            drawSlider(extractor, "Wave Flap Amplitude", String.format(Locale.ROOT, "%.1fx", amp),
                    x, curY, cardW, (amp - 0.5f) / 2.0f);
            curY += 42;

            // 3. Wind Flutter Toggle Switch
            boolean wind = cosmetics.isCapeWindSway();
            drawToggleRow(extractor, "Atmospheric Wind Sway", "Natural subtle air turbulence",
                    wind, x, curY, cardW, effMouseX, effMouseY);
            curY += 36;

            // Reset to Defaults Button
            int rstW = 120;
            int rstH = 20;
            int rstX = x + 4;
            boolean rstHover = isHovered(effMouseX, effMouseY, rstX, curY, rstW, rstH);
            GuiRenderUtils.fillRoundedRect(extractor, rstX, curY, rstW, rstH, 4, rstHover ? menuSurfaceHover() : menuSurface());
            GuiRenderUtils.drawRoundedOutline(extractor, rstX, curY, rstW, rstH, 4, rstHover ? menuAccent() : menuBorder());
            GuiRenderUtils.drawCenteredText(extractor, this.font, "↺ Reset Defaults", rstX + rstW / 2, curY + 5, rstHover ? 0xFFFFFFFF : 0xFF94A3B8);
        }

        // Smart Anti-Clip Auto-Hide section (available for ALL ranks)
        int ahY = autoHideSectionY(effTopY, hasPermission);
        extractor.text(this.font, "SMART ARMOR & ELYTRA AUTO-HIDE", x + 4, ahY, menuAccent());
        drawToggleRow(extractor, "Auto-Hide Headwear with Helmet", "Prevents clipping while wearing a helmet",
                cosmetics.isAutoHideHelmetHeadwear(), x, ahY + 14, cardW, effMouseX, effMouseY);
        drawToggleRow(extractor, "Auto-Hide Wings with Elytra", "Automatically hides 3D wings while wearing Elytra",
                cosmetics.isAutoHideElytraWings(), x, ahY + 48, cardW, effMouseX, effMouseY);

        // Aura Controls section (available for ALL ranks)
        int auraY = auraControlsSectionY(effTopY, hasPermission);
        extractor.text(this.font, "CUSTOM AURA CONTROLS", x + 4, auraY, menuAccent());
        drawCycleRow(extractor, "Aura Trigger Mode", "When world & 3D aura particles emit",
                cosmetics.getAuraMode(), x, auraY + 14, cardW, effMouseX, effMouseY);
        drawCycleRow(extractor, "Aura Particle Density", "Particle count & orbit burst strength",
                cosmetics.getAuraIntensity(), x, auraY + 48, cardW, effMouseX, effMouseY);
        drawToggleRow(extractor, "Hide Aura in 1st-Person", "OFF shows peripheral ground-ring sparks at feet",
                cosmetics.isHideAuraInFirstPerson(), x, auraY + 82, cardW, effMouseX, effMouseY);

        extractor.disableScissor();

        if (maxScroll > 0) {
            int sbX = x + width - 4;
            int sbW = 3;
            int sbH = Math.max(18, (int) ((double) viewH / totalContentH * viewH));
            int sbY = topY + (int) ((scroll / maxScroll) * (viewH - sbH));
            GuiRenderUtils.fillRoundedRect(extractor, sbX, topY, sbW, viewH, 1, 0x18FFFFFF);
            GuiRenderUtils.fillRoundedRect(extractor, sbX, sbY, sbW, sbH, 1, menuAccent());
        }
    }

    private void drawCycleRow(GuiGraphicsExtractor extractor, String title, String subtitle, String value,
                              int x, int y, int width, int mouseX, int mouseY) {
        int rowH = 29;
        boolean hover = isHovered(mouseX, mouseY, x, y, width, rowH);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, width, rowH, 4, hover ? menuSurfaceHover() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, width, rowH, 4, hover ? menuAccent() : menuBorder());
        extractor.text(this.font, title, x + 8, y + 4, 0xFFF8FAFC);
        extractor.text(this.font, GuiRenderUtils.truncate(this.font, subtitle, width - 92), x + 8, y + 15, 0xFF64748B);

        int pillW = Math.max(58, this.font.width(value) + 14);
        int pillH = 16;
        int pillX = x + width - pillW - 8;
        int pillY = y + (rowH - pillH) / 2;
        GuiRenderUtils.fillRoundedRect(extractor, pillX, pillY, pillW, pillH, 4, menuAccentAlpha(0x38));
        GuiRenderUtils.drawRoundedOutline(extractor, pillX, pillY, pillW, pillH, 4, menuAccent());
        GuiRenderUtils.drawCenteredText(extractor, this.font, value, pillX + pillW / 2, pillY + 4, 0xFFFFFFFF);
    }

    private void drawToggleRow(GuiGraphicsExtractor extractor, String title, String subtitle, boolean enabled,
                               int x, int y, int width, int mouseX, int mouseY) {
        int toggleH = 29;
        boolean toggleHover = isHovered(mouseX, mouseY, x, y, width, toggleH);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, width, toggleH, 4, toggleHover ? menuSurfaceHover() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, width, toggleH, 4, enabled ? menuAccent() : menuBorder());
        extractor.text(this.font, title, x + 8, y + 4, 0xFFF8FAFC);
        extractor.text(this.font, GuiRenderUtils.truncate(this.font, subtitle, width - 58), x + 8, y + 15, 0xFF64748B);

        int pillW = 36;
        int pillH = 16;
        int pillX = x + width - pillW - 8;
        int pillY = y + (toggleH - pillH) / 2;
        int pillBg = enabled ? menuAccent() : 0xFF334155;
        GuiRenderUtils.fillRoundedRect(extractor, pillX, pillY, pillW, pillH, 8, pillBg);
        int thumbX = enabled ? pillX + pillW - 14 : pillX + 2;
        GuiRenderUtils.fillRoundedRect(extractor, thumbX, pillY + 2, 12, 12, 6, 0xFFFFFFFF);
    }

    private void drawSlider(GuiGraphicsExtractor extractor, String label, String valueStr,
                            int x, int y, int width, float progress) {
        extractor.text(this.font, label, x + 4, y, 0xFFF8FAFC);
        int valW = this.font.width(valueStr);
        extractor.text(this.font, valueStr, x + width - valW - 4, y, menuAccent());

        int trackY = y + 14;
        int trackH = 7;
        GuiRenderUtils.fillRoundedRect(extractor, x + 4, trackY, width - 8, trackH, 3, menuBgDark());

        int fillW = (int) ((width - 8) * Math.clamp(progress, 0.0f, 1.0f));
        if (fillW > 0) {
            GuiRenderUtils.fillRoundedRect(extractor, x + 4, trackY, fillW, trackH, 3, menuAccent());
        }

        int thumbX = x + 4 + fillW - 4;
        GuiRenderUtils.fillRoundedRect(extractor, thumbX, trackY - 3, 8, 13, 3, 0xFFFFFFFF);
    }

    // --- 3D INTERACTIVE PREVIEW STAGE ---

    private void drawPreviewStage(GuiGraphicsExtractor extractor, CosmeticManager cosmetics,
                                  int x, int y, int width, int height, int mouseX, int mouseY) {
        // Stage Glassmorphic Container
        GuiRenderUtils.fillRoundedRect(extractor, x, y, width, height, 7, menuBgDark());
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, width, height, 7, menuBorder());

        // Header Title in Client Accent
        extractor.text(this.font, "✦ 3D PREVIEW", x + 8, y + 8, menuAccent());

        // Controls on Top Right: Reset Angle (↺) and Auto-Spin (▶ / ⏸)
        int btnSize = 16;
        int resetX = x + width - btnSize - 6;
        int resetY = y + 6;
        boolean resetHover = isHovered(mouseX, mouseY, resetX, resetY, btnSize, btnSize);
        GuiRenderUtils.fillRoundedRect(extractor, resetX, resetY, btnSize, btnSize, 3, resetHover ? menuSurfaceHover() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, resetX, resetY, btnSize, btnSize, 3, resetHover ? menuAccent() : menuBorder());
        GuiRenderUtils.drawCenteredText(extractor, this.font, "↺", resetX + btnSize / 2, resetY + 3, resetHover ? 0xFFFFFFFF : 0xFF94A3B8);

        int spinX = resetX - btnSize - 3;
        boolean spinHover = isHovered(mouseX, mouseY, spinX, resetY, btnSize, btnSize);
        GuiRenderUtils.fillRoundedRect(extractor, spinX, resetY, btnSize, btnSize, 3, spinHover ? menuSurfaceHover() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, spinX, resetY, btnSize, btnSize, 3, spinHover ? menuAccent() : menuBorder());
        GuiRenderUtils.drawCenteredText(extractor, this.font, autoRotate ? "⏸" : "▶", spinX + btnSize / 2, resetY + 3, spinHover ? 0xFFFFFFFF : 0xFF94A3B8);

        // Glowing Pedestal at player's feet
        int pedCenterX = x + width / 2;
        int pedY = y + height - 50;
        GuiRenderUtils.fillRoundedRect(extractor, pedCenterX - 42, pedY, 84, 8, 4, menuAccentAlpha(0x35));
        GuiRenderUtils.fillRoundedRect(extractor, pedCenterX - 30, pedY + 2, 60, 4, 2, menuAccentAlpha(0x65));

        Minecraft client = Minecraft.getInstance();
        int playerViewportY = y + 22;
        int playerViewportH = height - 76;

        // Render fresh 3D player with in-game vanilla nametag (works in-game and in main menu)
        render3DPlayer(extractor, x + 4, playerViewportY, width - 8, playerViewportH,
                previewScale, previewYaw, previewPitch, client);

        // Live TAB / Nametag Badge preview pill when inspecting or wearing a Badge
        String activeBadgeId = cosmetics != null ? cosmetics.getPreviewOrEquippedBadge() : null;
        if (activeType == CosmeticType.BADGE || activeBadgeId != null) {
            Rank selfRank = (StarClient.getInstance() != null && StarClient.getInstance().getRankManager() != null)
                    ? StarClient.getInstance().getRankManager().getSelfRank() : Rank.USER;
            String pname = NickToolState.rewriteNames(Component.literal(client.getUser().getName())).getString();
            Component rankIcon = Component.literal("⭐").withStyle(s -> s.withColor(selfRank.getRgb()));
            net.minecraft.network.chat.MutableComponent tagLine = Component.literal("")
                    .append(rankIcon)
                    .append(Component.literal(" " + pname));
            Component badgeComp = BadgeRegistry.buildBadgeComponent(activeBadgeId);
            if (badgeComp != null) {
                tagLine.append(Component.literal(" ")).append(badgeComp);
            }
            int pillW = Math.min(width - 16, this.font.width(tagLine) + 14);
            int pillX = pedCenterX - pillW / 2;
            int pillY = y + 25;
            GuiRenderUtils.fillRoundedRect(extractor, pillX, pillY, pillW, 15, 4, 0xCC0B111E);
            GuiRenderUtils.drawRoundedOutline(extractor, pillX, pillY, pillW, 15, 4,
                    badgeComp != null ? menuAccentAlpha(0xAA) : menuBorder());
            int txtX = pedCenterX - this.font.width(tagLine) / 2;
            extractor.text(this.font, tagLine, txtX, pillY + 4, 0xFFF8FAFC);
        }

        // Subtitle hint / Active Locked Preview CTA at bottom of 3D Stage
        if (previewedLockedItem != null && cosmetics != null) {
            String prevName = GuiRenderUtils.truncate(this.font, "👁 " + previewedLockedItem.displayName(), width - 16);
            GuiRenderUtils.drawCenteredText(extractor, this.font, prevName, pedCenterX, y + height - 39, 0xFFFBBF24);

            int actY = y + height - 24;
            int actH = 18;
            int clearW = 46;
            int buyW = width - clearW - 18;
            int buyX = x + 6;
            int clearX = buyX + buyW + 6;

            boolean buyHover = isHovered(mouseX, mouseY, buyX, actY, buyW, actH);
            boolean clearHover = isHovered(mouseX, mouseY, clearX, actY, clearW, actH);

            if (!cosmetics.hasRankRequirement(previewedLockedItem)) {
                GuiRenderUtils.fillRoundedRect(extractor, buyX, actY, buyW, actH, 4, buyHover ? 0x55F59E0B : 0x28F59E0B);
                GuiRenderUtils.drawRoundedOutline(extractor, buyX, actY, buyW, actH, 4, 0xFFF59E0B);
                GuiRenderUtils.drawCenteredText(extractor, this.font, "★ Premium Only", buyX + buyW / 2, actY + 5, 0xFFFCD34D);
            } else {
                int price = cosmetics.getEffectivePrice(previewedLockedItem);
                boolean canAfford = CosmeticEconomyManager.getInstance().getActiveBalance() >= price;
                String buyLabel = String.format(Locale.ROOT, "Buy 🪙 %,d", price);
                GuiRenderUtils.fillRoundedRect(extractor, buyX, actY, buyW, actH, 4,
                        canAfford ? (buyHover ? 0x70F59E0B : 0x38FBBF24) : (buyHover ? 0x40EF4444 : menuSurface()));
                GuiRenderUtils.drawRoundedOutline(extractor, buyX, actY, buyW, actH, 4,
                        canAfford ? 0xFFFBBF24 : 0xFF64748B);
                GuiRenderUtils.drawCenteredText(extractor, this.font, buyLabel, buyX + buyW / 2, actY + 5,
                        canAfford ? 0xFFFFFFFF : 0xFFCBD5E1);
            }

            GuiRenderUtils.fillRoundedRect(extractor, clearX, actY, clearW, actH, 4, clearHover ? 0x45EF4444 : menuSurface());
            GuiRenderUtils.drawRoundedOutline(extractor, clearX, actY, clearW, actH, 4, clearHover ? 0xFFEF4444 : menuBorder());
            GuiRenderUtils.drawCenteredText(extractor, this.font, "✕ Exit", clearX + clearW / 2, actY + 5, clearHover ? 0xFFFFFFFF : 0xFF94A3B8);
        } else {
            String hint = "Drag • Scroll to zoom";
            GuiRenderUtils.drawCenteredText(extractor, this.font, hint, pedCenterX, y + height - 36, 0xFF64748B);

            int barY = y + height - 20;
            String equippedSummary = buildEquippedSummary(cosmetics);
            GuiRenderUtils.drawCenteredText(extractor, this.font, equippedSummary, pedCenterX, barY, menuAccent());
        }
    }

    private PlayerSkin resolvePlayerSkin(Minecraft client) {
        if (client.player != null) {
            try {
                return client.player.getSkin();
            } catch (Exception ignored) {}
        }
        if (this.skinLookup == null) {
            client.getGameProfile();
            try {
                this.skinLookup = client.getSkinManager().createLookup(client.getGameProfile(), true);
            } catch (Exception ignored) {
            }
        }
        if (this.skinLookup != null) {
            try {
                PlayerSkin s = this.skinLookup.get();
                if (s != null) return s;
            } catch (Exception ignored) {}
        }
        client.getGameProfile();
        try {
            return DefaultPlayerSkin.get(client.getGameProfile());
        } catch (Exception ignored) {
        }
        return DefaultPlayerSkin.getDefaultSkin();
    }

    private AvatarRenderState buildAvatarRenderState(Minecraft client, float yaw) {
        AvatarRenderState state;
        if (client.player != null) {
            try {
                EntityRenderDispatcher dispatcher = client.getEntityRenderDispatcher();
                EntityRenderer<? super LivingEntity, ?> renderer = dispatcher.getRenderer(client.player);
                EntityRenderState raw = renderer.createRenderState(client.player, 1.0f);
                if (raw instanceof AvatarRenderState as) {
                    state = as;
                } else {
                    state = new AvatarRenderState();
                }
            } catch (Exception ignored) {
                state = new AvatarRenderState();
            }
        } else {
            state = new AvatarRenderState();
        }

        PlayerSkin skin = resolvePlayerSkin(client);

        // Apply previewed or equipped Cape cosmetic texture to PlayerSkin
        CosmeticManager cosmetics = CosmeticManager.getInstance();
        CapeCosmetic cape = cosmetics != null ? cosmetics.getPreviewOrEquippedCapeCosmetic() : null;
        if (cape != null && skin != null) {
            skin = new PlayerSkin(
                    skin.body(),
                    new ClientAsset.ResourceTexture(cape.assetId(), cape.textureId()),
                    skin.elytra(),
                    skin.model(),
                    skin.secure()
            );
        }
        assert skin != null;
        state.skin = skin;

        // Clean slate: strip armor, arrows, stingers, held items for a pristine wardrobe preview
        state.arrowCount = 0;
        state.stingerCount = 0;
        state.id = 0; // Local/preview marker for StarCosmeticLayer

        state.headEquipment = ItemStack.EMPTY;
        state.chestEquipment = ItemStack.EMPTY;
        state.legsEquipment = ItemStack.EMPTY;
        state.feetEquipment = ItemStack.EMPTY;

        state.rightHandItemStack = ItemStack.EMPTY;
        state.leftHandItemStack = ItemStack.EMPTY;
        state.rightHandItemState.clear();
        state.leftHandItemState.clear();
        state.headItem.clear();
        state.heldOnHead.clear();
        state.wornHeadType = null;
        state.wornHeadProfile = null;

        // Clean default standing poses
        state.rightArmPose = HumanoidModel.ArmPose.EMPTY;
        state.leftArmPose = HumanoidModel.ArmPose.EMPTY;
        state.mainArm = HumanoidArm.RIGHT;
        //? if <26.3 {
        state.attackArm = HumanoidArm.RIGHT;
        //?}
        state.isCrouching = false;
        state.isFallFlying = false;
        state.isVisuallySwimming = false;
        state.isPassenger = false;
        state.isUsingItem = false;
        state.swimAmount = 0.0f;
        state.elytraRotX = 0.0f;
        state.elytraRotY = 0.0f;
        state.elytraRotZ = 0.0f;

        // Ensure all player skin outer layers (hat, jacket, pants, sleeves) are visible
        state.showHat = true;
        state.showJacket = true;
        state.showLeftPants = true;
        state.showRightPants = true;
        state.showLeftSleeve = true;
        state.showRightSleeve = true;
        state.showCape = false; // StarCosmeticLayer renders fluid Wavey Cape

        state.capeFlap = 16.0f;
        state.capeLean = 0.0f;
        state.capeLean2 = 0.0f;

        state.bodyRot = 180.0f + yaw;
        state.yRot = 0.0f; // Head always looks straight forward relative to the model
        state.xRot = 0.0f; // Head remains level with the torso
        state.deathTime = 0.0f;
        state.walkAnimationPos = 0.0f;
        state.walkAnimationSpeed = 0.0f;
        state.hasRedOverlay = false;
        state.isFullyFrozen = false;
        state.isInWater = false;
        state.pose = Pose.STANDING;

        state.scale = 1.0f;
        state.ageScale = 1.0f;
        state.boundingBoxWidth = 0.6f;
        state.boundingBoxHeight = 1.8f;
        state.eyeHeight = 1.62f;

        state.shadowPieces.clear();
        state.outlineColor = 0;

        // Nametag: ⭐ <PlayerName> (matching in-game billboarding tag)
        RankManager rankManager = StarClient.getInstance() != null ? StarClient.getInstance().getRankManager() : null;
        Rank rank = rankManager != null ? rankManager.getSelfRank() : Rank.USER;
        String username;
        if (client.player != null) {
            username = client.player.getGameProfile().name();
        } else {
            username = client.getUser().getName();
        }

        Component nameComp = Component.literal(username);
        try {
            nameComp = NickToolState.rewriteNames(nameComp);
        } catch (Exception ignored) {}

        Component icon = Component.literal("⭐").withStyle(style -> style.withColor(rank != null ? rank.getRgb() : 0xFF38BDF8));
        state.nameTag = Component.literal("").append(icon).append(Component.literal(" ")).append(nameComp);
        state.nameTagAttachment = new Vec3(0.0, 1.8 + 0.5, 0.0);

        return state;
    }

    private void render3DPlayer(GuiGraphicsExtractor extractor, int x, int y, int width, int height,
                                float scale, float yaw, float pitch, Minecraft client) {
        if (client == null) return;
        AvatarRenderState state = buildAvatarRenderState(client, yaw);

        // Flip upside down for GUI, and set camera angle for billboard nametag
        Quaternionf rotation = new Quaternionf().rotateZ((float) Math.PI);
        Quaternionf overrideCameraAngle = new Quaternionf().rotateX((float) Math.toRadians(pitch));
        rotation.mul(overrideCameraAngle);

        Vector3f translation = new Vector3f(0.0f, state.boundingBoxHeight / 2.0f, 0.0f);
        extractor.entity(state, scale, translation, rotation, overrideCameraAngle, x, y, x + width, y + height);
    }

    private String buildEquippedSummary(CosmeticManager cosmetics) {
        if (cosmetics == null) return "No cosmetics";
        StringBuilder sb = new StringBuilder();
        if (cosmetics.getEquippedCape() != null) sb.append("✦ Cape ");
        if (cosmetics.getEquippedWings() != null) sb.append("★ Wings ");
        if (cosmetics.getEquippedHeadwear() != null) sb.append("👑 Head ");
        if (cosmetics.getEquippedPet() != null) sb.append("🐾 Pet ");
        if (cosmetics.getEquippedAura() != null) sb.append("✨ Aura ");
        if (cosmetics.getEquippedBadge() != null) sb.append("🏅 Badge ");
        return !sb.isEmpty() ? sb.toString().trim() : "None equipped";
    }

    // --- PURCHASE & STORE MODALS ---

    private void drawPurchaseModal(GuiGraphicsExtractor extractor, CosmeticManager cosmetics, CosmeticItem item,
                                   int pX, int pY, int pW, int pH, int mouseX, int mouseY) {
        // Dimmed backdrop over studio
        GuiRenderUtils.fillRoundedRect(extractor, pX, pY, pW, pH, 8, 0xCC060A12);

        int mW = 290;
        int mH = 192;
        int mX = pX + (pW - mW) / 2;
        int mY = pY + (pH - mH) / 2;

        CosmeticRarity rarity = item.rarity() != null ? item.rarity() : CosmeticRarity.COMMON;
        int rarityCol = rarity.getColor();
        int price = cosmetics.getEffectivePrice(item);
        int basePrice = item.basePrice();
        boolean discounted = cosmetics.hasPremiumDiscount() && price < basePrice;
        CosmeticEconomyManager economy = CosmeticEconomyManager.getInstance();
        long balance = economy.getActiveBalance();
        boolean canAfford = balance >= price;
        boolean canClaimDaily = economy.canClaimDailyActive();

        GuiRenderUtils.drawDropShadow(extractor, mX, mY, mW, mH, 8, 4, 120);
        GuiRenderUtils.fillRoundedRect(extractor, mX, mY, mW, mH, 8, menuBg());
        GuiRenderUtils.drawRoundedOutline(extractor, mX, mY, mW, mH, 8, rarityCol);

        // Header strip
        GuiRenderUtils.fillRoundedRect(extractor, mX + 1, mY + 1, mW - 2, 28, 7, menuSurface());
        extractor.fill(mX, mY + 28, mX + mW, mY + 29, menuBorder());
        GuiRenderUtils.drawText(extractor, this.font, "🪙 UNLOCK COSMETIC", mX + 12, mY + 10, 0xFFFDE68A, true);

        // Modal close '✕'
        int closeX = mX + mW - 22;
        int closeY = mY + 6;
        boolean closeHover = isHovered(mouseX, mouseY, closeX, closeY, 16, 16);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "✕", closeX + 8, closeY + 4, closeHover ? 0xFFEF4444 : 0xFF94A3B8);

        // Item summary card inside modal
        int boxX = mX + 14;
        int boxY = mY + 38;
        int boxW = mW - 28;
        int boxH = 50;
        GuiRenderUtils.fillRoundedRect(extractor, boxX, boxY, boxW, boxH, 5, menuBgDark());
        GuiRenderUtils.drawRoundedOutline(extractor, boxX, boxY, boxW, boxH, 5, (rarityCol & 0x00FFFFFF) | 0x88000000);

        // Miniature preview
        int thumbX = boxX + 8;
        int thumbY = boxY + 7;
        GuiRenderUtils.fillRoundedRect(extractor, thumbX, thumbY, 34, 36, 4, menuSurface());
        if (item.type() == CosmeticType.CAPE) {
            Identifier tex = PresetCosmetics.getOrRegisterCape(item.id());
            extractor.blit(tex, thumbX + 8, thumbY + 4, thumbX + 26, thumbY + 32,
                    1.0f / 64.0f, 11.0f / 64.0f, 1.0f / 32.0f, 17.0f / 32.0f);
        } else if (item.type() == CosmeticType.WINGS) {
            Identifier tex = PresetCosmetics.getOrRegisterWing(item.id());
            extractor.blit(tex, thumbX + 4, thumbY + 6, thumbX + 17, thumbY + 30, 0.0f, 0.85f, 0.0f, 0.85f);
            extractor.blit(tex, thumbX + 17, thumbY + 6, thumbX + 30, thumbY + 30, 0.85f, 0.0f, 0.0f, 0.85f);
        } else if (item.type() == CosmeticType.HEADWEAR) {
            Identifier tex = PresetCosmetics.getOrRegisterHeadwear(item.id());
            extractor.blit(tex, thumbX + 6, thumbY + 7, thumbX + 28, thumbY + 29, 0.0f, 1.0f, 0.0f, 1.0f);
        } else if (item.type() == CosmeticType.PET) {
            Identifier tex = PresetCosmetics.getOrRegisterPet(item.id());
            extractor.blit(tex, thumbX + 5, thumbY + 6, thumbX + 29, thumbY + 30, 0.0f, 1.0f, 0.0f, 1.0f);
        } else if (item.type() == CosmeticType.AURA) {
            Identifier tex = PresetCosmetics.getOrRegisterAura(item.id());
            extractor.blit(tex, thumbX + 5, thumbY + 6, thumbX + 29, thumbY + 30, 0.0f, 1.0f, 0.0f, 1.0f);
        } else if (item.type() == CosmeticType.BADGE) {
            drawBadgeThumbnail(extractor, item.id(), thumbX + 7, thumbY + 8, 20);
        }

        int infoX = thumbX + 42;
        GuiRenderUtils.drawText(extractor, this.font, GuiRenderUtils.truncate(this.font, item.displayName(), boxW - 56),
                infoX, boxY + 9, 0xFFF8FAFC, true);
        String meta = rarity.getLabel() + " • " + item.type().getDisplayName();
        GuiRenderUtils.drawText(extractor, this.font, meta, infoX, boxY + 22, rarityCol, false);
        String accountName = Minecraft.getInstance().getUser().getName();
        GuiRenderUtils.drawText(extractor, this.font, "Account: " + accountName, infoX, boxY + 34, 0xFF94A3B8, false);

        // Balance & Price Breakdown
        int statY = boxY + boxH + 10;
        String priceLabel = discounted
                ? String.format(Locale.ROOT, "🪙 %,d  (Premium -25%% from %,d)", price, basePrice)
                : String.format(Locale.ROOT, "🪙 %,d Star Coins", price);
        GuiRenderUtils.drawText(extractor, this.font, "Price:", mX + 16, statY, 0xFF94A3B8, false);
        GuiRenderUtils.drawText(extractor, this.font, priceLabel, mX + mW - 16 - this.font.width(priceLabel), statY, 0xFFFDE68A, true);

        statY += 14;
        String balLabel = String.format(Locale.ROOT, "🪙 %,d", balance);
        GuiRenderUtils.drawText(extractor, this.font, "Your Balance:", mX + 16, statY, 0xFF94A3B8, false);
        GuiRenderUtils.drawText(extractor, this.font, balLabel, mX + mW - 16 - this.font.width(balLabel), statY, 0xFFF8FAFC, true);

        statY += 14;
        if (canAfford) {
            String afterLabel = String.format(Locale.ROOT, "🪙 %,d", balance - price);
            GuiRenderUtils.drawText(extractor, this.font, "After Purchase:", mX + 16, statY, 0xFF94A3B8, false);
            GuiRenderUtils.drawText(extractor, this.font, afterLabel, mX + mW - 16 - this.font.width(afterLabel), statY, 0xFF34D399, true);
        } else {
            String needLabel = String.format(Locale.ROOT, "Need %,d more 🪙", price - balance);
            GuiRenderUtils.drawText(extractor, this.font, "Status:", mX + 16, statY, 0xFF94A3B8, false);
            GuiRenderUtils.drawText(extractor, this.font, needLabel, mX + mW - 16 - this.font.width(needLabel), statY, 0xFFF87171, true);
        }

        // Bottom Buttons
        int btnY = mY + mH - 32;
        int btnH = 22;
        int cancelW = 86;
        int primaryW = mW - cancelW - 36;
        int primaryX = mX + 14;
        int cancelX = primaryX + primaryW + 8;

        boolean primaryHover = isHovered(mouseX, mouseY, primaryX, btnY, primaryW, btnH);
        boolean cancelHover = isHovered(mouseX, mouseY, cancelX, btnY, cancelW, btnH);

        if (canAfford) {
            GuiRenderUtils.fillRoundedRect(extractor, primaryX, btnY, primaryW, btnH, 5, primaryHover ? 0xFF10B981 : 0xCC059669);
            GuiRenderUtils.drawRoundedOutline(extractor, primaryX, btnY, primaryW, btnH, 5, 0xFF34D399);
            GuiRenderUtils.drawCenteredText(extractor, this.font, String.format(Locale.ROOT, "✓ Unlock (🪙 %,d)", price),
                    primaryX + primaryW / 2, btnY + 6, 0xFFFFFFFF);
        } else if (canClaimDaily) {
            long dailyAmt = economy.getNextDailyRewardAmount(CosmeticManager.getActiveAccountKey());
            GuiRenderUtils.fillRoundedRect(extractor, primaryX, btnY, primaryW, btnH, 5, primaryHover ? 0x70F59E0B : 0x38F59E0B);
            GuiRenderUtils.drawRoundedOutline(extractor, primaryX, btnY, primaryW, btnH, 5, 0xFFFBBF24);
            GuiRenderUtils.drawCenteredText(extractor, this.font, String.format(Locale.ROOT, "🎁 Claim Daily +%,d 🪙", dailyAmt),
                    primaryX + primaryW / 2, btnY + 6, 0xFFFDE68A);
        } else {
            GuiRenderUtils.fillRoundedRect(extractor, primaryX, btnY, primaryW, btnH, 5, primaryHover ? menuAccentAlpha(0x45) : menuSurface());
            GuiRenderUtils.drawRoundedOutline(extractor, primaryX, btnY, primaryW, btnH, 5, menuAccent());
            GuiRenderUtils.drawCenteredText(extractor, this.font, "🪙 How to Get Star Coins",
                    primaryX + primaryW / 2, btnY + 6, 0xFFFFFFFF);
        }

        GuiRenderUtils.fillRoundedRect(extractor, cancelX, btnY, cancelW, btnH, 5, cancelHover ? menuSurfaceHover() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, cancelX, btnY, cancelW, btnH, 5, cancelHover ? 0xFFEF4444 : menuBorder());
        GuiRenderUtils.drawCenteredText(extractor, this.font, "Cancel", cancelX + cancelW / 2, btnY + 6, cancelHover ? 0xFFFFFFFF : 0xFF94A3B8);
    }

    private void drawStoreModal(GuiGraphicsExtractor extractor, CosmeticManager cosmetics,
                                int pX, int pY, int pW, int pH, int mouseX, int mouseY) {
        GuiRenderUtils.fillRoundedRect(extractor, pX, pY, pW, pH, 8, 0xCC060A12);

        int mW = 344;
        int mH = 252;
        int mX = pX + (pW - mW) / 2;
        int mY = pY + (pH - mH) / 2;

        CosmeticEconomyManager economy = CosmeticEconomyManager.getInstance();
        String accountKey = CosmeticManager.getActiveAccountKey();
        long balance = economy.getBalance(accountKey);
        boolean canClaim = economy.canClaimDaily(accountKey);
        int curStreak = economy.getCurrentDisplayStreak(accountKey);
        int nextStreak = economy.getNextDailyStreak(accountKey);
        long nextReward = economy.getNextDailyRewardAmount(accountKey);

        GuiRenderUtils.drawDropShadow(extractor, mX, mY, mW, mH, 8, 4, 120);
        GuiRenderUtils.fillRoundedRect(extractor, mX, mY, mW, mH, 8, menuBg());
        GuiRenderUtils.drawRoundedOutline(extractor, mX, mY, mW, mH, 8, 0xFFFBBF24);

        // Header
        GuiRenderUtils.fillRoundedRect(extractor, mX + 1, mY + 1, mW - 2, 28, 7, menuSurface());
        extractor.fill(mX, mY + 28, mX + mW, mY + 29, menuBorder());
        GuiRenderUtils.drawText(extractor, this.font, "🪙 STAR COINS & WEB STORE", mX + 12, mY + 10, 0xFFFDE68A, true);

        int closeX = mX + mW - 22;
        int closeY = mY + 6;
        boolean closeHover = isHovered(mouseX, mouseY, closeX, closeY, 16, 16);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "✕", closeX + 8, closeY + 4, closeHover ? 0xFFEF4444 : 0xFF94A3B8);

        // Account & Balance Summary
        int curY = mY + 37;
        String userLine = Minecraft.getInstance().getUser().getName();
        String balLine = String.format(Locale.ROOT, "🪙 %,d Star Coins", balance);
        GuiRenderUtils.drawText(extractor, this.font, "Account: " + userLine, mX + 14, curY, 0xFFCBD5E1, false);
        GuiRenderUtils.drawText(extractor, this.font, balLine, mX + mW - 14 - this.font.width(balLine), curY, 0xFFFDE68A, true);
        curY += 15;

        // 7-Day Streak Visual Strip
        int stripX = mX + 14;
        int stripW = mW - 28;
        int cellGap = 4;
        int cellW = (stripW - cellGap * 6) / 7;
        int cellH = 42;
        int activeDayIndex = canClaim ? Math.min(7, nextStreak) : Math.min(7, Math.max(1, curStreak));

        for (int day = 1; day <= 7; day++) {
            int cx = stripX + (day - 1) * (cellW + cellGap);
            boolean reached = !canClaim ? (day <= Math.min(7, curStreak)) : (day < Math.min(7, nextStreak));
            boolean isToday = (day == activeDayIndex);
            int cBg = reached ? 0x2634D399 : (isToday && canClaim ? 0x38F59E0B : menuBgDark());
            int cBorder = reached ? 0xFF34D399 : (isToday ? 0xFFFBBF24 : menuBorder());
            GuiRenderUtils.fillRoundedRect(extractor, cx, curY, cellW, cellH, 4, cBg);
            GuiRenderUtils.drawRoundedOutline(extractor, cx, curY, cellW, cellH, 4, cBorder);

            String dLbl = day == 7 ? "D7+" : ("D" + day);
            GuiRenderUtils.drawCenteredText(extractor, this.font, dLbl, cx + cellW / 2, curY + 5, reached ? 0xFF34D399 : 0xFF94A3B8);
            String amtLbl = "+" + CosmeticEconomyManager.rewardForStreakDay(day);
            GuiRenderUtils.drawCenteredText(extractor, this.font, amtLbl, cx + cellW / 2, curY + 18, isToday ? 0xFFFDE68A : 0xFFF8FAFC);
            String stateLbl = reached ? "✓" : (isToday && canClaim ? "🎁" : "🪙");
            GuiRenderUtils.drawCenteredText(extractor, this.font, stateLbl, cx + cellW / 2, curY + 29, reached ? 0xFF34D399 : 0xFF64748B);
        }
        curY += cellH + 9;

        // Star Client Website & Live Store Sync Card
        int webBoxH = 104;
        GuiRenderUtils.fillRoundedRect(extractor, stripX, curY, stripW, webBoxH, 5, menuBgDark());
        GuiRenderUtils.drawRoundedOutline(extractor, stripX, curY, stripW, webBoxH, 5, menuAccentAlpha(0x88));

        GuiRenderUtils.drawText(extractor, this.font, "🌐 Star Client Website & Store", stripX + 10, curY + 7, menuAccent(), true);

        // Live sync status badge
        boolean connected = StarBackendClient.isConnected();
        boolean linked = StarBackendClient.isLinkedToWeb();
        String statusText = linked ? "✓ Linked" : (connected ? "● Online" : "○ Local");
        int statusColor = linked ? 0xFF34D399 : (connected ? 0xFF38BDF8 : 0xFF94A3B8);
        int statusW = this.font.width(statusText) + 10;
        int statusX = stripX + stripW - statusW - 8;
        GuiRenderUtils.fillRoundedRect(extractor, statusX, curY + 5, statusW, 13, 3, (statusColor & 0x00FFFFFF) | 0x22000000);
        GuiRenderUtils.drawRoundedOutline(extractor, statusX, curY + 5, statusW, 13, 3, (statusColor & 0x00FFFFFF) | 0x77000000);
        GuiRenderUtils.drawCenteredText(extractor, this.font, statusText, statusX + statusW / 2, curY + 7, statusColor);

        if (activeLinkCode != null) {
            int codeBoxX = stripX + 8;
            int codeBoxY = curY + 22;
            int codeBoxW = stripW - 16;
            int codeBoxH = 36;
            boolean codeHover = isHovered(mouseX, mouseY, codeBoxX, codeBoxY, codeBoxW, codeBoxH);
            GuiRenderUtils.fillRoundedRect(extractor, codeBoxX, codeBoxY, codeBoxW, codeBoxH, 4, codeHover ? 0x2A34D399 : 0x1D10B981);
            GuiRenderUtils.drawRoundedOutline(extractor, codeBoxX, codeBoxY, codeBoxW, codeBoxH, 4, 0xFF34D399);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Link Code: " + activeLinkCode + "  (Copied!)",
                    codeBoxX + codeBoxW / 2, codeBoxY + 7, 0xFF6EE7B7);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Click here to open Website Account & paste code",
                    codeBoxX + codeBoxW / 2, codeBoxY + 21, 0xFFCBD5E1);
        } else {
            GuiRenderUtils.drawText(extractor, this.font, "Buy Star Coins, Premium Rank, or promo codes on the",
                    stripX + 10, curY + 23, 0xFF94A3B8, false);
            GuiRenderUtils.drawText(extractor, this.font, "website and sync unlocks straight to this account.",
                    stripX + 10, curY + 34, 0xFF94A3B8, false);
            String uuidShort = "Account ID: " + accountKey;
            GuiRenderUtils.drawText(extractor, this.font, GuiRenderUtils.truncate(this.font, uuidShort, stripW - 20),
                    stripX + 10, curY + 47, 0xFF64748B, false);
        }

        // 3 Website Action Buttons inside card
        int innerX = stripX + 8;
        int innerW = stripW - 16;
        int wGap = 6;
        int wBtnW = (innerW - wGap * 2) / 3;
        int wBtnH = 22;
        int wBtnY = curY + 64;

        int linkBtnX = innerX;
        int storeBtnX = innerX + wBtnW + wGap;
        int syncBtnX = storeBtnX + wBtnW + wGap;

        boolean linkHover = isHovered(mouseX, mouseY, linkBtnX, wBtnY, wBtnW, wBtnH);
        boolean storeHover = isHovered(mouseX, mouseY, storeBtnX, wBtnY, wBtnW, wBtnH);
        boolean syncHover = isHovered(mouseX, mouseY, syncBtnX, wBtnY, wBtnW, wBtnH);

        // Button 1: Get Link Code
        GuiRenderUtils.fillRoundedRect(extractor, linkBtnX, wBtnY, wBtnW, wBtnH, 4,
                linkHover ? 0x4534D399 : 0x2434D399);
        GuiRenderUtils.drawRoundedOutline(extractor, linkBtnX, wBtnY, wBtnW, wBtnH, 4,
                linkHover ? 0xFF6EE7B7 : 0xFF10B981);
        GuiRenderUtils.drawCenteredText(extractor, this.font, requestingLinkCode ? "Getting..." : "🔗 Link Code",
                linkBtnX + wBtnW / 2, wBtnY + 7, 0xFFFFFFFF);

        // Button 2: Open Web Store
        GuiRenderUtils.fillRoundedRect(extractor, storeBtnX, wBtnY, wBtnW, wBtnH, 4,
                storeHover ? menuAccentAlpha(0x55) : menuAccentAlpha(0x2A));
        GuiRenderUtils.drawRoundedOutline(extractor, storeBtnX, wBtnY, wBtnW, wBtnH, 4, menuAccent());
        GuiRenderUtils.drawCenteredText(extractor, this.font, "🌐 Open Store",
                storeBtnX + wBtnW / 2, wBtnY + 7, 0xFFFFFFFF);

        // Button 3: Sync Now
        GuiRenderUtils.fillRoundedRect(extractor, syncBtnX, wBtnY, wBtnW, wBtnH, 4,
                syncHover ? menuSurfaceHover() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, syncBtnX, wBtnY, wBtnW, wBtnH, 4,
                syncHover ? 0xFFFBBF24 : menuBorder());
        GuiRenderUtils.drawCenteredText(extractor, this.font, syncingBackend ? "Syncing..." : "🔄 Sync Now",
                syncBtnX + wBtnW / 2, wBtnY + 7, syncHover ? 0xFFFDE68A : 0xFFE2E8F0);

        String endpointHint = "Endpoint: " + StarBackendClient.getApiBaseUrl();
        GuiRenderUtils.drawCenteredText(extractor, this.font,
                GuiRenderUtils.truncate(this.font, endpointHint, stripW - 16),
                stripX + stripW / 2, curY + 91, 0xFF64748B);

        // Bottom Action Buttons
        int btnY = mY + mH - 32;
        int btnH = 22;
        int copyW = 104;
        int claimW = stripW - copyW - 8;
        int claimX = stripX;
        int copyX = claimX + claimW + 8;

        boolean claimHover = isHovered(mouseX, mouseY, claimX, btnY, claimW, btnH);
        boolean copyHover = isHovered(mouseX, mouseY, copyX, btnY, copyW, btnH);

        if (canClaim) {
            GuiRenderUtils.fillRoundedRect(extractor, claimX, btnY, claimW, btnH, 5, claimHover ? 0x70F59E0B : 0x3DF59E0B);
            GuiRenderUtils.drawRoundedOutline(extractor, claimX, btnY, claimW, btnH, 5, 0xFFFBBF24);
            GuiRenderUtils.drawCenteredText(extractor, this.font, String.format(Locale.ROOT, "🎁 Claim +%,d 🪙 (Day %d)", nextReward, nextStreak),
                    claimX + claimW / 2, btnY + 6, 0xFFFFFFFF);
        } else {
            GuiRenderUtils.fillRoundedRect(extractor, claimX, btnY, claimW, btnH, 5, menuSurface());
            GuiRenderUtils.drawRoundedOutline(extractor, claimX, btnY, claimW, btnH, 5, 0x5534D399);
            GuiRenderUtils.drawCenteredText(extractor, this.font, String.format(Locale.ROOT, "✓ Claimed Today (🔥 %dd Streak)", Math.max(1, curStreak)),
                    claimX + claimW / 2, btnY + 6, 0xFF34D399);
        }

        GuiRenderUtils.fillRoundedRect(extractor, copyX, btnY, copyW, btnH, 5, copyHover ? menuSurfaceHover() : menuSurface());
        GuiRenderUtils.drawRoundedOutline(extractor, copyX, btnY, copyW, btnH, 5, copyHover ? menuAccent() : menuBorder());
        GuiRenderUtils.drawCenteredText(extractor, this.font, "📋 Copy Account ID", copyX + copyW / 2, btnY + 6, copyHover ? 0xFFFFFFFF : 0xFFCBD5E1);
    }

    // --- TOAST NOTIFICATIONS ---

    private void drawToast(GuiGraphicsExtractor extractor, int pX, int pW, int pY) {
        if (toastMessage == null || System.currentTimeMillis() > toastExpiry) {
            toastMessage = null;
            return;
        }

        int toastW = this.font.width(toastMessage) + 20;
        int toastH = 20;
        int toastX = pX + (pW - toastW) / 2;
        int toastY = pY + 6;

        GuiRenderUtils.fillRoundedRect(extractor, toastX, toastY, toastW, toastH, 5, menuBgDark());
        GuiRenderUtils.drawRoundedOutline(extractor, toastX, toastY, toastW, toastH, 5, toastColor);
        GuiRenderUtils.drawCenteredText(extractor, this.font, toastMessage, toastX + toastW / 2, toastY + 5, toastColor);
    }

    public void showToast(String message, int color) {
        this.toastMessage = message;
        this.toastExpiry = System.currentTimeMillis() + 3200L;
        this.toastColor = color;
    }

    // --- INPUT & EVENT HANDLING ---

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean action) {
        if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            double mx = event.x();
            double my = event.y();
            int pX = panelX();
            int pY = panelY();
            int pW = panelWidth();
            int pH = panelHeight();
            CosmeticManager cosmetics = CosmeticManager.getInstance();

            // 0. Active Modal intercepts all clicks
            if (pendingPurchaseItem != null && cosmetics != null) {
                return handlePurchaseModalClick(cosmetics, pX, pY, pW, pH, mx, my);
            }
            if (showStoreModal && cosmetics != null) {
                return handleStoreModalClick(pX, pY, pW, pH, mx, my);
            }

            // 1. Back button
            int backBtnW = 50;
            int backBtnH = 20;
            int backBtnX = pX + 10;
            int backBtnY = pY + (HEADER_HEIGHT - backBtnH) / 2;
            if (isHovered(mx, my, backBtnX, backBtnY, backBtnW, backBtnH)) {
                close();
                return true;
            }

            // Close '✕' button
            int closeX = pX + pW - 22;
            int closeY = pY + (HEADER_HEIGHT - 18) / 2;
            int closeSize = 18;
            if (isHovered(mx, my, closeX, closeY, closeSize, closeSize)) {
                close();
                return true;
            }

            // Search clear '✕' button
            int searchBoxW = pW >= 540 ? 88 : 68;
            int searchH = 20;
            int searchX = pX + pW - searchBoxW - 28;
            int searchY = pY + (HEADER_HEIGHT - searchH) / 2;
            if (!searchQuery.isEmpty()) {
                int clearX = searchX + searchBoxW - 14;
                int clearY = searchY + 5;
                if (isHovered(mx, my, clearX - 2, clearY - 2, 12, 12)) {
                    if (this.searchBox != null) this.searchBox.setValue("");
                    this.searchQuery = "";
                    return true;
                }
            }

            // Category Tabs
            CosmeticType[] types = CosmeticType.values();
            String[] shortTabNames = {"✦ Capes", "★ Wings", "👑 Head", "🐾 Pets", "✨ Auras", "🏅 Badges", "⚙ Physics"};
            int tabH = 20;
            int[] tabWidths = new int[types.length];
            for (int i = 0; i < types.length; i++) {
                tabWidths[i] = this.font.width(shortTabNames[i]) + 6;
            }
            int curTabX = backBtnX + backBtnW + 6;
            int tabY = pY + (HEADER_HEIGHT - tabH) / 2;

            for (int i = 0; i < types.length; i++) {
                int tw = tabWidths[i];
                if (isHovered(mx, my, curTabX, tabY, tw, tabH)) {
                    this.activeType = types[i];
                    this.scroll = 0;
                    this.targetScroll = 0;
                    this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }
                curTabX += tw + 2;
            }

            // 2. Stage Click & Controls
            int stgX = pX + pW - stageWidth() - 12;
            int stgW = stageWidth();
            int stgY = contentTop();
            int stgH = contentBottom() - contentTop();

            int btnSize = 16;
            int resetX = stgX + stgW - btnSize - 6;
            int resetY = stgY + 6;
            if (isHovered(mx, my, resetX, resetY, btnSize, btnSize)) {
                this.previewYaw = 0.0f;
                this.previewPitch = 0.0f;
                this.previewScale = DEFAULT_SCALE;
                return true;
            }

            int spinX = resetX - btnSize - 3;
            if (isHovered(mx, my, spinX, resetY, btnSize, btnSize)) {
                this.autoRotate = !this.autoRotate;
                return true;
            }

            // Active locked preview Buy / Exit buttons at bottom of 3D Stage
            if (previewedLockedItem != null && cosmetics != null) {
                int actY = stgY + stgH - 24;
                int actH = 18;
                int clearW = 46;
                int buyW = stgW - clearW - 18;
                int buyX = stgX + 6;
                int clearX = buyX + buyW + 6;

                if (isHovered(mx, my, buyX, actY, buyW, actH)) {
                    if (!cosmetics.hasRankRequirement(previewedLockedItem)) {
                        showToast("★ Premium Rank required to unlock animated capes!", 0xFFF59E0B);
                    } else {
                        this.pendingPurchaseItem = previewedLockedItem;
                        this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    }
                    return true;
                }
                if (isHovered(mx, my, clearX, actY, clearW, actH)) {
                    clearLockedPreview(cosmetics);
                    this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 0.9F));
                    return true;
                }
            }

            if (isHovered(mx, my, stgX, stgY, stgW, stgH)) {
                this.isDraggingPlayer = true;
                return true;
            }

            // 3. Left Column clicks (Library or Physics)
            if (cosmetics != null) {
                int libX = pX + 12;
                int libW = libraryWidth();
                int topY = contentTop();
                int botY = contentBottom();

                if (activeType == CosmeticType.PHYSICS) {
                    if (handlePhysicsClick(cosmetics, libX, libW, topY, botY, mx, my)) return true;
                } else {
                    if (handleLibraryClick(cosmetics, libX, libW, topY, botY, mx, my)) return true;
                }
            }
        }

        return super.mouseClicked(event, action);
    }

    private boolean handlePurchaseModalClick(CosmeticManager cosmetics, int pX, int pY, int pW, int pH, double mx, double my) {
        int mW = 290;
        int mH = 192;
        int mX = pX + (pW - mW) / 2;
        int mY = pY + (pH - mH) / 2;

        // Click outside modal closes it
        if (!isHovered(mx, my, mX, mY, mW, mH)) {
            this.pendingPurchaseItem = null;
            return true;
        }

        // Top-right close '✕'
        if (isHovered(mx, my, mX + mW - 24, mY + 4, 20, 20)) {
            this.pendingPurchaseItem = null;
            return true;
        }

        int btnY = mY + mH - 32;
        int btnH = 22;
        int cancelW = 86;
        int primaryW = mW - cancelW - 36;
        int primaryX = mX + 14;
        int cancelX = primaryX + primaryW + 8;

        if (isHovered(mx, my, cancelX, btnY, cancelW, btnH)) {
            this.pendingPurchaseItem = null;
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 0.9F));
            return true;
        }

        if (isHovered(mx, my, primaryX, btnY, primaryW, btnH)) {
            CosmeticItem target = this.pendingPurchaseItem;
            int price = cosmetics.getEffectivePrice(target);
            CosmeticEconomyManager economy = CosmeticEconomyManager.getInstance();
            long balance = economy.getActiveBalance();

            if (balance >= price) {
                CosmeticEconomyManager.PurchaseResult res = cosmetics.purchase(target);
                if (res.success()) {
                    clearLockedPreview(cosmetics);
                    equipCosmetic(cosmetics, target);
                    this.pendingPurchaseItem = null;
                    this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.PLAYER_LEVELUP, 1.25F));
                    showToast("✓ Unlocked & equipped " + target.displayName() + "!", 0xFF34D399);
                    StarBackendClient.syncActiveAccountAsync(false, null);
                } else {
                    showToast(res.message(), 0xFFEF4444);
                }
            } else if (economy.canClaimDailyActive()) {
                claimDailyWithFeedback();
            } else {
                this.pendingPurchaseItem = null;
                this.showStoreModal = true;
            }
            return true;
        }

        return true;
    }

    private boolean handleStoreModalClick(int pX, int pY, int pW, int pH, double mx, double my) {
        int mW = 344;
        int mH = 252;
        int mX = pX + (pW - mW) / 2;
        int mY = pY + (pH - mH) / 2;

        if (!isHovered(mx, my, mX, mY, mW, mH) || isHovered(mx, my, mX + mW - 24, mY + 4, 20, 20)) {
            this.showStoreModal = false;
            return true;
        }

        int stripX = mX + 14;
        int stripW = mW - 28;
        int webBoxY = mY + 37 + 15 + 42 + 9; // matches curY in drawStoreModal

        // Click active link code banner to copy & open Account page in browser
        if (activeLinkCode != null) {
            int codeBoxX = stripX + 8;
            int codeBoxY = webBoxY + 22;
            int codeBoxW = stripW - 16;
            int codeBoxH = 36;
            if (isHovered(mx, my, codeBoxX, codeBoxY, codeBoxW, codeBoxH)) {
                Minecraft.getInstance().keyboardHandler.setClipboard(activeLinkCode);
                StarBackendClient.openAccountInBrowser();
                this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.15F));
                showToast("🌐 Copied " + activeLinkCode + " & opened Website Account!", 0xFF34D399);
                return true;
            }
        }

        // 3 Website Action Buttons inside card
        int innerX = stripX + 8;
        int innerW = stripW - 16;
        int wGap = 6;
        int wBtnW = (innerW - wGap * 2) / 3;
        int wBtnH = 22;
        int wBtnY = webBoxY + 64;

        int linkBtnX = innerX;
        int storeBtnX = innerX + wBtnW + wGap;
        int syncBtnX = storeBtnX + wBtnW + wGap;

        if (isHovered(mx, my, linkBtnX, wBtnY, wBtnW, wBtnH)) {
            if (!requestingLinkCode) {
                requestingLinkCode = true;
                this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.1F));
                StarBackendClient.requestLinkCodeAsync(res -> {
                    requestingLinkCode = false;
                    if (res != null && res.ok()) {
                        activeLinkCode = res.code();
                        showToast("🔗 Code " + res.code() + " copied! Paste on Website -> Account", 0xFF34D399);
                    } else {
                        showToast(res != null && res.error() != null ? res.error() : "Could not reach website", 0xFFEF4444);
                    }
                });
            }
            return true;
        }

        if (isHovered(mx, my, storeBtnX, wBtnY, wBtnW, wBtnH)) {
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.05F));
            StarBackendClient.openStoreInBrowser();
            showToast("🌐 Opening Star Client Web Store...", 0xFF38BDF8);
            return true;
        }

        if (isHovered(mx, my, syncBtnX, wBtnY, wBtnW, wBtnH)) {
            if (!syncingBackend) {
                syncingBackend = true;
                this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.05F));
                StarBackendClient.fetchGlobalRanksAsync();
                StarBackendClient.syncActiveAccountAsync(false, feedback -> {
                    syncingBackend = false;
                    if (feedback != null && feedback.ok()) {
                        showToast("✓ " + feedback.message(), 0xFF34D399);
                    } else {
                        showToast(feedback != null ? feedback.message() : "Website offline", 0xFFEF4444);
                    }
                });
            }
            return true;
        }

        int btnY = mY + mH - 32;
        int btnH = 22;
        int copyW = 104;
        int claimW = stripW - copyW - 8;
        int claimX = stripX;
        int copyX = claimX + claimW + 8;

        if (isHovered(mx, my, claimX, btnY, claimW, btnH)) {
            if (CosmeticEconomyManager.getInstance().canClaimDailyActive()) {
                claimDailyWithFeedback();
            } else {
                showToast("Come back tomorrow to extend your streak!", 0xFF38BDF8);
            }
            return true;
        }

        if (isHovered(mx, my, copyX, btnY, copyW, btnH)) {
            String key = CosmeticManager.getActiveAccountKey();
            Minecraft.getInstance().keyboardHandler.setClipboard(key);
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.1F));
            showToast("📋 Copied Account UUID to clipboard!", 0xFF34D399);
            return true;
        }

        return true;
    }

    private void claimDailyWithFeedback() {
        CosmeticEconomyManager.DailyClaimResult res = CosmeticEconomyManager.getInstance().claimDailyRewardActive();
        if (res.claimed()) {
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.1F));
            showToast(String.format(Locale.ROOT, "🎁 +%,d Star Coins! (Day %d Streak 🔥)", res.coinsAwarded(), res.newStreak()), 0xFFFBBF24);
            StarBackendClient.syncActiveAccountAsync(false, null);
        } else {
            showToast("Already claimed today's Star Coins!", 0xFF94A3B8);
        }
    }

    private boolean handleWalletBarClick(CosmeticManager cosmetics, int x, int width, int y, double mx, double my) {
        if (!isHovered(mx, my, x, y, width, WALLET_BAR_HEIGHT)) {
            return false;
        }
        CosmeticEconomyManager economy = CosmeticEconomyManager.getInstance();
        String accountKey = CosmeticManager.getActiveAccountKey();
        long balance = economy.getBalance(accountKey);
        boolean canClaim = economy.canClaimDaily(accountKey);
        int curStreak = economy.getCurrentDisplayStreak(accountKey);
        long nextReward = economy.getNextDailyRewardAmount(accountKey);

        String coinText = String.format(Locale.ROOT, "🪙 %,d", balance);
        int coinPillW = this.font.width(coinText) + 12;
        int coinPillX = x + 4;
        int pillY = y + 3;
        int pillH = 16;
        int plusX = coinPillX + coinPillW + 3;
        int plusW = 16;

        // Click balance pill or [+] opens Star Coins / Daily Streak modal
        if (isHovered(mx, my, coinPillX, pillY, coinPillW + 3 + plusW, pillH)) {
            this.showStoreModal = true;
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            return true;
        }

        int passX = plusX + plusW + 4;
        int passW = this.font.width("★ Pass") + 10;
        if (isHovered(mx, my, passX, pillY, passW, pillH)) {
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            this.minecraft.gui.setScreen(new StarPassScreen(this));
            return true;
        }

        // Daily Reward / Streak button
        int rightEdge = x + width - 4;
        if (cosmetics.hasStaffFreeUnlock()) {
            rightEdge -= (this.font.width("★ STAFF") + 12);
        } else if (cosmetics.hasPremiumDiscount()) {
            rightEdge -= (this.font.width("-25%") + 12);
        }
        String dailyLabel = canClaim
                ? String.format(Locale.ROOT, "🎁 +%,d", nextReward)
                : String.format(Locale.ROOT, "🔥 %dd", Math.max(1, curStreak));
        int dailyW = this.font.width(dailyLabel) + 12;
        int dailyX = Math.max(plusX + plusW + 4, rightEdge - dailyW);
        if (isHovered(mx, my, dailyX, pillY, dailyW, pillH)) {
            if (canClaim) {
                claimDailyWithFeedback();
            } else {
                this.showStoreModal = true;
                this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            }
            return true;
        }

        return true;
    }

    private boolean handleLibraryClick(CosmeticManager cosmetics, int x, int width, int topY, int bottomY,
                                       double mx, double my) {
        // 1. Wallet Bar clicks
        if (handleWalletBarClick(cosmetics, x, width, topY, mx, my)) {
            return true;
        }

        // 2. Filter Row clicks
        int filterY = topY + WALLET_BAR_HEIGHT + 4;
        int filterH = FILTER_ROW_HEIGHT;
        int ownedCount = CosmeticEconomyManager.getInstance()
                .getOwnedCountForType(CosmeticManager.getActiveAccountKey(), activeType, cosmetics);
        int totalCatCount = cosmetics.getPresetsByType(activeType).size();
        int shopCount = Math.max(0, totalCatCount - ownedCount);

        int fx = x;
        for (ShopFilter f : ShopFilter.values()) {
            String fText = switch (f) {
                case ALL -> "All (" + totalCatCount + ")";
                case OWNED -> "Owned (" + ownedCount + ")";
                case SHOP -> "Shop (" + shopCount + ")";
            };
            int fw = this.font.width(fText) + 10;
            if (isHovered(mx, my, fx, filterY, fw, filterH)) {
                this.shopFilter = f;
                this.scroll = 0;
                this.targetScroll = 0;
                this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
            fx += fw + 4;
        }

        if (activeType == CosmeticType.AURA) {
            boolean hasEquippedAura = cosmetics.getEquippedAura() != null;
            int unequipW = hasEquippedAura ? 58 : 0;
            int modeW = 92;
            int modeX = hasEquippedAura ? (x + width - modeW - unequipW - 4) : (x + width - modeW);
            if (isHovered(mx, my, modeX, filterY, modeW, filterH)) {
                String cur = cosmetics.getAuraMode();
                if ("Always".equals(cur)) cosmetics.setAuraMode("Only Moving");
                else if ("Only Moving".equals(cur)) cosmetics.setAuraMode("Only Sprinting");
                else cosmetics.setAuraMode("Always");
                this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                StarClient.getInstance().getConfigManager().saveConfig();
                return true;
            }
            if (hasEquippedAura) {
                int unequipX = x + width - unequipW;
                if (isHovered(mx, my, unequipX, filterY, unequipW, filterH)) {
                    unequipActiveCategory(cosmetics);
                    this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 0.9F));
                    StarClient.getInstance().getConfigManager().saveConfig();
                    return true;
                }
            }
        } else {
            if (hasEquippedItemInType(cosmetics, activeType)) {
                int unequipW = 64;
                int unequipX = x + width - unequipW;
                if (isHovered(mx, my, unequipX, filterY, unequipW, filterH)) {
                    unequipActiveCategory(cosmetics);
                    StarClient.getInstance().getConfigManager().saveConfig();
                    return true;
                }
            }
        }

        // 3. Cosmetic Cards
        int listTop = topY + LIBRARY_HEADER_HEIGHT;
        if (my < listTop || my > bottomY) return false;

        List<CosmeticItem> items = getFilteredItems(cosmetics);
        int renderY = listTop - (int) Math.round(scroll);
        int cardW = width - 12;

        for (CosmeticItem item : items) {
            if (isHovered(mx, my, x, renderY, cardW, CARD_HEIGHT)) {
                int btnW = 70;
                int btnH = 22;
                int btnX = x + cardW - btnW - 6;
                int btnY = renderY + (CARD_HEIGHT - btnH) / 2;
                boolean clickedButton = isHovered(mx, my, btnX, btnY, btnW, btnH);

                if (cosmetics.canEquip(item)) {
                    clearLockedPreview(cosmetics);
                    toggleEquip(cosmetics, item);
                    this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                    return true;
                }

                if (!cosmetics.hasRankRequirement(item)) {
                    if (clickedButton) {
                        showToast("★ Premium Rank required to unlock animated capes!", 0xFFF59E0B);
                    } else {
                        toggleLockedPreview(cosmetics, item);
                    }
                    return true;
                }

                // Locked & purchasable item: button opens Purchase Modal, card body previews live on 3D player!
                if (clickedButton) {
                    toggleLockedPreview(cosmetics, item);
                    if (previewedLockedItem == null) {
                        setLockedPreview(cosmetics, item);
                    }
                    this.pendingPurchaseItem = item;
                    this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.05F));
                } else {
                    toggleLockedPreview(cosmetics, item);
                }
                return true;
            }
            renderY += CARD_HEIGHT + CARD_GAP;
        }

        return false;
    }

    private void toggleLockedPreview(CosmeticManager cosmetics, CosmeticItem item) {
        if (previewedLockedItem != null && item.id().equals(previewedLockedItem.id())) {
            clearLockedPreview(cosmetics);
        } else {
            setLockedPreview(cosmetics, item);
        }
        this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private void setLockedPreview(CosmeticManager cosmetics, CosmeticItem item) {
        cosmetics.clearPreviewOverrides();
        this.previewedLockedItem = item;
        cosmetics.setPreviewOverride(item.type(), item.id());
        if (item.type() == CosmeticType.CAPE || item.type() == CosmeticType.WINGS) {
            // Gently face back if currently facing dead-front so cape/wings preview is immediately visible
            if (Math.abs(previewYaw % 360.0f) < 25.0f) {
                previewYaw = 155.0f;
            }
        } else if (item.type() == CosmeticType.PET) {
            // Face front-ish angled toward viewer so pet beside player is clearly visible
            previewYaw = -20.0f;
        }
    }

    private void clearLockedPreview(CosmeticManager cosmetics) {
        this.previewedLockedItem = null;
        if (cosmetics != null) {
            cosmetics.clearPreviewOverrides();
        }
    }

    private void drawBadgeThumbnail(GuiGraphicsExtractor extractor, String badgeId, int x, int y, int size) {
        BadgeRegistry.BadgeSpec spec = BadgeRegistry.get(badgeId);
        if (spec == null) return;
        int slot = Math.clamp(spec.glyph() - '\uE100', 0, 15);
        float u0 = slot / 16.0f;
        float u1 = (slot + 1) / 16.0f;
        extractor.blit(BADGES_TEXTURE, x, y, x + size, y + size, u0, u1, 0.0f, 1.0f);
    }

    private void equipCosmetic(CosmeticManager cosmetics, CosmeticItem item) {
        switch (item.type()) {
            case CAPE -> cosmetics.setEquippedCape(item.id());
            case WINGS -> cosmetics.setEquippedWings(item.id());
            case HEADWEAR -> cosmetics.setEquippedHeadwear(item.id());
            case PET -> cosmetics.setEquippedPet(item.id());
            case AURA -> cosmetics.setEquippedAura(item.id());
            case BADGE -> cosmetics.setEquippedBadge(item.id());
            default -> {}
        }
        if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
            StarClient.getInstance().getConfigManager().saveConfig();
        }
    }

    private void unequipActiveCategory(CosmeticManager cosmetics) {
        switch (activeType) {
            case CAPE -> cosmetics.setEquippedCape(null);
            case WINGS -> cosmetics.setEquippedWings(null);
            case HEADWEAR -> cosmetics.setEquippedHeadwear(null);
            case PET -> cosmetics.setEquippedPet(null);
            case AURA -> cosmetics.setEquippedAura(null);
            case BADGE -> cosmetics.setEquippedBadge(null);
            default -> {}
        }
        if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
            StarClient.getInstance().getConfigManager().saveConfig();
        }
    }

    private void toggleEquip(CosmeticManager cosmetics, CosmeticItem item) {
        boolean currentlyEquipped = isItemEquipped(cosmetics, item);
        String newId = currentlyEquipped ? null : item.id();

        switch (item.type()) {
            case CAPE -> cosmetics.setEquippedCape(newId);
            case WINGS -> cosmetics.setEquippedWings(newId);
            case HEADWEAR -> cosmetics.setEquippedHeadwear(newId);
            case PET -> cosmetics.setEquippedPet(newId);
            case AURA -> cosmetics.setEquippedAura(newId);
            case BADGE -> cosmetics.setEquippedBadge(newId);
            default -> {}
        }
        if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
            StarClient.getInstance().getConfigManager().saveConfig();
        }
    }

    private boolean isItemEquipped(CosmeticManager cosmetics, CosmeticItem item) {
        if (item == null || item.id() == null) return false;
        return switch (item.type()) {
            case CAPE -> item.id().equalsIgnoreCase(cosmetics.getEquippedCape());
            case WINGS -> item.id().equalsIgnoreCase(cosmetics.getEquippedWings());
            case HEADWEAR -> item.id().equalsIgnoreCase(cosmetics.getEquippedHeadwear());
            case PET -> item.id().equalsIgnoreCase(cosmetics.getEquippedPet());
            case AURA -> item.id().equalsIgnoreCase(cosmetics.getEquippedAura());
            case BADGE -> item.id().equalsIgnoreCase(cosmetics.getEquippedBadge());
            default -> false;
        };
    }

    private boolean handlePhysicsClick(CosmeticManager cosmetics, int x, int width, int topY, int bottomY,
                                       double mx, double my) {
        if (my < topY || my > bottomY) return false;
        boolean hasPermission = cosmetics.hasWavePhysicsPermission();
        int effTopY = topY - (int) Math.round(scroll);
        int ahY = autoHideSectionY(effTopY, hasPermission);

        // Smart Auto-Hide Toggles (accessible for all ranks)
        if (isHovered(mx, my, x, ahY + 14, width, 29)) {
            cosmetics.setAutoHideHelmetHeadwear(!cosmetics.isAutoHideHelmetHeadwear());
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            StarClient.getInstance().getConfigManager().saveConfig();
            return true;
        }
        if (isHovered(mx, my, x, ahY + 48, width, 29)) {
            cosmetics.setAutoHideElytraWings(!cosmetics.isAutoHideElytraWings());
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            StarClient.getInstance().getConfigManager().saveConfig();
            return true;
        }

        // Custom Aura Controls (accessible for all ranks)
        int auraY = auraControlsSectionY(effTopY, hasPermission);
        if (isHovered(mx, my, x, auraY + 14, width, 29)) {
            String cur = cosmetics.getAuraMode();
            if ("Always".equals(cur)) cosmetics.setAuraMode("Only Moving");
            else if ("Only Moving".equals(cur)) cosmetics.setAuraMode("Only Sprinting");
            else cosmetics.setAuraMode("Always");
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            StarClient.getInstance().getConfigManager().saveConfig();
            return true;
        }
        if (isHovered(mx, my, x, auraY + 48, width, 29)) {
            String cur = cosmetics.getAuraIntensity();
            if ("Low".equals(cur)) cosmetics.setAuraIntensity("Normal");
            else if ("Normal".equals(cur)) cosmetics.setAuraIntensity("High");
            else cosmetics.setAuraIntensity("Low");
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            StarClient.getInstance().getConfigManager().saveConfig();
            return true;
        }
        if (isHovered(mx, my, x, auraY + 82, width, 29)) {
            cosmetics.setHideAuraInFirstPerson(!cosmetics.isHideAuraInFirstPerson());
            this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
            StarClient.getInstance().getConfigManager().saveConfig();
            return true;
        }

        if (!hasPermission) return false;

        int curY = effTopY + 32;

        // Wave Speed slider
        if (isHovered(mx, my, x + 4, curY + 10, width - 8, 14)) {
            draggingSpeed = true;
            updateSpeedSlider(cosmetics, x, width, mx);
            return true;
        }
        curY += 42;

        // Wave Amplitude slider
        if (isHovered(mx, my, x + 4, curY + 10, width - 8, 14)) {
            draggingAmp = true;
            updateAmpSlider(cosmetics, x, width, mx);
            return true;
        }
        curY += 42;

        // Wind Sway toggle
        if (isHovered(mx, my, x, curY, width, 29)) {
            cosmetics.setCapeWindSway(!cosmetics.isCapeWindSway());
            StarClient.getInstance().getConfigManager().saveConfig();
            return true;
        }
        curY += 36;

        // Reset to Defaults
        if (isHovered(mx, my, x + 4, curY, 120, 20)) {
            cosmetics.setCapeWaveSpeed(1.0f);
            cosmetics.setCapeWaveAmplitude(1.0f);
            cosmetics.setCapeWindSway(true);
            StarClient.getInstance().getConfigManager().saveConfig();
            return true;
        }

        return false;
    }

    @Override
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dx, double dy) {
        if (isDraggingPlayer) {
            previewYaw += (float) (dx * 1.2);
            previewPitch = Math.clamp(previewPitch + (float) (dy * 0.8), -35.0f, 35.0f);
            return true;
        }

        CosmeticManager cosmetics = CosmeticManager.getInstance();
        if (cosmetics != null && cosmetics.hasWavePhysicsPermission()) {
            int libX = panelX() + 12;
            int libW = libraryWidth();
            if (draggingSpeed) {
                updateSpeedSlider(cosmetics, libX, libW, event.x());
                return true;
            }
            if (draggingAmp) {
                updateAmpSlider(cosmetics, libX, libW, event.x());
                return true;
            }
        }

        return super.mouseDragged(event, dx, dy);
    }

    private void updateSpeedSlider(CosmeticManager cosmetics, int x, int width, double mouseX) {
        float t = (float) Math.clamp((mouseX - (x + 4)) / (width - 8), 0.0, 1.0);
        float speed = Math.round((0.5f + t * 2.0f) * 10.0f) / 10.0f;
        cosmetics.setCapeWaveSpeed(speed);
        StarClient.getInstance().getConfigManager().saveConfig();
    }

    private void updateAmpSlider(CosmeticManager cosmetics, int x, int width, double mouseX) {
        float t = (float) Math.clamp((mouseX - (x + 4)) / (width - 8), 0.0, 1.0);
        float amp = Math.round((0.5f + t * 2.0f) * 10.0f) / 10.0f;
        cosmetics.setCapeWaveAmplitude(amp);
        StarClient.getInstance().getConfigManager().saveConfig();
    }

    @Override
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        this.isDraggingPlayer = false;
        this.draggingSpeed = false;
        this.draggingAmp = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
        if (pendingPurchaseItem != null || showStoreModal) {
            return true;
        }
        int stgX = panelX() + panelWidth() - stageWidth() - 12;
        int stgW = stageWidth();
        int stgY = contentTop();
        int stgH = contentBottom() - contentTop();

        if (isHovered(mouseX, mouseY, stgX, stgY, stgW, stgH)) {
            previewScale = Math.clamp(previewScale + (float) (verticalAmount * 3.5), 38.0f, 80.0f);
            return true;
        }

        int libX = panelX() + 12;
        int libW = libraryWidth();
        if (isHovered(mouseX, mouseY, libX, stgY, libW, stgH)) {
            targetScroll -= verticalAmount * 24.0;
            return true;
        }

        return super.mouseScrolled(mouseX, mouseY, horizontalAmount, verticalAmount);
    }

    @Override
    public boolean keyPressed(@NonNull KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            if (this.pendingPurchaseItem != null) {
                this.pendingPurchaseItem = null;
                return true;
            }
            if (this.showStoreModal) {
                this.showStoreModal = false;
                return true;
            }
            close();
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean charTyped(@NonNull CharacterEvent event) {
        if (pendingPurchaseItem != null || showStoreModal) {
            return false;
        }
        if (this.searchBox != null && this.searchBox.isFocused()) {
            return this.searchBox.charTyped(event);
        }
        return super.charTyped(event);
    }

    @Override
    public void onClose() {
        clearLockedPreview(CosmeticManager.getInstance());
        CosmeticEconomyManager.getInstance().save();
        if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
            StarClient.getInstance().getConfigManager().saveConfig();
        }
        super.onClose();
    }

    private void close() {
        clearLockedPreview(CosmeticManager.getInstance());
        CosmeticEconomyManager.getInstance().save();
        if (StarClient.getInstance() != null && StarClient.getInstance().getConfigManager() != null) {
            StarClient.getInstance().getConfigManager().saveConfig();
        }
        Minecraft client = Minecraft.getInstance();
        client.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        if (this.parent != null) {
            client.gui.setScreen(this.parent);
        } else {
            this.onClose();
        }
    }

    private List<CosmeticItem> getFilteredItems(CosmeticManager cosmetics) {
        List<CosmeticItem> list = new ArrayList<>();
        for (CosmeticItem item : cosmetics.getPresetsByType(activeType)) {
            if (!matchesSearch(item.displayName()) && !matchesSearch(item.description())) {
                continue;
            }
            boolean owned = cosmetics.isOwned(item);
            if (shopFilter == ShopFilter.OWNED && !owned) continue;
            if (shopFilter == ShopFilter.SHOP && owned) continue;
            list.add(item);
        }

        // Order: Equipped -> Owned (Starter/Unlocked) -> Shop (by rarity/price, then alphabetical)
        list.sort(Comparator
                .<CosmeticItem>comparingInt(item -> {
                    if (isItemEquipped(cosmetics, item)) return 0;
                    if (cosmetics.isOwned(item)) return 1;
                    return 2;
                })
                .thenComparingInt(item -> item.rarity() != null ? item.rarity().ordinal() : 0)
                .thenComparingInt(CosmeticItem::basePrice)
                .thenComparing(CosmeticItem::displayName, String.CASE_INSENSITIVE_ORDER));
        return list;
    }

    private boolean matchesSearch(String text) {
        if (searchQuery == null || searchQuery.trim().isEmpty()) return true;
        if (text == null) return false;
        return text.toLowerCase(Locale.ROOT).contains(searchQuery.trim().toLowerCase(Locale.ROOT));
    }

    private static boolean isHovered(double mouseX, double mouseY, int x, int y, int width, int height) {
        return mouseX >= x && mouseX <= x + width && mouseY >= y && mouseY <= y + height;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
