# Phantom Client

A modular utility/PvP client for **Minecraft Java Edition 1.21.1** on **NeoForge** (with experimental **Fabric** and **Forge** ports), with a custom ClickGUI, movable HUD, JSON profiles and a separate standalone launcher for Windows, macOS, Linux, and Debian.

> Use only on servers that allow client modifications. Many server-side mechanics (reach, knockback, flight, block placement speed) are enforced by the server; Phantom implements the strongest legitimate client-side behaviour for those modules and documents the limits in code.

## Building

Requires JDK 21.

```bash
./gradlew build            # produces build/libs/phantom-1.0.0.jar and runs the tests
./gradlew runClient        # launches a development client
./gradlew test             # JUnit tests (events, settings, config, mixin targets)
```

To build everything — the standalone launcher classes plus the NeoForge, Fabric and Forge mod
jars used by auto-injection — run the build script for your OS from the repo root:

```bash
bash build.sh                     # Linux/macOS/Debian
build.bat                         # Windows (Command Prompt)
```

Each mod jar builds independently; a loader that fails (for example offline) prints a warning
and the rest still build. Pass `--launcher-only` to build just the launcher classes without
Gradle or network access. Run it with `./launcher/run.sh` (Linux/macOS/Debian) or
`launcher\run.bat` (Windows). The launcher uses [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth) for Microsoft device-code auth.

To install the launcher instead of running it from the checkout, build the installers with
`bash package.sh` / `package.bat` (needs a JDK; use JDK 25+ to bundle a runtime that can launch
Minecraft 26.3): a self-contained app that bundles a Java 25 runtime and the mod jars, as `.exe`/`.msi`, `.dmg`/`.pkg` and `.deb`/`.rpm` installers, plus a
portable version (`bash package.sh --portable`): a folder with the self-contained app image, a
single `phantom-launcher.jar` that runs on any OS with Java 21+ (Java 25+ to launch Minecraft 26.3), the mod jars and `run.sh` /
`run.bat` to start it — the same run-file flow as the checkout. CI builds everything on every push
and attaches it to GitHub Releases on `v*` tags; see [Install](launcher/README.md#install).

The Phantom launcher **auto-injects** this jar at launch (NeoForge copies it into the instance's
`mods/`; Fabric and Forge load it without copying), so no manual install is needed. The launcher
also lists **Minecraft 26.3** (Fabric/NeoForge/Forge/vanilla, Java 25+); Phantom itself targets
1.21.1, so on 26.3 it launches without injecting the client. The Phantom master switch
(**Enable Phantom hacks (cheats)**) parks the client jar as `.phantom-off` instead of deleting it. Each Minecraft
version and mod loader runs in its own **sandbox** under `.minecraft/instances/<version>-<loader>/`,
isolating mods, config, saves and options. For other launchers, copy `build/libs/phantom-1.0.0.jar`
into the instance's `mods/` folder. See the [launcher instructions](launcher/README.md) for details.

### Fabric 1.21.1 (experimental)

```bash
bash gradlew -p fabric build
bash gradlew -p fabric runClient
```

Use JDK 21 and Fabric Loader 0.16.10 or newer for **Minecraft 1.21.1**. The Phantom launcher automatically adds the compatible remapped Fabric build at launch; it looks in `mods/`, then at the **Built jar** setting, then in `fabric/build/libs/`. Fabric API is added from the launcher cache if it is not already installed. See the [launcher instructions](launcher/README.md) for details. For other launchers, copy the Fabric Phantom and Fabric API JARs into the instance's `mods/` folder instead.

Fabric and NeoForge register the same modules through loader-specific input and rendering hooks. Fabric saves settings in `phantom-fabric/`, separate from NeoForge's `phantom/` settings.

To smoke-test the port, open a local world with `runClient`, open the ClickGUI with Right Shift, toggle FullBright, try InventoryMove in a container, check ItemScroller and a name tag, then press Insert to disable all modules. Restart and check that Fabric saves its own settings without modifying the NeoForge profile.

### Forge 1.21.1 (experimental)

```bash
bash forge/gradlew -p forge build
bash forge/gradlew -p forge runClient
```

Forge uses its own Gradle 9.3 wrapper because ForgeGradle 7 requires Gradle 9.3 or newer; the main, Fabric, and NeoForge builds continue using the root wrapper. ForgeGradle runs its internal Mavenizer tool on JDK 25 and uses JDK 8 for its mapping/installer steps, while the mod itself is compiled with JDK 21. On the first Forge build, `forge/settings.gradle` and `forge/build.gradle` provision any missing JDKs (8, 21, 25) into `~/.gradle/jdks` through Gradle's Foojay toolchain resolver so Mavenizer picks them up directly, and automatically clean up any interrupted JDK archives in `~/.gradle/caches/minecraftforge/forgegradle/mavenizer/caches/`.

The Forge build targets **Forge 52.1.2 or newer in the 52.x series** on **Minecraft 1.21.1**, with JDK 21. Forge removed its old `RenderGuiEvent` in 1.20.5 and only added the replacement HUD layer hook (`AddGuiOverlayLayersEvent`) in 52.1.2, so Phantom's HUD cannot render on 52.1.0 or 52.1.1 and the mod declares 52.1.2 as its minimum. The Phantom launcher adds the Forge JAR to the game classpath at startup, where Forge discovers it as a mod. It finds local builds in `forge/build/libs/`, or you can point **Built jar** at the artifact. There is no need to copy the JAR into `mods/` or click **Install / Update**. Forge does not require Fabric API.

Forge uses the same module registry as NeoForge and Fabric and saves settings separately in `phantom-forge/`. For a local smoke test, open the ClickGUI with Right Shift, toggle a movement module, check a HUD element and a world overlay, and press Insert to disable all modules.

## Architecture

| Area | Package | Purpose |
| --- | --- | --- |
| Entry/bridge | `com.phantom.client` | Mod initialisation and loader-specific event bridges |
| Events | `com.phantom.client.event` | Lightweight typed event bus and cancellable events |
| Modules | `com.phantom.client.module` | `Module` base class, categories, manager and five setting types |
| Config | `com.phantom.client.config` | JSON profiles, module state, HUD layout, GUI state |
| GUI | `com.phantom.client.gui` | ClickGUI, HUD elements/editor, notifications |
| Mixins | `com.phantom.client.mixin` | Packet/motion/attack hooks |
| Utilities | `com.phantom.client.util` | Minecraft, projection and drawing helpers |
| Launcher | `launcher/` | Independent Java 21 Swing launcher |

### Modules

Every module has a name, description, category, toggle state, configurable keybind, typed settings, enable/disable callbacks and event handling. Adding one is a single class plus a line in `ModuleManager.registerModules()`.

Categories: **Combat**, **Movement**, **Player**, **Render**, **World**, **Misc**.

The complete module list, grouped by category and otherwise in `ModuleManager.registerModules()`
order (the ClickGUI order):

**Combat (17)**

| Module | What it does |
| --- | --- |
| KillAura | Automatically attacks nearby entities. |
| AimAssist | Smoothly aims at nearby entities. |
| AutoClicker | Automatically clicks at a chosen CPS. |
| ReachDisplay | Displays the reach of your last attack. |
| Criticals | Attempts critical hits on every attack. |
| Velocity | Reduces or cancels knockback. |
| AntiKnockback | Reduces knockback during combat. |
| TriggerBot | Attacks the entity under your crosshair. |
| Hitbox | Highlights entity hitboxes with an overlay. |
| AutoTotem | Automatically equips a totem of undying. |
| AutoArmor | Equips and replaces armor automatically. |
| CrystalAura | Attacks and places end crystals. |
| Surround | Places blocks around the player. |
| AutoGapple | Automatically eats golden apples. |
| ShieldBreaker | Breaks shields by attacking blocking players. |
| TargetHud | Displays information about the current target. |
| ComboCounter | Counts consecutive attacks. |

**Movement (14)**

| Module | What it does |
| --- | --- |
| Sprint | Forces sprinting whenever the player is moving. |
| AutoSprint | Sprints after a single forward impulse. |
| Speed | Increases movement speed while staying within vanilla limits. |
| Step | Steps up single-block obstacles. |
| SafeWalk | Prevents walking off edges. |
| Jesus | Walks on the surface of water. |
| NoSlow | Maintains movement speed while using items or shielding. |
| Flight | Allows free movement through the air. |
| LongJump | Charges a boosted jump while standing still. |
| Spider | Climbs walls when moving into them. |
| InventoryMove | Allows movement while the inventory is open. |
| KeepSprint | Keeps sprinting while attacking or using items. |
| Blink | Delays movement packets to freeze server-side position. |
| Timer | Changes the client prediction tick rate. |

**Player (13)**

| Module | What it does |
| --- | --- |
| FullBright | Brightens the world in dark areas. |
| NoFall | Avoids fall damage near the ground. |
| FastPlace | Places blocks faster while holding use. |
| FastBreak | Breaks blocks faster while holding attack. |
| AutoTool | Automatically selects the best tool. |
| AutoEat | Automatically eats when hungry. |
| AntiAFK | Prevents being kicked for idling. |
| AutoFish | Automatically reels in when a fish bites. |
| ChestStealer | Quickly transfers items from containers. |
| InventoryCleaner | Drops unwanted inventory items. |
| ItemScroller | Scrolls the hotbar with the wheel or bound keys. |
| Freecam | Moves the camera independently from the player. |
| NameProtect | Hides the local player's name. |

**Render (13)**

| Module | What it does |
| --- | --- |
| ESP | Draws visible boxes around nearby entities. |
| Player ESP | Highlights other players through walls. |
| Mob ESP | Outlines nearby mobs through walls. |
| Item ESP | Highlights dropped items on the ground. |
| Chest ESP | Shows nearby chests, barrels and shulker boxes. |
| Tracers | Draws lines from the crosshair to entities. |
| Nametags | Customises entity name tags. |
| Storage ESP | Outlines all nearby storage containers. |
| Chams | Projected silhouettes for living entities. |
| Breadcrumbs | Draws a trail of recent player positions. |
| Block Overlay | Hides selected block screen overlays. |
| China Hat | Draws a cone above the nearest player's head. |
| ArrayList | Lists enabled modules in the top-right corner. |

**World (11)**

| Module | What it does |
| --- | --- |
| XRay | Reveals nearby ores through solid blocks. |
| Seed Finder | Finds the world seed used by XRay. |
| Nuker | Breaks nearby blocks automatically. |
| Scaffold | Automatically places blocks beneath you. |
| Eagle | Holds shift near edges to prevent falling. |
| Fast Mine | Accelerates breaking the block under the crosshair. |
| Auto Build | Builds a small platform or pillar automatically. |
| Cave Finder | Scans for nearby caves and draws screen markers. |
| Ore ESP | Outlines ores with configurable colours. |
| Anti Fire | Prevents fire damage and hides the fire overlay. |
| Weather Changer | Changes the client-side weather visuals. |

**Misc (15)**

| Module | What it does |
| --- | --- |
| Discord RPC | Writes local Rich Presence state for a Discord bridge. |
| HUD Editor | Enables the HUD editor overlay. |
| Click GUI | Opens the Phantom ClickGUI. |
| Notifications | Toggles HUD toast notifications. |
| Anti Crash | Reduces client load to avoid crash-heavy scenes. |
| Client Sounds | Plays vanilla UI sounds on client events. |
| ModuleList | Shows the active module list on the HUD. |
| Coordinates | Shows your current XYZ position on the HUD. |
| FPS Counter | Shows the current frame rate on the HUD. |
| Ping Display | Shows your server latency on the HUD. |
| Keystrokes | Shows keyboard input states on the HUD. |
| CPS Counter | Shows clicks per second on the HUD. |
| ArmorHUD | Shows armour durability on the HUD. |
| PotionHUD | Shows active potion effects on the HUD. |
| SessionInfo | Shows session play time and deaths on the HUD. |

### Settings

`BooleanSetting`, `NumberSetting` (bounded with step), `ModeSetting` (fixed choices), `ColorSetting` (ARGB), `KeybindSetting` (GLFW key code) and `StringSetting` (bounded free text) all serialise to JSON and reject invalid values.

### Config profiles

Profiles live in `.minecraft/phantom/profiles/<name>.json` (schema version 2, with automatic migration of legacy module names). `client.json` remembers the active profile, theme colour, GUI scale, sound preference and the ClickGUI/HUD editor/panic keys. The **PROFILES** button in the ClickGUI opens an in-game manager for creating, renaming, deleting, activating, exporting and importing profiles; exports are stored in `profiles/exports/`. The same operations are available from code via `ConfigManager`.

## Controls

| Key | Action |
| --- | --- |
| `Right Control` | Open/close ClickGUI (configurable, hacks menu) |
| `Right Shift` | Toggle HUD editor (configurable) |
| `Insert` | Panic: disable every enabled module (configurable) |
| Per-module keybind | Toggle that module (configured in ClickGUI) |

In the ClickGUI: left-click a module name toggles it, click `+`/`-` to expand settings, drag sliders, click modes/colours/keybinds to edit, and scroll the module list or settings panel. Each module's settings panel has its own `Keybind` row so every module can be bound to a key. The **KEYBINDS** button rebinds the ClickGUI, HUD editor and panic keys. Text settings (such as the Seed Finder seed) open an inline editor: type to append, `Backspace` to delete, `Esc` or another click to finish. Search filters by name and description; assigning a key already used by another module or a reserved GUI key shows a warning.

### Seed Finder / XRay

Enable **Seed Finder** to read the world seed automatically in singleplayer/LAN, or type a known seed when playing on a server (multiplayer servers never send their seed to the client). It can draw the active seed as a small overlay. **XRay** has a `Show Seed` setting that displays the same seed beside its ore overlay, so you always know which world the scan belongs to. Use XRay's `Block Filter` row to open the ore picker and tick exactly which blocks are highlighted; `Color Mode = By Ore` gives each ore type its own adjustable outline colour (diamond, emerald, gold, iron, copper, redstone, lapis, coal, ancient debris and other).

In the HUD editor: drag elements, drag the bottom-right corner to resize, use arrows to nudge, `H` to hide, `O` to change opacity, `G` to toggle 8 px snapping, `R` to reset and `Esc` to save. Shift-click selects multiple elements; keyboard edits apply to the whole selection.

## Launcher

The launcher uses the official Microsoft device-code → Xbox Live → XSTS → Minecraft profile flow. It never asks for or stores a Microsoft password; only a refresh token is kept locally so the next launch can silently renew the session. It supports every Minecraft release from **1.8.9 to the latest plus snapshots**: the Version box always lists 1.21.1, 26.3 and 1.8.9, and **All versions…** opens a searchable catalog of every release from 1.8.9 up and every snapshot (weekly, pre-release, RC) from Mojang's official version manifest, cached in the game directory and refreshed hourly. It detects NeoForge installations and a compatible Java runtime per version (from the version's own `javaVersion` metadata when installed, otherwise from the id: Java 25+ for 26.x, 21+ for 1.20.5+, 17+ for 1.18+, 16+ for 1.17, 8+ for older; an exact matching major is preferred when several runtimes are installed), manages custom profiles/RAM/JVM arguments, streams game output, and opens crash reports. Each Minecraft version and mod loader runs in its own **sandbox instance** (`.minecraft/instances/<version>-<loader>/`) so mods, config, saves and options never leak between them, while versions/libraries/assets are shared. Phantom is **auto-injected** for NeoForge, Fabric and Forge at launch — no manual install required. The **Enable Phantom hacks (cheats)** switch on the Launch tab (mirrored on the Client tab) turns the hacked client on or off per launch; when off, Phantom jars in the instance are parked as `.phantom-off` and restored when you switch it back on. Its **Mods** tab lists the active instance's mods with metadata and lets you enable/disable jars, and the Logs tab can copy or save a redacted diagnostics bundle (config, Java info, mod list, log tail and newest crash report). See `launcher/README.md` for details.

## Notes

- `FullBright` and `TargetHud` appear in multiple client lists; Phantom registers one implementation of each (`FullBright` under Player, `TargetHud` under Combat) rather than two duplicate modules with conflicting state.
- Server-authoritative mechanics cannot be changed by a client mod. Modules such as `Jesus`, `Step`, `Flight`, `Timer`, `Velocity` and `Hitbox` therefore operate on client prediction/rendering or send the same packets vanilla sends; they will not bypass server anti-cheat.
