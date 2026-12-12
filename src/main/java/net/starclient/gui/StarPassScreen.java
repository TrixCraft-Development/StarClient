package net.starclient.gui;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.starclient.ClientSettings;
import net.starclient.StarClient;
import net.starclient.cosmetics.CosmeticEconomyManager;
import net.starclient.cosmetics.CosmeticManager;
import net.starclient.pass.StarPassManager;
import net.starclient.pass.StarPassModels;
import net.starclient.pass.StarPassModels.PassAccountState;
import net.starclient.pass.StarPassModels.PassQuest;
import net.starclient.pass.StarPassModels.PassReward;
import net.starclient.pass.StarPassModels.PassTier;
import net.starclient.pass.StarPassModels.QuestCadence;
import net.starclient.pass.StarPassTheme;
import net.starclient.util.SoundCompat;
import org.jspecify.annotations.NonNull;

import java.time.YearMonth;
import java.util.List;
import java.util.Locale;

/**
 * In-Game Monthly Seasonal Star Pass UI: 50-tier Free & Premium track + stat-linked Quests.
 */
public class StarPassScreen extends Screen {

    private static final int TIER_COL_W = 104;
    private static final int TIER_COL_GAP = 6;

    private final Screen parent;
    private boolean showQuestsTab = false;
    private double trackScroll = 0.0;
    private double questScroll = 0.0;
    private String feedbackMsg = "";
    private long feedbackExpireMs = 0L;

    public StarPassScreen(Screen parent) {
        super(Component.literal("Star Pass"));
        this.parent = parent;
        StarPassManager.getInstance().refreshActiveProgress(false);
    }

    private int panelW() {
        return Math.clamp(this.width - 28, 520, 780);
    }

    private int panelH() {
        return Math.clamp(this.height - 28, 320, 460);
    }

    private void setFeedback(String msg) {
        this.feedbackMsg = msg;
        this.feedbackExpireMs = System.currentTimeMillis() + 3400L;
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
        //? if >=26.4 {
        /*
        super.extractRenderState(extractor);
        */
        //?} else {
        super.extractRenderState(extractor, mouseX, mouseY, delta);
        //?}

        StarPassManager mgr = StarPassManager.getInstance();
        PassAccountState state = mgr.getActiveState();
        YearMonth ym = YearMonth.now();
        StarPassTheme theme = StarPassTheme.forYearMonth(ym);
        List<PassTier> tiers = mgr.getTiersForCurrentSeason();
        int curTier = StarPassManager.getTierFromXp(state.xp);
        int curTierXp = StarPassManager.getXpIntoCurrentTier(state.xp);
        boolean premActive = mgr.isPremiumActive(state);
        boolean rankFreePrem = mgr.hasRankPremiumUnlocked();
        long coins = CosmeticEconomyManager.getInstance().getActiveBalance();
        int claimable = mgr.countClaimableRewards(state);

        ClientSettings cs = StarClient.getInstance().getClientSettings();
        int accent = theme.primaryColor();
        int bg = 0xF4000000 | (cs.getMenuBackgroundColor() & 0x00FFFFFF);
        int bgDark = cs.getMenuBackgroundDarkColor();
        int surface = cs.getMenuSurfaceColor();
        int surfaceHover = cs.getMenuSurfaceHoverColor();
        int border = cs.getMenuBorderColor();

        int pw = panelW();
        int ph = panelH();
        int px = (this.width - pw) / 2;
        int py = (this.height - ph) / 2;

        GuiRenderUtils.drawDropShadow(extractor, px, py, pw, ph, 10, 6, 135);
        GuiRenderUtils.fillRoundedRect(extractor, px, py, pw, ph, 10, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, px, py, pw, ph, 10, border);

        // 1. Season Banner Header
        int bannerH = 66;
        GuiRenderUtils.fillRoundedRect(extractor, px, py, pw, bannerH, 10, bgDark);
        extractor.fill(px + 1, py + bannerH, px + pw - 1, py + bannerH + 1, border);

        String title = "★ STAR PASS — " + theme.name().toUpperCase(Locale.ROOT);
        GuiRenderUtils.drawText(extractor, this.font, title, px + 14, py + 10, accent, true);

        String dates = StarPassTheme.formatDateRange(ym) + "  •  " + StarPassTheme.countdownLabel(ym);
        GuiRenderUtils.drawText(extractor, this.font, dates, px + 14, py + 23, 0xFF94A3B8, false);

        // Top-Right Action Controls
        int closeW = 50;
        int closeX = px + pw - closeW - 10;
        int topBtnY = py + 10;
        int btnH = 20;
        boolean closeHov = isHovered(mouseX, mouseY, closeX, topBtnY, closeW, btnH);
        GuiRenderUtils.fillRoundedRect(extractor, closeX, topBtnY, closeW, btnH, 5, closeHov ? 0x44EF4444 : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, closeX, topBtnY, closeW, btnH, 5, closeHov ? 0xFFF87171 : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "Close", closeX + closeW / 2, topBtnY + 6, closeHov ? 0xFFFCA5A5 : 0xFFE2E8F0);

        String coinLabel = String.format(Locale.ROOT, "🪙 %,d", coins);
        int coinW = this.font.width(coinLabel) + 14;
        int coinX = closeX - coinW - 6;
        GuiRenderUtils.fillRoundedRect(extractor, coinX, topBtnY, coinW, btnH, 5, 0x26FBBF24);
        GuiRenderUtils.drawRoundedOutline(extractor, coinX, topBtnY, coinW, btnH, 5, 0x99FBBF24);
        GuiRenderUtils.drawCenteredText(extractor, this.font, coinLabel, coinX + coinW / 2, topBtnY + 6, 0xFFFDE68A);

        String premLabel = rankFreePrem ? "★ PREMIUM (RANK)" : (premActive ? "★ PREMIUM ACTIVE" : "Unlock Premium (1,000 🪙)");
        int premW = this.font.width(premLabel) + 14;
        int premX = coinX - premW - 6;
        boolean premHov = !premActive && isHovered(mouseX, mouseY, premX, topBtnY, premW, btnH);
        int premBg = premActive ? 0x2834D399 : (premHov ? 0x55FBBF24 : 0x28FBBF24);
        int premBorder = premActive ? 0xFF34D399 : 0xFFFBBF24;
        GuiRenderUtils.fillRoundedRect(extractor, premX, topBtnY, premW, btnH, 5, premBg);
        GuiRenderUtils.drawRoundedOutline(extractor, premX, topBtnY, premW, btnH, 5, premBorder);
        GuiRenderUtils.drawCenteredText(extractor, this.font, premLabel, premX + premW / 2, topBtnY + 6,
                premActive ? 0xFF6EE7B7 : 0xFFFDE68A);

        // Progress Bar (Tier + XP + Claim All + Tier Skip)
        int progX = px + 14;
        int progY = py + 41;
        String claimLabel = claimable > 0 ? "Claim All (" + claimable + ")" : "All Claimed";
        int claimW = this.font.width(claimLabel) + 14;
        int claimX = px + pw - claimW - 10;
        boolean claimHov = claimable > 0 && isHovered(mouseX, mouseY, claimX, progY - 2, claimW, 18);
        GuiRenderUtils.fillRoundedRect(extractor, claimX, progY - 2, claimW, 18, 4,
                claimable > 0 ? (claimHov ? 0x5534D399 : 0x3034D399) : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, claimX, progY - 2, claimW, 18, 4,
                claimable > 0 ? 0xFF34D399 : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, claimLabel, claimX + claimW / 2, progY + 3,
                claimable > 0 ? 0xFFFFFFFF : 0xFF64748B);

        String skipLabel = "+1 Tier (150 🪙)";
        int skipW = this.font.width(skipLabel) + 12;
        int skipX = claimX - skipW - 6;
        boolean skipHov = curTier < StarPassManager.MAX_TIER && isHovered(mouseX, mouseY, skipX, progY - 2, skipW, 18);
        GuiRenderUtils.fillRoundedRect(extractor, skipX, progY - 2, skipW, 18, 4,
                skipHov ? surfaceHover : surface);
        GuiRenderUtils.drawRoundedOutline(extractor, skipX, progY - 2, skipW, 18, 4,
                skipHov ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, skipLabel, skipX + skipW / 2, progY + 3,
                curTier < StarPassManager.MAX_TIER ? 0xFFE2E8F0 : 0xFF64748B);

        String tierText = "Tier " + curTier + " / " + StarPassManager.MAX_TIER;
        GuiRenderUtils.drawText(extractor, this.font, tierText, progX, progY + 2, 0xFFF8FAFC, true);
        int barX = progX + this.font.width(tierText) + 10;
        int barW = Math.max(90, skipX - barX - 68);
        int barY = progY + 4;
        int barH = 7;
        GuiRenderUtils.fillRoundedRect(extractor, barX, barY, barW, barH, 3, surface);
        float fillFrac = curTier >= StarPassManager.MAX_TIER ? 1.0f : (float) curTierXp / StarPassManager.XP_PER_TIER;
        int fillW = Math.max(4, Math.round(barW * Math.clamp(fillFrac, 0.0f, 1.0f)));
        if (curTierXp > 0 || curTier >= StarPassManager.MAX_TIER) {
            GuiRenderUtils.fillRoundedRect(extractor, barX, barY, fillW, barH, 3, accent);
        }
        String xpTxt = curTier >= StarPassManager.MAX_TIER ? "MAX" : (curTierXp + "/" + StarPassManager.XP_PER_TIER + " XP");
        GuiRenderUtils.drawText(extractor, this.font, xpTxt, barX + barW + 8, progY + 2, 0xFF94A3B8, false);

        // 2. Sub-Tab Strip ([Rewards 1-50] [Quests]) + Status Toast
        int tabY = py + bannerH + 8;
        int tabH = 22;
        int tab1X = px + 14;
        int tab1W = 128;
        int tab2X = tab1X + tab1W + 6;
        int tab2W = 132;

        boolean t1Hov = isHovered(mouseX, mouseY, tab1X, tabY, tab1W, tabH);
        GuiRenderUtils.fillRoundedRect(extractor, tab1X, tabY, tab1W, tabH, 5,
                !showQuestsTab ? (0x35000000 | (accent & 0x00FFFFFF)) : (t1Hov ? surfaceHover : surface));
        GuiRenderUtils.drawRoundedOutline(extractor, tab1X, tabY, tab1W, tabH, 5, !showQuestsTab ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "🎁 Rewards (1-50)", tab1X + tab1W / 2, tabY + 7,
                !showQuestsTab ? 0xFFFFFFFF : 0xFF94A3B8);

        boolean t2Hov = isHovered(mouseX, mouseY, tab2X, tabY, tab2W, tabH);
        GuiRenderUtils.fillRoundedRect(extractor, tab2X, tabY, tab2W, tabH, 5,
                showQuestsTab ? (0x35000000 | (accent & 0x00FFFFFF)) : (t2Hov ? surfaceHover : surface));
        GuiRenderUtils.drawRoundedOutline(extractor, tab2X, tabY, tab2W, tabH, 5, showQuestsTab ? accent : border);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "📋 Quests & Stats", tab2X + tab2W / 2, tabY + 7,
                showQuestsTab ? 0xFFFFFFFF : 0xFF94A3B8);

        String notice = (System.currentTimeMillis() < feedbackExpireMs && !feedbackMsg.isEmpty())
                ? feedbackMsg
                : (state.lastRolloverSummary != null && !state.lastRolloverSummary.isBlank() ? state.lastRolloverSummary : theme.subtitle());
        int noticeX = tab2X + tab2W + 10;
        GuiRenderUtils.drawText(extractor, this.font,
                GuiRenderUtils.truncate(this.font, notice, Math.max(40, px + pw - noticeX - 12)),
                noticeX, tabY + 7, 0xFFCBD5E1, false);

        // 3. Body Viewport
        int bodyX = px + 14;
        int bodyY = tabY + tabH + 8;
        int bodyW = pw - 28;
        int bodyH = ph - (bodyY - py) - 24;

        if (!showQuestsTab) {
            renderTrackView(extractor, bodyX, bodyY, bodyW, bodyH, tiers, state, curTier, premActive,
                    accent, bgDark, surface, surfaceHover, border, mouseX, mouseY);
        } else {
            renderQuestsView(extractor, bodyX, bodyY, bodyW, bodyH, state.quests,
                    accent, bgDark, surface, border, mouseX, mouseY);
        }

        // Bottom hint
        String hint = !showQuestsTab
                ? "Scroll horizontally (Mouse Wheel) • Click Unlocked Rewards to Claim • Premium unlocks 50 exclusive items + Tier 50 Mythic Cape"
                : "Scroll Mouse Wheel • Quests track live deltas from stats.json across Singleplayer & Multiplayer worlds";
        GuiRenderUtils.drawCenteredText(extractor, this.font,
                GuiRenderUtils.truncate(this.font, hint, pw - 24),
                px + pw / 2, py + ph - 14, 0xFF64748B);
    }

    private void renderTrackView(GuiGraphicsExtractor extractor, int x, int y, int w, int h,
                                 List<PassTier> tiers, PassAccountState state, int curTier, boolean premActive,
                                 int accent, int bgDark, int surface, int surfaceHover, int border,
                                 int mouseX, int mouseY) {
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 7, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 7, border);

        int labelColW = 66;
        int trackX = x + labelColW;
        int trackW = w - labelColW - 6;

        int tierHeaderH = 22;
        int rowGap = 6;
        int rowH = Math.max(76, (h - tierHeaderH - rowGap * 3 - 8) / 2);
        int freeRowY = y + tierHeaderH + 4;
        int premRowY = freeRowY + rowH + rowGap;

        GuiRenderUtils.drawText(extractor, this.font, "TIER", x + 10, y + 7, 0xFF64748B, false);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "FREE", x + labelColW / 2, freeRowY + rowH / 2 - 4, 0xFFCBD5E1);
        GuiRenderUtils.drawCenteredText(extractor, this.font, "PREMIUM", x + labelColW / 2, premRowY + rowH / 2 - 4, 0xFFFBBF24);

        int totalW = tiers.size() * (TIER_COL_W + TIER_COL_GAP);
        double maxScroll = Math.max(0.0, totalW - trackW + 8);
        trackScroll = Math.clamp(trackScroll, 0.0, maxScroll);

        extractor.enableScissor(trackX, y + 2, trackX + trackW, y + h - 2);
        for (int i = 0; i < tiers.size(); i++) {
            PassTier pt = tiers.get(i);
            int colX = (int) Math.round(trackX + 4 + i * (TIER_COL_W + TIER_COL_GAP) - trackScroll);
            if (colX + TIER_COL_W < trackX || colX > trackX + trackW) continue;

            boolean reached = pt.tier() <= curTier;
            GuiRenderUtils.fillRoundedRect(extractor, colX, y + 4, TIER_COL_W, 16, 4,
                    reached ? (0x38000000 | (accent & 0x00FFFFFF)) : surface);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "Tier " + pt.tier(),
                    colX + TIER_COL_W / 2, y + 8, reached ? 0xFFFFFFFF : 0xFF64748B);

            drawRewardCell(extractor, colX, freeRowY, TIER_COL_W, rowH, pt.freeReward(),
                    reached, true, state.claimedFreeTiers.contains(pt.tier()),
                    accent, surface, surfaceHover, border, mouseX, mouseY);
            drawRewardCell(extractor, colX, premRowY, TIER_COL_W, rowH, pt.premiumReward(),
                    reached, premActive, state.claimedPremiumTiers.contains(pt.tier()),
                    0xFFFBBF24, surface, surfaceHover, border, mouseX, mouseY);
        }
        extractor.disableScissor();
    }

    private void drawRewardCell(GuiGraphicsExtractor extractor, int x, int y, int w, int h, PassReward reward,
                                boolean reached, boolean trackUnlocked, boolean claimed,
                                int accent, int surface, int surfaceHover, int border,
                                int mouseX, int mouseY) {
        if (reward == null) {
            GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 5, 0x400F172A);
            GuiRenderUtils.drawCenteredText(extractor, this.font, "—", x + w / 2, y + h / 2 - 4, 0xFF475569);
            return;
        }
        boolean canClaim = reached && trackUnlocked && !claimed;
        boolean hov = isHovered(mouseX, mouseY, x, y, w, h);
        int bg = claimed ? 0x2234D399 : (canClaim ? (hov ? 0x45000000 | (accent & 0x00FFFFFF) : 0x28000000 | (accent & 0x00FFFFFF)) : surface);
        int outline = claimed ? 0xFF34D399 : (canClaim ? accent : border);
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 5, bg);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 5, outline);

        GuiRenderUtils.drawCenteredText(extractor, this.font, reward.icon(), x + w / 2, y + 10, 0xFFFFFFFF);
        String line = GuiRenderUtils.truncate(this.font, reward.label(), w - 10);
        GuiRenderUtils.drawCenteredText(extractor, this.font, line, x + w / 2, y + 26, 0xFFE2E8F0);

        String status;
        int statusCol;
        if (claimed) {
            status = "✓ Claimed";
            statusCol = 0xFF34D399;
        } else if (!trackUnlocked) {
            status = "🔒 Premium";
            statusCol = 0xFFF59E0B;
        } else if (reached) {
            status = hov ? "CLICK TO CLAIM" : "Claim";
            statusCol = 0xFFFFFFFF;
        } else {
            status = "Locked";
            statusCol = 0xFF64748B;
        }
        GuiRenderUtils.fillRoundedRect(extractor, x + 6, y + h - 22, w - 12, 16, 4,
                canClaim ? accent : 0x550F172A);
        GuiRenderUtils.drawCenteredText(extractor, this.font, status, x + w / 2, y + h - 18,
                canClaim ? 0xFF090D16 : statusCol);
    }

    private void renderQuestsView(GuiGraphicsExtractor extractor, int x, int y, int w, int h,
                                  List<PassQuest> quests, int accent, int bgDark, int surface, int border,
                                  int mouseX, int mouseY) {
        GuiRenderUtils.fillRoundedRect(extractor, x, y, w, h, 7, bgDark);
        GuiRenderUtils.drawRoundedOutline(extractor, x, y, w, h, 7, border);

        int rowH = 44;
        int gap = 6;
        int totalH = quests.size() * (rowH + gap) + 8;
        double maxScroll = Math.max(0.0, totalH - h + 8);
        questScroll = Math.clamp(questScroll, 0.0, maxScroll);

        extractor.enableScissor(x + 2, y + 2, x + w - 2, y + h - 2);
        for (int i = 0; i < quests.size(); i++) {
            PassQuest q = quests.get(i);
            int qy = (int) Math.round(y + 8 + i * (rowH + gap) - questScroll);
            if (qy + rowH < y || qy > y + h) continue;
            int qx = x + 8;
            int qw = w - 16;

            int cadCol = switch (q.cadence) {
                case DAILY -> 0xFF38BDF8;
                case WEEKLY -> 0xFFA855F7;
                case MONTHLY -> 0xFFFBBF24;
            };
            GuiRenderUtils.fillRoundedRect(extractor, qx, qy, qw, rowH, 5, q.completed ? 0x2034D399 : surface);
            GuiRenderUtils.drawRoundedOutline(extractor, qx, qy, qw, rowH, 5, q.completed ? 0xFF34D399 : border);

            String tag = q.cadence.label.toUpperCase(Locale.ROOT);
            int tagW = this.font.width(tag) + 10;
            GuiRenderUtils.fillRoundedRect(extractor, qx + 8, qy + 7, tagW, 13, 3, 0x26000000 | (cadCol & 0x00FFFFFF));
            GuiRenderUtils.drawCenteredText(extractor, this.font, tag, qx + 8 + tagW / 2, qy + 9, cadCol);

            GuiRenderUtils.drawText(extractor, this.font, q.title, qx + 14 + tagW, qy + 9,
                    q.completed ? 0xFF6EE7B7 : 0xFFF8FAFC, true);

            String xpTxt = q.completed ? "✓ +" + q.xpReward + " XP" : ("+" + q.xpReward + " XP");
            GuiRenderUtils.drawText(extractor, this.font, xpTxt, qx + qw - this.font.width(xpTxt) - 10, qy + 9,
                    q.completed ? 0xFF34D399 : 0xFFFDE68A, true);

            int barX = qx + 8;
            int barY = qy + 26;
            int barW = qw - 110;
            GuiRenderUtils.fillRoundedRect(extractor, barX, barY, barW, 8, 3, bgDark);
            int fillW = Math.round(barW * q.getProgressRatio());
            if (fillW > 0) {
                GuiRenderUtils.fillRoundedRect(extractor, barX, barY, fillW, 8, 3, q.completed ? 0xFF34D399 : cadCol);
            }
            String progTxt = formatQuestProg(q);
            GuiRenderUtils.drawText(extractor, this.font, progTxt, barX + barW + 8, barY, 0xFF94A3B8, false);
        }
        extractor.disableScissor();
    }

    private static String formatQuestProg(PassQuest q) {
        if ("multiplayerTimeSec".equals(q.statKey) || "playtimeSec".equals(q.statKey)) {
            long pm = q.getProgress() / 60L;
            long tm = q.targetDelta / 60L;
            return pm + " / " + tm + " min";
        }
        return q.getProgress() + " / " + q.targetDelta;
    }

    @Override
    //? if >=26.4 {
    /*
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int button = event.button();
    */
    //?} else {
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();
        int button = event.button();
    //?}
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            StarPassManager mgr = StarPassManager.getInstance();
            PassAccountState state = mgr.getActiveState();
            YearMonth ym = YearMonth.now();
            List<PassTier> tiers = mgr.getTiersForCurrentSeason();
            boolean premActive = mgr.isPremiumActive(state);
            long coins = CosmeticEconomyManager.getInstance().getActiveBalance();

            int pw = panelW();
            int ph = panelH();
            int px = (this.width - pw) / 2;
            int py = (this.height - ph) / 2;
            int bannerH = 66;

            int closeW = 50;
            int closeX = px + pw - closeW - 10;
            int topBtnY = py + 10;
            int btnH = 20;
            if (isHovered(mx, my, closeX, topBtnY, closeW, btnH)) {
                playClick();
                this.minecraft.gui.setScreen(this.parent);
                return true;
            }

            String coinLabel = String.format(Locale.ROOT, "🪙 %,d", coins);
            int coinW = this.font.width(coinLabel) + 14;
            int coinX = closeX - coinW - 6;

            boolean rankFreePrem = mgr.hasRankPremiumUnlocked();
            String premLabel = rankFreePrem ? "★ PREMIUM (RANK)" : (premActive ? "★ PREMIUM ACTIVE" : "Unlock Premium (1,000 🪙)");
            int premW = this.font.width(premLabel) + 14;
            int premX = coinX - premW - 6;
            if (!premActive && isHovered(mx, my, premX, topBtnY, premW, btnH)) {
                playClick();
                setFeedback(mgr.buyPremiumPass());
                return true;
            }

            int progY = py + 41;
            int claimable = mgr.countClaimableRewards(state);
            String claimLabel = claimable > 0 ? "Claim All (" + claimable + ")" : "All Claimed";
            int claimW = this.font.width(claimLabel) + 14;
            int claimX = px + pw - claimW - 10;
            if (claimable > 0 && isHovered(mx, my, claimX, progY - 2, claimW, 18)) {
                playClick();
                int count = mgr.claimAllAvailable();
                setFeedback(count > 0 ? "Claimed " + count + " Star Pass reward(s)!" : "Nothing ready to claim.");
                return true;
            }

            String skipLabel = "+1 Tier (150 🪙)";
            int skipW = this.font.width(skipLabel) + 12;
            int skipX = claimX - skipW - 6;
            if (isHovered(mx, my, skipX, progY - 2, skipW, 18)) {
                playClick();
                setFeedback(mgr.buyTierSkip());
                return true;
            }

            int tabY = py + bannerH + 8;
            int tabH = 22;
            int tab1X = px + 14;
            int tab1W = 128;
            int tab2X = tab1X + tab1W + 6;
            int tab2W = 132;
            if (isHovered(mx, my, tab1X, tabY, tab1W, tabH)) {
                playClick();
                this.showQuestsTab = false;
                return true;
            }
            if (isHovered(mx, my, tab2X, tabY, tab2W, tabH)) {
                playClick();
                this.showQuestsTab = true;
                return true;
            }

            if (!showQuestsTab) {
                int bodyX = px + 14;
                int bodyY = tabY + tabH + 8;
                int bodyW = pw - 28;
                int bodyH = ph - (bodyY - py) - 24;
                int labelColW = 66;
                int trackX = bodyX + labelColW;
                int trackW = bodyW - labelColW - 6;
                int tierHeaderH = 22;
                int rowGap = 6;
                int rowH = Math.max(76, (bodyH - tierHeaderH - rowGap * 3 - 8) / 2);
                int freeRowY = bodyY + tierHeaderH + 4;
                int premRowY = freeRowY + rowH + rowGap;

                if (isHovered(mx, my, trackX, bodyY, trackW, bodyH)) {
                    for (int i = 0; i < tiers.size(); i++) {
                        PassTier pt = tiers.get(i);
                        int colX = (int) Math.round(trackX + 4 + i * (TIER_COL_W + TIER_COL_GAP) - trackScroll);
                        if (colX + TIER_COL_W < trackX || colX > trackX + trackW) continue;
                        if (pt.freeReward() != null && isHovered(mx, my, colX, freeRowY, TIER_COL_W, rowH)) {
                            playClick();
                            setFeedback(mgr.claimReward(pt.tier(), false));
                            return true;
                        }
                        if (pt.premiumReward() != null && isHovered(mx, my, colX, premRowY, TIER_COL_W, rowH)) {
                            playClick();
                            setFeedback(mgr.claimReward(pt.tier(), true));
                            return true;
                        }
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (!showQuestsTab) {
            double delta = scrollX != 0.0 ? -scrollX * 36.0 : -scrollY * 42.0;
            this.trackScroll += delta;
        } else {
            this.questScroll = Math.max(0.0, this.questScroll - scrollY * 28.0);
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (key == InputConstants.KEY_ESCAPE) {
            this.minecraft.gui.setScreen(this.parent);
            return true;
        }
        return super.keyPressed(event);
    }

    private void playClick() {
        this.minecraft.getSoundManager().play(SoundCompat.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    private static boolean isHovered(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx <= x + w && my >= y && my <= y + h;
    }
}
