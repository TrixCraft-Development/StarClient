# Star Client v0.18

> Welcome to Star Client **v0.18**! A high-performance, modular Fabric client for Minecraft 26.2 featuring **Performance Engine 3.0**, **Dynamic 3D Resolution Scaling**, a live **Client Profiler**, **Star Coins** cosmetic progression with **Website Store Sync**, and **130 customizable modules**.

---

## What's New

### Performance Engine 3.0, Dynamic Resolution Scaling & Live Profiler
- [NEW] **Resolution Scale (`RENDER`) — Backend-Aware FSR 1.0, CAS & Vulkan DLSS**: Renders the 3D world (including **Sodium** and **Distant Horizons**) at a scaled resolution (`Auto Dynamic` 5%-stepped FPS target `50%–100%`, or locked `Fixed Scale`) while keeping your HUD, chat, and ClickGUI at **100% native resolution**. Features cross-backend Blaze3D **FSR 1.0 (EASU + RCAS)** and **CAS Sharp** upscaling on both **OpenGL & Vulkan**, plus backend-locked (`🔒`) **Vulkan DLSS Super Resolution** (Halton jitter + camera-reprojection Motion Vectors via Java 25 FFM) and **Experimental DLSS Frame Generation** (`RTX 40/50` + Streamline `sl.interposer.dll`), plus automatic **Iris Shaderpack** pause.
- [PERF] **Performance Engine 3.5 (`RENDER`)**:
  - **Every Engine Option Toggleable**: `Smart HUD Caching` (~10 Hz HUD text/width cache), `Player Cosmetic Layer LOD` + `Player LOD Distance` + `Hide Distant Player Armor`, `Adaptive Distant Horizons` (`Min`/`Max DH LOD Distance` & `Pause DH Gen Under Load` via `DhApi`, cleanly restored on exit), and `GC & Stutter Diagnostics` can each be toggled independently for full vanilla control.
  - **Zero-GC Internal Overhaul**: Cached `RankManager` rank lookups, dirty-tracked active/bound/hold module arrays in `ModuleManager`, zero-lookup `HudOverlay` bindings, precomputed rounded-rect LUT + merged scanlines + 9-slice procedural GPU drop shadows in `GuiRenderUtils`, and a shared `0.6 ms` microsecond `ScannerBudget` across heavy world scanners (`World Map`, `Ore ESP`, `Chest ESP`, `Light Overlay`, `Mob Cap & Spheres`).
  - **Invisible-by-Default Engine Hooks**: Behind-Walls 3D DDA Occlusion Culling (`OcclusionCuller`), Hidden Back-Face Culling, Dropped Item & XP Clustering, Smart Leaf Culling, Expanded Face Culling (ice, glass, fluids), Smart Animated Textures tick divider, Particle Frustum/Fog/Occlusion culling + Hard Particle Cap, Client-Side Distant Entity & BlockEntity tick throttling, and Sound Distance & Concurrency Budget culling.
  - **Opt-In Aggressive Toggles & One-Click Presets**: Dynamic Render Distance (`Min` & `Max` sliders), Fast Clouds, Simplified Distant Mobs, Reduce Biome Blend, Hide Sheltered Weather, and Disable Distant Glint — paired with one-click **`Performance Preset`** profiles (`Vanilla+`, `Balanced`, `Esports`, `Potato`, `Custom`).
  - **Automatic Mod Compatibility**: `StarMixinPlugin` + `PerformanceModCompat` detect **Sodium**, **Distant Horizons**, **Lithium**, **FerriteCore**, **ImmediatelyFast**, **EntityCulling**, and **Iris**, yielding overlapping hooks automatically.
- [NEW] **Client Profiler & Stack Advisor in Lag Inspector (`WORLD` — Hotkey `;`)**: Added a 4th **`⚡ Profiler`** tab displaying 240-frame average frame time, **1% Low FPS**, heap usage & allocation rate (`MB/s`), subsystem EMA/peak timings, live per-second cull counters (including Player LOD), rolling 60s **GC Pause & Stutter (`>33ms` / `>50ms`) Diagnostics**, companion mod status pills, and 1-click **Copy Java 25 ZGC Flags**.

### Star Coins Cosmetic Economy & Official Website Sync
- [NEW] **Star Coins (`🪙`) Per-Account Progression**: Every Minecraft account now starts with the *Celestial Star* cape unlocked and maintains its own persistent **Star Coins (`🪙`)** wallet (`cosmetics_economy.json`) with **Daily Login & 7-Day Streak** rewards (`+100` to `+350 🪙/day`), rarity pricing (`Common` → `Mythic`), and live **3D Try-On** previews for locked capes, 3D wings, headwear, and trails.
- [NEW] **Website & Store Sync (`StarBackendClient`)**: Link your Minecraft account to the Star Client Website (`News`, `Changelog`, `Download`, `Account`, `Store`) using a verified 6-character in-game code so web-purchased Star Coins, cosmetics, bundles, and Premium/Supporter ranks sync directly into your client.

### Technical Survival & World Inspection
- [NEW] **Mob Cap & Spheres (`WORLD` — Hotkey `'`)**: Live Hostile (`70`), Passive (`10`), Water (`25`), and Ambient (`15`) mob cap progress HUD with pinnable **3D `24m` No-Spawn**, **`32m` Random Despawn**, and **`128m` Instant Despawn** spheres (`Rings`, `Full Wireframe`, `Equatorial Only`) and client-color theming.
- [NEW] **Mount Inspector (`WORLD`)**: Shows exact Speed (`b/s`), simulated Jump Height (blocks), Max Health, Chest Slots, Armor, and a `0–100%` quality tier badge for Horses, Donkeys, Mules, Camels, Llamas, Happy Ghasts, and pets (`Wolf`, `Cat`, `Parrot`) on the HUD, mount inventory side panel, and `★ BEST` herd markers.

### Previous Highlights (v0.15)
- **Loom Designer (`WORLD`)**: Interactive Banner Designer beside the Loom UI with 10 built-in presets, custom `banner_presets.json` saving, live Dye/Pattern checks, and 1-click Auto-Select Pattern.
- **Death History (`PLAYER` — Hotkey `]`)**: Persistent per-world death timeline & dropped inventory snapshot with 1-click **Pin Waypoint** and **Copy Coords**.
- **Sign Templates (`WORLD` — Hotkey `[`)**: `[Copy]`, `[Paste]`, `[Save]`, `[Templates]`, and `[Clear]` bar in the Sign Editor plus quick-copy hotkey for placed signs.
- **Lag Inspector (`WORLD` — Hotkey `;`)**: Live Entity, Block Entity, and Hottest Chunk hotspot breakdown with 1-click 3D highlighting.

---

## Shortcuts & Controls
- Press `Right Shift` to open the **ClickGUI** menu.
- Use the **HUD Editor** button to drag, snap, and scroll-scale your widgets on screen.
- Press `;` to open **Lag Inspector & Client Profiler**, `'` to pin **Mob Cap & Spheres**, `M` for **World Map**, `X` for **Storage Finder**, `]` for **Death History**, and `[` for **Sign Templates**.
- Press `ESC` or click the close button to exit this changelog.

> Star Client is continuously improving. Have feedback or suggestions? Feel free to share them!
