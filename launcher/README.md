# Phantom Client Launcher

A standalone, dependency-free Java 21 Swing launcher for Minecraft 1.21.1 with NeoForge and the
Phantom Client mod. It is separate from the NeoForge mod source; it only copies a built mod jar
into the Minecraft `mods` directory. It runs on Windows, macOS, Linux, and Debian with JDK 21.

## Build and run

Requirements: JDK 21 or newer on the `PATH`.

Linux/macOS/Debian:

```sh
cd launcher
bash build.sh
./run.sh
```

Windows (Command Prompt):

```bat
cd launcher
build.bat
run.bat
```

Classes are written to `launcher/build/classes`. No Gradle, Maven or third-party libraries are
used.

## First launch

1. The launcher detects the default Minecraft directory for your OS: `%APPDATA%\.minecraft` on
   Windows, `~/Library/Application Support/minecraft` on macOS, and `~/.minecraft` on Linux/Debian.
   Use **Browse…** on the Launch tab to override it.
2. Pick the installed version. `1.21.1` is always available and is downloaded from Mojang on
   first launch. Installed `versions/<id>/<id>.json` entries, including NeoForge installs, are
   detected automatically; `launcher_profiles.json` is also scanned for NeoForge profiles.
3. Open **Account** and sign in with Microsoft (see below).
4. Allocate RAM (default 4 GB) and optionally edit extra JVM arguments. The slider is capped at
   1 GB…min(16 GB, physical RAM − 1 GB), and values above 8 GB show a warning before launch.
5. Check the **Java runtime** row: Java 21+ is detected from a configured path, `JAVA_HOME`, then
   `PATH`. Use **Find Java…** to select a different executable.
6. Press **Launch Minecraft**. The preparation progress bar covers version JSON, client jar,
   libraries, natives and assets. Verified files are reused on later launches. The chosen Java
   executable is used for the game process; a missing/too-old runtime produces a launch warning.
7. Output appears live in the **Console** tab with color-coded errors/warnings. **Stop** terminates
   the game process. The **Mods** tab inventories installed jars at any time.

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

The **Client** tab:

* Scans `mods/` for `phantom-*.jar`, shows installed / not installed / update available.
* Checks `https://raw.githubusercontent.com/phantom-client/phantom/main/version.json` for the
  latest version. Offline failures are non-fatal; the installed state is still shown.
* **Install / Update** lets you choose the built `phantom-1.0.0.jar` (or any `phantom-*.jar`) and
  copies it into `mods/`, removing older Phantom jars. The chosen source path is remembered.
* Buttons open `gameDir/phantom` (client config) and `gameDir/mods`.

Select a detected NeoForge 1.21.1 version on the Launch tab so the mod is actually loaded.

## Mods tab

The **Mods** tab is a read-only browser for `<gameDir>/mods` (it never loads mod classes):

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
* The list refreshes automatically when the Minecraft directory changes or a mod is installed.

## Java runtime and RAM

The Launch tab runs `java -version` (3-second timeout) against, in order, the configured
`javaPath`, `JAVA_HOME/bin/java`, entries on `PATH`, and a bare `java`. The quoted version is
parsed (including legacy `1.x` names); Java 21+ is required. The status label shows the detected
version and executable path, in green when valid and red otherwise. **Find Java…** verifies a
chosen executable and stores it as `javaPath`; the selected executable is placed at the front of
the game command line.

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
* If Java is red on the Launch tab, install a 21+ JDK/JRE or set `javaPath` with **Find Java…**.
* Allocate 4–8 GB for modded Minecraft, and close other memory-heavy applications.
* Failed downloads are safe to retry; complete files are reused after SHA-1 verification.
* For crashes, use Logs → **Copy Diagnostics** (token redacted) or open the newest report there.

### Load Phantom automatically on Fabric 1.21.1

1. Build the Fabric artifact from the project root with `bash gradlew -p fabric build` (JDK 21).
2. In the launcher, select Minecraft **1.21.1**, choose **Fabric**, and enable **Auto-install on launch**, or select an existing Fabric 1.21.1 profile.
3. Launch. When the launcher is run from the checkout it finds the JAR in `fabric/build/libs/`; otherwise point **Built jar** at the remapped `phantom-fabric-1.21.1-*.jar`. You do not need to click **Install / Update**.

The launcher passes the JAR to Fabric Loader for that launch only; it does not copy it into or remove anything from `mods/`. It reuses any existing Fabric Phantom or Fabric API JAR in `mods/`, and downloads the pinned Fabric API into the launcher cache if needed. If no compatible Phantom JAR is found, the console explains how to provide one and Fabric starts without Phantom. The launcher respects a disabled Phantom JAR and a manually configured `-Dfabric.addMods` takes precedence.

### Launch Phantom on Forge 1.21.1

Build the Forge artifact from the project root with `bash gradlew -p forge build`. Choose Minecraft **1.21.1** and **Forge** in the launcher; select **52.1.0 or newer in the 52.x series** if choosing a loader version manually. Enable **Auto-install on launch** to install Forge, or choose an existing Forge profile. Launch normally. The launcher finds the artifact in `forge/build/libs/` when run from the checkout; otherwise point **Built jar** at `phantom-forge-1.21.1-*.jar`. Forge discovers Phantom on the launch classpath. The launcher does not copy it into `mods/` or change any files there, and it respects existing enabled or disabled Forge Phantom JARs.
