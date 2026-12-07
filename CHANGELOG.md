# Star Client v0.21

> Welcome to Star Client **v0.21**! A high-performance, modular Fabric client for Minecraft 26.2 featuring the **Singleplayer Glassmorphic Overhaul**, **Multiplayer Experience Suite**, **Performance Engine 4.0 & Smart World Engine (4.5)**, **Dynamic 3D Resolution Scaling**, a live **Client Profiler**, and **131 customizable modules**.

---

## What's New

### Singleplayer Glassmorphic Overhaul (`Custom Singleplayer Browser`)
- [NEW] **Custom Singleplayer Browser (`StarSingleplayerScreen`)**: Glassmorphic world browser integrated cleanly with `CreateWorldPrewarmer` and vanilla `WorldOpenFlows`, featuring collapsible **Folders** (drag worlds onto folder headers to organize), **★ Pins**, custom **Notes**, live search/filters (`All`, `★ Pinned`, `Survival`, `Creative`, `Hardcore`), sorting (`Last Played`, `Name A–Z`, `Disk Size`), a **Last Played Quick-Continue** banner, **`⚡ Quick Test`** 1-click Creative Superflat testing worlds, background-inspected **Disk Size & Seed** badges, and quick card actions (`Copy Seed`, `.zip` Backup, Open Folder, Details).
- [NEW] **Custom Create World (`StarCreateWorldScreen`) & Edit World (`StarEditWorldScreen`)**:
  - **Create New World**: Quick-Start preset templates (*Standard Survival*, *Hardcore*, *Redstone Flat*, *Creative Peaceful Always Day*), `🎲 Random` & **Saved Seed Bookmarks**, Folder/Note assignment at creation, and seamless delegation to vanilla *Game Rules*, *Data Packs*, *Experiments*, and *Preset Customizer*.
  - **Edit World**: Live world thumbnail & telemetry card, inline Note/Folder/Pin editing, async **Duplicate World**, **Make Backup (`.zip`)**, **Optimize World**, **Open World / Backups Folder**, **Reset Icon**, and **`world_export.json`** export.
  - **1-Click View Switch & Config Persistence**: Every browser, creation, and edit screen features a **`Vanilla View`** / **`✦ Star View`** toggle button and stores metadata separately in `config/starclient/world_meta.json`. Disable `"Custom Singleplayer Browser"` anytime in `Settings` for vanilla screens.

### Multiplayer Experience Suite
- [NEW] **Custom Server Browser (`StarMultiplayerScreen`)**: Glassmorphic multiplayer list syncing natively with `servers.dat` (`ServerList`), featuring collapsible **Folders** (drag-and-drop server reordering and drag-to-folder), **★ Pins**, custom **Notes**, mini ping history sparklines, a **Last Played Quick-Rejoin** card, live **Online Friend Badges** (`♥`) from server player samples, parallel async server pinging (including **ViaFabricPlus** multi-version protocol support), and a 1-click **`Vanilla View`** / **`✦ Star View`** switch (`Settings → Custom Server Browser`).
- [NEW] **Connection Health, Jitter & Server-Freeze Guard (`Ping Display`, `Server Info`)**:
  - Zero-GC 64-sample ring buffers compute EMA ping jitter (`±ms`), color-coded **Connection Health** (`Excellent` → `Good` → `Unstable` → `Lagging` → `Frozen`), and optional live **Ping Sparkline** & **TPS Sparkline** graphs.
  - Pulsing top-center **`⚠ Server Frozen: X.Xs`** warning banner (with optional chime) triggers automatically whenever no clientbound packets arrive for `>= 2.0s`.
- [NEW] **Smart `Auto Reconnect` & Smart `Tab`**:
  - `Auto Reconnect` gains **Exponential Backoff** (`5s → 10s → 20s → 30s`), **Smart Kick Filter** (automatically pauses on bans, whitelist, outdated client, or invalid session), and optional per-server or default post-reconnect **Rejoin Commands** (e.g. `/server survival`).
  - `Tab` gains **Sort Mode** (`Vanilla`, `Friends & Ranks First`, `Ping (Low -> High)`, `Alphabetical (A-Z)`), **Highlight Friends**, a **Top Stats Bar** (`Online • Friends • TPS • Ping ± Jitter`), and **Compact Mode** for 80–120+ player lobbies.

### Performance Engine 4.0, Smart World Engine (4.5) & Startup Optimizer
- [NEW] **Performance Engine 4.0 (`RENDER`)**:
  - **Seamless Render Distance + VRAM Grace Cache**: Incremental chunk ring updates without reloading inner chunks, smooth fog transition, and configurable `Chunk Cache Grace (s)`.
  - **Unified Frame-Time Governor, Chunk Upload Pacer & Smart Frame Pacer**: Coordinates CPU vs. GPU load (`1.5–4.0ms` adaptive chunk upload budget, microsecond hybrid sleep+spin pacer, optional `VRR Auto-Cap (Hz - 3)`), plus **Micro-Stutter Shield** (combat + rapid-motion freeze protection + custom hotkey).
  - **`Bottleneck HUD` (`UI`)**: Draggable HUD widget showing live CPU/GPU phase split, `1%` low FPS, active Governor action, and a 64-frame frametime sparkline.
- [NEW] **Smart World & Chunk-Gen Engine (v4.5) (`PERFORMANCE`)**: Toggleable **`Smart World Engine`** master control with **`Fast World-Entry`**, **`Join RD Ramp-In`** (`Initial Join RD` → saved RD at `+2 ch/s`), **`Pre-Warm Create World`**, **`Adaptive Chunk-Gen Threads`**, **`Async Background World Save`**, and a **`World-Load Timing Toast`**.
- [NEW] **Startup Optimizer (`Settings`)**: Toggleable `Async DataFixer Startup`, `Skip Unused DLSS Pre-Init`, `Defer Non-Essential Client Init`, and `Startup Timing Diagnostics`.

---

### Previous Highlights (v0.18)
- **Performance Engine 3.0 & Dynamic Resolution Scaling**: Backend-aware **FSR 1.0 (EASU + RCAS)**, **CAS Sharp**, and Vulkan **DLSS Super Resolution / Experimental Frame Generation**, 3D DDA occlusion culling, Player Cosmetic LOD, Adaptive Distant Horizons, one-click `Performance Preset` profiles, and the **`⚡ Profiler`** tab in Lag Inspector (`;`).
- **Star Coins & Official Website Sync**: Per-account **Star Coins (`🪙`)** progression, Daily Login Streaks, 82+ official capes + 3D wings/headwear/trails, interactive **3D Try-On**, and **Website Store Sync**.
- **Technical Survival & World Tools**: **Mob Cap & Spheres (`'`)**, **Mount Inspector**, **Loom Designer**, **Death History (`]`)**, **Sign Templates (`[`)**, and **Lag Inspector (`;`)**.

---

## Shortcuts & Controls
- Press `Right Shift` to open the **ClickGUI** menu.
- Use the **HUD Editor** button to drag, snap, and scroll-scale your **33** HUD widgets on screen.
- Press `;` to open **Lag Inspector & Client Profiler**, `'` to pin **Mob Cap & Spheres**, `M` for **World Map**, `X` for **Storage Finder**, `]` for **Death History**, and `[` for **Sign Templates**.
- Press `ESC` or click the close button to exit this changelog.

> Star Client is continuously improving. Have feedback or suggestions? Feel free to share them!
