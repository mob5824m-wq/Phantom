# Phantom Client Launcher

A standalone, dependency-free Java 21 Swing launcher (a Java 25 runtime is recommended to launch
**Minecraft 26.3**) for every Minecraft release from **1.8.9 to the latest** — including **all
snapshots** (weekly snapshots, pre-releases and RCs) — with Fabric, NeoForge and Forge. The default
Version box lists 1.21.1, 26.3 and 1.8.9; **All versions…** opens a searchable catalog of every
release from 1.8.9 up plus every snapshot, fetched from Mojang's official version manifest. It is
separate from the mod source; on 1.21.1 it **auto-injects** the built Phantom Client jar into the
active sandbox at launch. It runs on Windows, macOS, Linux and Debian; the installers bundle a
Java 25 runtime and the Phantom mod jars, so nothing else needs to be installed.

Phantom Client itself targets **1.21.1**; on every other version (26.3, 1.8.9, snapshots, …) the
launcher runs vanilla or other mods **without** injecting Phantom.

Every Minecraft version and mod loader runs in its own **sandbox instance**, and Phantom is
**auto-injected** on 1.21.1 for NeoForge, Fabric and Forge — no manual **Install / Update**
needed. See [Sandboxed instances](#sandboxed-instances) and [Auto-injection](#auto-injection).

## Install

Download the installer for your system from the repository's **Releases** page (every release lists
the files built for Windows, macOS and Linux) and run it. The installed launcher is self-contained:
it bundles a Java 25 runtime (no separate Java install is needed; the bundled runtime runs both
the launcher and the game — Minecraft 1.21.1 needs Java 21+, 26.3 needs Java 25+)
and the built Phantom mod jars for NeoForge, Fabric and Forge, so auto-injection on 1.21.1 works
out of the box.

| System | File | Result |
| --- | --- | --- |
| Windows | `Phantom-<version>.exe` (per-user, no administrator) or `.msi` | Start-menu and desktop shortcuts; uninstall from Settings → Apps |
| macOS (Apple Silicon) | `Phantom-<version>.dmg` or `.pkg` | `/Applications/Phantom.app` |
| Linux | `phantom_<version>-1_amd64.deb` or `phantom-<version>-1.x86_64.rpm` | `/opt/phantom`, `Phantom` on the `PATH`, an applications-menu entry |
| Any | `phantom-launcher-<version>-<os>-<arch>.tar.gz` / `.zip` | **Portable**: unpack and start `./run.sh` (`bash run.sh` if the executable bit was lost; `run.bat` on Windows). The folder holds the self-contained app image (`Phantom/`, `Phantom.app` or `Phantom\`, with its own Java runtime and the mod jars), the portable jar, `mod-jars/` and the run files |
| Any with Java 21+ | `phantom-launcher-<version>.jar` + `run.sh` / `run.bat` (+ `mod-jars/`) | **Portable jar**: the run files start it on any OS or CPU, including Intel Macs and ARM Linux; keep `mod-jars/` next to the jar for auto-injection |

The portable forms need no installation and write nothing outside the usual game and config
folders, so they also fit a USB stick. `run.sh` / `run.bat` work like the checkout's: they start the
app image when it is next to them (bundled runtime, no Java needed) and otherwise the jar with a
Java 21+ they locate on the system (`JAVA_HOME`, `PATH`, then the usual install folders), and stop
with a clear message when only an older Java is present. Build the portable folder yourself with
`bash package.sh --portable`; see [Building the installers](#building-the-installers).

* The installers are unsigned. On macOS, right-click **Phantom** → **Open** the first time (or run
  `xattr -dr com.apple.quarantine /Applications/Phantom.app` after copying it); on Windows,
  SmartScreen may need **More info** → **Run anyway**.
* Game files, sandbox instances, the launcher config and its caches stay where they always were
  (`~/.minecraft`, `%APPDATA%\.minecraft`, `~/Library/Application Support/minecraft` and the
  matching config folder); the installer only adds the app.
* Uninstall with the system's own app settings (Windows Settings → Apps, delete `Phantom.app`,
  `apt remove phantom` / `dnf remove phantom`).

Every CI run also builds the installers (`installers` job, uploaded as
`phantom-launcher-<OS>` artifacts) and attaches them to a GitHub Release on `v*` tags. To build
them yourself, see [Building the installers](#building-the-installers).

## Build and run

Requirements: JDK 21 or newer on the `PATH`. Building the mod jars additionally needs network
access for Gradle to fetch Minecraft and the mod loaders.

Linux/macOS/Debian:

```sh
# From the repo root: launcher classes + all three mod jars
bash build.sh

# Launcher classes only (fast, no network)
bash launcher/build.sh --launcher-only

launcher/run.sh
```

(`bash build.sh` inside `launcher/` is equivalent to the root `build.sh`.)

Windows (Command Prompt):

```bat
rem From the repo root: launcher classes + all three mod jars
build.bat

rem Launcher classes only (fast, no network)
launcher\build.bat --launcher-only

launcher\run.bat
```

(`launcher\build.bat` from inside `launcher\` is equivalent to the root `build.bat`.)

The launcher itself is plain Java: classes are written to `launcher/build/classes` with no
Gradle, Maven or third-party libraries. By default the build scripts then invoke the Gradle
wrapper to build the mod jars used by [auto-injection](#auto-injection):

| Loader | Gradle task | Artifact |
| --- | --- | --- |
| NeoForge | `gradlew build` | `build/libs/phantom-<version>.jar` |
| Fabric | `gradlew -p fabric build` | `fabric/build/libs/phantom-fabric-1.21.1-<version>.jar` |
| Forge | `forge/gradlew -p forge build` | `forge/build/libs/phantom-forge-1.21.1-<version>.jar` |

Each loader builds independently: if one fails (for example offline), the script prints a
warning and continues — the launcher still works, and auto-injection reports the missing jar
until it is built. `--with-jars` re-enables jar building explicitly; `--launcher-only`
(also `--no-jars`) skips it. The run scripts build only the launcher classes when they are
missing, so starting the launcher never forces a full Gradle build.

### Building the installers

`package.sh` / `package.bat` build the [installers](#install) and the portable version from the
launcher classes with `jpackage` (so a JDK is needed, not a JRE; use JDK 25+ to bundle a runtime that can launch Minecraft 26.3). Output goes to `launcher/dist/`
(ignored by git) and is listed at the end:

* the **portable folder**, always built: the self-contained app image (`Phantom/`, `Phantom.app` or
  `Phantom\`, with a bundled Java runtime and the mod jars from the Gradle builds when present), the
  cross-platform portable jar `phantom-launcher-<version>.jar` (launcher classes and dependencies
  merged into one file), `mod-jars/` beside it, and `run.sh` / `run.bat` (copied from
  `packaging/`), which start whichever form is present — the same build-then-run flow as
  `build.sh` + `run.sh` in the checkout, except that there is nothing left to build after unpacking;
* an **archive** of that folder, `phantom-launcher-<version>-<os>-<arch>.tar.gz` (`.zip` on Windows);
* the platform **installer(s)**, unless you pass `--portable`.

```sh
bash package.sh                     # portable folder + archive + .deb and .rpm (Linux) or .dmg and .pkg (macOS)
bash package.sh --portable          # portable folder + archive only: no installers, no WiX or rpm tools needed
bash package.sh --version 1.2.0     # explicit version (default: mod_version from gradle.properties)
bash package.sh --mod-jars DIR      # bundle the Phantom mod jars in DIR
                                    # (default: build/libs, fabric/build/libs, forge/build/libs)
bash package.sh --require-mod-jars  # fail unless the NeoForge, Fabric and Forge jars are all bundled
```

```bat
package.bat
package.bat --portable
```

Then start it with `dist/run.sh` or `dist\run.bat` (or the image's own launcher). `--types
app-image` is the same as `--portable`.

The same options apply on Windows. Relative `--mod-jars` and `--dest` paths are taken from the
directory you run the script in, not from `launcher/`. `.exe` and `.msi` need WiX 3
(`choco install wixtoolset --version 3.14.1`); `.deb` needs `dpkg-deb`, `dpkg` and `fakeroot`,
and `.rpm` needs `rpmbuild` (`apt install rpm fakeroot`). A missing tool only skips that installer,
with a warning — the portable folder and its archive are always produced. The whole run goes
through `packaging/Packager.java` (`--help` lists every option), which also verifies the result by
starting the packaged launcher (image and portable jar) with `--version` (it prints the version, the
runtime and one class per dependency jar, and exits non-zero if anything is missing). The icon files in `packaging/icon/` are regenerated with `python3 make_icons.py` (needs
Pillow).

## First launch

1. The launcher detects the default Minecraft directory for your OS: `%APPDATA%\.minecraft` on
   Windows, `~/Library/Application Support/minecraft` on macOS, and `~/.minecraft` on Linux/Debian.
   Use **Browse…** on the Launch tab to override it.
2. Pick the installed version. `1.21.1` is always available and is downloaded from Mojang on
   first launch. **All versions…** opens the version catalog: every release from **1.8.9** up plus
   every snapshot (searchable, filterable by releases/snapshots/pre-releases). Chosen versions are
   remembered in the Version box. Versions are downloaded from Mojang on first launch; installed
   `versions/<id>/<id>.json` entries, including NeoForge installs, are detected automatically;
   `launcher_profiles.json` is also scanned for NeoForge profiles.
3. Open **Account** and sign in with Microsoft (see below).
4. Allocate RAM (default 4 GB) and optionally edit extra JVM arguments. The slider is capped at
   1 GB…min(16 GB, physical RAM − 1 GB), and values above 8 GB show a warning before launch.
5. Check the **Java runtime** row: a compatible Java is detected from a configured path, `JAVA_HOME`,
   `PATH`, then common JDK folders. Use **Find Java…** to select a different executable. The minimum
   comes from the version's own `javaVersion` metadata when installed, otherwise from the version id:
   **26.x needs Java 25+**, **1.20.5+ needs 21+**, **1.18+ needs 17+**, **1.17 needs 16+**, older
   versions need **8+**. When several runtimes are installed, an exact matching major is preferred
   (so 1.8.9 runs on a real Java 8 rather than the bundled modern runtime when one is available).
6. Press **Launch Minecraft**. The preparation progress bar covers version JSON, client jar,
   libraries, natives and assets. Verified files are reused on later launches. The chosen Java
   executable is used for the game process; a missing/too-old runtime produces a launch warning.
7. Output appears live in the **Console** tab with color-coded errors/warnings. **Stop** terminates
   the game process. The **Mods** tab inventories installed jars at any time.

## Sandboxed instances

Each **(Minecraft version, mod loader)** combination runs in its own instance directory under
`<gameDir>/instances/<version>-<loader>/`, for example:

```
.minecraft/instances/1.21.1-neoforge/
.minecraft/instances/1.21.1-fabric/
.minecraft/instances/1.21.1-forge/
.minecraft/instances/1.21.1-vanilla/
.minecraft/instances/1.8.9-vanilla/
```

The instance is passed to the game as `--gameDir` (and is the process working directory), so its
`mods/`, Phantom config (`phantom/`, `phantom-fabric/` or `phantom-forge/`), `saves/`, `options.txt`,
`resourcepacks/`, `logs/` and `crash-reports/` are completely isolated from every other version and
loader. A Fabric mod can no longer crash a NeoForge launch, and 1.21.1 mods never load into 1.8.9.

The **Version** and **Mod loader** boxes on the Settings tab stay in step, because the Version box is
what actually launches: choosing **None** switches it to the plain Minecraft version, choosing a loader
switches it to that loader's installed profile for the same Minecraft version when one is listed (so
it launches even with auto-install off), and otherwise leaves the plain version for **Auto-install on
launch** to upgrade. Picking an installed loader profile in the Version box selects that loader in turn.

Shared, read-only game data — `versions/`, `libraries/`, `assets/` and extracted natives — stays in
the base game directory and is reused across instances, so nothing is duplicated. Upgrading a loader
within the same Minecraft version (e.g. NeoForge 21.1.176 → 21.1.268) keeps the same `1.21.1-neoforge`
instance, so your mods and worlds persist.

The **Mods** tab, **Install / Update**, the open-folder buttons and **Copy Diagnostics** all target
the active instance, and they switch automatically when you change the version or loader. The console
prints `Sandbox instance: …` at launch so you can see exactly which directory is in use.

> **Migrating an existing setup:** instances start empty. If you previously kept mods or worlds in the
> base `.minecraft/mods` or `.minecraft/saves`, copy the ones you want into the matching instance
> folder (only mods built for that version/loader). The base directory is left untouched, and the
> official Minecraft launcher keeps using it as before.

## Auto-injection

Phantom is loaded automatically for every supported loader; you do not need to click
**Install / Update** (it remains available for manual installs and updates):

* **NeoForge** — production NeoForge only discovers mods from its mods folder, so the launcher copies
  the built `phantom-1.0.0.jar` into the instance's `mods/` at launch. The copy is idempotent and never
  duplicates an existing install or re-enables a jar you disabled in the Mods tab.
* **Fabric** — passed via `-Dfabric.addMods` for that launch only (not copied into `mods/`); the pinned
  Fabric API is added automatically.
* **Forge** — added to the launch classpath, where Forge's mod locator discovers it (not copied into
  `mods/`).

For NeoForge the launcher looks for the jar in `build/libs/` (or `../build/libs/`) when run from the
checkout; otherwise point **Built jar** at it. Build it from the project root with `./gradlew build`.
If no compatible jar is found, the console explains how to provide one and the game starts without
Phantom. Fabric and Forge behave the same way with their own `fabric/build/libs/` and `forge/build/libs/`
artifacts.

## Microsoft authentication

The launcher implements Microsoft's **official OAuth 2.0 device-code flow**:

* Auth is implemented with [MinecraftAuth](https://github.com/RaphiMC/MinecraftAuth) (`JavaAuthManager` device-code flow).
* Default Microsoft OAuth public client ID: `00000000402b5328` (`MsaConstants.JAVA_TITLE_ID`).
* Scope: `service::user.auth.xboxlive.com::MBI_SSL` (configured by MinecraftAuth's Java title flow).
* It asks Microsoft for a `user_code` and `verification_uri`, shows both in the UI, then polls the
  token endpoint until you approve or the code expires.
* MinecraftAuth completes the Xbox Live, XSTS, Minecraft login, and profile exchange. The resulting
  Minecraft access token is passed to the game as `--accessToken`.

**No password is ever requested, transmitted by this launcher, or stored.** Only the Microsoft
**refresh token** is saved so future launches can silently refresh the session. Microsoft, XSTS and
Minecraft access tokens exist only in memory and are never written to disk. Press **Sign out / forget token** to
remove the stored refresh token. Sign-in can be cancelled at any time.

If Microsoft returns `unauthorized_client`/`AADSTS700016`, the configured OAuth client ID is not
usable for this device-code flow. The launcher stores the client ID in
`launcher.json` as `msClientId` (default: `00000000402b5328`). You can replace it with a Microsoft
OAuth public-client ID you control that is enabled for device-code flow and approved for Minecraft
Services; then sign in again.

Config location:

* Windows: `%APPDATA%\phantom-launcher\launcher.json`
* macOS: `~/Library/Application Support/phantom-launcher/launcher.json`
* Linux/Debian: `~/.phantom-launcher/launcher.json`

The file stores `gameDir`, `selectedVersion`, `ramMb`, `jvmArgs`, `modJarPath`, `javaPath`, custom
profiles and the refresh token. `javaPath` is the optional runtime chosen with **Find Java…**;
leave it empty to auto-detect. RAM is clamped to 1..min(16 GB, physical GB − 1) on load and save.
If the file is missing or malformed, safe defaults are used.

## Phantom Client mod

The **Client** tab (all paths are relative to the active [sandbox instance](#sandboxed-instances)):

* **Enable Phantom hacks (cheats)** is the master switch. The same switch is on the Launch tab; both
  stay in sync and persist in `launcher.json` as `includePhantomHacks`. When it is off, the launcher
  skips Phantom auto-injection and parks any Phantom jar already in the instance's `mods/` as
  `*.jar.phantom-off` (no loader scans that suffix). Switching it back on restores exactly the jars
  the switch parked, so jars you disabled yourself with a `.disabled` suffix stay disabled.
* Scans the instance's `mods/` for `phantom-*.jar`, shows installed / not installed / update available.
* Checks `https://raw.githubusercontent.com/phantom-client/phantom/main/version.json` for the
  latest version. Offline failures are non-fatal; the installed state is still shown.
* **Install / Update** lets you choose the built `phantom-1.0.0.jar` (or any `phantom-*.jar`) and
  copies it into the instance's `mods/`, removing older Phantom jars. The chosen source path is
  remembered. This is optional — NeoForge auto-injects the jar at launch (see [Auto-injection](#auto-injection)).
* Buttons open the instance's client config folder (`phantom/`, `phantom-fabric/` or `phantom-forge/`
  depending on the loader) and its `mods/`.

Select a detected NeoForge 1.21.1 version on the Launch tab so the mod is actually loaded.

## Mods tab

The **Mods** tab is a read-only browser for the active instance's `mods/` folder (it never loads mod
classes). It follows the selected version and loader, so it always shows the sandbox you are about to
launch:

* Lists every `.jar` and `.zip`, including files renamed with a `.disabled` suffix.
* Reads name, version, mod id and a short description from `neoforge.mods.toml`, `mods.toml`
  (first `[[mods]]` block), `fabric.mod.json` or `quilt.mod.json` inside the archive using
  `java.util.zip` and the built-in JSON parser. Missing metadata falls back to the filename
  (for example, `phantom-1.0.0.jar` → name `phantom-1.0.0`, version `1.0.0`).
* Shows enabled/disabled state and highlights Phantom Client. When the installed version differs
  from `version.json`, the row and status line show **update available**. Offline checks are
  non-fatal.
* **Search** filters by mod name, id and description. **Refresh** rescans, **Open Folder** opens
  `mods/`, and **Enable / Disable** renames the selected file by appending/removing `.disabled`.
  If a target name already exists, a numbered alternative such as `.disabled-1` is used, and an
  enable operation never overwrites an existing file.
* The list refreshes automatically when the Minecraft directory, version or loader changes (switching
  the active sandbox) or a mod is installed.

## Java runtime and RAM

The Launch tab runs `java -version` (3-second timeout) against, in order, the configured
`javaPath`, `JAVA_HOME/bin/java`, the JVM the launcher itself is running on (for an installed app
that is its bundled Java 25 runtime, so no separate Java is needed; from a checkout it is the JDK
running `run.sh`), entries on `PATH`, common JDK folders (`~/.gradle/jdks`, `~/.jdks`,
`/usr/lib/jvm`, `C:\Program Files\...`, …), and a bare `java`. The quoted version is parsed
(including legacy `1.x` names). The minimum major depends on the Minecraft version: **26.3 needs
Java 25+**, **1.21.1 needs Java 21+**, **1.8.9 needs Java 8+**. The status label shows the
detected version and executable path, in green when valid and red otherwise. **Find Java…**
verifies a chosen executable and stores it as `javaPath`; the selected executable is placed at
the front of the game command line.

RAM is clamped to at least 1 GB and at most `min(16 GB, physical RAM − 1 GB)` (16 GB when total
memory cannot be determined). Allocating more than 8 GB marks the slider label with a warning and
asks for confirmation before launch.

## Profiles and logs

The **Profiles** tab saves named launch configurations containing version, RAM, JVM arguments and
game directory; profiles can be applied or deleted. The **Logs** tab lists recent `ERROR`,
`Exception`, `Caused by` and `Fatal` lines from `logs/latest.log` and crash reports, and can open
the newest report in `crash-reports/`.

**Copy Diagnostics** assembles a shareable text report with the launcher config (the Microsoft
refresh token is replaced with `<redacted>`), the detected Java path/version, selected version and
RAM, the full mod inventory from the Mods tab helper, the tail of `logs/latest.log` and the newest
crash report, then copies it to the system clipboard. **Save Diagnostics…** writes the same text
to a chosen `.txt` file. Both show their result in the status line next to the buttons.

## Troubleshooting

The Launch tab always shows hints. Common fixes:

* Sign in again if a refresh token has been revoked.
* Point the launcher at the directory containing `versions/`, `assets/` and `mods/`.
* Select a NeoForge version if Phantom Client does not appear in-game.
* Check the Mods tab for a `.disabled` suffix or an outdated Phantom Client version.
* If Java is red on the Launch tab, set `javaPath` with **Find Java…** to a compatible `java`
  (Java 25+ for Minecraft 26.3, Java 21+ for 1.21.1, Java 8+ for 1.8.9; the installed launcher
  normally runs the game on its own bundled runtime).
* The installed launcher says a Phantom jar is missing: it only bundles the jars that existed when
  it was packaged. Set **Built jar** to a built jar, or install a release that bundles it.
* Allocate 4–8 GB for modded Minecraft, and close other memory-heavy applications.
* Failed downloads are safe to retry; complete files are reused after SHA-1 verification.
* For crashes, use Logs → **Copy Diagnostics** (token redacted) or open the newest report there.

### Load Phantom automatically on NeoForge 1.21.1

1. Build the NeoForge artifact from the project root with `./gradlew build` (JDK 21). This produces
   `build/libs/phantom-1.0.0.jar`.
2. In the launcher, select Minecraft **1.21.1**, choose **NeoForge**, and enable **Auto-install on
   launch**, or select an existing NeoForge 1.21.1 profile.
3. Launch. The launcher copies the jar into the `1.21.1-neoforge` instance's `mods/` and NeoForge loads
   it. You do not need to click **Install / Update**.

When run from the checkout the launcher finds the jar in `build/libs/`; the installed launcher
uses the copy bundled next to its own (see [Install](#install)); otherwise point **Built jar** at
it. An existing enabled or disabled Phantom jar in the instance is respected (never duplicated or
re-enabled). To update an injected jar, use **Install / Update** or delete it from the Mods tab and
relaunch. Turning **Enable Phantom hacks (cheats)** off parks any enabled Phantom jar as
`*.jar.phantom-off` before launch and restores it when the switch is turned back on.

### Load Phantom automatically on Fabric 1.21.1

1. Build the Fabric artifact from the project root with `bash gradlew -p fabric build` (JDK 21).
2. In the launcher, select Minecraft **1.21.1**, choose **Fabric**, and enable **Auto-install on launch**, or select an existing Fabric 1.21.1 profile.
3. Launch. When the launcher is run from the checkout it finds the JAR in `fabric/build/libs/` (the installed launcher uses its bundled copy); otherwise point **Built jar** at the remapped `phantom-fabric-1.21.1-*.jar`. You do not need to click **Install / Update**.

The launcher passes the JAR to Fabric Loader for that launch only; it does not copy it into or remove anything from `mods/`. It reuses any existing Fabric Phantom or Fabric API JAR in `mods/`, and downloads the pinned Fabric API into the launcher cache if needed. If no compatible Phantom JAR is found, the console explains how to provide one and Fabric starts without Phantom. The launcher respects a disabled Phantom JAR and a manually configured `-Dfabric.addMods` takes precedence.

### Launch Phantom on Forge 1.21.1

Build the Forge artifact from the project root with `bash forge/gradlew -p forge build` (or `forge\gradlew.bat -p forge build` on Windows). Forge uses its own Gradle 9.3 wrapper because ForgeGradle 7 requires Gradle 9.3 or newer. Choose Minecraft **1.21.1** and **Forge** in the launcher; select **52.1.2 or newer in the 52.x series** if choosing a loader version manually. Enable **Auto-install on launch** to install Forge, or choose an existing Forge profile. Launch normally. The launcher finds the artifact in `forge/build/libs/` when run from the checkout (the installed launcher uses its bundled copy); otherwise point **Built jar** at `phantom-forge-1.21.1-*.jar`. Forge discovers Phantom on the launch classpath. The launcher does not copy it into `mods/` or change any files there, and it respects existing enabled or disabled Forge Phantom JARs.
