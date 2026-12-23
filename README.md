# ⭐ Star Client

![Minecraft 26.2-26.4](https://img.shields.io/badge/Minecraft-26.2%20--%2026.4-34D399?style=for-the-badge&logo=minecraft&logoColor=white)
![Fabric](https://img.shields.io/badge/Mod%20Loader-Fabric%200.19.5%2B-38BDF8?style=for-the-badge)
![Java 25](https://img.shields.io/badge/Java-25-F59E0B?style=for-the-badge&logo=openjdk&logoColor=white)
![Version](https://img.shields.io/badge/Version-v0.26-A78BFA?style=for-the-badge)
![Editions](https://img.shields.io/badge/Editions-Full%20%7C%20Lite%20Fair--Play-10B981?style=for-the-badge)
![License](https://img.shields.io/badge/License-MIT-64748B?style=for-the-badge)

**Star Client** is a modern, high-performance modular Minecraft client built on **Fabric** for **Minecraft 26.2, 26.3, and 26.4 (Java 25)** via **Stonecutter** by **TrixCraft Development**. It ships as both **Star Client Full** and a compile-time-stripped **Star Client Lite (Fair-Play)** build with **0 cheat classes or mixins**, alongside a **Next-Gen HUD Editor & Custom Variable Text HUD**, an **Upgraded Chat Suite** (dynamic **Chat Tabs**, **Chat Heads**, **Chat Peek**, **Screenshot Hover Previews**), a **15×15 Crosshair Painter with Weapon Auto-Switch & Melee/Ranged Hitmarkers**, a **Unified In-Game Mod Config Hub (`Mods` Tab)**, a **Theme Engine & Custom Font Studio (`STAR-THEME:` Share Codes)**, a **Live Multiplayer Social Hub** (remote cosmetics, **3D Emote Wheel**, cross-server DMs, shared pings & **1-click Singleplayer World Hosting**), a **Monthly Seasonal Star Pass (50 Tiers + live stat Quests)**, **Name & TAB Badges**, an **In-Game & Launcher Crash Doctor**, the **Star Client Desktop Launcher** with multi-instance profile support, **132 customizable modules**, **39 draggable HUD widgets**, **Performance Engine 4.0 & Smart World Engine (4.5)**, custom **Singleplayer & Multiplayer Glassmorphic Browsers**, a **Star Coins (`🪙`)** economy synced across Launcher, Game & Website, an **In-Game Screenshot Gallery**, and **Saved Loadout Profiles** — while remaining compatible with Sodium, Distant Horizons, Iris, ViaFabricPlus, and standard Fabric mods.

---

## 📑 Table of Contents

1. [Key Highlights](#-key-highlights)
2. [Core Client Systems](#-core-client-systems)
   - [Glassmorphic ClickGUI & HUD Editor](#1-glassmorphic-clickgui--hud-editor)
   - [Custom Saved Profiles & Auto-Linking](#2-custom-saved-profiles--auto-linking)
   - [Cosmetics Studio, Badges & Website Store Sync](#3-cosmetics-studio-badges-star-coins--website-store-sync)
   - [Client Statistics Dashboard & Yearly Rewind](#4-client-statistics-dashboard--yearly-rewind)
   - [Account Manager, Custom Main Menu, Screenshot Gallery & Quick Server Switcher](#5-account-manager-custom-main-menu-screenshot-gallery--quick-server-switcher)
   - [Monthly Seasonal Star Pass & Quests](#6-monthly-seasonal-star-pass-50-tiers--quests)
   - [In-Game & Launcher Crash Doctor](#7-in-game--launcher-crash-doctor)
   - [Star Client Full vs. Lite & Desktop Launcher](#8-star-client-full-vs-lite--desktop-launcher)
   - [Unified In-Game Mod Config Hub (`Mods` Tab)](#9-unified-in-game-mod-config-hub-mods-tab)
   - [Theme Engine, Custom Fonts & `STAR-THEME:` Share Codes](#10-theme-engine-custom-fonts--star-theme-share-codes)
   - [Live Multiplayer Social Hub, 3D Emotes & 1-Click World Hosting](#11-live-multiplayer-social-hub-3d-emotes--1-click-world-hosting)
3. [General Client Settings (`Settings` Tab)](#-general-client-settings-settings-tab)
4. [Complete Modules & Settings Reference (132 Modules)](#-complete-modules--settings-reference-132-modules)
   - [🗡 Combat (7 Modules)](#-combat-7-modules)
   - [🎨 UI & Visuals (37 Modules)](#-ui--visuals-37-modules)
   - [👁 Render (15 Modules)](#-render-15-modules)
   - [🛡 Player (22 Modules)](#-player-22-modules)
   - [🚀 Movement (3 Modules)](#-movement-3-modules)
   - [🌍 World (21 Modules)](#-world-21-modules)
   - [🖥 Server (11 Modules)](#-server-11-modules)
   - [⚔ Cheats (16 Modules — Full Only)](#-cheats-16-modules)
5. [Default Keybinds](#-default-keybinds)
6. [Installation & Building from Source](#-installation--building-from-source)
7. [Configuration & Storage](#-configuration--storage)

---

## ✨ Key Highlights

- **Multi-Version & Dual Edition Builds (`Full` + `Lite`)**: Stonecutter compiles both **Star Client Full** (`starclient`) and **Star Client Lite** (`starclient_lite` — Fair-Play edition with 23 cheat/automation modules and cheat mixins stripped at compile time) for **MC 26.2, 26.3, and 26.4**.
- **Next-Gen HUD Editor, Custom Text HUD, Chat Suite & Crosshair Studio**: 6 draggable variable-text HUD cards with direct **`Move Card`** mode, widget grouping with merged backgrounds, per-widget `F3`/`Tab`/`Chat`/`Combat Only` visibility rules, adaptive **Chat Tabs**, inline **Chat Heads**, **Chat Peek**, **Screenshot Hover Previews**, a `15×15` **Crosshair Painter** (`STAR-XHAIR:` codes), **Weapon Auto-Switch**, and **Melee & Ranged Hitmarkers**.
- **Unified Mod Config Hub & Theme/Font Studio**: OneConfig-style **`Mods`** tab with reflective third-party config screen launching (no ModMenu required) and built-in `.json`/`.toml`/`.properties`/`.cfg` editor with auto-backups, plus **5 UI/HUD presets**, **bundled & drop-in TTF/OTF fonts**, per-widget overrides, and `STAR-THEME:` share codes.
- **Live Multiplayer Social & 1-Click World Hosting**: Self-hosted WebSocket Social Hub (`/ws/social`) providing real-time remote cosmetics & badges, an 8-slice **3D Emote Wheel (`B`)**, live Friend Presence, cross-server DMs, shared Tactical Pings (`Z`) & Waypoints, and invite-code Singleplayer World Hosting with zero port forwarding.
- **Monthly Seasonal Star Pass (50 Tiers + Quests)**: Calendar-month seasons (`01.MM.YYYY – DD.MM.YYYY`) with 12 cycling themes (*Frostfall*, *Astral Dawn*, *Solstice Blaze*, etc.), 50 Free & Premium tiers (`1,000 🪙` or auto-free for `>= Premium`), Mythic animated Tier 50 capes, month-end auto-grant rollover, and Daily/Weekly/Monthly quests hooked directly into `stats.json` (including `criticalHits`).
- **Name & TAB Badges + 120+ Cosmetics**: Equip **16 crisp pixel-art bitmap Badges** rendered behind your name in TAB & Nametags (preserving your rank-colored `⭐` in front), alongside **82+ official capes**, 4 seasonal Mythic capes, 3D wings, headwear, particle trails, Daily Login Streaks, and Star Coins bundle purchases in both Game & Launcher.
- **In-Game & Launcher Crash Doctor**: Rule-based crash, log, and Mixin conflict analyzer explaining crashes in plain English with one-click **`Disable <Module/Mod>`**, **`Increase RAM`**, and **`Open latest.log`** recovery actions.
- **Star Client Desktop Launcher (`launcher/`)**: Tauri + React desktop launcher with **Multi-Instance Profile Support** (isolated secondary sandboxes), **Full / Lite Edition Switcher**, **Cosmetic Locker, Shop & Star Coins Bundles**, **3D/2D Skin Painter**, **World Editor & Region Map**, **Star Pass Tab**, and live **Crash Doctor** popups.
- **Custom Singleplayer & Multiplayer Overhauls**: Sleek glassmorphic world and server browsers with collapsible folders, drag-and-drop organization, pins, notes, search/filters, quick-continue/rejoin banners, seed bookmarks, friend indicators, and 1-click **`Vanilla View` / `✦ Star View`** switching.
- **Performance Engine 4.0, Smart World Engine (4.5) & Profiler**: Zero-GC internal paths, **Seamless Render Distance** + VRAM cache grace, **Unified Frame-Time Governor**, **Chunk Upload Pacer**, **Micro-Stutter Shield**, **Smart Frame Pacer**, **Smart World Engine**, **Startup Optimizer**, **Dynamic 3D Resolution Scaling**, and live **Client Profiler** + **Bottleneck HUD**.

---

## 🧩 Core Client Systems

### 1. Glassmorphic ClickGUI & HUD Editor
- Open the **ClickGUI** anywhere (Main Menu or In-Game) by pressing **`Right Shift`** (configurable in Minecraft Controls).
- **Search & Favorites**: Instantly filter modules by name or pin favorite modules (`★`) to the top.
- **HUD Editor**:
  - Drag and drop any of the **39 HUD widgets** anywhere on screen (including **6 Custom Text HUD** cards).
  - **Scroll Wheel Scaling**: Hover any widget in the HUD Editor and scroll the mouse wheel to resize it individually (`0.50x` – `2.00x`).
  - **Magnetic Snap Guides**: Automatic horizontal, vertical, and screen-center alignment guides keep your HUD layout pixel-perfect.
  - **Widget Grouping & Visibility Rules**: Multi-select widgets to **`Group Selected`**, toggle **`Merge Group BG`**, **`Ungroup`**, or **`Align Stack Vertical / Horizontal`**. Right-click any widget to configure **`F3 Hide`**, **`Tab Hide`**, **`Chat Hide`**, and **`Combat Only`**, or toggle everything with the optional **`Hide All HUDs`** keybind.
  - **Shared HUD Appearance Settings**: Every HUD widget automatically includes:
    - `Transparent Background` (`Boolean`, default `false`) — Render text/icons cleanly without a card backdrop (also supported on `Tab`, `Scoreboard`, `Boss Bar`, `Chat`, and `Nametags`).
    - `Background Color` (`ColorMode`, default `Dark Blue`) — `Dark Blue`, `Black`, `Charcoal`, `Red`, `Orange`, `Amber`, `Green`, `Teal`, `Blue`, `Indigo`, `Purple`, `Pink`.
    - `Text Color` (`ColorMode`, default `White`) — `White`, `Sky Blue`, `Blue`, `Cyan`, `Green`, `Lime`, `Yellow`, `Orange`, `Red`, `Pink`, `Purple`.

### 2. Custom Saved Profiles & Auto-Linking
Accessible from the **`Profiles`** category or the quick-switcher in the ClickGUI header:
- **Full State Snapshots**: Each profile independently stores enabled modules, all module settings, keybinds, command macros, HUD widget positions & scales, client theme colors, and cosmetic selections.
- **Clipboard Share Codes**: Export any profile to your clipboard as a compressed `STAR-PROFILE:...` string (`📤`) or import a profile in one click (`📥`).
- **Per-Profile Hotkeys**: Bind a dedicated key (`⌨`) to any profile card to swap loadouts instantly in-game.
- **World & Server Auto-Selection**: Link specific Singleplayer worlds or Multiplayer server IPs to a profile so Star Client automatically switches to it when you join.

### 3. Cosmetics Studio, Badges, Star Coins & Website Store Sync
Accessible from the **`Cosmetics`** category (and synced with the Desktop Launcher's **Skin & Cosmetics** tab):
- **Per-Account Star Coins (`🪙`) Economy**: Every Minecraft account starts with free starter cosmetics (*Celestial Star* cape, *Star Signet* & *Fair-Play Aegis* badges) and earns persistent Star Coins (`cosmetic_accounts.json`) via **Daily Login & 7-Day Streak** rewards (`+100` to `+350 🪙/day`) and **Star Pass** progression. Developer/Admin/Owner accounts unlock all cosmetics automatically, and clicking the Star Coins badge opens in-app Coin Bundles.
- **Name & TAB Badges (`🏅 Badges`)**: **16 pixel-art bitmap badges** (`\uE100`–`\uE10F`: *Star Signet*, *Royal Crown*, *Storm Bolt*, *Blaze Ember*, *Prism Diamond*, *Frostfall Crystal*, *Verified Seal*, *Founders OG*, *Astral Nova*, *Staff Crest*, etc.) rendered cleanly **behind** your player name in TAB and Nametags while keeping your rank-colored `⭐` in front, with live `"⭐ <Name> <Badge>"` 3D preview and Backend/Launcher sync.
- **Interactive 3D Try-On Preview**: Drag-to-rotate live player preview in both the Main Menu and In-Game — click any locked item to preview it on your 3D avatar before unlocking.
- **Capes (`120+` Cosmetics Total)**:
  - **Star Client Originals & Seasonal Mythics**: *Celestial Star*, *Galaxy Nebula*, *Cyber Neon*, *Crimson Flame*, *Sakura Blossom*, *Void Abyssal*, *Emerald Matrix*, animated *Chroma Spectrum* & *Cosmic Core*, plus 4 seasonal Star Pass Mythic animated capes (*Frostfall Aurora*, *Astral Nova*, *Solstice Flare*, *Phantom Eclipse*).
  - **82 Official Capes Collection**: Minecon (`2011`–`2016`), *Alpha*, *1 Million*, *Mojang Studios*, *OptiFine* variants, *Lunar* variants, *Developer* capes, *Bug Tracker*, *Realms*, *Cobalt*, *Scrolls*, *Prismarine*, *Turtle*, *Copper*, *Villager Rescue*, and community classics.
- **Cape Physics**: Authentic `1:1` rigid vanilla cape physics or **16-segment fluid Wavey Cape simulation** with adjustable **Wave Speed**, **Wave Amplitude**, and **Atmospheric Wind Sway** toggle (automatically adapts onto Elytra wings).
- **3D Wings, Headwear & Particle Trails**: *Dragon Void*, *Archangel Light*, *Demonic Flame*, *Prismatic Fairy* wings; *Golden Halo*, *Infernal Horns*, *Shinobi Bandana*, *Neko Ears*; and 6 particle trails with `Always` / movement modes.
- **Website & Store Sync (`StarBackendClient`)**: Generate a verified 6-character link code in-game to connect your Minecraft account to the **Star Client Website & Store** (`website/`), automatically syncing web-purchased Star Coins, cosmetic bundles, equipped badges, and ranks into the client.

### 4. Client Statistics Dashboard & Yearly Rewind
Accessible from the **`Stats`** category:
- Tracks lifetime **Singleplayer**, **Multiplayer**, and **Combined** gameplay metrics:
  - Playtime & Menu Time, Client Launches, Unique Active Days, Current & Longest Daily Login Streaks.
  - Player Kills, Mob Kills, Deaths, K/D Ratio, Hearts Lost & Regenerated.
  - Blocks Placed, Blocks Mined, Blocks Traveled, Items Crafted, Items Broken, Food Eaten, Worlds Created/Joined, Servers Joined, and Chat Messages Sent.
- **Rewind of the Year ("Yearly Rewind")**:
  - At the end of the year (or any custom date configured in `RewindManager.java`), players receive an interactive 5-slide animated **Rewind of the Year** story (`Intro & Streaks`, `Playtime Breakdown`, `Combat & Battles`, `World Builder & Explorer`, and `Shareable Summary Card`).
  - Automatically displays a launch popup (`"Your rewind of the year is here. Press below to watch it"`) on first launch during the active Rewind window (`7 days` by default, configurable via `RewindManager.REWIND_DURATION_DAYS`).
  - Includes dedicated **`✨ Rewind`** rewatch buttons in both the **Stats Menu** header and on the **Main Menu** throughout the active Rewind period.

### 5. Account Manager, Custom Main Menu, Screenshot Gallery & Quick Server Switcher
- **In-Game Account Manager**: Switch seamlessly between **Microsoft** accounts and **Offline** accounts without restarting the game, with cached 3D skin avatars.
- **Custom Star Title Screen**: Modern glassmorphic main menu with quick access to Singleplayer, Multiplayer, Cosmetics, Account Switcher, Screenshot Gallery, Changelog viewer, and Settings.
- **In-Game Screenshot Gallery (`📷 Gallery`)**: Accessible from the **Main Menu**, **Pause Menu (`ESC`)**, and **ClickGUI** sidebar. Browse captured screenshots in a responsive thumbnail grid with resolution badges (`720p`, `1080p`, `1440p`, `4K`, `8K`), live filename search, and a fullscreen lightbox viewer with one-click **Copy Image to Clipboard**, **Open File/Folder**, **Rename**, and **Delete**.
- **Custom Multiplayer Browser (`StarMultiplayerScreen`)**: Glassmorphic server browser syncing natively with `servers.dat` (`ServerList`), featuring collapsible **Folders**, **★ Pins**, custom **Notes**, mini ping sparklines, **Last Played Quick-Rejoin**, **Online Friend Badges (`♥`)**, drag-and-drop server/folder organization, parallel async server pinging (ViaFabricPlus compatible), and a 1-click **`Vanilla View` / `✦ Star View`** toggle.
- **Custom Singleplayer Overhaul (`StarSingleplayerScreen`, `StarCreateWorldScreen`, `StarEditWorldScreen`)**: Glassmorphic world browser with collapsible **Folders**, **★ Pins**, **Notes**, search/filters/sorting (`Last Played`, `Name A–Z`, `Disk Size`), **Last Played Quick-Continue**, **`⚡ Quick Test`** Creative Superflat launcher, async **Disk Size & Seed** inspection, 1-click Seed Copy / `.zip` Backup / World Duplication / Info Export, Quick-Start creation templates, **Saved Seed Bookmarks**, and 1-click **`Vanilla View` / `✦ Star View`** switching.
- **Quick Server Switcher (`🌐 Switch Server`)**: Accessible from the **Pause Menu (`ESC`)** and **ClickGUI** sidebar. Opens instantaneously from cached `servers.dat` snapshots (30s TTL) with off-thread file loading, 6-thread parallel DNS/SRV pinging (10s timeout guard), a persistent 48-icon LRU texture cache with async PNG decoding, search + direct IP join, and **1-click** server switching without returning to the Main Menu.
- **Fabric Mod Manager**: Automatically detects and lists all loaded Fabric mods alongside Star Client.

### 6. Monthly Seasonal Star Pass (50 Tiers + Quests)
Accessible from the **Main Menu (`★ Pass`)**, **ClickGUI → Settings (`★ Star Pass`)**, **Cosmetics Studio (`★ Pass`)**, and the Desktop Launcher's **Star Pass** tab:
- **Calendar-Month Seasons**: Strictly runs from the **1st to the last day of every month** (e.g. `01.12.2026 – 31.12.2026`), automatically cycling through **12 monthly themes** (*Astral Dawn*, *Frostfall*, *Solstice Blaze*, etc.) with live countdown timers.
- **50-Tier Free & Premium Tracks**: Advance `500 XP` per tier (`25,000 XP` total) with **Retroactive Claiming**, **`Claim All`**, optional **`+1 Tier Skip` (`150 🪙`)**, and **Month-End Auto-Grant** rollover so earned unclaimed rewards are never lost.
- **Premium Access**: Unlock the full 50-tier Premium track for **`1,000 Star Coins/month`** (or get it **free automatically** with `Premium` rank or higher) to claim seasonal Mythic animated capes, exclusive badges, wings, and Star Coin bundles.
- **Live Stat-Driven Quests**: **Daily** (midnight reset), **Weekly** (Monday reset), and **Monthly** quests hook directly into `stats.json` deltas (`blocksMined`, `blocksPlaced`, `itemsCrafted`, `mobKills`, `criticalHits`, `blocksTraveled`, `multiplayerTimeSec`) so every block mined, item crafted, or crit landed in Singleplayer or Multiplayer counts automatically.

### 7. In-Game & Launcher Crash Doctor
- **Rule-Based Crash & Mixin Analyzer (`CrashDoctor`)**: Automatically inspects intercepted crashes (`Prevent Game Crashes`), `latest.log`, and `crash-reports/*.txt` for Out-of-Memory errors, Mixin target/injection conflicts, DLSS DLL mismatches, OpenGL/Shader errors, incompatible Fabric mods, or faulty Star Client modules.
- **1-Click Recovery**: Click the **Crash Prevented** banner on the Title Screen (or **`🩺 Crash Doctor`** in `Settings`) to read plain-English fixes, inspect the offending mod/module, and apply **`Disable <Module>`** / **`Disable <Mod>.jar`** / **`Increase RAM`** directly.

### 8. Star Client Full vs. Lite & Desktop Launcher
- **Dual Build Editions (`Full` vs. `Lite`)**: Competitive servers ban clients that bundle cheat classes even when modules are disabled. **Star Client Lite** (`StarClient-Lite-*.jar`, mod ID `starclient_lite`) excludes all `23` cheat/automation modules and their mixins at compile time and displays a **🛡 Lite** fair-play badge.
- **Star Client Desktop Launcher (`launcher/`)**: Built with Tauri v2, Rust & React, featuring **Multi-Instance Profile Support** (launch primary profile + isolated secondary sandboxes), **Full / Lite Edition Switcher**, **World Editor & Region Map**, **Skin & Cosmetic Studio**, **Star Pass**, **Hub & Gallery**, **Accounts** (with colored rank star/badges), live **Console & Crash Doctor modal**, and automatic dev-JAR syncing.

### 9. Unified In-Game Mod Config Hub (`Mods` Tab)
Accessible from the **`Mods`** category in ClickGUI:
- **Rich Mod Browser (`ModsViewRenderer`, `FabricModManager`)**: Displays installed Fabric mods with icons, authors, version pills, descriptions, homepage links, live search, **`★ Pinned`** favorites (`pinned_mods.json`), **`⚙ Config`** filter, and a **`Libs`** toggle (hiding Fabric API sub-modules by default).
- **Zero-Dependency Reflective ModMenu Bridge (`ModConfigBridge`)**: Discovers `modmenu` entrypoints via `FabricLoader` reflection to launch third-party config screens (Sodium, Iris, YACL, Cloth Config, Distant Horizons, etc.) even when ModMenu itself is not installed.
- **Built-In Glassmorphic Config File Editor (`ModConfigEditorScreen`)**: In-place editor for `.json`, `.json5`, `.toml`, `.properties`, and `.cfg` files in `.minecraft/config/` with toggles, numeric steppers, inline text fields, search filtering, comment preservation, and automatic `.bak` backup & restore (`config/starclient/mod_config_backups/`).

### 10. Theme Engine, Custom Fonts & `STAR-THEME:` Share Codes
Accessible via **`🎨 Themes`** in ClickGUI Settings or **`🎨 Theme`** in the HUD Editor:
- **5 Built-In Style Presets (`ThemePreset`, `ThemeStudioScreen`)**: *Glassmorphic*, *Minimalist*, *OLED Black*, *Vanilla+*, and *Cyber*, alongside granular **Corner Radius (`0–12px`)**, **HUD Background & Border Opacity (`0–100%`)**, **HUD Drop Shadow**, and **Chroma Accent & Speed** controls.
- **Per-Widget HUD Style Overrides**: Right-click any widget in the HUD Editor to override corner radius (`Global / 0 / 4 / 8px`), chroma borders, and drop shadows independently.
- **Custom Fonts (`CustomFontManager`)**: Bundles open-source **Roboto** (Apache 2.0) and **Bai Jamjuree** / **Bai Jamjuree Bold** (SIL OFL 1.1) and auto-loads user drop-in `.ttf` / `.otf` files from `config/starclient/fonts/`, falling back seamlessly to Minecraft's vanilla glyphs for icons and Name Badges.
- **Clipboard Share Codes (`STAR-THEME:...`)**: Export and import your theme palette, font settings, and optional full HUD layout + per-widget overrides in one click.

### 11. Live Multiplayer Social Hub, 3D Emotes & 1-Click World Hosting
Accessible via **`👥 Social`** / **`🌍 Host / Social`** in the Pause Menu (`ESC`), the ClickGUI bottom toolbar, and **`B`** for the Emote Wheel:
- **WebSocket Social Hub & Built-In World Relay (`website/server/socialHub.js`)**: Zero-dependency RFC 6455 WebSocket server mounted at `/ws/social` on the existing Star Client Node.js backend (`GET /api/social/status`).
- **Real-Time Remote Cosmetics & Badges Sync**: Equipped Capes, 3D Wings, Headwear, Pets, Auras, and Name/TAB Badges automatically sync live so nearby Star Client players see each other's loadouts.
- **8-Slice 3D Emote Wheel (`B`)**: Play animated 3D poses (*Wave*, *Salute*, *GG Cheer*, *Sit Down*, *Dab*, *Royal Bow*, *Star Dance*, *Victory Spin*) synced live to nearby Star Client users, with Star Coins unlocks.
- **Friends, DMs, Shared Pings & World Hosting (`SocialHubScreen`)**: Live **Friends & Presence** with 1-click Join Friend, **Cross-Server Direct Messages**, **Shared Tactical Pings (`Z`) & Waypoints**, and **1-Click Singleplayer World Hosting** (`STAR-XXXX` invite codes & Friends-Only mode via the built-in TCP relay).

---

## ⚙ General Client Settings (`Settings` Tab)

Global settings that control Star Client's theme, menus, and safeguards:

| Setting | Type | Options / Details | Default | Description |
| :--- | :--- | :--- | :---: | :--- |
| **UI Theme Preset** | Mode | `Glassmorphic`, `Minimalist`, `OLED Black`, `Vanilla+`, `Cyber`, `Custom` | `Glassmorphic` | Global UI and HUD visual preset (managed via **`🎨 Themes`**). |
| **Client Menu Color** | Color | `Sky Blue`, `Blue`, `Cyan`, `Green`, `Lime`, `Yellow`, `Orange`, `Red`, `Pink`, `Purple` | `Sky Blue` | Primary accent color across all Star Client menus, sliders, and themed HUD elements. |
| **Client Menu Background** | Color | `Slate`, `OLED Black`, `Midnight`, `Near Black`, `Charcoal`, `Deep Navy`, `Deep Purple`, `Dark Forest`, `Maroon`, `Lead`, `Slate Light` | `Slate` | Surface and panel background palette for client menus. |
| **UI Corner Radius** | Number | `0` – `12px` | `6` | Global corner roundness across panels, cards, and HUD widgets (`0` = sharp corners). |
| **HUD Background Opacity** | Number | `0` – `100%` | `80%` | Background fill opacity applied across Star Client HUD cards. |
| **HUD Border Opacity** | Number | `0` – `100%` | `50%` | Outline border opacity applied across Star Client HUD cards. |
| **HUD Drop Shadow** | Boolean | `true` / `false` | `true` | Draws soft drop shadows beneath Star Client panels and HUD cards. |
| **Chroma Accent & Borders** | Boolean | `true` / `false` | `false` | Smoothly animates menu accents and HUD borders through a rainbow spectrum. |
| **Chroma Speed** | Number | `0.5` – `5.0x` | `1.5x` | Speed multiplier for chroma accent and border animation. |
| **Client Font / Font Size** | Font | `vanilla`, `roboto`, `bai_jamjuree`, `bai_jamjuree_semibold`, or drop-in `.ttf`/`.otf` (`8.0` – `14.0px`) | `vanilla` (`10.0`) | Custom font used across Star Client UI & HUDs with automatic vanilla fallback for icons/badges. |
| **Main Menu Background** | Mode | `Modern Dark`, `Custom Wallpaper`, `Vanilla Panorama` | `Modern Dark` | Background style rendered on the main title screen. |
| **Modern Buttons** | Boolean | `true` / `false` | `true` | Applies Star Client's rounded glassmorphic styling to standard Minecraft UI buttons. |
| **Custom Server Browser** | Boolean | `true` / `false` | `true` | Uses Star Client's glassmorphic Multiplayer browser (`StarMultiplayerScreen`) with folders, pins, notes, and friend badges (can be bypassed anytime with `Vanilla View`). |
| **Custom Singleplayer Browser** | Boolean | `true` / `false` | `true` | Uses Star Client's glassmorphic Singleplayer World Browser, Create World, and Edit World screens (can be bypassed anytime with `Vanilla View`). |
| **HUD Text Shadow** | Boolean | `true` / `false` | `true` | Draws a crisp drop shadow behind HUD widget text for readability. |
| **Show Name Icon** | Boolean | `true` / `false` | `true` | Displays the Star Client badge next to your name in the tab list and nametag. |
| **Keybind Notifications** | Boolean | `true` / `false` | `true` | Shows a slide-in corner toast notification when toggling modules via keybinds. |
| **Toast Notifications** | Boolean | `true` / `false` | `true` | Shows slide-in corner toast notifications for profile switches, screenshots, friends, waypoints, durability alerts, and timers. |
| **Remove Splash Text** | Boolean | `true` / `false` | `true` | Hides the yellow rotating splash text on the main menu. |
| **Container Animations** | Boolean | `true` / `false` | `false` | Smooth cubic ease-out pop-in and glide animation when opening inventories and chests. |
| **Container Background Blur** | Boolean | `true` / `false` | `true` | Applies Gaussian background blur behind open inventory and container screens. |
| **Friend List** | Modal List | Opens **Friends Manager** | `[]` | Manage global client friends with face avatars, custom note/role tags, and one-click online player suggestions. |
| **Show Friend Badge** | Boolean | `true` / `false` | `true` | Shows a friend badge next to friends' names in overhead nametags and the multiplayer Tab list. |
| **Friend Badge Style** | Mode | `♥ Heart`, `★ Star`, `🛡 Ally`, `✦ Sparkle`, `[FRIEND]` | `♥ Heart` | Customizable badge icon displayed next to friends' names. |
| **Friend Color** | Color | `Sky Blue`, `Blue`, `Cyan`, `Green`, `Lime`, `Yellow`, `Orange`, `Red`, `Pink`, `Purple` | `Green` | Highlight color used for friend badges, Tab rows, Entity ESP, Hitboxes, and Minimap blips. |
| **Friend Chat Badges** | Boolean | `true` / `false` | `true` | Displays friend badge in front of friends' names in chat messages. |
| **Friend Notifications** | Boolean | `true` / `false` | `true` | Pushes slide-in corner toast notifications whenever a friend joins or leaves your server. |
| **Friend Notification Sound** | Boolean | `true` / `false` | `true` | Plays a subtle chime sound on friend join or leave. |
| **Middle Click Friend** | Boolean | `true` / `false` | `true` | Middle-click any player in-game to quickly add or remove them as a friend. |
| **Protect Friends in Combat** | Boolean | `true` / `false` | `true` | Prevents `Aimbot`, `Kill Aura`, and `Auto Clicker` from targeting your friends. |
| **Highlight Friends in ESP** | Boolean | `true` / `false` | `true` | Highlights friends using your `Friend Color` in `Entity ESP`, `Hitboxes`, and `Minimap`. |
| **Discord Rich Presence** | Boolean | `true` / `false` | `true` | Displays your live Minecraft status (Main Menu, Server IP, Singleplayer World, Dimension & Session Playtime) on your Discord profile via native Windows IPC with a live connection status header. |
| **Discord Show Server IP** | Boolean | `true` / `false` | `true` | Shows the multiplayer server address on Discord (turn off for privacy to show `"Playing Multiplayer"`). |
| **Discord Show World Name** | Boolean | `true` / `false` | `true` | Shows your singleplayer world name on Discord (turn off to show `"Playing Singleplayer"`). |
| **Discord Show Dimension** | Boolean | `true` / `false` | `true` | Displays your active dimension (`Overworld`, `The Nether`, `The End`) in your Discord status. |
| **Discord Show Playtime** | Boolean | `true` / `false` | `true` | Shows live elapsed session playtime on your Discord profile. |
| **Discord App ID (Optional)** | Text | Custom Discord Developer App ID | `""` | Leave empty to use the built-in Minecraft RPC app, or paste your own Discord Application ID named `"Star Client"`. |
| **Hypixel API Key** | Secret Text | API key from `hypixel.dev` | `""` | API key used by Hypixel server integration modules. |
| **Async DataFixer Startup** | Boolean | `true` / `false` | `true` | Initializes and optimizes Minecraft's DataFixer graph on parallel background threads without blocking window creation. |
| **Skip Unused DLSS Pre-Init** | Boolean | `true` / `false` | `true` | Skips loading NVIDIA Streamline/DLSS DLLs before Vulkan init unless `Resolution Scale` is configured to use DLSS. |
| **Defer Non-Essential Client Init** | Boolean | `true` / `false` | `true` | Defers GUI class preloading, mod-list scanning, startup backup writes, and non-essential I/O until after the game window opens. |
| **Startup Timing Diagnostics** | Boolean | `true` / `false` | `true` | Logs a concise per-phase startup millisecond breakdown to `latest.log` upon reaching the Title Screen. |
| **Experimental Features** | Boolean | `true` / `false` | `false` | Unlocks experimental modules currently in active development (prompts a confirmation warning modal with an `"I understand!"` button before enabling). |
| **Palette Crash Safeguard** | Boolean | `true` / `false` | `true` | Protects against client crashes caused by malformed server chunk palette IDs. |
| **Prevent Game Crashes** | Boolean | `true` / `false` | `false` | Attempts to intercept runtime crashes, save the crash report, and return you to the Main Menu instead of closing the game (prompts a confirmation warning modal with an `"I understand!"` button before enabling). |

---

## 📦 Complete Modules & Settings Reference (132 Modules)

> **Note:** Every HUD widget module (`[HUD]`) also includes **Transparent Background**, **Background Color**, and **Text Color** appearance settings in addition to the module-specific settings listed below.

---

### 🗡 Combat (7 Modules)

#### 1. **Reach Display** `[HUD]`
Displays the exact block distance of your most recent melee hit.
- `Reset Time` (`Number`: `1.0` – `15.0s`, step `1.0`, default `5.0`) — Seconds before resetting back to `0.00`.

#### 2. **Combo Counter** `[HUD]`
Tracks consecutive melee hits landed without taking damage.
- `Reset Time` (`Number`: `1.0` – `10.0s`, step `0.5`, default `4.0`) — Inactivity timeout before resetting the combo.

#### 3. **Hit Color**
Customizes the damage flash tint color and opacity rendered on hurt entities.
- `Use Client Color` (`Boolean`, default `false`)
- `Tint Color` (`ColorMode`, default `Crimson Red`)
- `Opacity` (`Number`: `0.10` – `1.00`, step `0.05`, default `0.60`)

#### 4. **Hit Particles**
Spawns extra customizable particle bursts when attacking entities.
- `Always Crit` (`Boolean`, default `true`)
- `Particle Type` (`Mode`: `Crit`, `Enchanted`, `Both`, `Heart`, `Flame`, default `Crit`)
- `Multiplier` (`Number`: `1` – `10x`, step `1`, default `2`)

#### 5. **Low Fire**
Lowers the first-person burning fire overlay so your screen stays clear in combat.
- `Height Offset` (`Number`: `-0.50` – `0.00`, step `0.05`, default `-0.25`)

#### 6. **Low Shield**
Repositions and scales the first-person shield model for unobstructed visibility.
- `Height Offset` (`Number`: `-0.60` – `0.00`, step `0.05`, default `-0.25`)
- `Side Offset` (`Number`: `-0.30` – `0.30`, step `0.05`, default `0.00`)
- `Scale` (`Number`: `0.50` – `1.20x`, step `0.05`, default `1.00`)
- `Lower When Blocking` (`Boolean`, default `true`) — Keep shield lowered while actively blocking.

#### 7. **1.8 Module**
Authentic Minecraft 1.8.9 mechanics, block-hitting animations, instant swap, red armor damage flash, and classic sounds.
- `Block-Hitting` (`Boolean`, default `true`) — Classic 45° sword blocking pose and authentic block-hit swing chops.
- `Old Swing` (`Boolean`, default `true`) — Snappy 1.8 arm swing trajectory without modern weapon tilt.
- `Old Re-equip` (`Boolean`, default `true`) — Instant item swap without 1.9+ item lowering dip delay.
- `Old Rod & Bow` (`Boolean`, default `true`) — Classic 1.8 upright fishing rod stance and centered bow draw angle.
- `Old Eating & Drinking` (`Boolean`, default `true`) — Bouncy mouth-bobbing eating animation without sideways hand tilt.
- `Red Armor Flash` (`Boolean`, default `true`) — Flashes entire equipped armor bright red when taking damage.
- `Hide Modern Cooldown` (`Boolean`, default `true`) — Hides modern crosshair attack indicator and hotbar weapon cooldown bar.
- `Disable Sweep Effects` (`Boolean`, default `true`) — Disables modern sword sweep attack particle waves and sweep sound.
- `Hide Offhand (1st Person)` (`Boolean`, default `true`) — Hides offhand item in first person for classic single-item view.
- `Instant 1.8 Sneaking` (`Boolean`, default `true`) — Snappy sneak transition without camera glide, snapping eye height instantly to `1.54`.
- `Old Hit Sounds` (`Boolean`, default `true`) — Classic punch impact hit sounds instead of modern swooshes.
- `Bow Ding` (`Boolean`, default `true`) — Plays classic high-pitched chime ding when hitting players with arrows.

---

### 🎨 UI & Visuals (37 Modules)

#### 1. **Keystrokes** `[HUD]` *(Enabled by default)*
Displays a modern real-time WASD, Jump, and Mouse button overlay.
- `Show Mouse` (`Boolean`, default `true`) — Display LMB/RMB buttons with live CPS counters.

#### 2. **FPS Display** `[HUD]` *(Enabled by default)*
Displays real-time frames per second on the HUD.

#### 3. **Ping Display** `[HUD]` *(Enabled by default)*
Displays your current server network latency (`ms`), live EMA jitter (`±ms`), and an optional rolling ping sparkline on the HUD.
- `Show Jitter (±ms)` (`Boolean`, default `true`) — Display connection ping variance alongside latency.
- `Show Ping Sparkline` (`Boolean`, default `false`) — Render a compact 32-sample live latency sparkline under the badge.

#### 4. **Coordinates** `[HUD]` *(Enabled by default)*
Displays your live `X`, `Y`, `Z` world position on the HUD.

#### 5. **Active Modules** `[HUD]` *(Enabled by default)*
Displays a sorted arraylist of currently enabled modules on screen.

#### 6. **Zoom** *(Hold Key: `C`)*
Hold to zoom in smoothly with scroll-wheel magnification and proportional sensitivity scaling.
- `FOV` (`Number`: `1.0` – `100.0`, step `0.5`, default `30.0`) — Target zoomed-in field of view.
- `Smooth Transition` (`Boolean`, default `true`) — Exponentially interpolate FOV when zooming or scrolling.
- `Transition Speed` (`Number`: `4.0` – `30.0`, step `1.0`, default `14.0`) — Glide animation speed.
- `Scroll Step` (`Number`: `1.0` – `15.0`, step `0.5`, default `4.0`) — FOV change per mouse-wheel notch.
- `Mouse Sensitivity` (`Number`: `10.0` – `250.0%`, step `5.0`, default `100.0`) — Camera turn speed multiplier while zoomed.
- `Cinematic Camera` (`Boolean`, default `false`) — Enable vanilla smooth cinematic camera damping while zoomed.
- `Reset on Release` (`Boolean`, default `false`) — Reset zoom back to `30.0` FOV after releasing the zoom key.

#### 7. **Target HUD** `[HUD]`
Displays a combat info card showing your target's 3D head/avatar, health bar, distance, and equipped gear (renders a `♥ FRIEND` pill when targeting friends).
- `Target Mode` (`Mode`: `Crosshair & Attack`, `Attack Only`, `Crosshair Only`, default `Crosshair & Attack`)
- `Players Only` (`Boolean`, default `false`) — Only show Target HUD for players.
- `Show Armor` (`Boolean`, default `true`) — Render the target's equipped armor and held items.
- `Hold Time` (`Number`: `0.5` – `10.0s`, step `0.5`, default `3.0`) — Seconds to keep showing the card after looking away.

#### 8. **Potion Effects** `[HUD]`
Displays active status effects with icons, amplifiers, and live countdown timers on the HUD.
- `Hide Vanilla Icons` (`Boolean`, default `true`) — Hide vanilla top-right potion icons while enabled.

#### 9. **CPS Display** `[HUD]`
Displays your real-time clicks per second.
- `Show Right Click` (`Boolean`, default `true`) — Show both LMB and RMB CPS (`LMB | RMB`).

#### 11. **Speedometer** `[HUD]`
Displays your live horizontal movement speed.
- `Unit` (`Mode`: `m/s`, `km/h`, default `m/s`)

#### 12. **Custom Crosshair**
Replaces the vanilla crosshair with a customizable reticle, `15×15` pixel painter, weapon auto-switch presets, hostile/friend tinting, and melee & ranged hitmarkers.
- `Shape` (`Mode`: `Cross`, `Circle`, `Dot`, `Cross + Dot`, `Pixel Grid`, default `Cross`)
- `Open Crosshair Painter` (`Boolean`, action) — Opens the interactive `15×15` **Crosshair Painter** with `None`/`X`/`Y`/`Quad` symmetry, 6 built-in presets (*Plus*, *Chevron*, *Brackets*, *T-Dot*, *Diamond*, *Sniper*), Clear/Invert, Dark/Light/Sky live previews, and `STAR-XHAIR:` clipboard share codes.
- `Use Client Color` (`Boolean`, default `true`) — Sync crosshair color with `Client Menu Color`.
- `Color` (`ColorMode`, default `Sky Blue`) — Custom color when `Use Client Color` is disabled.
- `Center Dot` (`Boolean`, default `true`) — Draw a 1px/custom center dot.
- `Outline` (`Boolean`, default `true`) — Draw a dark high-contrast outline around crosshair elements.
- `Dynamic` (`Boolean`, default `true`) — Expand crosshair gap dynamically when moving or attacking.
- `Hide in Third-Person (F5)` (`Boolean`, default `true`) — Hide the custom crosshair when in third-person perspective.
- `Cooldown Indicator` (`Boolean`, default `true`) — Render 1.9+ weapon attack cooldown bar below the crosshair.
- `Always Show Cooldown` (`Boolean`, default `false`) — Show cooldown bar regardless of vanilla attack indicator setting.
- `Friend Tint` (`Boolean`, default `true`) — Tint crosshair emerald green when aiming at a friend so you immediately know not to attack.
- `Hostile Tint` (`Boolean`, default `false`) — Tint crosshair when aiming at a hostile mob.
- `Enemy Tint Color` (`ColorMode`, default `Crimson`) — Color applied when aiming at a hostile mob.
- `Weapon Auto-Switch` (`Boolean`, default `false`) — Automatically switch crosshair preset based on held weapon/item.
- `Melee Preset` (`Mode`: `Default`, `Plus`, `Chevron`, `Brackets`, `T-Dot`, `Diamond`, `Sniper`, `Pixel Grid`, default `Default`)
- `Ranged Preset` (`Mode`: same options, default `Sniper`) — Active when holding a bow, crossbow, or trident.
- `Throwable Preset` (`Mode`: same options, default `Brackets`) — Active when holding pearls, snowballs, eggs, potions, XP bottles, wind charges, or fishing rods.
- `Hitmarker` (`Boolean`, default `true`) — Flash a fading diagonal `✕` hitmarker on melee hits **and** ranged hits (bows, crossbows, thrown tridents, snowballs, eggs, wind charges).
- `Hitmarker Crit Highlight` (`Boolean`, default `true`) — Tint hitmarker gold on melee critical hits and critical arrows.
- `Hitmarker Sound` (`Boolean`, default `false`) — Play a crisp tick sound on hit (deduplicated across damage/arrow packets).
- `Hitmarker Size` (`Number`: `2` – `10px`, step `1`, default `5`) — Arm length of the hitmarker.
- `Hitmarker Duration` (`Number`: `60` – `500ms`, step `20`, default `180`) — Fade duration of the hitmarker flash.
- `Size` (`Number`: `1` – `12px`, step `1`, default `4`) — Arm length or circle radius.
- `Gap` (`Number`: `0` – `10px`, step `1`, default `2`) — Inner gap from center.
- `Thickness` (`Number`: `1` – `4px`, step `1`, default `1`) — Line thickness.

#### 13. **Tab** *(Enabled by default)*
Upgrades the multiplayer player Tab list with glassmorphic styling, smart sorting, friend highlights, top telemetry stats bar, 3D head layers, and numeric ping.
- `Transparent Background` (`Boolean`, default `false`)
- `Use Client Theme` (`Boolean`, default `true`)
- `Show Ping Numbers` (`Boolean`, default `true`) — Color-coded numeric latency (`ms`) instead of bars.
- `Show Player Heads` (`Boolean`, default `true`) — Render player face avatars with 3D hat layer.
- `Show Header & Footer` (`Boolean`, default `true`) — Show server header and footer text.
- `Highlight Self` (`Boolean`, default `true`) — Accent-highlight your own row in the tab list.
- `Sort Mode` (`Mode`: `Vanilla`, `Friends & Ranks First`, `Ping (Low -> High)`, `Alphabetical (A-Z)`, default `Vanilla`) — Choose how online players are sorted in Tab.
- `Highlight Friends` (`Boolean`, default `true`) — Tint friends' rows with your `Friend Color`.
- `Show Top Stats Bar` (`Boolean`, default `true`) — Display `Online`, `Friends`, `TPS`, and `Ping (±Jitter)` above the player grid.
- `Compact Mode` (`Boolean`, default `false`) — Use tighter spacing and up to 5 columns for 80–120+ player lobbies.
- `Background Opacity` (`Number`: `10` – `100%`, step `5`, default `75`)
- `Rounded Corners` (`Boolean`, default `true`)
- `Text Shadow` (`Boolean`, default `true`)

#### 14. **Scoreboard** *(Enabled by default)*
Modern glassmorphic sidebar scoreboard with optional score-number hiding and vertical positioning.
- `Transparent Background` (`Boolean`, default `false`)
- `Hide Red Numbers` (`Boolean`, default `true`) — Hide red score index numbers on the right.
- `Use Client Theme` (`Boolean`, default `true`)
- `Show Border` (`Boolean`, default `true`)
- `Background Opacity` (`Number`: `10` – `100%`, step `5`, default `70`)
- `Rounded Corners` (`Boolean`, default `true`)
- `Text Shadow` (`Boolean`, default `true`)
- `Offset Y` (`Number`: `-150` – `150px`, step `5`, default `0`) — Vertical screen offset.

#### 15. **Boss Bar** *(Enabled by default)*
Sleek customizable boss health bar with dynamic width expansion and health percentage readout.
- `Transparent Background` (`Boolean`, default `false`)
- `Show Percentage` (`Boolean`, default `true`) — Display live HP `%` next to the boss name.
- `Show Boss Name` (`Boolean`, default `true`)
- `Use Client Theme` (`Boolean`, default `true`)
- `Color` (`ColorMode`, default `Neon Cyan`) — Custom bar color when `Use Client Theme` is off.
- `Rounded Corners` (`Boolean`, default `true`)
- `Show Border` (`Boolean`, default `true`)
- `Bar Width` (`Number`: `80` – `300px`, step `2`, default `150`)
- `Bar Height` (`Number`: `3` – `14px`, step `1`, default `5`)
- `Background Opacity` (`Number`: `10` – `100%`, step `5`, default `70`)
- `Text Shadow` (`Boolean`, default `true`)

#### 17. **Clock Display** `[HUD]`
Displays real-world local system time on the HUD.
- `Format` (`Mode`: `24-Hour`, `12-Hour`, default `24-Hour`)
- `Show Seconds` (`Boolean`, default `true`)
- `Only Time` (`Boolean`, default `false`) — Minimalist time-only display without icon or prefix.
- `Show Icon` (`Boolean`, default `true`)
- `Show Text` (`Boolean`, default `false`) — Show `"Time:"` label prefix.

#### 18. **Compass Display** `[HUD]`
Displays a scrolling horizontal directional compass ribbon or compact cardinal heading card.
- `Style` (`Mode`: `Ribbon`, `Compact`, default `Ribbon`)
- `Show Degrees` (`Boolean`, default `true`) — Display numeric yaw heading badge (`0°` – `360°`).
- `Show Intercardinals` (`Boolean`, default `true`) — Show `NE`, `SE`, `SW`, `NW` markers on the ribbon.
- `Ribbon Width` (`Number`: `140` – `320px`, step `10`, default `210`)

#### 19. **Server Info** `[HUD]`
Customizable server & session telemetry card with Connection Health rating, live TPS sparkline, and Server-Freeze Warning banner.
- `Show IP / World` (`Boolean`, default `true`) — Current server address or Singleplayer world name.
- `Show Server Brand` (`Boolean`, default `true`) — Server software brand (e.g., *Paper*, *Velocity*, *Vanilla*).
- `Show Version` (`Boolean`, default `true`) — Minecraft version reported by the server.
- `Show TPS` (`Boolean`, default `true`) — Live color-coded estimated server ticks per second (`20.0 TPS`).
- `Show Connection Health` (`Boolean`, default `true`) — Color-coded connection status (`Excellent`, `Good`, `Unstable`, `Lagging`, or `Frozen`).
- `Show TPS Sparkline` (`Boolean`, default `false`) — Render a compact live TPS sparkline below the card.
- `Server Freeze Warning` (`Boolean`, default `true`) — Show a pulsing top-center `⚠ Server Frozen: X.Xs` banner if no server packets arrive for `>= 2.0s`.
- `Freeze Warning Sound` (`Boolean`, default `false`) — Play a subtle warning chime when a server freeze begins.
- `Show Session Time` (`Boolean`, default `true`) — Elapsed play time in the current session.
- `Compact Mode` (`Boolean`, default `false`) — Combine enabled items onto a single horizontal bar.

#### 20. **Memory Display** `[HUD]`
Displays JVM RAM allocation metrics and an optional FPS sparkline graph.
- `Show Percentage` (`Boolean`, default `true`)
- `Show Megabytes` (`Boolean`, default `false`) — Show `Used / Total MB`.
- `Show Usage Bar` (`Boolean`, default `true`) — Visual memory progress bar.
- `Show FPS Graph` (`Boolean`, default `false`) — Live rolling FPS mini sparkline graph.

#### 21. **Minimap** `[HUD]`
Top-down terrain minimap with height shading, entity radar blips, and Waypoint pin integration.
- `Shape` (`Mode`: `Square`, `Circle`, default `Square`)
- `Size` (`Number`: `64` – `160px`, step `4`, default `96`)
- `Zoom` (`Number`: `0.5x` – `4.0x`, step `0.25`, default `1.0`)
- `Rotate with Player` (`Boolean`, default `true`) — Rotate map with camera yaw or lock North-Up.
- `Show Waypoints` (`Boolean`, default `true`) — Render active `Waypoints` on the minimap.
- `Show Players` (`Boolean`, default `true`)
- `Show Hostile Mobs` (`Boolean`, default `true`)
- `Show Passive Mobs` (`Boolean`, default `false`)
- `Show Items` (`Boolean`, default `false`) — Show dropped item stacks on radar.
- `Show Cardinals` (`Boolean`, default `true`) — Show `N`, `E`, `S`, `W` border markers.
- `Show Coordinates` (`Boolean`, default `true`) — Show compact `X, Y, Z` label below the map.

#### 22. **World Info** `[HUD]`
Displays live environment and world metadata.
- `Show Biome` (`Boolean`, default `true`)
- `Show Day` (`Boolean`, default `true`) — In-game world day counter.
- `Show Light Level` (`Boolean`, default `true`) — Block/sky light readout with mob-spawn warning color.
- `Show Chunk` (`Boolean`, default `false`) — Chunk coordinates and intra-chunk position.
- `Show Seed` (`Boolean`, default `false`) — World seed (automatic in Singleplayer; captures `/seed` on Multiplayer).
- `Compact Mode` (`Boolean`, default `false`)

#### 23. **Item Counter** `[HUD]`
Displays live total counts of key PvP & survival items across your entire inventory and offhand.
- `Orientation` (`Mode`: `Horizontal`, `Vertical`, default `Horizontal`)
- `Hide Zero` (`Boolean`, default `true`) — Hide tracked item icons when count is `0`.
- `Totems` (`Boolean`, default `true`)
- `Golden Apples` (`Boolean`, default `true`)
- `Enchanted Gapples` (`Boolean`, default `false`)
- `Ender Pearls` (`Boolean`, default `true`)
- `Arrows` (`Boolean`, default `true`)
- `Healing Potions` (`Boolean`, default `false`)
- `XP Bottles` (`Boolean`, default `false`)
- `End Crystals` (`Boolean`, default `false`)
- `Building Blocks` (`Boolean`, default `false`)

#### 24. **Chat**
Comprehensive chat overhaul with timestamps, anti-spam stacking, click-to-copy, `Ctrl + F` chat history search, cross-server history, banned-word censoring, mention highlights, dynamic chat tabs, inline chat heads, chat peek, and screenshot hover previews.
- `Transparent Background` (`Boolean`, default `false`) — Hide the dark chat backdrop.
- `Timestamps` (`Boolean`, default `true`) — Prepend local time to incoming chat messages.
- `Time Format` (`Mode`: `24h (HH:mm)`, `24h (HH:mm:ss)`, `12h (hh:mm a)`, default `24h (HH:mm)`)
- `Compact Chat` (`Boolean`, default `true`) — Collapse duplicate messages with `[x2]`, `[x3]` counters.
- `Click to Copy` (`Boolean`, default `true`) — Click chat lines to copy their text to the clipboard.
- `Copy Server & Mod Info` (`Boolean`, default `true`) — Also allow click-to-copy on server announcements, system messages, and mod info lines.
- `Chat Search (Ctrl+F)` (`Boolean`, default `true`) — Press `Ctrl + F` (or click the `🔍 Search` button above the chat bar) to live-search through your chat history with highlighted matches and 1-click copy.
- `Save Chat History` (`Boolean`, default `true`) — Preserve chat history when switching servers or worlds, inserting a styled `⭐ Joined <Server / World>` divider between sessions.
- `Extended History` (`Number`: `100` – `5000`, step `100`, default `1000`) — Maximum scrollback message limit.
- `Word Filter` (`Boolean`, default `true`) — Censor configured banned words in chat by replacing each letter with `*`.
- `Banned Words` (`BannedWordListSetting`) — Opens the **Banned Words Manager** modal to add, preview (`word → ****`), or remove censored words/phrases.
- `Mention Highlight` (`Boolean`, default `true`) — Highlight your username inside chat message bodies when mentioned.
- `Mention Color` (`ColorMode`, default `Yellow`) — `Yellow`, `Gold`, `Sky Blue`, `Cyan`, `Green`, `Lime`, `Orange`, `Red`, `Pink`, `Purple`, `White`.
- `Mention Sound` (`Boolean`, default `true`) — Play a subtle ping sound when mentioned.
- `Chat Tabs` (`Boolean`, default `true`) — Display adaptive channel pills (`All`, `Party`, `Guild`, `DMs`, `Alerts` + custom tabs in `chat_tabs.json`) right above visible chat lines, rising as chat fills up while preserving full message history across tabs.
- `Chat Tab Auto-Prefix` (`Boolean`, default `true`) — Automatically prepend `/p ` or `/g ` when sending messages in Party or Guild tabs.
- `Chat Peek` (`Boolean`, default `true`) — Hold the `Chat Peek` keybind to view and scroll chat history without opening the chat screen.
- `Chat Heads` (`Boolean`, default `true`) — Render inline player skin heads next to incoming player chat messages.
- `Chat Head 3D Hat` (`Boolean`, default `true`) — Include the player's outer 3D hat layer on inline chat heads.
- `Chat Head Position` (`Mode`: `After Timestamp`, `Before Message`, default `After Timestamp`) — Choose where inline chat heads appear.
- `Screenshot Hover Preview` (`Boolean`, default `true`) — Show a floating thumbnail preview card when hovering screenshot links in chat.

#### 25. **Scrollable Tooltips**
Scroll tall or wide item tooltips vertically and horizontally so overflowing lore never clips off-screen.
- `Vertical Scroll` (`Boolean`, default `true`) — Mouse Wheel or `Up` / `Down` Arrow keys.
- `Horizontal Scroll` (`Boolean`, default `true`) — `Shift` + Mouse Wheel or `Left` / `Right` Arrow keys.
- `Scroll Speed` (`Number`: `4` – `40px`, step `2`, default `14`)
- `Only When Overflowing` (`Boolean`, default `false`) — Only scroll tooltips that exceed screen height/width.
- `Reset on New Item` (`Boolean`, default `true`) — Reset scroll offset when hovering a different slot.

#### 26. **Block Info** `[HUD]`
WAILA (*"What Am I Looking At"*) HUD widget showing the targeted block or entity's 3D icon, harvestability check, optimal breaking tool & required tier, live mining duration & progress bar, contextual block state details (crop growth `%`, redstone power, honey level, repeater delay, cauldron/composter fill), and **Entity Info** (live health/armor bars, Horse/Camel speed & jump height, Villager profession & tier, pet tame state, and player ping/friend tags).
- `Show Icon` (`Boolean`, default `true`)
- `Show Entities` (`Boolean`, default `true`) — Inspect targeted players, mobs, mounts, and villagers when looking at an entity.
- `Show Entity Health` (`Boolean`, default `true`) — Display live health hearts, armor points, and a bottom health progress bar on living entities.
- `Show Entity Stats` (`Boolean`, default `true`) — Display mount speed (`m/s`) & jump height (`blocks`), Villager profession/tier, pet tame/sitting status, and player ping/friend tags.
- `Show Harvestability` (`Boolean`, default `true`) — `✔ Harvestable` / `✕ Wrong Tool` / `∞ Unbreakable`.
- `Show Optimal Tool` (`Boolean`, default `true`) — Displays optimal tool type & required tier (e.g., `Pickaxe (Iron+)`, `Pickaxe (Diamond+)`, `Shovel`, `Axe`, `Hoe`, `Shears`).
- `Show Break Time` (`Boolean`, default `true`) — Estimated break time (`s` / `Instant`) + live breaking `%` progress bar.
- `Show Block Details` (`Boolean`, default `true`)
- `Show Coordinates` (`Boolean`, default `false`)
- `Include Fluids` (`Boolean`, default `false`)
- `Max Distance` (`Number`: `3.0` – `20.0` blocks, step `0.5`, default `5.5`)

#### 27. **Hunger & Saturation**
AppleSkin-style golden saturation outlines on the hunger bar, pulsing held-food restoration preview, exhaustion progress bar, and food tooltip nutrition/saturation stats.
- `Show Saturation` (`Boolean`, default `true`)
- `Show Food Preview` (`Boolean`, default `true`) — Pulsing preview of restored hunger & saturation when holding edible food.
- `Show Exhaustion Bar` (`Boolean`, default `true`) — Subtle exhaustion progress bar behind the hunger bar.
- `Food Tooltip Info` (`Boolean`, default `true`) — Appends `🍖 +X Hunger • ✦ +Y.Y Saturation` to food tooltips.

#### 28. **Chat Calculator**
Live floating calculator and Nether/Overworld coordinate converter above the chat input bar when typing expressions starting or ending with `=`.
- `Math Expressions` (`Boolean`, default `true`) — Supports `+`, `-`, `*`, `/`, `%`, `^`, parentheses, `st`/`sb`/`k`/`m` suffixes, `pi`, `e`, and math functions (`= 27*64`, `I need 27*64=`).
- `Show Item Stacks` (`Boolean`, default `true`) — Displays `64`-stack and Shulker Box breakdown next to whole results.
- `Coord Converter` (`Boolean`, default `true`) — `=nether [x z]`, `=ow [x z]`, or `=coords` (`÷8` / `×8` conversion).
- `Tab to Insert` (`Boolean`, default `true`) — Press `Tab` to replace the expression in chat with the clean result.

#### 29. **Pinned Notes** `[HUD]`
Draggable HUD checklist and sticky notes card for coordinates, material goals, and reminders.
- `Title` (`Text`, default `"Pinned Notes"`)
- `Notes List` (`NoteListSetting`) — Opens the **Pinned Notes & Checklist** modal to add, check off (`[✓]`), or delete notes.
- `Show Checkboxes` (`Boolean`, default `true`)
- `Show Completed` (`Boolean`, default `true`) — Keep completed notes visible with strikethrough or hide them automatically.
- `Hide When Empty` (`Boolean`, default `false`)

#### 30. **Stopwatch & Timer** `[HUD]`
Draggable HUD stopwatch and countdown timer with start/pause/reset hotkey controls and completion alerts.
- `Mode` (`Mode`: `Stopwatch`, `Countdown`, default `Stopwatch`)
- `Running` (`Boolean`, default `false`) — Start or pause the active timer.
- `Reset Timer` (`Boolean`, default `false`) — Immediately resets the timer back to `00:00.0`.
- `Keybind Action` (`Mode`: `Start / Pause`, `Toggle Module`, default `Start / Pause`)
- `Double-Tap Reset` (`Boolean`, default `true`) — Double-press the hotkey within `350ms` to reset.
- `Countdown Minutes` (`Number`: `0.5` – `120.0` min, step `0.5`, default `5.0`)
- `Show Milliseconds` (`Boolean`, default `true`) — Display tenths of a second (`.0`).
- `Alert Sound` (`Boolean`, default `true`) — Play a chime and corner toast notification when the countdown finishes.

#### 31. **Sound Radar** `[HUD]`
Directional audio compass and circular HUD radar card visualizing 3D in-game sounds (footsteps, explosions, projectiles, chests/blocks, mobs) with distance readouts and optional crosshair directional chevrons.
- `Display Mode` (`Mode`: `Radar Card`, `Crosshair Indicators`, `Both`, default `Radar Card`)
- `Range` (`Number`: `8.0` – `64.0` blocks, step `4.0`, default `32.0`)
- `Fade Time (s)` (`Number`: `1.0` – `5.0s`, step `0.5`, default `2.5`)
- `Track Players` (`Boolean`, default `true`) — Detect footsteps, swimming, pearls, and eating.
- `Track Explosions` (`Boolean`, default `true`) — Detect TNT, Creeper hisses, and explosions.
- `Track Projectiles` (`Boolean`, default `true`) — Detect bows, crossbows, and arrows.
- `Track Chests & Blocks` (`Boolean`, default `true`) — Detect chests, doors, and pistons.
- `Track Mobs` (`Boolean`, default `true`) — Detect hostile mob sounds.
- `Show Distance` (`Boolean`, default `true`) — Display distance in blocks next to sound pings.
- `Show Sound Name` (`Boolean`, default `true`) — Display sound type label.

#### 32. **Potion Alerts**
Audio note block pling and bass notify pings, actionbar alerts, and corner toasts when positive potion buffs are about to expire or when harmful debuffs strike.
- `Expiry Warning` (`Boolean`, default `true`) — Notify when beneficial potion buffs are about to expire.
- `Expiry Threshold (s)` (`Number`: `3.0` – `30.0s`, step `1.0`, default `10.0`)
- `Expiry Sound Ping` (`Boolean`, default `true`) — Play a crisp note block pling when a potion buff is expiring.
- `Debuff Alert` (`Boolean`, default `true`) — Alert when afflicted with harmful debuffs (Poison, Wither, Darkness, Bad Omen, Slowness, Mining Fatigue).
- `Debuff Sound Ping` (`Boolean`, default `true`) — Play a bass alert tone when afflicted with a debuff.
- `Show Cure Indicator` (`Boolean`, default `true`) — Display an on-screen cure reminder badge (`🥛 Drink Milk to Cure!`) while afflicted with a debuff.
- `Actionbar Warning` (`Boolean`, default `true`) — Display overlay warnings on the in-game actionbar.
- `Toast Notifications` (`Boolean`, default `true`) — Push slide-in corner toast notifications for potion alerts.

#### 33. **Loot Feed** `[HUD]`
RPG-style animated notification feed displaying items as you pick them up (`+X`) or drop/use them (`-X`) with 3D item icons, automatic stack merging, rarity colors, and smooth slide/fade transitions.
- `Use Client Color` (`Boolean`, default `true`) — Match card border accent to Client Menu Color.
- `Color` (`ColorModeSetting`, default `Sky Blue`) — Accent color when `Use Client Color` is off.
- `Show Pickups` (`Boolean`, default `true`) — Show items gained or picked up (`+X`).
- `Show Drops / Used` (`Boolean`, default `true`) — Show items dropped, placed, or consumed (`-X`).
- `Merge Stacks` (`Boolean`, default `true`) — Combine consecutive pickups or drops of the same item into one updating row (`+4` → `+16` → `+32`).
- `Show Item Name` (`Boolean`, default `true`) — Display item name next to the 3D icon and count.
- `Show Rarity Color` (`Boolean`, default `true`) — Color item names according to item rarity and enchantment state.
- `Max Entries` (`Number`: `2` – `10`, step `1`, default `5`) — Maximum number of rows visible at once.
- `Duration` (`Number`: `1.5` – `10.0s`, step `0.5`, default `4.0`) — Seconds each row stays visible before fading out.
- `Animation` (`Mode`: `Slide`, `Fade`, `None`, default `Slide`) — Row entry and exit animation style.

#### 34. **Now Playing** `[HUD]`
Draggable Windows Media HUD displaying currently playing tracks from Spotify, YouTube Music, Apple Music, VLC, and web browsers with animated equalizer bars, smooth marquee scrolling, and optional in-game media control shortcuts (`Alt+P` Play/Pause, `Alt+←/→` Prev/Next).
- `Style` (`Mode`: `Card`, `Compact`, default `Card`) — Visual layout of the Now Playing widget.
- `Use Client Color` (`Boolean`, default `true`) — Match accent color and visualizer to Client Menu Color.
- `Accent Color` (`ColorModeSetting`, default `Sky Blue`) — Accent color when `Use Client Color` is off.
- `Show Visualizer` (`Boolean`, default `true`) — Display animated audio equalizer bars while music plays.
- `Show Duration` (`Boolean`, default `true`) — Display the real-time elapsed/total song timer (`0:37/1:20`) alongside the bottom progress bar.
- `Bar Mode` (`Mode`: `Progress`, `Remaining`, default `Progress`) — Fill the timeline bar with elapsed song progress or drain it to show remaining time left.
- `Show Artist` (`Boolean`, default `true`) — Display the track artist name alongside the title.
- `Show Source App` (`Boolean`, default `true`) — Display the media source app name (e.g. Spotify, Chrome).
- `Hide When Idle` (`Boolean`, default `false`) — Hide the HUD widget automatically when no media is playing.
- `Media Hotkeys` (`Boolean`, default `true`) — Enable in-game `Alt+P` (Play/Pause) and `Alt+Left/Right` (Prev/Next) shortcuts.

#### 35. **Keyword Alerts**
Highlights custom chat keywords, triggers a slide-in corner Toast notification, and plays a configurable sound chime whenever matching chat messages arrive.
- `Keywords` (`KeywordAlertListSetting`) — Opens the in-game **Chat Keyword Alerts** editor with quick-add preset chips, live highlight preview, and sound chime test.
- `Use Client Color` (`Boolean`, default `false`) — Match highlight and toast accent to Client Menu Color.
- `Highlight Color` (`ColorModeSetting`, default `Gold`) — Highlight color for matched keywords when `Use Client Color` is off.
- `Bold Highlight` (`Boolean`, default `true`) — Render matched keywords in bold text inside chat.
- `Whole Word Only` (`Boolean`, default `true`) — Only match whole words rather than partial substrings.
- `Ignore Own Messages` (`Boolean`, default `true`) — Do not alert on chat messages sent by yourself.
- `Toast Alert` (`Boolean`, default `true`) — Show a slide-in corner Toast notification on match.
- `Sound Alert` (`Boolean`, default `true`) — Play a chime sound when a keyword matches.
- `Sound Type` (`Mode`: `Pling`, `Bell`, `Ding`, `Level Up`, `Bass`, default `Pling`) — Chime sound played when a keyword matches.

#### 36. **Color Formatting Bar**
Adds a compact glassmorphic 1-click Minecraft color & formatting toolbar (all 16 color swatches `0–9`/`a–f`, Bold, Italic, Underline, Strikethrough, Obfuscated, Reset, plus a live `&` / `§` prefix switcher) to Sign Editors, Book & Quill, and Anvil Rename screens.
- `Code Prefix` (`Mode`: `Auto`, `& (Servers)`, `§ (Vanilla)`, default `Auto`) — `Auto` uses `§` in Books and `&` in Signs/Anvils.
- `Show on Signs` (`Boolean`, default `true`)
- `Show on Books` (`Boolean`, default `true`)
- `Show on Anvil` (`Boolean`, default `true`)

#### 37. **Gear Comparison**
Displays a side-by-side glassmorphic comparison card beside item tooltips when hovering weapons, tools, or armor in inventories and containers — showing an overall upgrade verdict (`▲ UPGRADE`, `▼ LOWER`, `◆ MIXED`), green/red stat diffs (`Damage`, `Atk Speed`, `Est. DPS`, `Mine Speed`, `Armor`, `Toughness`, `KB Resist`, `Durability`), and Enchantment gain/loss diffs against your equipped gear or matching hotbar tool.
- `Display Mode` (`Mode`: `Always`, `Hold Key`, default `Always`)
- `Compare Key` (`Mode`: `Shift`, `Ctrl`, `Alt`, default `Shift`)
- `Compare Armor` (`Boolean`, default `true`)
- `Compare Weapons & Tools` (`Boolean`, default `true`)
- `Smart Hotbar Match` (`Boolean`, default `true`) — Automatically compare tools/weapons against the matching item in your hotbar when not holding one in your main hand.
- `Show Enchantment Diffs` (`Boolean`, default `true`)
- `Show Durability Diff` (`Boolean`, default `true`)
- `Include Enchant Bonuses` (`Boolean`, default `true`) — Factor Sharpness damage & Efficiency mining speed bonuses into comparisons.

#### 38. **Bottleneck HUD** `[HUD]`
Draggable live CPU/GPU bottleneck badge displaying `1%` low FPS, active Frame-Time Governor action, CPU vs. GPU phase milliseconds, and a 64-frame frametime sparkline.
- `Style` (`Mode`: `Card + Sparkline`, `Pill`, default `Card + Sparkline`)
- `Show Sparkline` (`Boolean`, default `true`) — Render live 64-frame frametime bars in Card mode.
- `Show Governor Action` (`Boolean`, default `true`) — Show which adaptive knob the Frame-Time Governor is actively tuning.
- `Show CPU/GPU Split` (`Boolean`, default `true`) — Display CPU vs. GPU render milliseconds.
- `Use Client Color` (`Boolean`, default `true`) — Match accent border to `Client Menu Color`.

#### 39. **Custom Text HUD** `[HUD]`
Up to **6 draggable variable-text HUD cards** (`custom_text_1`..`custom_text_6`) supporting multi-line templates, `&` color codes, **20 live tokens** (`{fps}`, `{ping}`, `{cps}`, `{lmb}`, `{rmb}`, `{x}`, `{y}`, `{z}`, `{coords}`, `{biome}`, `{direction}`, `{speed}`, `{tps}`, `{mem}`, `{day}`, `{time}`, `{server}`, `{combo}`, `{reach}`, `{players}`), and direct single-card positioning.
- `Open Template Editor` (`Boolean`, action) — Opens the 6-card **Custom Text HUD Editor** (`CustomTextHudScreen`) with clickable token chips, per-card enable/transparent toggles, live preview, and the **`✥ Move Card`** direct drag/scale/nudge mode.

---

### 👁 Render (15 Modules)

#### 26. **Fullbright** *(Default Key: `B`)*
Grants maximum visibility in dark caves, dimensions, and underwater.
- `Mode` (`Mode`: `Gamma`, `Night Vision`, `Both`, default `Gamma`)

#### 27. **Damage Indicators** *(Enabled by default)*
Spawns RPG-style floating damage numbers and critical-hit callouts above hurt entities.
- `Format` (`Mode`: `Damage & Heart`, `Hearts Only`, `Number Only`, default `Damage & Heart`)
- `Show Crits` (`Boolean`, default `true`) — Highlight critical hits in gold (`✧`).
- `Show Self` (`Boolean`, default `true`) — Show indicators when you take damage.
- `Show Heart Icon` (`Boolean`, default `true`)
- `Scale` (`Number`: `0.5` – `2.0x`, step `0.1`, default `1.0`)
- `Duration` (`Number`: `0.5` – `3.0s`, step `0.1`, default `1.2`)
- `Movement` (`Mode`: `Bounce Up`, `Float Up`, `Static`, default `Bounce Up`)

#### 29. **Block Outline**
Customizes the targeted block wireframe outline color, thickness, and opacity.
- `Use Client Color` (`Boolean`, default `true`)
- `Color` (`ColorMode`, default `Sky Blue`)
- `Thickness` (`Number`: `1.0` – `5.0`, step `0.5`, default `2.0`)
- `Opacity` (`Number`: `0.10` – `1.00`, step `0.05`, default `0.85`)

#### 30. **No Hurt Cam**
Reduces or eliminates camera tilt shake when taking damage.
- `Hurt Shake %` (`Number`: `0` – `100%`, step `5`, default `0%`)

#### 33. **Item Physics**
Dropped items tumble realistically through the air and rest flat on the ground.
- `Rotation Speed` (`Number`: `0.5` – `5.0`, step `0.5`, default `2.0`)

#### 35. **Motion Blur**
Applies a smooth directional camera-rotation motion blur post-processing shader.
- `Strength` (`Number`: `1` – `5`, step `1`, default `2`)

#### 36. **Hand Customizer**
Full 3D viewmodel customization for first-person main-hand and off-hand items.
- `Main Hand X` / `Main Hand Y` / `Main Hand Z` (`Number`: `-1.00` – `1.00`, step `0.05`, default `0.00`)
- `Main Hand Scale` (`Number`: `0.30` – `2.00x`, step `0.05`, default `1.00`)
- `Main Hand Pitch` / `Main Hand Yaw` / `Main Hand Roll` (`Number`: `-180°` – `180°`, step `5°`, default `0°`)
- `Mirror Offhand` (`Boolean`, default `true`) — Mirror main-hand offsets and scale onto the off-hand.
- `Offhand X` / `Offhand Y` / `Offhand Z` (`Number`: `-1.00` – `1.00`, step `0.05`, default `0.00`)
- `Offhand Scale` (`Number`: `0.30` – `2.00x`, step `0.05`, default `1.00`)
- `Swing Speed` (`Number`: `0.2` – `3.0x`, step `0.1`, default `1.0`) — Attack swing animation speed multiplier.

#### 37. **Hitboxes**
Renders clean customizable 3D entity hitboxes without needing vanilla `F3 + B` debug mode.
- `Use Client Color` (`Boolean`, default `false`)
- `Color` (`ColorMode`, default `White`)
- `Show Eye Line` (`Boolean`, default `true`) — Red eye-height ring around living entities.
- `Show Look Vector` (`Boolean`, default `true`) — Blue view-direction ray from entity eyes.
- `Highlight Target` (`Boolean`, default `true`) — Highlight crosshair-targeted entity in gold.
- `Players Only` (`Boolean`, default `false`)
- `Include Projectiles & Items` (`Boolean`, default `true`)
- `Thickness` (`Number`: `1.0` – `4.0px`, step `0.5`, default `1.5`)
- `Opacity` (`Number`: `0.20` – `1.00`, step `0.05`, default `0.90`)
- `Range` (`Number`: `8` – `128` blocks, step `4`, default `48`)

#### 38. **Trajectories**
Predicts and renders real-time 3D flight paths and impact markers for bows, crossbows, tridents, ender pearls, snowballs, eggs, wind charges, potions, and XP bottles.
- `Use Client Color` (`Boolean`, default `true`)
- `Color` (`ColorMode`, default `Sky Blue`)
- `Preview Uncharged Bow` (`Boolean`, default `true`) — Preview full-charge arc while holding a bow/trident.
- `Landing Box` (`Boolean`, default `true`) — Render 3D landing marker at impact point.
- `Highlight Hit Entity` (`Boolean`, default `true`) — Highlight entities predicted to be hit in green.
- `Show Distance` (`Boolean`, default `true`) — Show impact distance readout.
- `Thickness` (`Number`: `1.0` – `4.0px`, step `0.5`, default `2.0`)

#### 39. **Fog Customizer**
Independently disable or tune underwater, lava, status-effect, and atmospheric terrain fog.
- `Disable Water Fog` (`Boolean`, default `true`)
- `Disable Lava Fog` (`Boolean`, default `true`)
- `Disable Blindness Fog` (`Boolean`, default `true`) — Removes Blindness, Darkness, and Powder Snow fog.
- `Disable Terrain Fog` (`Boolean`, default `false`)
- `Fog Distance` (`Number`: `0.2x` – `3.0x`, step `0.1`, default `1.5x`)

#### 40. **Glint Customizer**
Customize enchantment glint animation speed and intensity, force glint onto all items, or disable glint completely.
- `Glint Speed` (`Number`: `0.0` – `5.0x`, step `0.1`, default `1.0`)
- `Glint Strength` (`Number`: `0.00` – `2.00x`, step `0.05`, default `1.00`)
- `Force Glint on All Items` (`Boolean`, default `false`)
- `Disable All Glint` (`Boolean`, default `false`)

#### 41. **Performance**
Performance Engine 3.0 FPS optimizer with zero-GC internal hot paths, behind-walls 3D DDA occlusion culling, smart leaf & expanded face culling, animation/shadow/equipment LOD, visual item/XP clustering, particle caps, client-side tick & sound throttling, adaptive/idle FPS protection, automatic **Sodium / EntityCulling** compatibility, and one-click presets.
- **Entity & Behind-Walls Occlusion Culling**:
  - `Cull Distant Entities` (`Boolean`, default `true`), `Max Entity Distance` (`Number`: `16` – `128`, default `64`), `Cull Distant Players` (`Boolean`, default `false`)
  - `Occlusion Culling` (`Boolean`, default `true`) — Skips entities & block entities completely hidden behind solid walls via zero-GC 3D DDA raycasting (auto-disabled if EntityCulling is loaded).
  - `Occlusion Cull Players` (`Boolean`, default `false`), `Occlusion Min Distance` (`Number`: `3` – `16`, default `6`)
- **Armor Stand, Item Frame & Back-Face Culling**:
  - `Cull Armor Stands` (`Boolean`, default `true`), `Armor Stand Distance` (`Number`: `8` – `64`, default `32`), `Keep Named Holograms` (`Boolean`, default `true`)
  - `Cull Item Frames` (`Boolean`, default `true`), `Item Frame Distance` (`Number`: `8` – `64`, default `24`)
  - `Cull Hidden Back-Faces` (`Boolean`, default `true`) — Skips wall-mounted item frames, paintings, signs, and banners viewed from behind their solid wall.
- **Dropped Item & XP Orb Culling + Clustering**:
  - `Cull Dropped Items` (`Boolean`, default `true`), `Dropped Item Distance` (`Number`: `8` – `64`, default `32`)
  - `Cluster Dropped Items` (`Boolean`, default `true`), `Max Items Per Cell` (`Number`: `2` – `32`, default `8`) — Caps rendered items per `2×2×2` block cell.
  - `Cluster XP Orbs` (`Boolean`, default `true`), `Max XP Orbs Per Cell` (`Number`: `2` – `32`, default `6`) — Caps rendered XP orbs per `2×2×2` block cell.
- **Block Entity, Sign Text & Animation LOD**:
  - `Cull Block Entities` (`Boolean`, default `true`), `Max Block Entity Distance` (`Number`: `16` – `96`, default `48`)
  - `Hide Distant Sign Text` (`Boolean`, default `true`), `Sign Text Distance` (`Number`: `8` – `48`, default `16`)
  - `Freeze Distant Block Animations` (`Boolean`, default `true`), `Block Animation Distance` (`Number`: `8` – `64`, default `24`) — Freezes banner sway, chest/bell animations, and distant enchanting books.
- **Entity Shadow & Equipment LOD**:
  - `Cull Entity Shadows` (`Boolean`, default `true`), `Shadow Max Distance` (`Number`: `0` – `64`, default `24`)
  - `Cull Distant Mob Equipment` (`Boolean`, default `true`), `Mob Equipment Distance` (`Number`: `8` – `64`, default `28`)
- **World Geometry & Fog Culling**:
  - `Smart Leaf Culling` (`Boolean`, default `true`), `Fog-Aware Auto-Cull` (`Boolean`, default `true`), `Disable Beacon Beams` (`Boolean`, default `false`), `Disable Weather Rendering` (`Boolean`, default `false`), `Disable Clouds` (`Boolean`, default `false`)
- **Particle Limiter & Hard Cap**:
  - `Particle Reduction` (`Number`: `0` – `100%`, default `25%`), `Hard Particle Cap` (`Boolean`, default `true`), `Max Active Particles` (`Number`: `100` – `4000`, default `1000`)
  - Filters (`Boolean`): `Disable Explosion Particles` (`false`), `Disable Firework Particles` (`false`), `Disable Block Break Particles` (`false`), `Disable Potion Particles` (`false`), `Disable Weather Particles` (`true`)
- **Adaptive, Menu & Idle FPS Protection**:
  - `Adaptive FPS Protection` (`Boolean`, default `true`), `Target FPS` (`Number`: `30` – `240`, default `60`)
  - `Limit Unfocused FPS` (`Boolean`, default `true`), `Unfocused Max FPS` (`Number`: `5` – `60`, default `15`)
  - `Limit Menu FPS` (`Boolean`, default `true`), `Menu Max FPS` (`Number`: `15` – `120`, default `60`)
  - `Limit AFK FPS` (`Boolean`, default `true`), `AFK Delay (s)` (`Number`: `15` – `300s`, default `60s`), `AFK Max FPS` (`Number`: `5` – `60`, default `20`)
- **Performance Engine 3.0 (Invisible by Default)**:
  - `Smart Animated Textures` (`Boolean`, default `true`), `Animation Tick Divider` (`Number`: `1` – `6`, default `2`) — Auto-disabled if Sodium is installed.
  - `Expanded Face Culling` (`Boolean`, default `true`) — Culls hidden interior faces between adjacent ice, glass, and submerged fluids (auto-disabled if Sodium is installed).
  - `Cull Occluded Particles` (`Boolean`, default `true`) — Skips particle quads behind solid walls or fog.
  - `Throttle Distant Entity Ticks` (`Boolean`, default `true`), `Throttle Distant Block Ticks` (`Boolean`, default `true`) — Client-side tick throttling only.
  - `Sound Distance & Budget Culling` (`Boolean`, default `true`), `Max Concurrent Sounds` (`Number`: `16` – `128`, default `48`)
- **Opt-In Aggressive Optimizations (Off by Default)** & **One-Click Preset**:
  - `Dynamic Render Distance` (`Boolean`, default `false`), `Min Dynamic Render Distance` (`Number`: `4` – `16`, default `6`), `Max Dynamic Render Distance` (`Number`: `6` – `32`, default `16`)
  - `Seamless Render Distance` (`Boolean`, default `true`), `Chunk Cache Grace (s)` (`Number`: `0` – `60s`, default `15s`) — Resizes render distance incrementally without reloading inner chunks and caches hidden outer-ring chunks in VRAM before freeing.
  - `Fast Clouds` (`Boolean`, default `false`), `Simplified Distant Mobs` (`Boolean`, default `false`), `Simplified Mob Distance` (`Number`: `12` – `64`, default `28`)
  - `Reduce Biome Blend` (`Boolean`, default `false`), `Hide Sheltered Weather` (`Boolean`, default `false`), `Disable Distant Glint` (`Boolean`, default `false`), `Glint Max Distance` (`Number`: `6` – `64`, default `20`)
- **Performance Engine 3.5 — Smart HUD Caching, Lobby Player LOD, Adaptive DH & GC Diagnostics**:
  - `Smart HUD Caching` (`Boolean`, default `true`) — Caches formatted HUD widget text & widths at `~10 Hz` to eliminate high-FPS string GC churn.
  - `Player Cosmetic Layer LOD` (`Boolean`, default `true`), `Player LOD Distance` (`Number`: `16` – `96`, default `32`), `Hide Distant Player Armor` (`Boolean`, default `false`) — Hides distant players' capes, cosmetics, outer skin layers, stuck arrows, and (optionally) distant armor/held items.
  - `Adaptive Distant Horizons` (`Boolean`, default `false`), `Min DH LOD Distance` (`Number`: `32` – `256`, default `64`), `Max DH LOD Distance` (`Number`: `64` – `512`, default `256`), `Pause DH Gen Under Load` (`Boolean`, default `true`) — Dynamically tunes Distant Horizons LOD distance & generation via `DhApi` and restores original values cleanly on exit.
  - `GC & Stutter Diagnostics` (`Boolean`, default `true`) — Tracks JVM GC pauses and `>33ms` / `>50ms` stutter frames in `Lag Inspector → ⚡ Profiler`.
- **Performance Engine 4.0 — Frame-Time Governor, Upload Pacer & Micro-Stutter Shield**:
  - `Frame-Time Governor` (`Boolean`, default `true`) — Unified CPU-vs-GPU bottleneck governor coordinating Resolution Scale, Culling, Seamless RD, and Distant Horizons without oscillation.
  - `Chunk Upload Pacer` (`Boolean`, default `true`) — Adaptive `1.5–4.0 ms` per-frame chunk build/upload budget to eliminate traversal `1%` low spikes (nearby & block edits remain instant).
  - `Micro-Stutter Shield` (`Boolean`, default `true`), `Shield Auto-Trigger` (`Mode`: `Combat + Fast Motion`, `Combat Only`, `Manual Only`, default `Combat + Fast Motion`), `Shield Combat Hold (s)` (`Number`: `3` – `15s`, default `8s`) — Temporarily freezes background chunk/DH churn and locks RD/Res Scale during PvP combat or fast motion.
  - `Smart Frame Pacer` (`Boolean`, default `true`), `VRR Auto-Cap (Hz - 3)` (`Boolean`, default `false`) — Microsecond hybrid sleep+spin frame pacer with optional G-Sync/FreeSync `Hz - 3` cap.
- **Performance Engine 4.5 — Smart World & Chunk-Gen Engine**:
  - `Smart World Engine` (`Boolean`, default `true`) — Master toggle for fast world-entry, join RD ramp-in, pre-warmed Create World cache, adaptive chunk-gen threads, and async world saving (off = 100% vanilla).
  - `Fast World-Entry` (`Boolean`, default `true`) — Removes `prepareLevels` polling delays and enters as soon as the spawn chunk & safe ring are ready.
  - `Join RD Ramp-In` (`Boolean`, default `true`), `Initial Join RD` (`Number`: `4` – `12`, default `8`) — Joins at a snappy starting radius and expands outward cleanly via Seamless RD (`+2 ch/s`) without altering your saved Render Distance.
  - `Pre-Warm Create World` (`Boolean`, default `true`) — Preloads default datapacks & worldgen registries in the background on opening Singleplayer.
  - `Adaptive Chunk-Gen Threads` (`Boolean`, default `true`) — Bursts background chunk-gen priority during world load and yields to the Render thread during gameplay (auto-yields sizing to C2ME/ModernFix).
  - `Async Background World Save` (`Boolean`, default `true`) — Returns to the Title Screen immediately while saving singleplayer worlds in the background with safe re-entry/shutdown guards (auto-yields to FastQuit).
  - `World-Load Timing Toast` (`Boolean`, default `true`) — Displays a compact world-load timing breakdown toast upon entering a world.
- **One-Click Preset**:
  - `Performance Preset` (`Mode`: `Vanilla+`, `Balanced`, `Esports`, `Potato`, `Custom`, default `Balanced`) — Applies tuned profiles or switches cleanly to `Custom` on manual edits.

#### 42. **Resolution Scale**
Renders the 3D world (compatible with **Sodium** and **Distant Horizons**) at a smoothly scaled internal resolution and upscales it using cross-backend Blaze3D shaders (**FSR 1.0 EASU+RCAS**, **CAS Sharp**, **Linear**, **Nearest**) or backend-locked **Vulkan DLSS Super Resolution** & **Experimental DLSS Frame Generation** while keeping HUD, chat, and ClickGUI at **100% native resolution**. Unsupported options automatically show an inline ClickGUI lock badge (`🔒 Vulkan Only`, `🔒 RTX Only`, `🔒 DLSS DLL`, `🔒 FG JVM Arg`) and fall back safely to FSR 1.0.
- `Upscaler` (`Mode`: `FSR 1.0 (EASU + RCAS)`, `CAS Sharp`, `Linear (Smooth)`, `Nearest (Crisp)`, `DLSS Super Resolution`, default `FSR 1.0 (EASU + RCAS)`)
- `Sharpness` (`Number`: `0.00` – `1.00`, step `0.05`, default `0.35`) — RCAS / CAS sharpening strength.
- `Mode` (`Mode`: `Auto Dynamic`, `Fixed Scale`, default `Auto Dynamic`) — Dynamically steps in 5% increments to hold Target FPS or locks a constant scale.
- `Fixed Scale (%)` (`Number`: `50` – `100%`, step `5`, default `80%`)
- `Target FPS` (`Number`: `30` – `240` FPS, step `5`, default `60`)
- `Min Scale (%)` (`Number`: `50` – `95%`, step `5`, default `65%`)
- `Max Scale (%)` (`Number`: `60` – `100%`, step `5`, default `100%`)
- `DLSS Quality` (`Mode`: `DLAA (100%)`, `Ultra Quality (77%)`, `Quality (67%)`, `Balanced (58%)`, `Performance (50%)`, `Auto Dynamic`, default `Quality (67%)`) — Locked until Vulkan + RTX + DLSS DLLs are active.
- `DLSS Frame Generation (Experimental)` (`Boolean`, default `false`) — Requires Vulkan + RTX 40/50 + Streamline `sl.interposer.dll` + FG JVM arg.
- `Pause with Iris Shaders` (`Boolean`, default `true`) — Automatically pauses scaling when an Iris shaderpack is active.
- `Open DLSS Folder` (`Boolean`, action) — Opens `.minecraft/config/starclient/dlss/`.
- `Copy Frame Gen JVM Arg` (`Boolean`, action) — Copies `-Dorg.lwjgl.vulkan.libname=...sl.interposer.dll` to clipboard.

#### 42. **Nametags**
Upgrades overhead player nametags with health, ping, 3rd-person self-tag, scaling, and transparent backdrop support.
- `Transparent Background` (`Boolean`, default `false`)
- `Own Nametag (3rd Person)` (`Boolean`, default `true`) — Render your own nametag in `F5` third-person view.
- `Show Health` (`Boolean`, default `true`) — Append live heart HP readout (`❤ 20`).
- `Show Ping` (`Boolean`, default `true`) — Append network latency (`[24ms]`).
- `Scale` (`Number`: `0.5` – `2.5x`, step `0.1`, default `1.0`)
- `Distance Scale` (`Boolean`, default `false`) — Scale up distant nametags so they stay legible.

#### 43. **Item ESP**
Highlights dropped items on the ground with 2D/3D boxes, Chams fills, tracer lines, item icons, and stack count labels.
- `Style` (`Mode`: `Box 2D`, `Box 3D`, `Chams`, `Glowing`, default `Box 2D`)
- `Boxes` (`Boolean`, default `true`)
- `Tracers` (`Boolean`, default `true`)
- `Labels` (`Boolean`, default `true`) — Shows item name, stack count (`x64`), and distance (`m`).
- `Show Item Icon` (`Boolean`, default `true`)
- `Use Client Colors` (`Boolean`, default `true`) — Syncs box outlines & tracer lines to `Client Menu Color` and box/label fills to `Client Menu Background`.
- `Line Color` (`ColorMode`, default `Sky Blue`) — Custom box/tracer color when `Use Client Colors` is off.
- `Fill Color` (`ColorMode`, default `Slate`) — Custom box/label fill color when `Use Client Colors` is off.
- `Range` (`Number`: `4` – `100` blocks, step `1`, default `32`)

#### 44. **Low Health Vignette**
Renders a smooth heartbeat-pulsing vignette around the screen edges when your health drops at or below a configurable threshold.
- `Health Threshold` (`Number`: `2.0` – `16.0` HP, step `1.0`, default `8.0`)
- `Max Opacity %` (`Number`: `15` – `90%`, step `5`, default `55%`)
- `Pulse Speed` (`Number`: `0.5` – `5.0x`, step `0.5`, default `2.0`)
- `Use Client Color` (`Boolean`, default `false`)
- `Color` (`ColorMode`, default `Crimson`)

---

### 🛡 Player (17 Modules)

#### 43. **Armor HUD** `[HUD]`
Displays equipped armor pieces, optional held item, durability values, low-durability audio/visual alerts, and optional tool/Elytra break protection.
- `Orientation` (`Mode`: `Horizontal`, `Vertical`, default `Vertical`)
- `Mirror Items` (`Boolean`, default `false`) — Reverse armor display order (`Helmet ↔ Boots`).
- `Show Held Item` (`Boolean`, default `false`)
- `Low Durability Alert` (`Boolean`, default `true`) — Red warning flash when gear drops below `Warning Threshold %`.
- `Warning Threshold %` (`Number`: `5` – `30%`, step `1`, default `15%`)
- `Durability Sound Ping` (`Boolean`, default `true`) — Plays an alert chime and actionbar warning when armor, Elytra, or tools drop below threshold.
- `Prevent Tool Breaking` (`Boolean`, default `false`) — Stops mining, attacking, or right-clicking with valuable tools/weapons/Elytra at `≤ 2` durability so gear never shatters.
- `Durability` (`Mode`: `Show current & max Durability`, `Only current`, `Hidden`, default `Show current & max Durability`)

#### 44. **Inventory HUD** `[HUD]`
Floating real-time inventory preview widget plus an in-container **Inventory Search Bar** that highlights matching items and dims non-matches across item names, IDs, and lore lines.
- `Show HUD Widget` (`Boolean`, default `true`) — Can be disabled to use only the Inventory Search bar.
- `Include Hotbar` (`Boolean`, default `false`)
- `Show Offhand` (`Boolean`, default `true`)
- `Show Armor` (`Boolean`, default `false`)
- `Show Title` (`Boolean`, default `false`)
- `Highlight Selected` (`Boolean`, default `true`)
- `Show Slot Backgrounds` (`Boolean`, default `true`)
- `Hide in Inventory` (`Boolean`, default `true`)
- `Inventory Search` (`Boolean`, default `true`) — Places an instant search bar below container/creative screens.

#### 45. **Auto Tool**
Automatically switches to the fastest hotbar tool when mining a block.
- `Switch Back` (`Boolean`, default `true`) — Return to your previous hotbar slot after mining.

#### 46. **Free Look** *(Hold Key: `G`)*
Hold to orbit a `360°` third-person camera freely around your character without changing your movement heading.

#### 47. **Auto Armor**
Automatically equips higher-protection armor pieces from your inventory.
- `Delay` (`Number`: `5` – `40` ticks, step `5`, default `10`)

#### 48. **Auto Totem**
Automatically swaps a *Totem of Undying* from your inventory into your off-hand whenever your off-hand empties.

#### 49. **Auto Eat**
Automatically eats food when your hunger drops below a configurable threshold.
- `Hunger Threshold` (`Number`: `1` – `19`, step `1`, default `12`)
- `Select Food` (`Boolean`, default `true`) — Automatically select food from your hotbar if needed.

#### 50. **Auto Fish**
Automatically detects bobber bites, reels in catches, and recasts your fishing rod.
- `Auto Recast` (`Boolean`, default `true`)

#### 51. **Auto Chest Loot**
Quickly transfers all items from opened chests into your inventory.
- `Delay` (`Number`: `0` – `10` ticks, step `1`, default `1`)
- `Close After` (`Boolean`, default `true`) — Automatically close the chest once looted.

#### 52. **Nick-Tool**
Client-side name hider and streamer utility to replace your own name and other players' names across chat, nametags, and UI.
- `Your Nick` (`Text`, default `""`) — Custom display name shown for yourself.
- `Nick List` (`NickEntryListSetting`) — Manage real-username → custom-nickname mappings.

#### 53. **Quick Commands**
Bind custom hotkeys to instantly run server commands (`/hub`, `/l`, `/play ...`) or send chat messages.
- `Command Macros` (`MacroListSetting`) — Opens the **Command Macros Manager** modal.
- `Chat Feedback` (`Boolean`, default `false`) — Print a client confirmation in chat when a macro fires.

#### 54. **Auto Respawn**
Automatically respawns you upon dying with an optional delay timer and Death screen countdown banner.
- `Respawn Delay` (`Number`: `0.0` – `10.0s`, step `0.1`, default `0.0`)
- `Show Countdown` (`Boolean`, default `true`)

#### 55. **Auto Reconnect**
Automatically reconnects to your last multiplayer server when disconnected, featuring live countdown controls, exponential backoff, kick filtering, and post-reconnect hub commands.
- `Reconnect Delay` (`Number`: `1.0` – `60.0s`, step `0.5`, default `5.0`) — Base delay in seconds before retrying.
- `Exponential Backoff` (`Boolean`, default `true`) — Scales retry delay after consecutive failed reconnect attempts (`5s → 10s → 20s → 30s`).
- `Smart Kick Filter` (`Boolean`, default `true`) — Pauses auto-reconnect when banned, not whitelisted, outdated client/server, or invalid session.
- `Server Freeze Warning` (`Boolean`, default `true`) — Allows freeze banner alerts alongside `Server Info`.
- `Rejoin Command Enabled` (`Boolean`, default `false`) — Runs a fallback command `1.5s` after auto-reconnecting when no per-server command is configured.
- `Rejoin Command` (`Text`, default `""`) — Default command to execute after auto-reconnecting (e.g. `/server survival`).

#### 56. **Better Screenshots**
Asynchronous lag-free `F2` screenshot saving with automatic Windows clipboard image copy, interactive chat action buttons, and custom output resolutions (`720p`, `1080p`, `1440p`, `4K`, `8K`, or `Custom`).
- `Resolution` (`Mode`: `Native`, `720p`, `1080p`, `1440p`, `4K`, `8K`, `Custom`, default `Native`) — Output resolution for screenshots (resamples seamlessly from any window or monitor size).
- `Keep Aspect Ratio` (`Boolean`, default `true`) — Preserves your display's perspective ratio (16:9, 16:10, 21:9 ultrawide) so blocks and geometry never stretch or squish.
- `Custom Width` (`Number`: `320` – `7680px`, step `10`, default `1920`) — Custom horizontal resolution when `Resolution` is set to `Custom`.
- `Custom Height` (`Number`: `240` – `4320px`, step `10`, default `1080`) — Custom vertical resolution when `Resolution` is set to `Custom`.
- `Auto Copy to Clipboard` (`Boolean`, default `true`) — Copies the captured PNG image directly to your system clipboard.
- `Chat Action Buttons` (`Boolean`, default `true`) — Appends clickable `[Open]`, `[Folder]`, and `[Copy]` chips in chat.

#### 57. **Container Preview**
Renders an inline glassmorphic preview card anchored cleanly outside the item tooltip when hovering **Shulker Boxes** (`3×9` grid), **Ender Chests** (cached `3×9` contents), or **Filled Maps** (`128×128` live canvas).
- `Display Mode` (`Mode`: `Always`, `Hold Key`, default `Always`)
- `Preview Key` (`Mode`: `Shift`, `Ctrl`, `Alt`, default `Shift`) — Shows a non-overlapping `Hold [Key] to preview` badge below the tooltip until pressed.
- `Shulker Boxes` (`Boolean`, default `true`)
- `Filled Maps` (`Boolean`, default `true`)
- `Ender Chest` (`Boolean`, default `true`)

#### 58. **Death Recap** `[HUD]`
Comprehensive post-death summary card on the Death Screen displaying killer name & 3D skin avatar, weapon used, lost XP levels, coordinates, and dimension, with one-click `[📌 Set Waypoint]` and `[📋 Copy Coords]` buttons. Fully draggable and resizable in the HUD Editor with custom background/text theme colors.
- `Auto Death Waypoint` (`Boolean`, default `true`) — Automatically registers a red death waypoint at your death coordinates.
- `Show Killer Avatar` (`Boolean`, default `true`) — Render the killer's 3D skin face avatar when slain by a player.
- `Auto Open Waypoint Screen` (`Boolean`, default `false`) — Immediately open the Waypoint Manager upon death.

#### 59. **Radial Quick-Swap** *(Hold Key: `R`)*
Glassmorphic 8-slice circular wheel centered on your crosshair while holding a hotkey to instantly equip weapons, tools, water buckets, pearls, and food without scrolling the hotbar.
- `Mode` (`Mode`: `Smart Survival`, `Hotbar Slots (1-8)`, default `Smart Survival`) — `Smart Survival` automatically finds your best Sword, Pickaxe, Axe, Shovel, Water Bucket, Ender Pearl, Food/Gapple, and Blocks/Bow; `Hotbar Slots (1-8)` maps directly to slots 1–8.
- `Radius` (`Number`: `60` – `130px`, step `5`, default `85`) — Circular wheel distance from crosshair.
- `Show Item Count` (`Boolean`, default `true`) — Display item stack counts on wheel slices.
- `Play Sound` (`Boolean`, default `true`) — Plays an equipment click sound when releasing on a slot.

#### 60. **Low Blocks**
Monitors bridging blocks (Wool, Wood, Terracotta, Concrete, End Stone, Sandstone, Glass, Stone) and alerts you before you run out and fall into the void.
- `Warning Threshold` (`Number`: `4.0` – `64.0`, step `4.0`, default `16.0`) — Remaining block count to trigger warning.
- `Critical Threshold` (`Number`: `2.0` – `16.0`, step `2.0`, default `4.0`) — Block count to escalate to urgent critical alert.
- `Sound Alert` (`Boolean`, default `true`) — Play a warning audio chime when block count drops low.
- `Sound Type` (`Mode`: `Pling`, `Ding`, `Bass`, `Bell`, `Anvil`, default `Pling`)
- `Screen Badge` (`Boolean`, default `true`) — Display floating warning pill badge on screen.
- `Actionbar Alert` (`Boolean`, default `false`) — Send urgent actionbar alert text.
- `Only When Holding` (`Boolean`, default `true`) — Only warn while holding a bridge block in main or offhand.
- `Sound Cooldown` (`Number`: `1.0` – `10.0s`, step `0.5`, default `3.0`)

#### 61. **Slot Lock** *(Default Key: `L`)*
Locks any hotbar, inventory, armor, or offhand slot (press the hotkey while hovering a slot in any inventory/container, or while holding a hotbar slot in-game) with a crisp pixel-art padlock icon so you never accidentally drop (`Q` / `Ctrl+Q`), shift-click into chests, or swap your prized items. Locked slots persist automatically per profile.
- `Block Dropping (Q)` (`Boolean`, default `true`) — Prevent dropping locked items with `Q` / `Ctrl+Q` in-world or inside containers.
- `Block Moving & Swapping` (`Boolean`, default `true`) — Prevent picking up, Shift-clicking, or hotbar-swapping (`1–9` / `F`) locked slots inside containers.
- `Block Offhand Swap (F)` (`Boolean`, default `true`) — Prevent swapping a locked hotbar or offhand slot with `F`.
- `Show on Hotbar` (`Boolean`, default `true`) — Display a subtle pixel padlock icon on locked hotbar & offhand slots on the HUD.
- `Show Slot Border` (`Boolean`, default `true`) — Draw a crisp colored outline around locked slots (flashes red when a drop or move is blocked).
- `Use Client Color` (`Boolean`, default `false`) — Match lock badge & border color to Client Menu Color.
- `Lock Color` (`ColorMode`, default `Gold`) — Lock badge & border color when `Use Client Color` is off.
- `Sound Feedback` (`Boolean`, default `true`) — Play subtle chimes when locking, unlocking, or blocking a drop.
- `Clear All Locks` (`Boolean`, action) — Immediately unlock every currently locked slot.

#### 62. **Sound Muffler**
Selectively mute or quietly lower annoying individual Minecraft sounds without reducing your overall game volume, featuring 11 one-click sound category toggles and a custom filter modal with a live **Recently Played Sounds** 1-click mute list.
- `Muffle Volume (%)` (`Number`: `0` – `50%`, step `5`, default `0%`) — `0%` silences matched sounds completely; higher values quietly scale down their volume.
- `Custom Sounds` (`MutedSoundListSetting`) — Opens the custom filter editor to add custom sound IDs/substrings or 1-click mute any recently played sound.
- One-Click Presets (`Boolean`): `Nether Portals` (default `true`), `Rain & Thunder`, `Villagers`, `Endermen`, `Minecarts`, `Pistons`, `Fire & Lava`, `Elytra Wind`, `Water & Cave Ambient`, `Farm Animals`, `Beacon & Conduit`.

#### 63. **Crafting Calculator** *(Default Key: `O`)*
Glassmorphic bulk crafting material calculator (press `O` in-game or while hovering any item in an inventory/chest) merging your unlocked recipes with 80+ curated Minecraft recipes, supporting recursive raw-material expansion, stack breakdowns, live inventory availability comparison, and 1-click clipboard shopping-list export.
- `Open Calculator` (`Boolean`, action) — Open the Crafting Material Calculator immediately from ClickGUI.
- `Default Raw Breakdown` (`Boolean`, default `false`) — Automatically expand crafted intermediates (like Planks/Chests/Sticks) into raw materials when opening.

#### 64. **Death History** *(Default Key: `]`)*
Persistent per-world timeline (`death_history.json`) recording every death — timestamp, killer/cause, coordinates, dimension, lost XP levels, and a full visual snapshot of carried armor, offhand, and inventory items (using a rolling alive snapshot so server death-clears never lose loot info), complete with 1-click **Pin Waypoint** and **Copy Coords**.
- `Open Death History` (`Boolean`, action) — Open the Death History & Loot Log modal immediately.
- `Record Dropped Loot` (`Boolean`, default `true`) — Snapshot carried armor, offhand, and inventory stacks on every death.
- `Max Saved Deaths` (`Number`: `10` – `200`, step `10`, default `50`)
- `Clear History` (`Boolean`, action) — Delete all saved death history entries.

---

### 🚀 Movement (3 Modules)

#### 61. **Toggle Sprint** *(Default Key: `V`)*
Automatically engages sprinting whenever moving forward.

#### 62. **Safe Walk**
Prevents you from accidentally walking off block edges without needing to hold sneak.

#### 63. **Toggle Sneak**
Tap your sneak key once to stay crouched hands-free.
- `Unsneak in Containers` (`Boolean`, default `true`) — Temporarily release sneak when opening inventories/chests.

---

### 🌍 World (21 Modules)

#### 64. **Time Changer** *(Default Key: `T`)*
Overrides the client-side sky time and lighting without affecting the server.
- `Preset` (`Mode`: `Custom`, `Sunrise`, `Morning`, `Noon`, `Afternoon`, `Sunset`, `Night`, `Midnight`, default `Noon`)
- `Time` (`Number`: `0` – `24000` ticks, step `100`, default `6000`) — Used when `Preset` is set to `Custom`.

#### 65. **Weather Changer**
Overrides client-side weather rendering independently of server weather.
- `Weather` (`Mode`: `Clear`, `Rain`, `Thunder`, default `Clear`)

#### 66. **Waypoints**
Per-server and per-world 3D waypoints with vertical beacon beams, distance badges, dimension isolation, optional Nether `8:1` coordinate projection, automatic death markers, and an inline ClickGUI overview list + full Waypoint Manager modal.
- `Show Beam` (`Boolean`, default `true`)
- `Show Distance` (`Boolean`, default `true`)
- `Auto Death Waypoint` (`Boolean`, default `true`) — Automatically records/updates your `Last Death` location.
- `Cross-Dimension Sync (8:1)` (`Boolean`, default `false`) — Project Overworld ↔ Nether coordinates (`÷8` / `×8`).
- `Scale` (`Number`: `0.5` – `2.5x`, step `0.1`, default `1.0`)
- `Max Distance` (`Number`: `100` – `30000` blocks, step `100`, default `5000`)
- `Quick Add Action` (`Mode`: `Open Creator`, `Instant Save`, default `Open Creator`)
- `Waypoints List` (`WaypointListSetting`) — Inline overview list (`[OW]` / `[Nether]` / `[End]` tags, visibility toggle, edit, delete, and `+ Add Waypoint`).

#### 67. **Light Overlay**
Renders a 3D mob-spawn grid on nearby solid surfaces: **Red** markers where hostile mobs can spawn anytime (`skyLight == 0`) and **Yellow** markers where hostile mobs can spawn at night (`skyLight > 0`).
- `Style` (`Mode`: `Cross`, `Square`, `Diamond`, default `Cross`)
- `Range` (`Number`: `6` – `32` blocks, step `2`, default `16`)
- `Show Night Spawns` (`Boolean`, default `true`)
- `Max Safe Block Light` (`Number`: `0` – `7`, step `1`, default `0`)
- `Line Thickness` (`Number`: `1.0` – `3.5px`, step `0.5`, default `1.5`)

#### 68. **Chunk Borders**
Renders clean customizable `16×16` chunk boundary wireframes, `16`-block vertical sub-chunk rings, neighbor chunk corners, and automatic **Slime Chunk** floor highlights when the world seed is known.
- `Use Client Color` (`Boolean`, default `false`)
- `Border Color` (`ColorMode`, default `Yellow`)
- `Show Sub-Chunks` (`Boolean`, default `true`)
- `Show Wall Grid` (`Boolean`, default `true`)
- `Show Neighbor Corners` (`Boolean`, default `true`)
- `Highlight Slime Chunks` (`Boolean`, default `true`)
- `Height Range` (`Number`: `16` – `96` blocks, step `16`, default `32`)
- `Line Thickness` (`Number`: `1.0` – `4.0px`, step `0.5`, default `1.5`)

#### 69. **Spawner Overlay**
Highlights nearby **Mob Spawners**, **Trial Spawners**, and **Vaults** with 3D bounding boxes, mob type & `● Active` / `○ Standby` badges, and a 3D `16`-block player activation radius ring.
- `Highlight Box` (`Boolean`, default `true`)
- `Activation Radius (16m)` (`Boolean`, default `true`) — Renders a 16-block activation ring (Green when inside `≤ 16m`, Red when outside).
- `Show Info Label` (`Boolean`, default `true`)
- `Include Trial & Vaults` (`Boolean`, default `true`)
- `Tracers` (`Boolean`, default `false`)
- `Use Client Color` (`Boolean`, default `false`)
- `Color` (`ColorMode`, default `Gold`)
- `Range` (`Number`: `16` – `96` blocks, step `8`, default `48`)
- `Line Thickness` (`Number`: `1.0` – `4.0px`, step `0.5`, default `1.5`)

#### 70. **Tactical Ping** *(Default Key: `Z`)*
Apex/Shooter-style 3D tactical crosshair ping marker (press hotkey up to `150` blocks away; hold `Sneak` + hotkey to clear all active pings) that automatically detects **Enemies**, **Allies / Friends**, **Primed TNT / Fireballs**, **Beds**, **Chests**, **Resources**, **Spawners**, and **Locations** with 3D beams, highlight boxes, and off-screen edge arrows.
- `Duration (s)` (`Number`: `5.0` – `60.0s`, step `5.0`, default `15.0`)
- `Max Range` (`Number`: `30` – `250` blocks, step `10`, default `150`)
- `Max Pings` (`Number`: `1` – `6`, step `1`, default `4`)
- `Show Beam` (`Boolean`, default `true`)
- `Show Coordinates` (`Boolean`, default `false`)
- `Off-Screen Arrows` (`Boolean`, default `true`)
- `Sound Effect` (`Boolean`, default `true`)
- `Chat Callout` (`Mode`: `Off`, `Send Chat Message`, `Copy to Clipboard`, default `Off`)
- `Use Client Color` (`Boolean`, default `false`)
- `Color` (`ColorModeSetting`, default `Sky Blue`)
- `Clear All Pings` (`Boolean`, default `false`) — Click to immediately remove active markers.

#### 71. **Villager Trades**
Enhances the Villager Trading UI by highlighting **Max-Level & Rare Enchanted Books** (`Mending`, `Protection IV`, `Sharpness V`, `Unbreaking III`, `Looting III`, `Fortune III`, etc.) and enchanted gear, displaying a glassmorphic **Trade Inspector** side panel with vanilla-accurate emerald price ratings (`GREAT` / `FAIR` / `PRICY` / `CURSE`), and playing roll alerts when rerolling Librarians.
- `Highlight Trade Rows` (`Boolean`, default `true`) — Draw glowing borders & star markers on notable offers inside the trade list.
- `Show Inspector Panel` (`Boolean`, default `true`) — Display a Trade Inspector side panel listing all enchanted trades and ratings at a glance.
- `Only Show When Enchanted` (`Boolean`, default `true`) — Automatically hide the Inspector panel for non-enchanted villagers.
- `Include Enchanted Gear` (`Boolean`, default `true`) — Also inspect enchanted armor, tools, and weapons from Smiths and Fletchers.
- `Show Price Ratings` (`Boolean`, default `true`) — Show `GREAT` / `FAIR` / `PRICY` emerald cost badges (plus `↓` discount indicators).
- `Highlight Only Max Level` (`Boolean`, default `false`) — Only highlight max-level or treasure enchantments (and curses).
- `Roll Alert Sound` (`Boolean`, default `true`) — Play a celebratory chime when a Villager offers a Max-Level or Treasure book.
- `Roll Alert Toast` (`Boolean`, default `true`) — Push a slide-in corner Toast summarizing the best Librarian roll.
- `Alert Only Great Prices` (`Boolean`, default `false`) — Only alert when the book also has a `GREAT` emerald cost.

#### 72. **Anvil Helper**
Enhances Minecraft's Anvil GUI with per-slot Prior Work Penalty / Anvil Use badges (`2/6`), true XP level cost calculation past vanilla's `"Too Expensive!"` (40+) cap, conflicting enchantment warnings, and a live reverse-order Swap XP Optimizer (`"💡 Swap inputs: Save X lvls!"`).
- `Show Slot Use Badges` (`Boolean`, default `true`) — Display compact anvil-use badges below the Anvil input slots.
- `Show True Cost (40+)` (`Boolean`, default `true`) — Reveal the real XP level cost when vanilla displays `"Too Expensive!"`.
- `Swap Order Optimizer` (`Boolean`, default `true`) — Alert whenever swapping left and right inputs reduces XP cost.
- `Show Helper Panel` (`Boolean`, default `true`) — Display the glassmorphic Anvil Helper panel beside the Anvil UI.
- `Always Show Panel` (`Boolean`, default `false`) — Keep the helper panel visible even when the Anvil is empty.

#### 73. **Brewing Guide**
Interactive glassmorphic Potion Brewing Guide beside Minecraft's Brewing Stand UI displaying all vanilla potion recipes with ingredient icons, live inventory ownership checks (`✓`), an `All` / `Have` filter toggle, Redstone/Glowstone/Corrupt badges, and a modifier legend.
- `Highlight Owned` (`Boolean`, default `true`) — Highlight recipes whose ingredient is currently in your inventory or Brewing Stand.
- `Show Modifier Legend` (`Boolean`, default `true`) — Display the modifier legend (`Redstone +Time`, `Glowstone +II`, `Gunpowder Splash`, `Dragon's Breath Lingering`).

#### 74. **Furnace Helper**
Glassmorphic side panel for Furnaces, Blast Furnaces (`2×`), and Smokers (`2×`) displaying exact remaining stack smelt time (`mm:ss`), live smelt & fuel progress bars, exact fuel needed (Coal, Blaze Rods, Dried Kelp Blocks, Lava Buckets), and a **Fuel Waste Warning** when burning high-capacity fuel on small stacks.
- `Fuel Waste Warning` (`Boolean`, default `true`) — Warn when a single fuel unit would waste burn capacity on a small input stack.
- `Always Show Panel` (`Boolean`, default `false`) — Keep the Furnace Helper panel visible even when empty and idle.

#### 75. **Enchant & Grindstone**
Enhances both Enchanting Tables (scanning the `5×2×5` bookshelf ring for `0–15` active bookshelves and flagging torches/carpets/blocks obstructing air gaps) and Grindstones (previewing exact vanilla XP orb/level returns and warning before stripping Treasure enchantments like `Mending`, `Soul Speed`, `Swift Sneak`, `Wind Burst`, or `Frost Walker`).
- `Enchanting Table Helper` (`Boolean`, default `true`) — Show bookshelf count (`0–15`), max-level readiness, and obstructed-gap alerts beside the Enchanting Table UI.
- `Grindstone Helper` (`Boolean`, default `true`) — Preview exact min–max XP orbs, estimated level gain, and Curse reminders beside the Grindstone UI.
- `Treasure Enchant Warning` (`Boolean`, default `true`) — Highlight treasure enchantments with a crimson warning before disenchanting.

#### 76. **Beacon Helper**
Enhances Beacon screens with a Pyramid Tier (`0–4`) & Range (`±20m` – `±50m`) helper panel showing exact remaining mineral blocks for the next tier, sky-beam obstruction alerts, and active Primary/Secondary effects — plus renders glowing 3D Beacon coverage boundaries and floating `Inside`/`Outside` badges in the world.
- `Show Beacon UI Panel` (`Boolean`, default `true`) — Display the Pyramid & Range helper panel beside the Beacon UI.
- `Show 3D Range Box` (`Boolean`, default `true`) — Render glowing 3D horizontal Beacon coverage boundaries around nearby Beacons.
- `Show Beacon Label` (`Boolean`, default `true`) — Show floating tier, range, and `Inside`/`Outside` badges above Beacons.
- `Scan Range` (`Number`: `24` – `160` blocks, step `8`, default `96`)
- `Use Client Color` (`Boolean`, default `true`) — Match 3D boundary lines to Client Menu Color.
- `Color` (`ColorMode`, default `Sky Blue`) — Custom 3D boundary color when `Use Client Color` is off.
- `Line Thickness` (`Number`: `1.0` – `4.0px`, step `0.5`, default `1.5`)

#### 77. **Redstone Inspector**
Crisp glassmorphic crosshair HUD badge inspecting Redstone Dust (`0–15` power + 15-segment signal bar), Repeaters (delay ticks & locked state), Comparators (`Compare`/`Subtract`), Note Blocks (exact musical pitch `F#3`–`F#5` & instrument), Daylight Detectors, Observers, Copper Bulbs, Pistons, Hoppers, Crafters, and comparator-readable blocks (Composter, Cauldron, Cake, Beehive, Respawn Anchor, Chiseled Bookshelf, End Portal Frame, Jukebox, Lectern).
- `Position` (`Mode`: `Below Crosshair`, `Top Center`, default `Below Crosshair`)
- `Show Signal Bar` (`Boolean`, default `true`) — Render a 15-segment color-coded signal bar.
- `Show Note Pitch` (`Boolean`, default `true`) — Show exact musical note pitch (`F#3`–`F#5`) on Note Blocks.
- `Show Containers & Misc` (`Boolean`, default `true`) — Also inspect comparator-readable blocks (Composter, Cauldron, Cake, Beehive, Respawn Anchor, etc.).

#### 78. **World Map** *(Default Key: `M`)*
Fullscreen zoomable & pannable interactive World Map that caches explored chunks per world/server and dimension (persisted to `.minecraft/config/starclient/worldmap/`), renders Waypoint pins and loaded players/friends, displays live cursor coordinates, biome, distance & Overworld ↔ Nether conversion, and offers a right-click context menu to create/edit/delete Waypoints or copy coordinates.
- `Open World Map` (`Boolean`, action) — Open the World Map immediately from ClickGUI.
- `Show Waypoints` (`Boolean`, default `true`)
- `Show Players` (`Boolean`, default `true`)
- `Show Chunk Grid` (`Boolean`, default `false`) — Overlay `16×16` chunk boundaries (toggleable in-map with `G`).
- `Show Coordinates & Biome` (`Boolean`, default `true`)
- `Save Explored Map` (`Boolean`, default `true`) — Save explored terrain tiles to disk automatically.
- `Clear Map Cache` (`Boolean`, action) — Clear cached terrain for the current world/dimension.

#### 79. **Storage Finder** *(Default Key: `X`)*
Automatically remembers the contents of opened **Chests**, **Double Chests**, **Barrels**, **Shulker Boxes** (including nested Shulker items inside chests), **Hoppers**, and **Dispensers/Droppers** per world/server and dimension (`storage_finder.json`). Press `X` to search by item name, custom name, enchantment (`mending`, `protection iv`), or potion effect, then highlight every matching container in 3D through walls with pulsing outlines, exact item counts (`×256`), distances, and 1-click Waypoint pinning.
- `Open Storage Finder` (`Boolean`, action) — Open the Base Storage Search overlay immediately.
- `Clear Active Highlight` (`Boolean`, action) — Clear active 3D highlights immediately.
- `Index Nested Shulkers` (`Boolean`, default `true`) — Also index items stored inside Shulker Boxes placed inside chests/barrels.
- `Show 3D Boxes` (`Boolean`, default `true`) — Draw pulsing 3D outline boxes around matching containers (merged cleanly for Double Chests).
- `Show Labels` (`Boolean`, default `true`) — Show floating item count (`×128`) and distance tags.
- `Tracers` (`Boolean`, default `false`) — Draw tracer lines from crosshair to matching containers.
- `Highlight Duration (s)` (`Number`: `0` – `300s`, step `15`, default `90`) — `0` stays active until manually cleared.
- `Auto-Clear When Opened` (`Boolean`, default `false`) — Automatically clear highlights when opening a matched container.
- `Max Range` (`Number`: `16` – `256` blocks, step `16`, default `128`)
- `Use Client Color` (`Boolean`, default `true`) / `Color` (`ColorMode`, default `Sky Blue`) / `Line Thickness` (`Number`: `1.0` – `4.0px`, default `2.0`)
- `Clear Storage Cache` (`Boolean`, action) — Clear indexed containers for the current world/dimension.

#### 80. **Sign Templates** *(Default Key: `[`)*
Adds a sleek `[📋 Copy]`, `[📥 Paste]`, `[★ Save]`, `[📑 Templates ▾]`, and `[Clear]` toolbar inside Minecraft's Sign Editor (positioned cleanly below the Color Formatting Bar) plus a quick-copy hotkey (`[`) when looking at any placed Sign (front or back) to clone labels across storage rooms (`sign_templates.json`).
- `Show Sign Editor Bar` (`Boolean`, default `true`) — Display the Copy/Paste/Templates toolbar in the Sign Editor.
- `Sync OS Clipboard` (`Boolean`, default `true`) — Also copy sign lines to your Windows clipboard.

#### 81. **Lag Inspector** *(Default Key: `;`)*
Pinpoints FPS drops in bases and lobbies by scanning loaded chunks, breaking down all **Entities** and **Block Entities** by type with heat bars, ranking the **Hottest Chunks** by weighted lag score, offering 1-click **3D Hotspot Highlighting** & Waypoint pinning, and featuring a live **`⚡ Profiler`** tab tracking 240-frame avg ms, **1% Low FPS**, heap allocation rate (`MB/s`), subsystem EMA/peak timings, active `Resolution Scale`, and live Performance Engine 3.0 cull counters (`/sec`).
- `Open Lag Inspector` (`Boolean`, action) — Scan and open the Lag & Entity Hotspot Inspector immediately.
- `Clear 3D Highlight` (`Boolean`, action) — Clear active 3D hotspot highlights.
- `Scan Range` (`Number`: `32` – `256` blocks, step `16`, default `96`)
- `Top Highlighted Chunks` (`Number`: `1` – `15`, step `1`, default `5`)
- `Line Thickness` (`Number`: `1.0` – `4.0px`, step `0.2`, default `1.8`)

#### 82. **Loom Designer**
Interactive glassmorphic Banner Designer & Pattern Guide beside Minecraft's Loom UI with 10 built-in banner presets, authentic 3D banner previews, 1-click **Save Banner** from the Loom into persistent custom presets (`banner_presets.json`), live prefix step-by-step progress tracking, Dye & Pattern Item inventory checks, and **1-click Auto-Select Pattern** directly inside the Loom.
- `Check Inventory Dyes` (`Boolean`, default `true`) — Display live inventory availability checks for required banners, dyes, and special pattern items.
- `Auto-Select Pattern` (`Boolean`, default `true`) — Click any step in the guide to automatically select that exact pattern inside the Loom.

#### 83. **Mount Inspector**
Shows exact **Speed (`b/s`)**, simulated **Jump Height (blocks)**, **Max Health**, **Chest Slots**, **Armor**, and a **`0–100%` quality tier rating** for Horses, Donkeys, Mules, Camels, Llamas, Happy Ghasts, and pets (`Wolf`, `Cat`, `Parrot`) across a crosshair/riding HUD card, mount inventory side panel, and `★ BEST` 3D herd markers.
- `Show HUD Overlay` (`Boolean`, default `true`), `HUD Position` (`Mode`: `Top Center`, `Crosshair Right`, `Bottom Left`, `Bottom Right`, default `Top Center`)
- `Inspect Range` (`Number`: `4` – `24` blocks, step `1`, default `12`)
- `Show While Riding` (`Boolean`, default `true`), `Show Inventory Panel` (`Boolean`, default `true`), `Inspect Pets` (`Boolean`, default `true`)
- `Highlight Best in Herd` (`Boolean`, default `true`), `Show All Herd Tiers` (`Boolean`, default `false`), `Herd Highlight Range` (`Number`: `8` – `48` blocks, step `4`, default `24`)
- `Use Client Color` (`Boolean`, default `true`), `Color` (`ColorMode`, default `Sky Blue`)

#### 84. **Mob Cap & Spheres** *(Default Key: `'`)*
Displays live nearby **Hostile (`70`)**, **Passive (`10`)**, **Water (`25`)**, and **Ambient (`15`)** mob cap progress bars and draws **3D `24m` No-Spawn**, **`32m` Random Despawn**, and **`128m` Instant Despawn** spheres around you or a pinned AFK spot (press `'` to pin/unpin).
- `Show Mob Cap HUD` (`Boolean`, default `true`), `HUD Position` (`Mode`: `Top Right`, `Top Left`, `Bottom Right`, `Bottom Left`, default `Top Right`), `Show All Categories` (`Boolean`, default `true`), `Exclude Named & Riding` (`Boolean`, default `true`)
- `Show 3D Spheres` (`Boolean`, default `true`), `Sphere Style` (`Mode`: `Rings`, `Full Wireframe`, `Equatorial Only`, default `Rings`), `Show 24m No-Spawn` (`Boolean`, default `true`), `Show 32m Despawn Ring` (`Boolean`, default `true`), `Show 128m Instant Despawn` (`Boolean`, default `true`), `Show 3D Labels` (`Boolean`, default `true`), `Line Thickness` (`Number`: `1.0` – `4.0px`, step `0.5`, default `1.5`)
- `Use Client Color` (`Boolean`, default `true`), `Color` (`ColorMode`, default `Sky Blue`), `Distinct Sphere Colors` (`Boolean`, default `true`)
- `Pin Current Position` (`Boolean`, action), `Clear Pinned Spot` (`Boolean`, action)

---

### 🖥 Server (11 Modules)

#### 70. **Hypixel Level Head**
Displays players' Hypixel Network, Bedwars, or SkyWars level badges above their heads *(requires `Hypixel API Key` in Client Settings)*.
- `Level Type` (`Mode`: `Network`, `Bedwars`, `Skywars`, default `Network`)
- `Level Color` (`ColorMode`, default `Gold`)
- `Show Prefix` (`Boolean`, default `true`)
- `Background` (`Boolean`, default `true`)
- `Show Self` (`Boolean`, default `false`)
- `Hypixel Only` (`Boolean`, default `true`)
- `Range` (`Number`: `1` – `256` blocks, step `1`, default `64`)
- `Y Offset` (`Number`: `-60` – `20`, step `1`, default `-20`)
- `Update Interval` (`Number`: `10` – `600s`, step `10`, default `60`)

#### 71. **Hypixel Player Stats** *(Experimental)*
One-shot action keybind that looks up a player's Bedwars, SkyWars, and Duels statistics via the Hypixel API and prints a formatted summary in chat.
- `Target` (`Mode`: `Crosshair`, `Nearest`, `Self`, default `Crosshair`)
- `Bedwars` (`Boolean`, default `true`)
- `SkyWars` (`Boolean`, default `true`)
- `Duels` (`Boolean`, default `true`)
- `Show Level` (`Boolean`, default `true`)
- `Show Wins/Losses` (`Boolean`, default `true`)
- `Show Kills/Deaths` (`Boolean`, default `true`)
- `Show Extras` (`Boolean`, default `false`) — Finals, beds broken, goals, assists, winstreak.
- `Hypixel Only` (`Boolean`, default `true`)
- `Range` (`Number`: `1` – `256` blocks, step `1`, default `64`)
- `Cache Duration` (`Number`: `30` – `3600s`, step `30`, default `300`)
- `Debug` (`Boolean`, default `true`)

#### 72. **TNT Timer**
Renders a live color-coded countdown timer (`seconds`) above primed TNT entities.

#### 73. **Auto GG**
Automatically sends customizable `GG` and `GLHF` messages on match end/start across major multiplayer servers with anti-spoof chat detection.
- `GG Message` (`Text`, default `"gg"`)
- `GG Delay` (`Number`: `0.0` – `5.0s`, step `0.1`, default `1.0`)
- `Auto GLHF` (`Boolean`, default `false`)
- `GLHF Message` (`Text`, default `"glhf"`)
- `GLHF Delay` (`Number`: `0.0` – `5.0s`, step `0.1`, default `1.0`)
- `Cooldown` (`Number`: `3` – `30s`, step `1`, default `8`)

#### 74. **Bed Defense (Base Defense)**
Scans nearby beds in Bedwars and renders a floating glassmorphic card above each bed displaying its defense layers (`Obsidian`, `End Stone`, `Wood`, `Clay`, `Glass`, `Wool`, `Water`), 3D block icons, layer order, and `⚠ Exposed` warnings when a bed is uncovered or has missing defense blocks.
- `Highlight Bed` (`Boolean`, default `true`) — Renders a glowing 3D highlight bounding box around the bed.
- `Show Block Icons` (`Boolean`, default `true`) — Renders miniature 3D floating block icons for each defense layer.
- `Show Layer Names` (`Boolean`, default `true`) — Displays text badges for each layer material.
- `Show Exposed Alert` (`Boolean`, default `true`) — Shows a red `⚠ EXPOSED` warning badge if the bed is directly accessible without mining defenses.
- `Max Layers` (`Number`: `1` – `4`, step `1`, default `3`) — Number of block defense layers to inspect outward from the bed.
- `Range` (`Number`: `8` – `96` blocks, step `8`, default `48`) — Detection radius in blocks around the player.

#### 75. **Fireball Alert**
Tracks incoming fireballs in Bedwars and mini-games to warn you before they hit or knock you off bridges.
- `Sound Alert` (`Boolean`, default `true`) — Play a warning chime when an incoming fireball is detected.
- `Sound Type` (`Mode`: `Bell`, `Pling`, `Ding`, `Anvil`, `Bass`, default `Bell`)
- `Screen Warning` (`Boolean`, default `true`) — Display a high-visibility pulsing warning banner on screen with distance & ETA.
- `Direction Arrow` (`Boolean`, default `true`) — Display directional pointer (`▲ Ahead`, `◀ Left`, `▶ Right`, `▼ Behind`) indicating where the fireball is coming from.
- `World Box` (`Boolean`, default `true`) — Draw a 3D glowing highlight box around the fireball in the world.
- `Tracer Line` (`Boolean`, default `true`) — Draw a 3D tracer line from screen center towards the fireball.
- `Detection Range` (`Number`: `20.0` – `100.0` blocks, step `5.0`, default `60.0`)
- `Direct Threat Only` (`Boolean`, default `true`) — Only trigger alerts for fireballs trajectory-calculated to land near you (`< 8.5` blocks).
- `Toast Alert` (`Boolean`, default `false`) — Show a slide-in corner toast on initial detection.

#### 76. **Base Alert**
Automatically locks onto your team's bed on Bedwars match start or initial spawn, monitors your base perimeter, and alerts you when enemy players enter your territory so you never get snuck on or lose your bed unexpectedly.
- `Alert Radius` (`Number`: `10.0` – `50.0` blocks, step `1.0`, default `25.0`) — Radius around your bed to trigger intruder alerts.
- `Ignore NPCs` (`Boolean`, default `true`) — Filters out Hypixel Shopkeepers, Upgrades NPCs, and server Citizens bots.
- `Sound Alert` (`Boolean`, default `true`) — Play alarm chimes when an enemy enters the base perimeter (increases pitch when `< 10m`).
- `Sound Type` (`Mode`: `Bell`, `Pling`, `Ding`, `Anvil`, `Bass`, default `Ding`)
- `Sound Cooldown` (`Number`: `1.0` – `10.0s`, step `0.5`, default `3.0`)
- `Screen Threat HUD` (`Boolean`, default `true`) — Render top-screen threat card showing nearest intruder's name, distance to bed, relative direction, and held item (e.g. `⛏ Diamond Pickaxe`, `🧨 TNT`).
- `Show Held Item` (`Boolean`, default `true`) — Displays the enemy's main hand item in the threat alert.
- `Invis Enemy Alert` (`Boolean`, default `true`) — Highlights invisible players with special `👻 INVISIBLE!` warning when they step inside base radius.
- `3D Perimeter Ring` (`Boolean`, default `true`) — Renders a glowing 3D defense boundary circle on the ground around your bed.
- `3D Threat Box` (`Boolean`, default `true`) — Highlights invading enemy players in the world with a glowing 3D box.
- `Tracer Line` (`Boolean`, default `false`) — Renders a tracer line from screen center towards invading enemies.
- `Bed Status Marker` (`Boolean`, default `true`) — Floating 3D status badge directly above your team's bed (`🛏 Your Bed: [SAFE]` / `⚠ BASE ATTACK!`).
- `Toast Notification` (`Boolean`, default `true`) — Fires a corner toast notification on intruder detection.

#### 77. **Team Health** `[HUD]`
Displays an RPG-style party HUD in the corner (fully draggable in HUD Editor) showing teammates' 3D skin face avatars, live HP bars, distance, golden absorption hearts, and damage alerts.
- `Use Client Color` (`Boolean`, default `true`) — Matches widget header, card outline, and avatar frames to Client Menu Color.
- `Color` (`ColorModeSetting`, default `Sky Blue`) — Accent color when `Use Client Color` is disabled (Sky Blue, Cyan, Emerald, Gold, Crimson, Pink, Purple, White).
- `Show Distance` (`Boolean`, default `true`) — Displays distance in meters to each teammate.
- `Show Health Bar` (`Boolean`, default `true`) — Displays color-coded health bar (Green → Yellow → Red).
- `Show Health Text` (`Boolean`, default `true`) — Displays numerical HP readout on the bar.
- `Show Absorption` (`Boolean`, default `true`) — Displays golden absorption hearts from golden apples.
- `Damage Flash` (`Boolean`, default `true`) — Pulses the teammate's card red when they take damage.
- `Include Friends` (`Boolean`, default `true`) — Automatically includes Star Client friends as teammates.
- `Show Self` (`Boolean`, default `false`) — Includes yourself in the party list.
- `Max Teammates` (`Number`: `1` – `8`, step `1`, default `4`)

#### 78. **TNT Blast Radius**
Renders a glowing 3D blast radius sphere and ground danger ring around primed TNT entities, with floating fuse timer countdowns and danger warnings when standing inside the blast radius.
- `Blast Radius` (`Number`: `2.0` – `8.0` blocks, step `0.5`, default `4.0`) — Explosion damage radius.
- `Style` (`Mode`: `Ground Ring`, `3D Sphere`, `Both`, default `Both`)
- `Show Fuse Timer` (`Boolean`, default `true`) — Floating 3D fuse timer seconds tag above TNT (`💣 3.2s`).
- `Danger Alert` (`Boolean`, default `true`) — Pulses red and displays `⚠ DANGER` when standing inside the blast radius.
- `Line Thickness` (`Number`: `1.0` – `4.0px`, step `0.2`, default `1.8`)
- `Range` (`Number`: `8.0` – `64.0` blocks, step `4.0`, default `36.0`)
- `Use Client Color` (`Boolean`, default `false`)

#### 79. **Bedwars Timers** `[HUD]`
Tracks Hypixel and Bedwars Diamond and Emerald island generator spawn cycles with live countdown timers, upgrade event progression, audio chimes, and smooth filling progress bars.
- `Use Client Color` (`Boolean`, default `true`) — Matches card accent color and border to Client Menu Color.
- `Color` (`ColorModeSetting`, default `Sky Blue`) — Accent color when `Use Client Color` is off.
- `Display Mode` (`Mode`: `Full Card`, `Compact`, default `Full Card`) — Full detailed card or ultra-minimal horizontal pill.
- `Audio Chimes` (`Boolean`, default `true`) — Plays a distinctive alert chime 3 seconds before resources spawn.
- `Sound Type` (`Mode`: `Pling`, `Ding`, `Bell`, `Bass`, default `Pling`)
- `Show Progress Bar` (`Boolean`, default `true`) — Displays smooth 60fps filling visual progress bars.
- `Show Tier Badges` (`Boolean`, default `true`) — Displays `[I]`, `[II]`, `[III]` tier indicators.
- `Show Next Event` (`Boolean`, default `true`) — Displays countdown to next match stage (e.g. `⏳ Diamond II: 3:24`).
- `Only In Bedwars` (`Boolean`, default `false`) — Hides widget when not playing in a Bedwars match (always visible in HUD Editor).

#### 80. **Bedwars Upgrades** `[HUD]`
Automatically tracks your team's purchased **Bedwars Upgrades** (`Sharpness`, `Protection I–IV`, `Maniac Miner I–II`, `Iron` → `Molten Forge`, `Heal Pool`, `Dragon Buff`) and active **Trap queue (`0–3`)** from match chat, flashing urgent audio & banner alerts when an enemy triggers a trap.
- `Use Client Color` (`Boolean`, default `true`) — Matches card accent and border to Client Menu Color.
- `Color` (`ColorModeSetting`, default `Sky Blue`) — Accent color when `Use Client Color` is off.
- `Display Mode` (`Mode`: `Full Card`, `Compact`, default `Full Card`) — Full 2-column grid + trap queue chips or compact single-row pill.
- `Trap Trigger Alert` (`Boolean`, default `true`) — Pulses red banner & outline when a trap is set off.
- `Alert Sound` (`Boolean`, default `true`) — Plays audio chimes when upgrades are bought or traps trigger.
- `Sound Type` (`Mode`: `Bell`, `Pling`, `Ding`, `Anvil`, `Bass`, default `Bell`)
- `Toast Notifications` (`Boolean`, default `true`) — Pushes slide-in corner toast alert when a trap is triggered.
- `Hide Unpurchased` (`Boolean`, default `false`) — Compactly hides upgrades not yet unlocked in the match.
- `Only In Bedwars` (`Boolean`, default `false`) — Hides widget when not playing in a Bedwars match (always visible in HUD Editor).
- `Reset Tracker` (`Boolean`, default `false`) — Click to clear tracked upgrades and trap queue.

---

### ⚔ Cheats (15 Modules)

> ⚠️ **Disclaimer:** Modules in the `Cheats` category are intended strictly for **Singleplayer**, **private servers**, or **environments where movement/combat modifications are explicitly permitted**. Always respect server rules.

#### 79. **Fly** *(Default Key: `F`)*
Enables free creative-style flight with adjustable speed.
- `Speed` (`Number`: `1.0` – `10.0x`, step `0.5`, default `1.0`)

#### 80. **Entity ESP** *(Default Key: `Y`)*
Highlights nearby players and mobs through walls with boxes, Chams fills, tracer lines, and labels.
- `Players Only` (`Boolean`, default `true`)
- `Style` (`Mode`: `Glowing`, `Box 2D`, `Box 3D`, `Chams`, default `Glowing`)
- `Boxes` (`Boolean`, default `true`)
- `Tracers` (`Boolean`, default `true`)
- `Labels` (`Boolean`, default `true`)
- `Use Client Colors` (`Boolean`, default `true`) — Syncs box outlines & tracer lines to `Client Menu Color` and box/label fills to `Client Menu Background`.
- `Line Color` (`ColorMode`, default `Sky Blue`) — Custom box/tracer color when `Use Client Colors` is off.
- `Fill Color` (`ColorMode`, default `Slate`) — Custom box/label fill color when `Use Client Colors` is off.
- `Range` (`Number`: `1` – `100` blocks, step `1`, default `32`)

#### 81. **Anti Knockback** *(Default Key: `K`)*
Reduces or cancels incoming velocity knockback packets.
- `Reduction` (`Number`: `0` – `100%`, step `5`, default `100%`)

#### 82. **Walk on Water** *(Default Key: `J`)*
Allows walking across water surfaces as solid ground (hold Sneak to submerge).

#### 83. **Speed** *(Default Key: `N`)*
Multiplies horizontal ground movement velocity.
- `Speed` (`Number`: `1.0` – `10.0x`, step `0.5`, default `2.0`)

#### 84. **Scaffold**
Automatically places blocks from your hotbar beneath your feet while walking.
- `Tower` (`Boolean`, default `true`) — Hold Jump while standing still to build straight upward.

#### 85. **Free Cam** *(Default Key: `U`)*
Detaches the camera so you can fly freely through the world while your player body remains stationary.
- `Speed` (`Number`: `0.1` – `10.0` blocks/tick, step `0.1`, default `1.0`)

#### 86. **Aimbot** *(Default Key: `H`)*
Smoothly rotates toward nearby targets with optional automatic attacking.
- `Targets` (`Mode`: `Players & Mobs`, `Players Only`, `Mobs Only`, default `Players & Mobs`)
- `Range` (`Number`: `1.0` – `10.0` blocks, step `1.0`, default `6.0`)
- `Attack Distance` (`Number`: `0.5` – `5.0` blocks, step `0.1`, default `3.0`)
- `Smooth` (`Number`: `1.0` – `30.0°/tick`, step `1.0`, default `10.0`)
- `Auto Attack` (`Boolean`, default `true`)
- `PVP Mode` (`Mode`: `1.9+`, `1.8`, default `1.9+`)

#### 87. **Kill Aura**
Automatically attacks valid entities within range using configurable target priority and weapon cooldown modes.
- `Range` (`Number`: `1.0` – `8.0` blocks, step `0.5`, default `4.5`)
- `Players Only` (`Boolean`, default `false`)
- `Priority` (`Mode`: `Closest`, `Lowest HP`, `Angle`, default `Closest`)
- `Attack Mode` (`Mode`: `1.9+`, `1.8`, default `1.9+`)

#### 88. **Auto Clicker**
Automatically attacks living entities under your crosshair at a configurable CPS rate.
- `CPS` (`Number`: `1` – `30`, step `1`, default `12`)
- `When Holding` (`Boolean`, default `true`) — Only click while holding Left Mouse Button.

#### 89. **Fast Place**
Removes the vanilla right-click block placement delay.

#### 90. **Fast Break**
Accelerates block mining speed and eliminates block-break cooldown ticks.
- `Speed` (`Number`: `1.0` – `10.0x`, step `0.5`, default `3.0`)

#### 91. **No Fall**
Mitigates fall distance tracking to prevent fall damage.
- `Mode` (`Mode`: `Safe`, `Strict`, default `Safe`)

#### 92. **Chest ESP**
Highlights storage containers (Chests, Trapped Chests, Barrels, Ender Chests, Shulker Boxes) through walls.
- `Range` (`Number`: `8` – `128` blocks, step `8`, default `48`)
- `Boxes` (`Boolean`, default `true`)
- `Tracers` (`Boolean`, default `true`)
- `Labels` (`Boolean`, default `true`)

#### 93. **Ore ESP**
Scans and highlights valuable ore blocks through terrain with per-ore color coding.
- `Show Diamond` (`Boolean`, default `true`)
- `Show Ancient Debris` (`Boolean`, default `true`)
- `Show Iron` (`Boolean`, default `false`)
- `Show Gold` (`Boolean`, default `false`)
- `Show Coal` (`Boolean`, default `false`)
- `Show Redstone` (`Boolean`, default `false`)
- `Show Lapis` (`Boolean`, default `false`)
- `Show Copper` (`Boolean`, default `false`)
- `Show Emerald` (`Boolean`, default `false`)
- `Range` (`Number`: `8` – `64` blocks, step `4`, default `32`)
- `Boxes` (`Boolean`, default `true`)
- `Tracers` (`Boolean`, default `true`)
- `Labels` (`Boolean`, default `true`)

---

## ⌨ Default Keybinds

All module keybinds can be customized or cleared directly inside the **ClickGUI**:

| Key | Action / Module | Mode |
| :---: | :--- | :---: |
| `Right Shift` | **Open Star Client ClickGUI** | Toggle |
| `C` | **Zoom** | Hold |
| `G` | **Free Look** (`360°` Orbit Camera) | Hold |
| `R` | **Radial Quick-Swap** | Hold |
| `M` | **World Map** (Fullscreen Interactive Map) | Action |
| `X` | **Storage Finder** (Base Container Item Search) | Action |
| `]` | **Death History** (Death Timeline & Loot Log) | Action |
| `[` | **Sign Templates** (Quick-Copy Looked-At Sign) | Action |
| `;` | **Lag Inspector** (Base Lag Inspector & Client Profiler) | Action |
| `'` | **Mob Cap & Spheres** (Pin/Unpin AFK Despawn Spheres) | Action |
| `L` | **Slot Lock** (Lock Hovered/Held Slot) | Action |
| `O` | **Crafting Calculator** | Action |
| `Z` | **Tactical Ping** (`Sneak + Z` to Clear) | Action |
| `V` | **Toggle Sprint** | Toggle |
| `B` | **3D Emote Wheel** *(opens radial emote menu in-game)* | Action |
| `T` | **Time Changer** | Toggle |
| `F` | **Fly** | Toggle |
| `Y` | **Entity ESP** | Toggle |
| `K` | **Anti Knockback** | Toggle |
| `J` | **Walk on Water** | Toggle |
| `N` | **Speed** | Toggle |
| `U` | **Free Cam** | Toggle |
| `H` | **Aimbot** | Toggle |
| *Unbound* | **Hide All HUDs** *(configure in Controls)* | Toggle |
| *Unbound* | **Chat Peek** *(view & scroll chat history)* | Hold |

---

## 🛠 Installation & Building from Source

### Requirements
- **Minecraft**: `26.2`, `26.3`, or `26.4`
- **Fabric Loader**: `0.19.5+`
- **Fabric API**: Matching Fabric API for MC `26.2`, `26.3`, or `26.4`
- **Java Runtime / JDK**: **Java 25** (`JDK 25`)

### Installing the Mod
1. Install **Fabric Loader** for Minecraft `26.2`, `26.3`, or `26.4` (or use the included **Star Client Desktop Launcher** under `launcher/`).
2. Place **Fabric API** and either **StarClient-Full** (`StarClient-Full-*.jar`) or **StarClient-Lite** (`StarClient-Lite-*.jar` — Fair-Play edition without cheat classes/mixins) into your `.minecraft/mods` folder.
3. Launch Minecraft using **Java 25** and press **`Right Shift`** to open the Star Client menu.

### Building from Source (Stonecutter Dual Full + Lite)
```powershell
# Builds BOTH StarClient-Full and StarClient-Lite JARs for all MC versions (26.2, 26.3, 26.4)
.\gradlew.bat chiseledBuild

# Optional single-edition builds:
.\gradlew.bat chiseledBuild -Pedition=full
.\gradlew.bat chiseledBuild -Pedition=lite
```
Built JARs are written to each `versions/<mc>/build/libs/` directory and collected together in `build/libs/`.

---

## 💾 Configuration & Storage

All client data is stored cleanly inside `.minecraft/config/starclient/`:
- `client_config.json` / `config.json` — Active settings, module states, keybinds, profiles, banned words, macros, nicknames, HUD layout & widget scales, and per-account cosmetic loadouts (including equipped Name Badges).
- `cosmetic_accounts.json` (`cosmetics_economy.json`) — Per-account Star Coins (`🪙`) wallet, unlocked cosmetics & badges, and Daily Login Streak state.
- `star_pass.json` — Monthly Star Pass XP, claimed Free & Premium tiers, Premium unlock state, Daily/Weekly/Monthly quest baselines & progress, and rollover history.
- `backend.json` — Optional Website & Store API base URL override (`http://localhost:3001` by default).
- `waypoints.json` — Per-server and per-world saved 3D waypoints.
- `accounts.json` — Saved Microsoft & Offline account entries for the Account Switcher.
- `friends.json` — Client Friends list, custom friend notes, and role tags.
- `server_meta.json` — Multiplayer browser folders, pins, notes, last-played server, rejoin commands, and ping sparkline samples.
- `world_meta.json` — Singleplayer browser folders, pins, notes, and Saved Seed Bookmarks.
- `stats.json` — Lifetime Singleplayer & Multiplayer client statistics (including `criticalHits`) and login streaks used by Stats, Rewind & Star Pass Quests.
- `death_history.json` / `storage_finder.json` / `sign_templates.json` / `banner_presets.json` / `worldmap/` — Persistent death timelines, container item indexes, sign & banner presets, and explored World Map chunk tiles.
- `pinned_mods.json` / `mod_config_backups/` — Pinned mods list for the **`Mods`** tab and automatic `.bak` backups created by the built-in Config File Editor.
- `custom_huds.json` / `chat_tabs.json` / `crosshair.json` — Saved **Custom Text HUD** card templates, custom **Chat Tabs**, and the `15×15` **Custom Crosshair** pixel grid.
- `fonts/` — Optional user drop-in `.ttf` / `.otf` custom font files loaded by `CustomFontManager` (never redistributed by Star Client).

---

## 📄 License

Star Client's source code is licensed under the **MIT License** (see [LICENSE](LICENSE)) — Developed by **TrixCraft Development**.

Bundled third-party fonts (*Roboto* under Apache License 2.0, *Bai Jamjuree* under SIL Open Font License 1.1) retain their respective upstream licenses — see [THIRD_PARTY_LICENSES.md](THIRD_PARTY_LICENSES.md).
