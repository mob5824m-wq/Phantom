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
`bash package.sh` / `package.bat` (needs a JDK 21+): a self-contained app that bundles a Java 21
runtime and the mod jars, as `.exe`/`.msi`, `.dmg`/`.pkg` and `.deb`/`.rpm` installers plus a
portable archive. CI builds them on every push and attaches them to GitHub Releases on `v*` tags;
see [Install](launcher/README.md#install).

The Phantom launcher **auto-injects** this jar at launch (NeoForge copies it into the instance's
`mods/`; Fabric and Forge load it without copying), so no manual install is needed. Each Minecraft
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

Forge uses its own Gradle 9.3 wrapper because ForgeGradle 7 requires Gradle 9.3 or newer; the main, Fabric, and NeoForge builds continue using the root wrapper. ForgeGradle also runs its internal Mavenizer tool on JDK 25, so the first Forge build downloads one into `~/.gradle/jdks` through the Foojay toolchain resolver in `forge/settings.gradle` (as the official Forge MDK does); the mod itself is still compiled with JDK 21.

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

In the ClickGUI: left-click a module name toggles it, click `+`/`-` to expand settings, drag sliders, click modes/colours/keybinds to edit, and scroll the module list. Text settings (such as the Seed Finder seed) open an inline editor: type to append, `Backspace` to delete, `Esc` or another click to finish. Search filters by name and description; assigning a key already used by another module or a reserved GUI key shows a warning. Conflicting module keybinds still fire every matching module, so choose unique keys.

### Seed Finder / XRay

Enable **Seed Finder** to read the world seed automatically in singleplayer/LAN, or type a known seed when playing on a server (multiplayer servers never send their seed to the client). It can draw the active seed as a small overlay. **XRay** has a `Show Seed` setting that displays the same seed beside its ore overlay, so you always know which world the scan belongs to. The seed persists in the active profile like any other module setting.

In the HUD editor: drag elements, drag the bottom-right corner to resize, use arrows to nudge, `[`/`]` to scale, `H` to hide, `O` to change opacity, `G` to toggle 8 px snapping, `R` to reset and `Esc` to save. Shift-click selects multiple elements; keyboard edits apply to the whole selection.

## Launcher

The launcher uses the official Microsoft device-code → Xbox Live → XSTS → Minecraft profile flow. It never asks for or stores a Microsoft password; only a refresh token is kept locally so the next launch can silently renew the session. It detects NeoForge installations and Java 21+ runtimes, manages custom profiles/RAM/JVM arguments, streams game output, and opens crash reports. Each Minecraft version and mod loader runs in its own **sandbox instance** (`.minecraft/instances/<version>-<loader>/`) so mods, config, saves and options never leak between them, while versions/libraries/assets are shared. Phantom is **auto-injected** for NeoForge, Fabric and Forge at launch — no manual install required. Its **Mods** tab lists the active instance's mods with metadata and lets you enable/disable jars, and the Logs tab can copy or save a redacted diagnostics bundle (config, Java info, mod list, log tail and newest crash report). See `launcher/README.md` for details.

## Notes

- `FullBright` and `TargetHud` appear in multiple client lists; Phantom registers one implementation of each (`FullBright` under Player, `TargetHud` under Combat) rather than two duplicate modules with conflicting state.
- Server-authoritative mechanics cannot be changed by a client mod. Modules such as `Jesus`, `Step`, `Flight`, `Timer`, `Velocity` and `Hitbox` therefore operate on client prediction/rendering or send the same packets vanilla sends; they will not bypass server anti-cheat.
