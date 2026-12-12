# Star Client v0.23

> Welcome to Star Client **v0.23**! Featuring **Minecraft 26.2, 26.3 & 26.4** support, **Dual Full & Lite (Fair-Play) Builds**, the **Monthly Seasonal Star Pass (50 Tiers + Quests)**, **Name & TAB Badges**, the **Crash Doctor**, and major **Desktop Launcher** upgrades.

---

## What's New

### Dual Editions: Star Client Full & Lite (Fair-Play)
- [NEW] **Compile-Time Fair-Play Split (`Full` + `Lite`)**: Every Stonecutter build now produces both **Star Client Full** (`starclient`) and **Star Client Lite** (`starclient_lite`), stripping all `23` cheat/automation modules and their mixins at compile time for competitive fair-play servers.
- [NEW] **Lite Fair-Play UI & Launcher Switcher**: Displays a **🛡 Lite** badge on the Title Screen & ClickGUI, hides the `Cheats` category cleanly, shows the real mod version (`0.23+mc26.x`), and switches per profile in the Desktop Launcher.

### Monthly Seasonal Star Pass (50 Tiers + Quests)
- [NEW] **Monthly Calendar Seasons & 12 Themes**: Seasons run strictly from the **1st to the last day of each month** (`01.MM.YYYY - DD.MM.YYYY`), cycling through **12 themes** (*Astral Dawn*, *Frostfall*, *Solstice Blaze*, etc.) with countdowns and automatic month-end reward rollover.
- [NEW] **50-Tier Free & Premium Tracks (`★ Star Pass`)**: Progress `500 XP/tier` to unlock Star Coins, Badges, Cosmetics, and **4 seasonal Mythic animated capes**. Unlock Premium for **`1,000 🪙/month`** (or free for `>= Premium` ranks), plus `Claim All` & `+1 Tier Skip (150 🪙)`.
- [NEW] **Stat-Driven Quests (`stats.json` + `criticalHits`)**: Daily (midnight reset), Weekly (Monday reset), and Monthly quests track blocks mined/placed, items crafted, mobs defeated, distance traveled, multiplayer playtime, and **critical hits** in Singleplayer & Multiplayer.

### New Cosmetic Type: Name & TAB Badges
- [NEW] **16 Pixel-Art Name Badges (`🏅 Badges`)**: Equip bitmap icons (*Royal Crown*, *Storm Bolt*, *Frostfall Crystal*, *Verified Seal*, *Founders OG*, *Astral Nova*, *Staff Crest*, etc.) rendered **behind** your name in TAB and Nametags while keeping your rank `⭐` in front, synced with the Desktop Launcher & Website.

### In-Game & Launcher Crash Doctor & MC 26.2–26.4 Support
- [NEW] **Crash Doctor (`CrashDoctorScreen` & Launcher Modal)**: Explains game crashes, RAM OOMs, DLSS mismatches, and Mixin conflicts in plain English with one-click **`Disable <Module/Mod>`**, **`Increase RAM`**, and **`Open latest.log`**.
- [FIX] **MC 26.3 & 26.4 Compatibility + Fixes**: Fixed `OptionsScreen` / `extractRenderState` rendering, `OverlayTexture` reload crash, `LevelLoadingScreen` input buffer bounds crash, `EquipmentLayerRendererMixin`, and Lite version badge detection.

---

### Previous Highlights (v0.21)
- **Singleplayer & Multiplayer Glassmorphic Browsers**: Folders, **★ Pins**, Notes, ping/TPS sparklines, **`⚡ Quick Test`** worlds, **Server-Freeze Guard**, and **`Vanilla View` / `✦ Star View`**.
- **Performance Engine 4.0 & Smart World Engine (4.5)**: **Seamless Render Distance**, **Frame-Time Governor**, **Micro-Stutter Shield**, **Bottleneck HUD**, **Fast World-Entry**, and **Startup Optimizer**.

---

## Shortcuts & Controls
- Press `Right Shift` to open the **ClickGUI** menu.
- Click **`★ Pass`** on the Main Menu, Cosmetics Studio, or Settings to open the **Star Pass**.
- Use the **HUD Editor** button to drag, snap, and scroll-scale your **33** HUD widgets on screen.
- Press `;` for **Lag Inspector & Client Profiler**, `'` for **Mob Cap & Spheres**, `M` for **World Map**, and `X` for **Storage Finder**.
- Press `ESC` or click the close button to exit this changelog.
