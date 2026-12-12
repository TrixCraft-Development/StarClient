# Star Client v0.23

> Welcome to Star Client **v0.23**! Featuring **Multi-Version support (Minecraft 26.2, 26.3 & 26.4)**, **Dual Full & Lite (Fair-Play) Build Editions**, the **Monthly Seasonal Star Pass (50 Tiers + live stat Quests)**, **Name & TAB Badges**, the **In-Game & Launcher Crash Doctor**, and major **Star Client Desktop Launcher** upgrades.

---

## What's New

### Dual Build Editions: Star Client Full & Star Client Lite (Fair-Play)
- [NEW] **Compile-Time Split Builds (`StarClient-Full` & `StarClient-Lite`)**: Every build (`chiseledBuild` / `build`) now compiles both **Star Client Full** (`starclient`) and **Star Client Lite** (`starclient_lite` — Fair-Play edition with all `23` cheat/automation modules and their mixins completely stripped at compile time for competitive servers).
- [NEW] **Lite Fair-Play Identity & Launcher Toggle**: Lite builds display a **🛡 Lite** pill on the Title Screen & ClickGUI, hide the `Cheats` category cleanly, resolve the real Fabric mod version (`0.23+mc26.x`), and can be toggled per profile directly in the Desktop Launcher (`Home` & `Profiles`).

### Monthly Seasonal Star Pass (50 Tiers + Quests)
- [NEW] **Calendar-Month Seasons & 12 Themes**: Seasons run strictly from the **1st through the last day of every month** (e.g. `01.12.2026 - 31.12.2026`), automatically rotating across **12 seasonal themes** (*Astral Dawn*, *Frostfall*, *Solstice Blaze*, etc.) with live countdown timers and month-end auto-grant rollover for earned unclaimed rewards.
- [NEW] **50-Tier Free & Premium Track**: Earn `500 XP` per tier, unlock Premium for **`1,000 Star Coins/month`** (automatically unlocked for `>= Premium` ranks), claim retroactively or use `Claim All` / `+1 Tier Skip (150 🪙)`, and earn **4 new seasonal Mythic animated capes** (*Frostfall Aurora*, *Astral Nova*, *Solstice Flare*, *Phantom Eclipse*).
- [NEW] **Live `stats.json` Quests (`StarPassScreen` & Launcher `Star Pass` Tab)**: **Daily** (midnight reset), **Weekly** (Monday reset), and **Monthly** quests track live `stats.json` deltas (`blocksMined`, `blocksPlaced`, `itemsCrafted`, `mobKills`, `blocksTraveled`, `multiplayerTimeSec`) plus newly tracked **`criticalHits`** (`CombatStatsTracker`) across any Singleplayer world or Multiplayer server.

### New Cosmetic Type: Name & TAB Badges
- [NEW] **16 Pixel-Art Name & TAB Badges (`BadgeRegistry`, `badges.png`)**: Unlock and equip 16 custom bitmap icons (*Star Signet*, *Royal Crown*, *Storm Bolt*, *Blaze Ember*, *Prism Diamond*, *Frostfall Crystal*, *Verified Seal*, *Founders OG*, *Astral Nova*, *Staff Crest*, etc.) displayed **behind** your player name in TAB and Nametags while keeping your colored rank `⭐` in front.
- [NEW] **In-Game & Launcher Sync**: Added the **`🏅 Badges`** category + live `"⭐ <Name> <Badge>"` 3D preview to `CosmeticsScreen`, `StarBackendClient` backend sync, and the Desktop Launcher Locker/Shop.

### In-Game & Launcher Crash Doctor
- [NEW] **Plain-English Crash & Mixin Analyzer (`CrashDoctor`, `CrashDoctorScreen`)**: Diagnoses intercepted game crashes, `latest.log`, and `crash-reports/*.txt` (Out-of-Memory RAM issues, Mixin conflicts, DLSS DLL mismatches, Shader/OpenGL errors, missing mods) with one-click **`Disable <Module>`** recovery in-game and **`🩺 Crash Doctor`** in `Settings`.
- [NEW] **Launcher Crash Doctor Modal (`CrashDoctorModal`)**: Automatically flags crashes on exit or in Console logs with instant **`Disable <Mod>.jar`**, **`Increase RAM`**, and **`Open Log File`** fixes.

### Multi-Version Support (MC 26.2, 26.3 & 26.4) & Launcher Upgrades
- [NEW] **Stonecutter Multi-Version Support (`26.2`, `26.3`, `26.4`)**: Full compatibility across MC `26.2`, `26.3` (SDL3 input / `OptionsScreen`), and `26.4` (`GuiGraphicsExtractor.extractRenderState` & `screentriangle` post-effect shaders), plus Desktop Launcher **Multi-Instance Support**, **Star Coins Bundles**, **Cosmetic Locker & Shop**, **UI Fullscreen Scaling**, and **Account Rank Badges**.
- [FIX] Resolved `26.3`/`26.4` `OverlayTexture` crash (`Destination texture is closed`), `LevelLoadingScreen` `IndexOutOfBoundsException`, `EquipmentLayerRendererMixin` injection descriptor, and Lite `vStable` version string fallback.

---

### Previous Highlights (v0.21 & v0.18)
- **v0.21 — Singleplayer & Multiplayer Overhauls & Performance Engine 4.0 / 4.5**: Custom Glassmorphic Singleplayer & Multiplayer Browsers with folders, pins & notes, **Connection Health & Server-Freeze Guard**, Smart `Auto Reconnect` & `Tab`, **Seamless Render Distance**, **Frame-Time Governor**, **Micro-Stutter Shield**, **Smart World Engine**, and **Startup Optimizer**.
- **v0.18 — Performance Engine 3.0, Star Coins & Survival Tools**: **FSR 1.0 / CAS Sharp / Vulkan DLSS**, **Star Coins (`🪙`)** wallet & **Website Sync**, 82+ official capes, **Client Profiler**, **Mob Cap & Spheres (`'`)**, **Death History (`]`)**, and **Loom Designer**.

---

## Shortcuts & Controls
- Press `Right Shift` to open the **ClickGUI** menu.
- Click **`★ Pass`** on the Main Menu, Cosmetics Studio, or Settings to open the **Star Pass**.
- Use the **HUD Editor** button to drag, snap, and scroll-scale your **33** HUD widgets on screen.
- Press `;` to open **Lag Inspector & Client Profiler**, `'` to pin **Mob Cap & Spheres**, `M` for **World Map**, `X` for **Storage Finder**, `]` for **Death History**, and `[` for **Sign Templates**.
- Press `ESC` or click the close button to exit this changelog.

> Star Client is continuously improving. Have feedback or suggestions? Feel free to share them!
