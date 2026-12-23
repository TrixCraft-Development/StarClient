# Star Client v0.26

> Welcome to Star Client **v0.26**! Featuring the **Next-Gen HUD Editor & Custom Variable Text HUD**, **Upgraded Chat Suite** (dynamic **Chat Tabs**, inline **Chat Heads**, **Chat Peek**, and **Screenshot Hover Previews**), and **Crosshair Studio** (`15×15` painter, presets, **Weapon Auto-Switch**, and **Melee & Ranged Hitmarkers**) — all fully configurable across **Minecraft 26.2, 26.3 & 26.4** (`Full` + `Lite`).

---

## What's New

### Next-Gen HUD Editor & Custom Variable Text HUD
- [NEW] **`Custom Text HUD` Module (`CustomTextHudManager`, `CustomTextHudScreen`)**: Create up to **6 draggable variable-text HUD cards** (`custom_text_1`..`custom_text_6`) with **20 live tokens** (`{fps}`, `{ping}`, `{cps}`, `{lmb}`, `{rmb}`, `{x}`, `{y}`, `{z}`, `{coords}`, `{biome}`, `{direction}`, `{speed}`, `{tps}`, `{mem}`, `{day}`, `{time}`, `{server}`, `{combo}`, `{reach}`, `{players}`), multi-line templates, `&` color codes, clickable token chips, and live preview.
- [NEW] **Direct `✥ Move Card` Single-Card Mode**: Click **`✥ Move Card`** inside the Custom Text HUD Editor to auto-enable and directly drag that single card over the live game with center snap lines, **mouse-wheel scaling**, **arrow-key nudging** (`Shift` = 5 px), and **`↺ Reset`**.
- [NEW] **HUD Widget Grouping & Merged Group Backgrounds**: Multi-select widgets in the HUD Editor to **`Group Selected`**, toggle **`Merge Group BG`** for unified glass cards, **`Ungroup`**, or run **`Align Stack Vertical / Horizontal`**.
- [NEW] **Global & Per-Widget Visibility Rules**: Configure **`F3 Hide`**, **`Tab Hide`**, **`Chat Hide`**, and **`Combat Only`** per widget (right-click in HUD Editor) or globally in Settings, plus an optional **`Hide All HUDs`** keybind.
- [NEW] **Profile Snapshots**: Custom text cards and custom crosshair pixel grids are now persisted inside `ConfigManager` profiles and standalone JSON files (`custom_huds.json`, `crosshair.json`).

### Upgraded Chat Suite (All Configurable in `UI → Chat`)
- [NEW] **Dynamic Chat Tabs (`ChatTabManager`, `ChatTabs`)**: Built-in **`All`**, **`Party`** (`/p `), **`Guild`** (`/g `), **`DMs`**, and **`Alerts`** tabs plus custom regex/keyword tabs (`chat_tabs.json`), unread counters, and optional **`Chat Tab Auto-Prefix`**.
- [NEW] **Adaptive Top-of-Chat Positioning & Full History Preservation**: Tabs sit cleanly above visible chat lines and glide upward as chat fills up (no floating bar on an empty chat), and every incoming message is always retained in `allMessages` so switching tabs never drops history.
- [NEW] **Inline Chat Heads**: Native MC player skin avatars next to incoming chat messages, with toggles for **`Chat Heads`**, **`Chat Head 3D Hat`**, and **`Chat Head Position`** (`After Timestamp` / `Before Message`).
- [NEW] **Chat Peek (`ChatPeek`)**: Hold the configurable **`Chat Peek`** keybind to view and scroll chat history without opening the chat screen.
- [NEW] **Screenshot Hover Preview (`ChatScreenshotPreview`)**: Hover screenshot links/chips in chat to show an async-decoded floating thumbnail card (16-texture LRU cache).

### Crosshair Studio, Weapon Auto-Switch & Melee/Ranged Hitmarkers (`UI → Custom Crosshair`)
- [NEW] **15×15 Crosshair Painter (`CrosshairEditorScreen`)**: Interactive pixel canvas with **`None` / `X` / `Y` / `Quad`** symmetry, **6 built-in presets** (*Plus*, *Chevron*, *Brackets*, *T-Dot*, *Diamond*, *Sniper*), **Clear / Invert**, **Dark / Light / Sky** live previews, and **`STAR-XHAIR:`** clipboard share codes.
- [NEW] **Weapon Auto-Switch & Perspective Rules**: Automatically swap presets for **`Melee`**, **`Ranged`**, and **`Throwable`** items, toggle **`Hide in Third-Person (F5)`**, and highlight hostile mobs with **`Hostile Tint`** + **`Enemy Tint Color`**.
- [NEW] **Melee & Ranged Hitmarkers**: Fading diagonal `✕` hitmarker with **`Hitmarker Crit Highlight`** (gold crits), **`Hitmarker Size`**, **`Hitmarker Duration`**, and optional **`Hitmarker Sound`** — now works on **both melee hits AND ranged weapons** (bows, crossbows, thrown tridents, snowballs, eggs, wind charges) via server damage and arrow-hit packets with `80 ms` deduplication.

---

### Previous Highlights (v0.25, v0.23 & v0.21)
- **v0.25 — Mod Config Hub, Theme/Font Studio, Social Hub & Quick Server Switcher Speedup**: OneConfig-style ClickGUI **`Mods`** tab with reflective ModMenu bridge and built-in config file editor; **Theme & Font Studio** (`STAR-THEME:` share codes, bundled *Roboto* & *Bai Jamjuree*, per-widget overrides); WebSocket **Social Hub** (`/ws/social`) with remote cosmetics, **3D Emote Wheel (`B`)**, cross-server DMs, shared pings, and **1-click Singleplayer World Hosting**; instant **Quick Server Switcher** (30s snapshot cache, 6-thread pinging, 48-icon LRU cache); and full bundled font license compliance.
- **v0.23 — Dual Full/Lite Editions, Monthly Star Pass, Badges & Crash Doctor**: Compile-time stripped **Star Client Lite (Fair-Play)** builds, 50-tier monthly **Star Pass** with live `stats.json` Quests, **16 pixel-art Name & TAB Badges**, in-game & launcher **Crash Doctor**, and MC `26.2–26.4` Stonecutter support.
- **v0.21 — Singleplayer & Multiplayer Overhauls & Performance Engine 4.0 / 4.5**: Glassmorphic world & server browsers with folders/pins/notes, **Connection Health & Server-Freeze Guard**, **Seamless Render Distance**, **Frame-Time Governor**, **Micro-Stutter Shield**, **Smart World Engine**, and **Startup Optimizer**.

---

## Shortcuts & Controls
- Press `Right Shift` to open the **ClickGUI** menu (includes **`🧩 Mods`**, **`🎨 Themes`**, and **`👥 Social`**).
- Press `B` in-game to open the **3D Emote Wheel**.
- Click **`★ Pass`** on the Main Menu, Cosmetics Studio, or Settings to open the **Star Pass**.
- Use the **HUD Editor** button to drag, snap, group, scroll-scale, and per-widget style your **39** HUD widgets on screen.
- Optional unbound keybinds (configure in Minecraft Controls): **`Hide All HUDs`** and **`Chat Peek`**.
- Press `;` to open **Lag Inspector & Client Profiler**, `'` to pin **Mob Cap & Spheres**, `M` for **World Map**, `X` for **Storage Finder**, `]` for **Death History**, and `[` for **Sign Templates**.
- Press `ESC` or click the close button to exit this changelog.

> Star Client is continuously improving. Have feedback or suggestions? Feel free to share them!
