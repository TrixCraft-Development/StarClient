# Star Client v0.25

> Welcome to Star Client **v0.25**! Featuring the **Unified In-Game Mod Config Hub (`Mods` Tab)**, the **Theme Engine & Custom Font Studio (`STAR-THEME:` Share Codes)**, **Live Multiplayer Social, Remote Cosmetics, 3D Emotes (`B`) & 1-Click Singleplayer World Hosting**, and a major **Quick Server Switcher Performance Overhaul** — across **Minecraft 26.2, 26.3 & 26.4** (`Full` + `Lite`).

---

## What's New

### Unified In-Game Mod Config Hub (OneConfig-Style)
- [NEW] **ClickGUI `Mods` Tab (`ModsViewRenderer`, upgraded `FabricModManager`)**: Browse all installed Fabric mods with icons, authors, version pills, descriptions, homepage links, live search, **`★ Pinned`** favorites, **`⚙ Config`** filter, and a **`Libs`** toggle (hiding Fabric API sub-modules by default).
- [NEW] **Zero-Dependency Reflective ModMenu Bridge (`ModConfigBridge`)**: Discovers `modmenu` entrypoints via reflection so you can open third-party mod config screens (Sodium, Iris, YACL, Cloth Config, Distant Horizons, etc.) even without ModMenu installed.
- [NEW] **Built-In Glassmorphic Config File Editor (`ModConfigEditorScreen`)**: Edit `.json`, `.json5`, `.toml`, `.properties`, and `.cfg` files under `.minecraft/config/` directly in-game with typed toggles, numeric steppers, inline text fields, search filtering, comment preservation, and automatic `.bak` backup & restore.

### Theme Engine, Custom Fonts & Shareable Style/HUD Packs
- [NEW] **Theme & Font Studio (`ThemeStudioScreen`)**: Open via **`🎨 Themes`** in ClickGUI Settings or **`🎨 Theme`** in the HUD Editor. Includes 5 built-in presets (*Glassmorphic*, *Minimalist*, *OLED Black*, *Vanilla+*, *Cyber*), `OLED Black` surface option, granular **Corner Radius**, **HUD Background & Border Opacity**, **HUD Drop Shadow**, and **Chroma Accent & Speed** controls.
- [NEW] **Per-Widget HUD Style Overrides**: Right-click any widget in the HUD Editor to override corner radius (`Global / 0 / 4 / 8px`), chroma borders, and drop shadows individually.
- [NEW] **Custom TTF/OTF Font Engine (`CustomFontManager`)**: Ships open-source bundled fonts (*Roboto* under Apache 2.0, *Bai Jamjuree* & *Bai Jamjuree Bold* under SIL OFL 1.1) plus automatic loading of user drop-in `.ttf` / `.otf` files from `config/starclient/fonts/`, with seamless vanilla fallback for icons and Name Badges.
- [NEW] **Shareable `STAR-THEME:` Codes**: Export and import your theme palette, font selection, and optional full HUD layout + per-widget overrides via clipboard share codes.

### Live Multiplayer Social, Remote Cosmetics, 3D Emotes & 1-Click World Hosting
- [NEW] **WebSocket Social Hub & Built-In World Relay (`website/server/socialHub.js`)**: Zero-dependency RFC 6455 WebSocket server mounted at `/ws/social` on the existing Star Client Node.js backend, powering live social sync and relay tunnels with `GET /api/social/status`.
- [NEW] **Real-Time Remote Cosmetics & Badges Sync**: Other Star Client players automatically see your equipped Capes, 3D Wings, Headwear, Pets, Auras, and Name/TAB Badges in multiplayer.
- [NEW] **8-Slice 3D Emote Wheel (`B`)**: Trigger animated 3D player poses (*Wave*, *Salute*, *GG Cheer*, *Sit Down*, *Dab*, *Royal Bow*, *Star Dance*, *Victory Spin*) synced live to nearby Star Client users, with Star Coins unlocks.
- [NEW] **Social & Co-op Hub (`SocialHubScreen`)**: Accessible from the Pause Menu (**`👥 Social`** / **`🌍 Host / Social`**) and ClickGUI bottom bar — features live **Friends & Presence** (with 1-click Join Friend), **Cross-Server Direct Messages**, **Shared Tactical Pings (`Z`) & Waypoints**, and **1-Click Singleplayer World Hosting** (`STAR-XXXX` invite codes & Friends-Only mode, zero port forwarding).

### Quick Server Switcher Performance & Licensing Fixes
- [PERF] **Instant Quick Server Switcher (`ServerSwitcherScreen`)**: Now opens immediately from a static snapshot cache (30s TTL) with off-thread `servers.dat` loading, 6-thread parallel DNS/SRV pinging with a 10s timeout guard, and a persistent 48-icon LRU texture cache with background PNG decoding and throttled GPU uploads.
- [FIX] **Bundled Font License Compliance**: Removed the Windows-supplied `cascadia_mono.ttf` copy and added `OFL-1.1.txt`, `APACHE-2.0.txt`, `NOTICE.txt`, and `THIRD_PARTY_LICENSES.md` for full upstream compliance.
- [FIX] **Multi-Version & Helper Fixes**: Added MC `26.4` `extractRenderState` guards across all new screens and fixed cross-version `event.key()`, `RankManager.getSelfRank()`, and `CosmeticManager.getActiveAccountKey()` calls.

---

### Previous Highlights (v0.23 & v0.21)
- **v0.23 — Dual Full/Lite Editions, Monthly Star Pass, Badges & Crash Doctor**: Compile-time stripped **Star Client Lite (Fair-Play)** builds, 50-tier monthly **Star Pass** with live `stats.json` Quests, **16 pixel-art Name & TAB Badges**, in-game & launcher **Crash Doctor**, and MC `26.2–26.4` Stonecutter support.
- **v0.21 — Singleplayer & Multiplayer Overhauls & Performance Engine 4.0 / 4.5**: Glassmorphic world & server browsers with folders/pins/notes, **Connection Health & Server-Freeze Guard**, **Seamless Render Distance**, **Frame-Time Governor**, **Micro-Stutter Shield**, **Smart World Engine**, and **Startup Optimizer**.

---

## Shortcuts & Controls
- Press `Right Shift` to open the **ClickGUI** menu (includes **`🧩 Mods`**, **`🎨 Themes`**, and **`👥 Social`**).
- Press `B` in-game to open the **3D Emote Wheel**.
- Click **`★ Pass`** on the Main Menu, Cosmetics Studio, or Settings to open the **Star Pass**.
- Use the **HUD Editor** button to drag, snap, scroll-scale, and per-widget style your **33** HUD widgets on screen.
- Press `;` to open **Lag Inspector & Client Profiler**, `'` to pin **Mob Cap & Spheres**, `M` for **World Map**, `X` for **Storage Finder**, `]` for **Death History**, and `[` for **Sign Templates**.
- Press `ESC` or click the close button to exit this changelog.

> Star Client is continuously improving. Have feedback or suggestions? Feel free to share them!
