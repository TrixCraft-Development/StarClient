# Star Client v0.21

> Welcome to Star Client **v0.21**! Featuring the **Singleplayer Glassmorphic Overhaul**, **Multiplayer Experience Suite**, **Performance Engine 4.0 & Smart World Engine (4.5)**, **Dynamic 3D Resolution Scaling**, and **131 customizable modules**.

---

## What's New

### Singleplayer Glassmorphic Overhaul
- [NEW] **Custom Singleplayer Browser (`StarSingleplayerScreen`)**: Collapsible **Folders** (drag worlds to organize), **★ Pins**, custom **Notes**, search/filters/sorting (`Last Played`, `Name A–Z`, `Disk Size`), **Last Played Quick-Continue**, **`⚡ Quick Test`** Creative Superflat worlds, async **Disk Size & Seed** badges, plus Copy Seed, `.zip` Backup, and Open Folder actions.
- [NEW] **Custom Create World & Edit World**: Quick-Start presets (*Survival*, *Hardcore*, *Redstone Flat*, *Creative Day*), `🎲 Random` & **Saved Seed Bookmarks**, Folder/Note assignment at creation, async **Duplicate World**, **Optimize World**, **Reset Icon**, **Export Info (`world_export.json`)**, and a 1-click **`Vanilla View`** / **`✦ Star View`** switch (`Settings → Custom Singleplayer Browser`).

### Multiplayer Experience Suite
- [NEW] **Custom Server Browser (`StarMultiplayerScreen`)**: Glassmorphic list synced natively with `servers.dat`, featuring collapsible **Folders**, **★ Pins**, **Notes**, mini ping sparklines, **Last Played Quick-Rejoin**, **Online Friend Badges (`♥`)**, drag-and-drop reordering, parallel async pinging (**ViaFabricPlus** multi-version ready), and 1-click **`Vanilla View`** / **`✦ Star View`** (`Settings → Custom Server Browser`).
- [NEW] **Connection Health, Jitter & Freeze Guard**: `Ping Display` adds live Jitter (`±ms`) & sparkline; `Server Info` adds **Connection Health** (`Excellent` → `Frozen`) & TPS sparkline; pulsing **`⚠ Server Frozen: X.Xs`** top-center warning banner alerts after `>= 2.0s` of packet silence.
- [NEW] **Smart `Auto Reconnect` & Smart `Tab`**: Exponential Backoff (`5s → 10s → 20s → 30s`), Smart Kick Filter, and post-reconnect **Rejoin Commands** (`/server ...`), plus `Tab` sorting (`Vanilla`, `Friends & Ranks First`, `Ping`, `A–Z`), **Highlight Friends**, **Top Stats Bar**, and **Compact Mode**.

### Performance Engine 4.0, Smart World Engine & Startup Optimizer
- [PERF] **Performance Engine 4.0 (`RENDER` & `Bottleneck HUD`)**: **Seamless Render Distance** + `Chunk Cache Grace (s)`, Unified **Frame-Time Governor**, **Chunk Upload Pacer**, **Micro-Stutter Shield**, **Smart Frame Pacer**, optional **`VRR Auto-Cap (Hz - 3)`**, and the new **`Bottleneck HUD`** widget.
- [PERF] **Smart World Engine (v4.5)**: Toggleable **`Fast World-Entry`**, **`Join RD Ramp-In`**, **`Pre-Warm Create World`**, **`Adaptive Chunk-Gen Threads`**, **`Async Background World Save`**, and **`World-Load Timing Toast`**.
- [PERF] **Startup Optimizer (`Settings`)**: Toggleable `Async DataFixer Startup`, `Skip Unused DLSS Pre-Init`, `Defer Non-Essential Client Init`, and `Startup Timing Diagnostics`.

### Previous Highlights (v0.18)
- **Performance Engine 3.0 & Resolution Scale**: Backend-aware **FSR 1.0**, **CAS Sharp**, Vulkan **DLSS**, 3D DDA occlusion culling, Player LOD, Adaptive Distant Horizons, and the **Client Profiler** (`;` → `⚡ Profiler`).
- **Star Coins & Survival Tools**: Per-account **Star Coins (`🪙`)**, Website Store Sync, 82+ official capes, **Mob Cap & Spheres (`'`)**, **Mount Inspector**, **Death History (`]`)**, and **Loom Designer**.

---

## Shortcuts & Controls
- Press `Right Shift` to open the **ClickGUI** menu.
- Use the **HUD Editor** button to drag, snap, and scroll-scale your **33** HUD widgets on screen.
- Press `;` for **Lag Inspector & Client Profiler**, `'` for **Mob Cap & Spheres**, `M` for **World Map**, and `X` for **Storage Finder**.
- Press `ESC` or click the close button to exit this changelog.
