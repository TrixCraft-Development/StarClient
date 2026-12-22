# Star Client v0.25

> Welcome to Star Client **v0.25**! Featuring the **Unified In-Game Mod Config Hub (`Mods` Tab)**, the **Theme Engine & Custom Font Studio**, **Live Multiplayer Social, Remote Cosmetics, 3D Emotes (`B`) & 1-Click World Hosting**, and an **instant Quick Server Switcher** — across **MC 26.2, 26.3 & 26.4**.

---

## What's New

### Unified In-Game Mod Config Hub (`Mods` Tab)
- [NEW] **ClickGUI `Mods` Tab**: Browse installed Fabric mods with icons, authors, version pills, search, **`★ Pinned`** favorites, **`⚙ Config`** filter, and a **`Libs`** toggle.
- [NEW] **Reflective ModMenu Bridge (`ModConfigBridge`)**: Opens third-party mod config screens (Sodium, Iris, YACL, Cloth Config, etc.) without requiring ModMenu to be installed.
- [NEW] **Built-In Config File Editor**: Edit `.json`, `.json5`, `.toml`, `.properties`, and `.cfg` files in `.minecraft/config/` with toggles, steppers, search, comment preservation, and automatic `.bak` backup & restore.

### Theme Engine, Custom Fonts & `STAR-THEME:` Share Codes
- [NEW] **Theme & Font Studio (`🎨 Themes`)**: 5 presets (*Glassmorphic*, *Minimalist*, *OLED Black*, *Vanilla+*, *Cyber*), `OLED Black` surface, **Corner Radius**, **HUD Opacity**, **Drop Shadow**, **Chroma Accent & Speed**, and per-widget right-click style overrides in the HUD Editor.
- [NEW] **Custom Fonts**: Bundled open-source *Roboto* (Apache 2.0) and *Bai Jamjuree* / *Bold* (SIL OFL 1.1) plus user drop-in `.ttf` / `.otf` files in `config/starclient/fonts/` with automatic vanilla icon fallback.
- [NEW] **Shareable Style Codes**: Export and import `STAR-THEME:...` clipboard codes with optional HUD layouts.

### Live Social Hub, Remote Cosmetics, 3D Emotes & World Hosting
- [NEW] **Live Cosmetics & Badges Sync**: Other Star Client players automatically see your equipped Capes, Wings, Headwear, Pets, Auras, and Name/TAB Badges via the `/ws/social` WebSocket hub.
- [NEW] **3D Emote Wheel (`B`)**: 8 animated poses (*Wave*, *Salute*, *GG Cheer*, *Sit Down*, *Dab*, *Royal Bow*, *Star Dance*, *Victory Spin*) synced live with Star Coins unlocks.
- [NEW] **Social Hub & Co-op Hosting (`👥 Social`)**: Friends presence + 1-click Join Friend, Cross-Server DMs, Shared Tactical Pings (`Z`) & Waypoints, and 1-click Singleplayer World Hosting (`STAR-XXXX` codes / Friends-Only mode).

### Quick Server Switcher Speedup & License Cleanup
- [PERF] **Instant Quick Server Switcher**: Cached 30s server snapshots, off-thread `servers.dat` loading, 6-thread parallel DNS/SRV pinging with 10s timeout guard, and a persistent 48-icon LRU cache with async PNG decoding.
- [FIX] **Font Licensing**: Removed the Windows-supplied `cascadia_mono.ttf` copy and bundled `OFL-1.1.txt`, `APACHE-2.0.txt`, and `NOTICE.txt` alongside the open-source fonts.

---

### Previous Highlights (v0.23 & v0.21)
- **v0.23**: Dual **Full & Lite (Fair-Play)** builds, 50-tier monthly **Star Pass + Quests**, **16 Name & TAB Badges**, in-game & launcher **Crash Doctor**, and MC `26.2–26.4` support.
- **v0.21**: Glassmorphic Singleplayer & Multiplayer browsers, **Server-Freeze Guard**, and **Performance Engine 4.0 / 4.5**.

---

## Shortcuts & Controls
- Press `Right Shift` for **ClickGUI** (`🧩 Mods`, `🎨 Themes`, `👥 Social`).
- Press `B` in-game for the **3D Emote Wheel**.
- Click **`★ Pass`** on the Main Menu, Cosmetics Studio, or Settings for the **Star Pass**.
- Press `;` for **Lag Inspector & Client Profiler**, `'` for **Mob Cap & Spheres**, `M` for **World Map**, and `X` for **Storage Finder**.
- Press `ESC` or click the close button to exit this changelog.
