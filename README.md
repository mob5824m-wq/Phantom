# Phantom Client

A modular utility/PvP client for **Minecraft Java Edition 1.21.1** on **NeoForge**, with a custom ClickGUI, movable HUD, JSON profiles and a separate standalone launcher for Windows, macOS, Linux, and Debian.

> Use only on servers that allow client modifications. Many server-side mechanics (reach, knockback, flight, block placement speed) are enforced by the server; Phantom implements the strongest legitimate client-side behaviour for those modules and documents the limits in code.

## Building

Requires JDK 21.

```bash
./gradlew build            # produces build/libs/phantom-1.0.0.jar and runs the tests
./gradlew runClient        # launches a development client
./gradlew test             # JUnit tests (events, settings, config, mixin targets)
```

The standalone launcher is built separately:

```bash
cd launcher && bash build.sh      # Linux/macOS/Debian
cd launcher && build.bat          # Windows
```

Run it with `./launcher/run.sh` (Linux/macOS/Debian) or `launcher\run.bat` (Windows). The launcher uses [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth) for Microsoft device-code auth.

Copy `build/libs/phantom-1.0.0.jar` into `.minecraft/mods` (or use the launcher's Install/Update button).

## Architecture

| Area | Package | Purpose |
| --- | --- | --- |
| Entry/bridge | `com.phantom.client` | Mod initialisation and NeoForge → Phantom event bridge |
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

The launcher uses the official Microsoft device-code → Xbox Live → XSTS → Minecraft profile flow. It never asks for or stores a Microsoft password; only a refresh token is kept locally so the next launch can silently renew the session. It detects NeoForge installations and Java 21+ runtimes, manages custom profiles/RAM/JVM arguments, installs/updates the mod jar, streams game output, and opens crash reports. Its **Mods** tab lists installed mods with metadata and lets you enable/disable jars, and the Logs tab can copy or save a redacted diagnostics bundle (config, Java info, mod list, log tail and newest crash report). See `launcher/README.md` for details.

## Notes

- `FullBright` and `TargetHud` appear in multiple client lists; Phantom registers one implementation of each (`FullBright` under Player, `TargetHud` under Combat) rather than two duplicate modules with conflicting state.
- Server-authoritative mechanics cannot be changed by a client mod. Modules such as `Jesus`, `Step`, `Flight`, `Timer`, `Velocity` and `Hitbox` therefore operate on client prediction/rendering or send the same packets vanilla sends; they will not bypass server anti-cheat.
