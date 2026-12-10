package phantom.launcher;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.DefaultListModel;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComponent;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JSlider;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.ChangeEvent;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Dialog;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.datatransfer.StringSelection;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/** Standalone Phantom Client launcher UI. */
public final class LauncherApp extends JFrame {
    private static final String TROUBLESHOOTING = """
            Troubleshooting:
            • Sign in with Microsoft in the Account tab; a browser device-code page is used, never a password form.
            • Choose the same Minecraft directory that contains versions/, assets/ and mods/.
            • Supported vanilla versions: every release from 1.8.9 to the latest (including 26.3) plus
            snapshots — use "All versions…" to browse them; installed loader profiles appear automatically.
            • Enable a mod loader and "Auto-install on launch" to install Fabric, NeoForge or Forge for the selected version.
            • NeoForge supports 1.20+ and 26.x; use Fabric or Forge for older versions.
            • Allocate 4–8 GB RAM for modded Minecraft and close other heavy applications.
            • Java is detected from JAVA_HOME/PATH and common JDK folders; 26.x needs Java 25+, 1.20.5+ needs 21+,
            1.18+ needs 17+, 1.17 needs 16+, older versions need 8+. An exact matching runtime is preferred when installed.
            • Phantom Client is built for these releases: 1.21–1.21.11 and 26.1–26.3 (injection needs the
            matching mod jar; other versions launch without the hacked client).
            • The Mods tab lists jars/zips, including .disabled files, and can toggle them.
            • If a download fails, check the network and press Launch again; verified files are reused.
            • If the game crashes, use Logs -> Copy Diagnostics (the refresh token is redacted).
            """;

    private final LauncherConfig config = LauncherConfig.load();
    private AuthService authService;
    private final ConsolePanel console = new ConsolePanel();
    private final ErrorLogPanel errorLog;
    private final ModsPanel modsPanel;
    private final ModrinthBrowser modrinthBrowser;
    private final Launcher launcher = new Launcher();

    private volatile AuthResult session;
    private volatile JavaRuntime.Probe javaProbe = JavaRuntime.Probe.missing();
    /** The requirement and configured path {@link #javaProbe} was probed for, so launches can reuse it. */
    private volatile int probedRequiredJava = -1;
    private volatile String probedJavaPath;
    private MinecraftInstall install;
    private ModManager modManager;
    private ModLoaderInstaller loaderInstaller;
    /** Active sandbox the Mods tab, mod install and diagnostics point at; null until first computed. */
    private volatile Path activeInstanceDir;
    private String activeFamily = Instances.VANILLA;

    private final JPanel contentPanel = new JPanel(new BorderLayout());
    private final Map<String, UiTheme.NavButton> navButtons = new LinkedHashMap<>();
    private final Map<String, JComponent> sectionViews = new LinkedHashMap<>();
    private String currentSection = "Launch";
    private JComboBox<MinecraftInstall.VersionEntry> versionCombo;
    private JComboBox<ModLoaderInstaller.Type> loaderCombo;
    private JComboBox<String> profileCombo;
    private JTextField gameDirField;
    private JTextField jvmField;
    private JTextField modJarField;
    private JTextField loaderVersionField;
    private JTextField userCodeField;
    private JTextField verificationField;
    private JTextField clientIdField;
    private JSlider ramSlider;
    private JCheckBox autoInstallBox;
    private JCheckBox launchHacksBox;
    private JCheckBox includePhantomHacksBox;
    private boolean updatingHacksToggle;
    private JLabel ramLabel;
    private JLabel javaStatusLabel;
    private JLabel statusLabel;
    private JLabel accountChip;
    private JLabel authLabel;
    private JLabel modStatusLabel;
    private JLabel remoteVersionLabel;
    private JLabel dirPreflight;
    private JLabel javaPreflight;
    private JLabel versionPreflight;
    private JLabel forgePreflight;
    private JLabel loaderPreflight;
    private JLabel loaderCompatPreflight;
    private JLabel hacksPreflight;
    private JLabel accountPreflight;
    private JLabel stageAuth;
    private JLabel stageFiles;
    private JLabel stageNatives;
    private JLabel stageStart;
    private JTextArea hintArea;
    private JPanel helpPanel;
    private JButton helpToggle;
    private JProgressBar progressBar;
    private JButton launchButton;
    private JButton stopButton;
    private JButton loginButton;
    private JButton cancelAuthButton;
    private JButton refreshSessionButton;
    private JButton installModButton;

    private volatile LaunchState launchState = LaunchState.IDLE;
    private String neoForgeText = "NeoForge: not detected";
    private String lastProgressStage = "";
    private SwingWorker<AuthResult, Void> authWorker;
    private SwingWorker<AuthResult, Void> refreshWorker;
    private SwingWorker<ModManager.ModState, Void> modWorker;
    private SwingWorker<InstallScan, Void> versionWorker;
    private SwingWorker<Integer, LaunchProgress> launchWorker;

    public static void main(String[] args) {
        for (String arg : args) {
            if (arg.equals("--version") || arg.equals("-v")) {
                System.exit(printVersion());
            }
        }
        SwingUtilities.invokeLater(() -> {
            UiTheme.install();
            new LauncherApp().setVisible(true);
        });
    }

    /**
     * Headless self-check used by the installer build: prints the launcher version and the runtime it
     * runs on, and verifies that every bundled dependency jar is on the classpath (the packaged app
     * is launched with {@code --version} in CI). Returns the process exit code: 0 when healthy.
     */
    private static int printVersion() {
        String version = LauncherApp.class.getPackage().getImplementationVersion();
        System.out.println("Phantom Client Launcher " + (version == null || version.isBlank() ? "dev" : version));
        System.out.println("Runtime: Java " + System.getProperty("java.version") + " (" + System.getProperty("java.home") + ")");
        System.out.println("From: " + AppHome.describe());
        boolean healthy = true;
        for (String dependency : BUNDLED_DEPENDENCIES) {
            try {
                Class.forName(dependency, false, LauncherApp.class.getClassLoader());
                System.out.println("Dependency: " + dependency + " - ok");
            } catch (ClassNotFoundException e) {
                System.out.println("Dependency: " + dependency + " - MISSING");
                healthy = false;
            }
        }
        return healthy ? 0 : 2;
    }

    /** One class per jar in {@code launcher/lib}, proving the packaged classpath includes each. */
    private static final List<String> BUNDLED_DEPENDENCIES = List.of(
            "net.raphimc.minecraftauth.MinecraftAuth",
            "net.lenni0451.commons.httpclient.HttpClient",
            "net.lenni0451.commons.gson.GsonParser",
            "com.google.gson.Gson");

    private LauncherApp() {
        super("Phantom Client Launcher");
        authService = new AuthService(config.msClientId);
        install = new MinecraftInstall(config.gameDirPath(), console::appendSystem);
        modManager = new ModManager(config.gameDirPath());
        loaderInstaller = new ModLoaderInstaller(config.gameDirPath(), console::appendSystem);
        errorLog = new ErrorLogPanel(config.gameDirPath());
        modsPanel = new ModsPanel(config.gameDirPath());
        modrinthBrowser = new ModrinthBrowser(config.gameDirPath().resolve("instances"));
        errorLog.setDiagnosticsSupplier(() -> new ErrorLogPanel.DiagnosticsContext(
                config.diagnosticsJson(),
                javaProbe.display(),
                selectedVersion() == null ? config.selectedVersion : selectedVersion().id,
                config.ramMb,
                diagnosticsGameDir()));

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1180, 780);
        setMinimumSize(new Dimension(1000, 680));
        setLocationRelativeTo(null);
        setBackground(UiTheme.BG);
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (launcher.isRunning()) {
                    int answer = JOptionPane.showConfirmDialog(LauncherApp.this,
                            "Minecraft is still running. Close the launcher anyway?",
                            "Game running", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
                    if (answer != JOptionPane.YES_OPTION) {
                        return;
                    }
                }
                persistUi();
                dispose();
            }
        });

        buildUi();
        refreshVersions();
        refreshProfiles();
        updateRamLabel();
        updateAuthLabel();
        updatePreflight();
        setStatus("Ready", UiTheme.MUTED);
        setProgress(0, "Idle");

        if (!config.refreshToken.isBlank()) {
            refreshSession(false);
        }
        refreshModState();
        refreshJavaStatus();
    }

    private void buildUi() {
        setLayout(new BorderLayout());
        JPanel root = new JPanel(new BorderLayout());
        root.setBackground(UiTheme.BG);
        root.add(buildHeader(), BorderLayout.NORTH);
        root.add(buildBody(), BorderLayout.CENTER);
        root.add(buildFooter(), BorderLayout.SOUTH);
        add(root, BorderLayout.CENTER);
    }

    private JComponent buildHeader() {
        JPanel header = new JPanel(new BorderLayout(12, 8));
        header.setBackground(UiTheme.PANEL);
        header.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(0, 0, 1, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(6, 16, 6, 16)));
        UiTheme.LogoPanel logo = new UiTheme.LogoPanel();
        header.add(logo, BorderLayout.WEST);
        accountChip = UiTheme.chip("ACCOUNT  •  Not signed in", UiTheme.MUTED);
        header.add(accountChip, BorderLayout.EAST);
        return header;
    }

    private JComponent buildBody() {
        JPanel body = new JPanel(new BorderLayout(12, 12));
        body.setBackground(UiTheme.BG);
        body.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));
        body.add(buildSidebar(), BorderLayout.WEST);

        contentPanel.setOpaque(false);
        sectionViews.put("Launch", buildLaunchTab());
        sectionViews.put("Account", buildAccountTab());
        sectionViews.put("Client", buildClientTab());
        sectionViews.put("Mods", modsPanel);
        sectionViews.put("Browse Mods", modrinthBrowser);
        sectionViews.put("Profiles", buildProfilesTab());
        sectionViews.put("Diagnostics", buildDiagnosticsTab());
        body.add(contentPanel, BorderLayout.CENTER);
        showSection("Launch");
        return body;
    }

    private JComponent buildSidebar() {
        JPanel sidebar = new JPanel(new BorderLayout(8, 8));
        sidebar.setBackground(UiTheme.PANEL);
        sidebar.setPreferredSize(new Dimension(186, 0));
        sidebar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(UiTheme.BORDER, 1, true),
                BorderFactory.createEmptyBorder(12, 10, 12, 10)));

        JPanel nav = new JPanel(new GridBagLayout());
        nav.setOpaque(false);
        String[] sections = {"Launch", "Account", "Client", "Mods", "Browse Mods", "Profiles", "Diagnostics"};
        for (int i = 0; i < sections.length; i++) {
            String section = sections[i];
            UiTheme.NavButton button = UiTheme.navButton(section);
            button.addActionListener(e -> showSection(section));
            navButtons.put(section, button);
            GridBagConstraints c = baseConstraints();
            c.gridx = 0;
            c.gridy = i;
            c.weightx = 1;
            c.fill = GridBagConstraints.HORIZONTAL;
            c.insets = new Insets(2, 0, 2, 0);
            nav.add(button, c);
        }
        sidebar.add(nav, BorderLayout.NORTH);

        JLabel footer = UiTheme.mutedLabel("<html><div width='150'>Phantom Client<br>1.21.1 + 26.3 + 1.8.9<br>Fabric / Forge / NeoForge</div></html>");
        footer.setBorder(BorderFactory.createEmptyBorder(10, 14, 4, 4));
        sidebar.add(footer, BorderLayout.SOUTH);
        return sidebar;
    }

    private JComponent buildFooter() {
        JPanel footer = new JPanel(new BorderLayout(14, 6));
        footer.setBackground(UiTheme.PANEL_ALT);
        footer.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, UiTheme.BORDER),
                BorderFactory.createEmptyBorder(9, 14, 9, 14)));

        JPanel actions = new JPanel();
        actions.setOpaque(false);
        actions.setLayout(new BoxLayout(actions, BoxLayout.X_AXIS));
        launchButton = UiTheme.button("Launch Minecraft");
        stopButton = UiTheme.dangerButton("Stop");
        stopButton.setEnabled(false);
        launchButton.addActionListener(e -> startLaunch());
        stopButton.addActionListener(e -> stopLaunch());
        actions.add(launchButton);
        actions.add(Box.createHorizontalStrut(8));
        actions.add(stopButton);
        footer.add(actions, BorderLayout.WEST);

        JPanel center = new JPanel(new BorderLayout(0, 3));
        center.setOpaque(false);
        statusLabel = new JLabel("Ready");
        statusLabel.setForeground(UiTheme.TEXT);
        progressBar = new JProgressBar(0, 100);
        progressBar.setStringPainted(true);
        progressBar.setForeground(UiTheme.ACCENT);
        center.add(statusLabel, BorderLayout.NORTH);
        center.add(progressBar, BorderLayout.SOUTH);
        footer.add(center, BorderLayout.CENTER);
        return footer;
    }

    private void showSection(String section) {
        if (section == null || section.isBlank()) {
            return;
        }
        currentSection = section;
        contentPanel.removeAll();
        JComponent view = sectionViews.computeIfAbsent(section, key -> switch (key) {
            case "Account" -> buildAccountTab();
            case "Client" -> buildClientTab();
            case "Mods" -> modsPanel;
            case "Browse Mods" -> modrinthBrowser;
            case "Profiles" -> buildProfilesTab();
            case "Diagnostics" -> buildDiagnosticsTab();
            default -> buildLaunchTab();
        });
        contentPanel.add(view, BorderLayout.CENTER);
        contentPanel.revalidate();
        contentPanel.repaint();
        for (Map.Entry<String, UiTheme.NavButton> entry : navButtons.entrySet()) {
            entry.getValue().setActive(entry.getKey().equals(section));
        }
    }

    private JComponent buildLaunchTab() {
        JPanel tab = new JPanel(new BorderLayout(12, 12));
        tab.setBackground(UiTheme.BG);

        JPanel top = new JPanel(new GridLayout(1, 2, 12, 12));
        top.setOpaque(false);

        JPanel configuration = UiTheme.card("Configuration");
        configuration.setLayout(new BorderLayout(10, 10));
        versionCombo = new JComboBox<>();
        versionCombo.setRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                  boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value instanceof MinecraftInstall.VersionEntry entry) {
                    setText(entry.toString());
                }
                return this;
            }
        });
        versionCombo.addActionListener(e -> {
            saveSettings();
            // Picking an installed loader profile selects that loader family in the Mod loader box.
            syncLoaderToSelectedVersion();
            refreshJavaStatus();
            updatePreflight();
        });

        gameDirField = textField(config.gameDir, 22);
        gameDirField.addActionListener(e -> applyGameDirChange());
        gameDirField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                applyGameDirChange();
            }
        });
        JButton browseGameDir = UiTheme.secondaryButton("Browse…");
        browseGameDir.addActionListener(e -> {
            Path chosen = chooseDirectory("Minecraft directory", config.gameDirPath());
            if (chosen != null) {
                gameDirField.setText(chosen.toString());
                applyGameDirChange();
            }
        });

        ramSlider = new JSlider(LauncherConfig.MIN_RAM, LauncherConfig.maxRecommendedRamMb(),
                LauncherConfig.clampRam(config.ramMb));
        ramSlider.setMajorTickSpacing(2048);
        ramSlider.setMinorTickSpacing(256);
        ramSlider.setPaintTicks(true);
        ramSlider.setBackground(UiTheme.PANEL);
        ramSlider.addChangeListener((ChangeEvent e) -> {
            updateRamLabel();
            saveSettings();
        });
        ramLabel = UiTheme.mutedLabel("");

        jvmField = textField(config.jvmArgs, 24);
        jvmField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                saveSettings();
            }
        });

        loaderCombo = new JComboBox<>(ModLoaderInstaller.Type.values());
        loaderCombo.setSelectedItem(ModLoaderInstaller.Type.parse(config.modLoader));
        loaderCombo.addActionListener(e -> {
            saveSettings();
            // The Version box is what launches, so re-point it at the chosen loader (or plain Minecraft
            // for "None") instead of keeping whatever loader profile was selected before.
            if (loaderCombo.getSelectedItem() instanceof ModLoaderInstaller.Type type) {
                syncVersionToLoader(type);
            }
            updatePreflight();
        });
        loaderVersionField = textField(config.loaderVersion, 12);
        loaderVersionField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                saveSettings();
            }
        });
        autoInstallBox = new JCheckBox("Auto-install on launch", config.autoInstallLoader);
        autoInstallBox.setOpaque(false);
        autoInstallBox.setForeground(UiTheme.TEXT);
        autoInstallBox.addActionListener(e -> {
            saveSettings();
            updatePreflight();
        });

        launchHacksBox = new JCheckBox("Enable Phantom hacks (cheats)", config.includePhantomHacks);
        launchHacksBox.setOpaque(false);
        launchHacksBox.setForeground(UiTheme.TEXT);
        launchHacksBox.setToolTipText("ON: launch with the Phantom client mod. "
                + "OFF: launch the same version/loader without cheats.");
        launchHacksBox.addActionListener(e -> {
            if (!updatingHacksToggle) setPhantomHacksEnabled(launchHacksBox.isSelected());
        });

        javaStatusLabel = UiTheme.mutedLabel("Checking Java runtime…");
        JButton findJavaButton = UiTheme.secondaryButton("Find Java…");
        findJavaButton.addActionListener(e -> chooseJava());
        JButton allVersionsButton = UiTheme.secondaryButton("All versions…");
        allVersionsButton.addActionListener(e -> openVersionBrowser());

        JPanel settingsGrid = new JPanel(new GridBagLayout());
        settingsGrid.setOpaque(false);
        addRow(settingsGrid, 0, "Version", withButton(versionCombo, allVersionsButton));
        addRow(settingsGrid, 1, "Minecraft directory", withButton(gameDirField, browseGameDir));
        addRow(settingsGrid, 2, "RAM", withLabel(ramSlider, ramLabel));
        addRow(settingsGrid, 3, "Java runtime", withButton(javaStatusLabel, findJavaButton));
        addRow(settingsGrid, 4, "Extra JVM arguments", jvmField);
        addRow(settingsGrid, 5, "Mod loader", loaderCombo);
        addRow(settingsGrid, 6, "Loader version (blank = latest)", loaderVersionField);
        addRow(settingsGrid, 7, "Install", autoInstallBox);
        addRow(settingsGrid, 8, "Phantom hacks", launchHacksBox);
        configuration.add(settingsGrid, BorderLayout.CENTER);
        top.add(configuration);

        JPanel readiness = UiTheme.card("Launch readiness");
        readiness.setLayout(new BorderLayout(10, 10));
        JPanel checks = new JPanel(new GridBagLayout());
        checks.setOpaque(false);
        dirPreflight = UiTheme.chip("Checking…", UiTheme.MUTED);
        javaPreflight = UiTheme.chip("Checking Java…", UiTheme.MUTED);
        versionPreflight = UiTheme.chip("Checking version…", UiTheme.MUTED);
        forgePreflight = UiTheme.chip("Checking loader…", UiTheme.MUTED);
        loaderPreflight = UiTheme.chip("Auto-install off", UiTheme.MUTED);
        loaderCompatPreflight = UiTheme.chip("", UiTheme.MUTED);
        loaderCompatPreflight.setVisible(false);
        accountPreflight = UiTheme.chip("Checking account…", UiTheme.MUTED);
        addRow(checks, 0, "Directory", dirPreflight);
        addRow(checks, 1, "Runtime", javaPreflight);
        addRow(checks, 2, "Version", versionPreflight);
        addRow(checks, 3, "Detected loader", forgePreflight);
        addRow(checks, 4, "Loader install", loaderPreflight);
        addRow(checks, 5, "Version + loader", loaderCompatPreflight);
        addRow(checks, 6, "Account", accountPreflight);
        hacksPreflight = UiTheme.chip("Phantom hacks ON", UiTheme.SUCCESS);
        addRow(checks, 7, "Phantom hacks", hacksPreflight);

        JPanel checklist = new JPanel();
        checklist.setOpaque(false);
        checklist.setLayout(new BoxLayout(checklist, BoxLayout.Y_AXIS));
        stageAuth = UiTheme.mutedLabel("○ Account");
        stageFiles = UiTheme.mutedLabel("○ Verify and download files");
        stageNatives = UiTheme.mutedLabel("○ Extract natives");
        stageStart = UiTheme.mutedLabel("○ Start game");
        checklist.add(stageAuth);
        checklist.add(stageFiles);
        checklist.add(stageNatives);
        checklist.add(stageStart);
        addRow(checks, 8, "Steps", checklist);
        readiness.add(checks, BorderLayout.CENTER);
        top.add(readiness);
        tab.add(top, BorderLayout.NORTH);

        helpPanel = UiTheme.card("Troubleshooting");
        hintArea = new JTextArea(TROUBLESHOOTING);
        hintArea.setEditable(false);
        hintArea.setLineWrap(true);
        hintArea.setWrapStyleWord(true);
        hintArea.setOpaque(false);
        hintArea.setBackground(UiTheme.PANEL);
        hintArea.setForeground(UiTheme.MUTED);
        hintArea.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        helpPanel.add(new JScrollPane(hintArea), BorderLayout.CENTER);
        helpPanel.setVisible(false);
        helpToggle = UiTheme.secondaryButton("Show troubleshooting");
        helpToggle.addActionListener(e -> {
            boolean show = !helpPanel.isVisible();
            helpPanel.setVisible(show);
            helpToggle.setText(show ? "Hide troubleshooting" : "Show troubleshooting");
            tab.revalidate();
        });
        JPanel helpArea = new JPanel(new BorderLayout(0, 6));
        helpArea.setOpaque(false);
        JPanel helpBar = new JPanel();
        helpBar.setOpaque(false);
        helpBar.add(helpToggle);
        helpArea.add(helpBar, BorderLayout.NORTH);
        helpArea.add(helpPanel, BorderLayout.CENTER);
        tab.add(helpArea, BorderLayout.CENTER);

        JScrollPane scroll = new JScrollPane(tab);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(UiTheme.BG);
        return scroll;
    }

    private JPanel buildAccountTab() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(UiTheme.BG);
        JPanel card = UiTheme.card("Microsoft account");
        card.setLayout(new BorderLayout(12, 12));

        authLabel = new JLabel();
        authLabel.setForeground(UiTheme.TEXT);
        JTextArea explain = new JTextArea("""
                Phantom Launcher uses Microsoft's official device-code flow. Press Sign in,
                open the verification page, enter the shown code and approve the request.
                This launcher never asks for a password and never stores your access token.
                If Microsoft reports an unauthorized OAuth client, set "msClientId" in
                launcher.json to a Microsoft OAuth client ID you own that is allowed
                for device-code Minecraft authentication, then sign in again.
                """);
        explain.setEditable(false);
        explain.setOpaque(false);
        explain.setBackground(UiTheme.PANEL);
        explain.setForeground(UiTheme.MUTED);
        explain.setLineWrap(true);
        explain.setWrapStyleWord(true);

        JPanel fields = new JPanel(new GridBagLayout());
        fields.setOpaque(false);
        userCodeField = textField("—", 16);
        userCodeField.setEditable(false);
        userCodeField.setFont(new Font(Font.MONOSPACED, Font.BOLD, 20));
        userCodeField.setForeground(UiTheme.ACCENT);
        verificationField = textField("—", 34);
        verificationField.setEditable(false);
        addRow(fields, 0, "Device code", userCodeField);
        addRow(fields, 1, "Verification page", verificationField);
        clientIdField = textField(config.msClientId, 30);
        clientIdField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                saveSettings();
            }
        });
        JButton applyClientId = UiTheme.secondaryButton("Apply client ID");
        applyClientId.addActionListener(e -> {
            saveSettings();
            setStatus(config.msClientId.isBlank()
                    ? "Using default OAuth client ID" : "OAuth client ID saved", UiTheme.SUCCESS);
        });
        addRow(fields, 2, "OAuth client ID", withButton(clientIdField, applyClientId));
        addRow(fields, 3, "Tip", UiTheme.mutedLabel(
                "Leave blank to use the MinecraftAuth default client ID."));

        loginButton = UiTheme.button("Sign in with Microsoft");
        cancelAuthButton = UiTheme.dangerButton("Cancel sign-in");
        cancelAuthButton.setEnabled(false);
        refreshSessionButton = UiTheme.secondaryButton("Refresh session");
        JButton signOutButton = UiTheme.secondaryButton("Sign out / forget token");
        JButton openPageButton = UiTheme.secondaryButton("Open verification page");
        JButton copyCodeButton = UiTheme.secondaryButton("Copy code");

        loginButton.addActionListener(e -> startDeviceLogin());
        cancelAuthButton.addActionListener(e -> cancelLogin());
        refreshSessionButton.addActionListener(e -> refreshSession(true));
        signOutButton.addActionListener(e -> signOut());
        openPageButton.addActionListener(e -> openVerificationPage());
        copyCodeButton.addActionListener(e -> {
            String code = userCodeField.getText();
            if (!code.isBlank() && !"—".equals(code)) {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(code), null);
                setStatus("Device code copied", UiTheme.SUCCESS);
            }
        });

        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(loginButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(cancelAuthButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(refreshSessionButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(signOutButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(openPageButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(copyCodeButton);

        JPanel content = new JPanel(new BorderLayout(12, 12));
        content.setOpaque(false);
        content.add(authLabel, BorderLayout.NORTH);
        content.add(explain, BorderLayout.CENTER);
        content.add(fields, BorderLayout.SOUTH);
        card.add(content, BorderLayout.CENTER);
        card.add(buttons, BorderLayout.SOUTH);
        wrapper.add(card, BorderLayout.NORTH);
        return wrapper;
    }

    private JPanel buildClientTab() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(UiTheme.BG);
        JPanel card = UiTheme.card("Phantom Client mod");
        card.setLayout(new BorderLayout(12, 12));

        modStatusLabel = new JLabel("Checking installation…");
        modStatusLabel.setFont(modStatusLabel.getFont().deriveFont(Font.BOLD, 14f));
        remoteVersionLabel = UiTheme.mutedLabel("Checking latest version…");

        modJarField = textField(config.modJarPath, 32);
        modJarField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                saveSettings();
            }
        });
        JButton browseJar = UiTheme.secondaryButton("Choose jar…");
        browseJar.addActionListener(e -> {
            Path current = config.modJarPath.isBlank() ? null : Path.of(config.modJarPath);
            Path chosen = chooseFile("Built Phantom Client jar", current);
            if (chosen != null) {
                modJarField.setText(chosen.toString());
                saveSettings();
            }
        });

        installModButton = UiTheme.button("Install / Update");
        installModButton.addActionListener(e -> installMod());
        JButton refreshModButton = UiTheme.secondaryButton("Check version");
        refreshModButton.addActionListener(e -> refreshModState());
        JButton openConfigButton = UiTheme.secondaryButton("Open client config folder");
        openConfigButton.addActionListener(e -> {
            try {
                ModManager.openFolder(diagnosticsGameDir().resolve(Instances.configDirName(activeFamily)));
            } catch (IOException ex) {
                showError("Could not open client config folder: " + ex.getMessage());
            }
        });
        JButton openModsButton = UiTheme.secondaryButton("Open mods folder");
        openModsButton.addActionListener(e -> {
            try {
                ModManager.openFolder(modManager.modsDir());
            } catch (IOException ex) {
                showError("Could not open mods folder: " + ex.getMessage());
            }
        });

        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        addRow(grid, 0, "Status", modStatusLabel);
        addRow(grid, 1, "Remote version", remoteVersionLabel);
        addRow(grid, 2, "Built jar", withButton(modJarField, browseJar));
        includePhantomHacksBox = new JCheckBox("Enable Phantom hacks (cheats)", config.includePhantomHacks);
        includePhantomHacksBox.setOpaque(false);
        includePhantomHacksBox.setForeground(UiTheme.TEXT);
        includePhantomHacksBox.setToolTipText("The same master switch as the Launch tab. "
                + "OFF launches without the Phantom client mod.");
        includePhantomHacksBox.addActionListener(e -> {
            if (!updatingHacksToggle) setPhantomHacksEnabled(includePhantomHacksBox.isSelected());
        });
        addRow(grid, 3, "", includePhantomHacksBox);
        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(installModButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(refreshModButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(openConfigButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(openModsButton);
        grid.setBorder(BorderFactory.createEmptyBorder(0, 0, 16, 0));
        JPanel content = new JPanel(new BorderLayout(12, 12));
        content.setOpaque(false);
        content.add(grid, BorderLayout.CENTER);
        content.add(buttons, BorderLayout.SOUTH);
        card.add(content, BorderLayout.CENTER);
        wrapper.add(card, BorderLayout.NORTH);
        return wrapper;
    }

    private JPanel buildProfilesTab() {
        JPanel wrapper = new JPanel(new BorderLayout());
        wrapper.setBackground(UiTheme.BG);
        JPanel card = UiTheme.card("Custom launch profiles");
        profileCombo = new JComboBox<>();
        JButton saveButton = UiTheme.button("Save current as profile");
        JButton applyButton = UiTheme.secondaryButton("Apply selected");
        JButton deleteButton = UiTheme.dangerButton("Delete selected");
        JButton gameDirButton = UiTheme.secondaryButton("Open Minecraft folder");

        saveButton.addActionListener(e -> saveCurrentAsProfile());
        applyButton.addActionListener(e -> applyProfile());
        deleteButton.addActionListener(e -> deleteProfile());
        gameDirButton.addActionListener(e -> {
            try {
                ModManager.openFolder(config.gameDirPath());
            } catch (IOException ex) {
                showError("Could not open Minecraft folder: " + ex.getMessage());
            }
        });

        JPanel row = new JPanel();
        row.setOpaque(false);
        row.setLayout(new BoxLayout(row, BoxLayout.X_AXIS));
        row.add(saveButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(applyButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(deleteButton);
        row.add(Box.createHorizontalStrut(8));
        row.add(gameDirButton);

        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        addRow(grid, 0, "Profiles", profileCombo);
        addRow(grid, 1, "Actions", row);
        addRow(grid, 2, "Tip", UiTheme.mutedLabel(
                "Profiles store version, mod loader, auto-install flag, RAM, JVM arguments and game directory."));
        card.add(grid, BorderLayout.CENTER);
        wrapper.add(card, BorderLayout.NORTH);
        return wrapper;
    }

    private JComponent buildDiagnosticsTab() {
        JPanel tab = new JPanel(new BorderLayout(12, 12));
        tab.setBackground(UiTheme.BG);

        JPanel consoleCard = UiTheme.card("Live console");
        consoleCard.add(console, BorderLayout.CENTER);
        JPanel consoleButtons = new JPanel();
        consoleButtons.setOpaque(false);
        JButton clear = UiTheme.secondaryButton("Clear console");
        clear.addActionListener(e -> console.clear());
        JButton copy = UiTheme.secondaryButton("Copy console");
        copy.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(console.text()), null);
            setStatus("Console copied", UiTheme.SUCCESS);
        });
        consoleButtons.add(clear);
        consoleButtons.add(Box.createHorizontalStrut(8));
        consoleButtons.add(copy);
        consoleCard.add(consoleButtons, BorderLayout.SOUTH);

        JPanel logsCard = UiTheme.card("Crash reports and diagnostics");
        logsCard.add(errorLog, BorderLayout.CENTER);
        JPanel logButtons = new JPanel();
        logButtons.setOpaque(false);
        JButton openCrash = UiTheme.button("Open latest crash report");
        openCrash.addActionListener(e -> {
            Path crash = errorLog.latestCrashReport();
            if (crash == null) {
                JOptionPane.showMessageDialog(this, "No crash report found in " + config.gameDirPath().resolve("crash-reports"),
                        "No crash report", JOptionPane.INFORMATION_MESSAGE);
                return;
            }
            openFile(crash);
        });
        JButton refresh = UiTheme.secondaryButton("Refresh logs");
        refresh.addActionListener(e -> errorLog.refresh());
        logButtons.add(openCrash);
        logButtons.add(Box.createHorizontalStrut(8));
        logButtons.add(refresh);
        logsCard.add(logButtons, BorderLayout.SOUTH);

        tab.add(consoleCard, BorderLayout.CENTER);
        tab.add(logsCard, BorderLayout.SOUTH);
        JScrollPane scroll = new JScrollPane(tab);
        scroll.setBorder(null);
        scroll.getViewport().setBackground(UiTheme.BG);
        return scroll;
    }

    private JPanel formPanel() {
        JPanel panel = new JPanel(new GridBagLayout());
        panel.setOpaque(false);
        return panel;
    }

    private void addRow(JPanel panel, int row, String label, java.awt.Component component) {
        GridBagConstraints c = baseConstraints();
        c.gridx = 0;
        c.gridy = row;
        c.anchor = GridBagConstraints.WEST;
        panel.add(new JLabel(label), c);
        c.gridx = 1;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        panel.add(component, c);
    }

    private GridBagConstraints baseConstraints() {
        GridBagConstraints c = new GridBagConstraints();
        c.insets = new Insets(5, 5, 5, 5);
        return c;
    }

    private JTextField textField(String value, int columns) {
        JTextField field = new JTextField(value == null ? "" : value, columns);
        UiTheme.styleField(field);
        return field;
    }

    private JPanel withButton(java.awt.Component field, JButton button) {
        JPanel panel = new JPanel(new BorderLayout(6, 0));
        panel.setOpaque(false);
        panel.add(field, BorderLayout.CENTER);
        panel.add(button, BorderLayout.EAST);
        return panel;
    }

    private JPanel withLabel(JSlider slider, JLabel label) {
        JPanel panel = new JPanel(new BorderLayout(8, 0));
        panel.setOpaque(false);
        panel.add(slider, BorderLayout.CENTER);
        panel.add(label, BorderLayout.EAST);
        return panel;
    }

    private void refreshVersions() {
        if (versionWorker != null && !versionWorker.isDone()) {
            versionWorker.cancel(true);
        }
        versionPreflightColor(UiTheme.MUTED, "Scanning versions…");
        String previous = config.selectedVersion;
        MinecraftInstall currentInstall = install;
        versionWorker = new SwingWorker<InstallScan, Void>() {
            @Override
            protected InstallScan doInBackground() {
                List<MinecraftInstall.VersionEntry> entries =
                        currentInstall.detectVersions(List.copyOf(config.customVersions));
                MinecraftInstall.NeoForgeInfo neoForge = currentInstall.detectNeoForge();
                return new InstallScan(entries, neoForge);
            }

            @Override
            protected void done() {
                if (isCancelled() || currentInstall != install) {
                    return;
                }
                try {
                    InstallScan scan = get();
                    neoForgeText = scan.neoForge.summary();
                    versionCombo.removeAllItems();
                    for (MinecraftInstall.VersionEntry entry : scan.entries) {
                        versionCombo.addItem(entry);
                    }
                    boolean found = false;
                    for (int i = 0; i < versionCombo.getItemCount(); i++) {
                        if (versionCombo.getItemAt(i).id.equals(previous)) {
                            versionCombo.setSelectedIndex(i);
                            found = true;
                            break;
                        }
                    }
                    if (!found && versionCombo.getItemCount() > 0) {
                        versionCombo.setSelectedIndex(0);
                        config.selectedVersion = versionCombo.getItemAt(0).id;
                    }
                    updatePreflight();
                } catch (Exception e) {
                    versionPreflightColor(UiTheme.DANGER_HOVER, "Could not scan versions");
                    console.appendError("Version scan failed: " + e.getMessage());
                }
            }
        };
        versionWorker.execute();
    }

    private void versionPreflightColor(Color color, String text) {
        if (versionPreflight != null) {
            UiTheme.updateChip(versionPreflight, text, color);
        }
    }

    private SwingWorker<?, ?> versionCatalogWorker;

    /**
     * Opens a searchable catalog of every launchable Minecraft version: releases from 1.8.9 up plus
     * snapshots (including pre-releases and RCs). Versions chosen here are remembered and stay in
     * the Version box across restarts.
     */
    private void openVersionBrowser() {
        Window owner = SwingUtilities.getWindowAncestor(this);
        JDialog dialog = new JDialog(owner, "Choose a Minecraft version", Dialog.ModalityType.APPLICATION_MODAL);
        JPanel content = new JPanel(new BorderLayout(10, 10));
        content.setBackground(UiTheme.BG);
        content.setBorder(BorderFactory.createEmptyBorder(12, 12, 12, 12));

        JPanel filterRow = new JPanel(new BorderLayout(8, 8));
        filterRow.setOpaque(false);
        JTextField searchField = new JTextField();
        searchField.setToolTipText("Filter by version id, e.g. 25w46a or 1.20");
        JComboBox<MinecraftVersions.Kind> kindCombo = new JComboBox<>(MinecraftVersions.Kind.values());
        kindCombo.setBackground(UiTheme.PANEL);
        kindCombo.setForeground(UiTheme.TEXT);
        filterRow.add(searchField, BorderLayout.CENTER);
        filterRow.add(kindCombo, BorderLayout.EAST);
        content.add(filterRow, BorderLayout.NORTH);

        DefaultListModel<MinecraftVersions.Entry> model = new DefaultListModel<>();
        JList<MinecraftVersions.Entry> list = new JList<>(model);
        list.setBackground(UiTheme.PANEL);
        list.setForeground(UiTheme.TEXT);
        list.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        list.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public java.awt.Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                                   boolean selected, boolean focused) {
                super.getListCellRendererComponent(list, value, index, selected, focused);
                if (value instanceof MinecraftVersions.Entry entry) {
                    String date = entry.releaseTime() == null ? ""
                            : " • " + entry.releaseTime().toString().substring(0, 10);
                    setText("<html><b>" + html(entry.id()) + "</b>  <span style='color:#8ea0b5'>"
                            + html(entry.typeLabel()) + date + "</span></html>");
                }
                return this;
            }
        });
        JScrollPane scroll = new JScrollPane(list);
        scroll.getVerticalScrollBar().setUnitIncrement(16);
        content.add(scroll, BorderLayout.CENTER);

        JLabel status = UiTheme.mutedLabel("Loading the Minecraft version catalog…");
        JButton selectButton = UiTheme.button("Select");
        JButton cancelButton = UiTheme.secondaryButton("Cancel");
        selectButton.setEnabled(false);
        JPanel bottom = new JPanel(new BorderLayout(8, 8));
        bottom.setOpaque(false);
        bottom.add(status, BorderLayout.CENTER);
        JPanel buttons = new JPanel(new GridLayout(1, 2, 8, 8));
        buttons.setOpaque(false);
        buttons.add(cancelButton);
        buttons.add(selectButton);
        bottom.add(buttons, BorderLayout.EAST);
        content.add(bottom, BorderLayout.SOUTH);

        Runnable applyFilter = () -> {
            String query = searchField.getText().trim().toLowerCase(java.util.Locale.ROOT);
            Object kindValue = kindCombo.getSelectedItem();
            MinecraftVersions.Kind kind = kindValue instanceof MinecraftVersions.Kind k
                    ? k : MinecraftVersions.Kind.ALL;
            model.clear();
            for (MinecraftVersions.Entry entry : catalogEntries) {
                if (entry.isSupported() && kind.matches(entry)
                        && (query.isEmpty() || entry.id().toLowerCase(java.util.Locale.ROOT).contains(query))) {
                    model.addElement(entry);
                }
            }
            status.setText(model.size() + " versions");
        };
        searchField.getDocument().addDocumentListener(new javax.swing.event.DocumentListener() {
            @Override
            public void insertUpdate(javax.swing.event.DocumentEvent e) {
                applyFilter.run();
            }

            @Override
            public void removeUpdate(javax.swing.event.DocumentEvent e) {
                applyFilter.run();
            }

            @Override
            public void changedUpdate(javax.swing.event.DocumentEvent e) {
                applyFilter.run();
            }
        });
        kindCombo.addActionListener(e -> applyFilter.run());
        list.addListSelectionListener(e -> selectButton.setEnabled(list.getSelectedValue() != null));
        Runnable confirm = () -> {
            MinecraftVersions.Entry entry = list.getSelectedValue();
            if (entry != null) {
                selectCatalogVersion(entry);
            }
            dialog.dispose();
        };
        selectButton.addActionListener(e -> confirm.run());
        list.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override
            public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2 && list.getSelectedValue() != null) {
                    confirm.run();
                }
            }
        });
        cancelButton.addActionListener(e -> dialog.dispose());
        dialog.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosed(java.awt.event.WindowEvent e) {
                if (versionCatalogWorker != null && !versionCatalogWorker.isDone()) {
                    versionCatalogWorker.cancel(true);
                }
            }
        });

        dialog.setContentPane(content);
        dialog.setSize(560, 620);
        dialog.setLocationRelativeTo(owner);
        // Start the fetch before the (modal) dialog blocks; the worker fills the list while open.
        versionCatalogWorker = new SwingWorker<MinecraftVersions.Catalog, Void>() {
            @Override
            protected MinecraftVersions.Catalog doInBackground() throws IOException {
                return MinecraftVersions.load(config.gameDirPath());
            }

            @Override
            protected void done() {
                if (isCancelled()) {
                    return;
                }
                try {
                    catalogEntries = get().select(MinecraftVersions.Kind.ALL);
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    status.setText("Could not load the version catalog: " + cause.getMessage());
                    return;
                }
                applyFilter.run();
                // Pre-select the version currently chosen, so the dialog opens where the user is.
                for (int i = 0; i < model.size(); i++) {
                    if (model.get(i).id().equals(config.selectedVersion)) {
                        list.setSelectedIndex(i);
                        list.ensureIndexIsVisible(i);
                        break;
                    }
                }
            }
        };
        versionCatalogWorker.execute();
        dialog.setVisible(true);
    }

    /** Entries currently loaded in the version catalog dialog; empty until it loaded. */
    private List<MinecraftVersions.Entry> catalogEntries = List.of();

    /** Adds a catalog version to the Version box (and the persisted custom list), then selects it. */
    private void selectCatalogVersion(MinecraftVersions.Entry entry) {
        config.addCustomVersion(entry.id());
        config.save();
        for (int i = 0; i < versionCombo.getItemCount(); i++) {
            if (versionCombo.getItemAt(i).id.equals(entry.id())) {
                versionCombo.setSelectedIndex(i);
                return;
            }
        }
        MinecraftInstall.VersionEntry added = new MinecraftInstall.VersionEntry(entry.id(),
                install.versionJsonPath(entry.id()), false);
        versionCombo.addItem(added);
        versionCombo.setSelectedItem(added);
    }

    private void updatePreflight() {
        if (dirPreflight == null) {
            return;
        }
        Path dir = config.gameDirPath();
        boolean dirOk = Files.isDirectory(dir);
        UiTheme.updateChip(dirPreflight,
                dirOk ? "Game directory ready" : "Game directory missing",
                dirOk ? UiTheme.SUCCESS : new Color(0xFFD166));

        int requiredJava = requiredJavaMajor();
        boolean javaOk = javaProbe.executable() != null && JavaRuntime.supports(javaProbe.version(), requiredJava);
        UiTheme.updateChip(javaPreflight,
                javaOk ? "Java " + requiredJava + "+ ready" : "Java " + requiredJava + "+ needed",
                javaOk ? UiTheme.SUCCESS : UiTheme.DANGER_HOVER);

        MinecraftInstall.VersionEntry selected = selectedVersion();
        if (selected == null) {
            UiTheme.updateChip(versionPreflight, "Select a version", UiTheme.MUTED);
        } else {
            UiTheme.updateChip(versionPreflight,
                    selected.id + (selected.installed ? " installed" : " downloads on launch"),
                    selected.installed ? UiTheme.SUCCESS : new Color(0xFFD166));
        }

        String versionForLoader = selected == null ? config.selectedVersion : selected.id;
        ModLoaderInstaller.Type loaderType = ModLoaderInstaller.Type.parse(config.modLoader);
        List<String> detected = loaderInstaller == null
                ? List.of() : loaderInstaller.installedVersions(loaderType, versionForLoader);
        String detectedText = detected.isEmpty()
                ? (loaderType == ModLoaderInstaller.Type.NONE
                        ? (neoForgeText == null ? "No loader selected" : neoForgeText)
                        : loaderType.display() + ": not installed")
                : loaderType.display() + ": " + detected.get(0)
                        + (detected.size() > 1 ? " (+" + (detected.size() - 1) + " more)" : "");
        boolean detectedOk = !detected.isEmpty()
                || (loaderType == ModLoaderInstaller.Type.NONE && neoForgeText != null
                && !neoForgeText.toLowerCase().contains("not detected"));
        UiTheme.updateChip(forgePreflight, detectedText, detectedOk ? UiTheme.SUCCESS : UiTheme.MUTED);

        String loaderInstallText;
        Color loaderInstallColor;
        if (loaderType == ModLoaderInstaller.Type.NONE) {
            loaderInstallText = "Not selected";
            loaderInstallColor = UiTheme.MUTED;
        } else if (!config.autoInstallLoader) {
            loaderInstallText = loaderType.display() + " selected • auto-install off";
            loaderInstallColor = new Color(0xFFD166);
        } else if (!detected.isEmpty()) {
            loaderInstallText = loaderType.display() + " ready";
            loaderInstallColor = UiTheme.SUCCESS;
        } else {
            loaderInstallText = "Will install " + loaderType.display() + " on launch";
            loaderInstallColor = new Color(0xFFD166);
        }
        UiTheme.updateChip(loaderPreflight, loaderInstallText, loaderInstallColor);

        // Warn when the selected loader does not support the selected version. The check queries the
        // loader metadata servers, so it runs in the background instead of freezing the EDT; the chip
        // updates when it returns. The base Minecraft version is checked, not a loader profile id.
        String minecraftVersionForLoader = selected == null ? config.selectedVersion : minecraftVersionOf(selected.id);
        ModLoaderInstaller.Type compatLoaderType = ModLoaderInstaller.Type.parse(config.modLoader);
        refreshLoaderCompatAsync(compatLoaderType, minecraftVersionForLoader);

        if (hacksPreflight != null) {
            String phantomMinecraft = selected == null ? config.selectedVersion : minecraftVersionOf(selected.id);
            if (!config.includePhantomHacks) {
                UiTheme.updateChip(hacksPreflight, "Phantom hacks OFF • vanilla launch", UiTheme.MUTED);
            } else if (phantomMinecraft != null && !PhantomMods.supports(phantomMinecraft)) {
                UiTheme.updateChip(hacksPreflight,
                        "Phantom hacks unavailable on " + phantomMinecraft + " • launches without it",
                        new Color(0xFFD166));
            } else {
                UiTheme.updateChip(hacksPreflight, "Phantom hacks ON", UiTheme.SUCCESS);
            }
        }

        boolean signedIn = session != null && !session.isExpired();
        boolean hasToken = config.refreshToken != null && !config.refreshToken.isBlank();
        if (signedIn) {
            UiTheme.updateChip(accountPreflight, "Signed in as " + session.name, UiTheme.SUCCESS);
        } else if (hasToken) {
            UiTheme.updateChip(accountPreflight, "Saved session can refresh", new Color(0xFFD166));
        } else {
            UiTheme.updateChip(accountPreflight, "Sign in required", UiTheme.DANGER_HOVER);
        }

        refreshInstanceTargets();
    }

    private SwingWorker<?, ?> loaderCompatWorker;

    /**
     * Checks loader/version compatibility in the background and updates the preflight chip.
     * Reports the loader's own "does not support" message for clearly incompatible pairs
     * (e.g. NeoForge + 1.8.9); hides the chip when the pair is supported or unknown.
     */
    private void refreshLoaderCompatAsync(ModLoaderInstaller.Type loaderType, String minecraftVersion) {
        if (loaderCompatWorker != null && !loaderCompatWorker.isDone()) {
            loaderCompatWorker.cancel(true);
        }
        if (loaderType == ModLoaderInstaller.Type.NONE || minecraftVersion == null || loaderInstaller == null) {
            loaderCompatPreflight.setVisible(false);
            return;
        }
        loaderCompatPreflight.setVisible(true);
        UiTheme.updateChip(loaderCompatPreflight,
                "Checking " + loaderType.display() + " support…", UiTheme.MUTED);
        loaderCompatWorker = new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                try {
                    List<String> compat = loaderInstaller.installedVersions(loaderType, minecraftVersion);
                    if (compat.isEmpty()) {
                        // No installed profile — query the available versions to trigger the
                        // "does not support" exception for clearly incompatible pairs.
                        loaderInstaller.availableVersions(loaderType, minecraftVersion);
                    }
                    return null;
                } catch (IOException e) {
                    return e.getMessage() == null || e.getMessage().isBlank()
                            ? "Incompatible version + loader" : e.getMessage();
                } catch (RuntimeException e) {
                    return "Incompatible version + loader";
                }
            }

            @Override
            protected void done() {
                String message;
                try {
                    message = get();
                } catch (Exception cancelledOrFailed) {
                    return; // Superseded by a newer check or shutting down.
                }
                if (message == null) {
                    loaderCompatPreflight.setVisible(false);
                } else {
                    loaderCompatPreflight.setVisible(true);
                    UiTheme.updateChip(loaderCompatPreflight, message, UiTheme.DANGER_HOVER);
                }
            }
        };
        loaderCompatWorker.execute();
    }

    private int requiredJavaMajor() {
        MinecraftInstall.VersionEntry selected = selectedVersion();
        String id = selected == null ? config.selectedVersion : selected.id;
        // A locally installed profile knows its requirement exactly (javaVersion in the merged
        // JSON); the id heuristic is only the fallback for versions that are not installed yet.
        MinecraftInstall.ResolvedVersion resolved = install == null ? null : install.resolveVersionLocal(id);
        if (resolved != null && resolved.requiredJavaMajor > 0) {
            return resolved.requiredJavaMajor;
        }
        return JavaRuntime.minimumMajorForMinecraft(id);
    }

    private void refreshProfiles() {
        if (profileCombo == null) {
            return;
        }
        String previous = config.activeProfile;
        profileCombo.removeAllItems();
        for (LauncherConfig.Profile profile : config.profiles) {
            profileCombo.addItem(profile.name);
        }
        if (previous != null && !previous.isBlank()) {
            profileCombo.setSelectedItem(previous);
        }
    }

    private MinecraftInstall.VersionEntry selectedVersion() {
        if (versionCombo == null || versionCombo.getSelectedIndex() < 0) {
            return null;
        }
        return versionCombo.getItemAt(versionCombo.getSelectedIndex());
    }

    /** The sandbox the current selection would launch into, computed without network access. */
    private Instance currentInstance() {
        MinecraftInstall.VersionEntry selected = selectedVersion();
        String id = selected == null ? config.selectedVersion : selected.id;
        ModLoaderInstaller.Type loaderType = ModLoaderInstaller.Type.parse(config.modLoader);
        // A plain version only gains a loader when auto-install is on (that is when the install
        // runs at launch); otherwise the actual launch stays vanilla, so predict the same here.
        String family = loaderType == ModLoaderInstaller.Type.NONE || !config.autoInstallLoader
                ? Instances.VANILLA : loaderType.name().toLowerCase(java.util.Locale.ROOT);
        String minecraftVersion = Instances.vanillaVersion(id);
        MinecraftInstall.ResolvedVersion resolved = install == null ? null : install.resolveVersionLocal(id);
        if (resolved != null) {
            minecraftVersion = resolved.minecraftVersion;
            String resolvedFamily = Instances.loaderFamily(resolved.id, resolved.mainClass);
            // A loader selected over a vanilla profile installs at launch; preview its sandbox now.
            family = Instances.VANILLA.equals(resolvedFamily) ? family : resolvedFamily;
        }
        if (minecraftVersion == null) {
            // The profile is not installed locally yet and is not a plain vanilla version; fall back
            // to the base directory until the loader is installed and the version can be resolved.
            return new Instance(config.gameDirPath(), family);
        }
        return new Instance(Instances.dir(config.gameDirPath(), minecraftVersion, family), family);
    }

    /**
     * Re-points the Version box after the Mod loader box changed: "None" selects the plain Minecraft
     * version, a loader selects that loader's installed profile when one is listed (so it launches even
     * with auto-install off), otherwise the plain version, which auto-install upgrades at launch.
     */
    private void syncVersionToLoader(ModLoaderInstaller.Type loader) {
        MinecraftInstall.VersionEntry selected = selectedVersion();
        if (selected == null || loaderCombo == null || versionCombo == null) {
            return;
        }
        String wantedFamily = loader == ModLoaderInstaller.Type.NONE
                ? Instances.VANILLA : loader.name().toLowerCase(java.util.Locale.ROOT);
        List<String> available = new ArrayList<>();
        for (int i = 0; i < versionCombo.getItemCount(); i++) {
            available.add(versionCombo.getItemAt(i).id);
        }
        String target = Instances.versionForLoader(wantedFamily, selected.id, available, this::minecraftVersionOf);
        if (target == null || target.equals(selected.id)) {
            return;
        }
        for (int i = 0; i < versionCombo.getItemCount(); i++) {
            if (versionCombo.getItemAt(i).id.equals(target)) {
                // Fires the version listener, which saves the new selection and updates the preflight.
                versionCombo.setSelectedItem(versionCombo.getItemAt(i));
                return;
            }
        }
    }

    /** Selecting an installed loader profile in the Version box selects that family in the Mod loader box. */
    private void syncLoaderToSelectedVersion() {
        MinecraftInstall.VersionEntry selected = selectedVersion();
        if (selected == null || loaderCombo == null) {
            return;
        }
        ModLoaderInstaller.Type type = switch (Instances.loaderFamily(selected.id, null)) {
            case Instances.NEOFORGE -> ModLoaderInstaller.Type.NEOFORGE;
            case Instances.FORGE -> ModLoaderInstaller.Type.FORGE;
            case Instances.FABRIC -> ModLoaderInstaller.Type.FABRIC;
            default -> null;
        };
        if (type != null && loaderCombo.getSelectedItem() != type) {
            loaderCombo.setSelectedItem(type);
        }
    }

    /** The base Minecraft version of a listed id: itself when plain, otherwise the profile's parent. */
    private String minecraftVersionOf(String id) {
        String vanilla = Instances.vanillaVersion(id);
        if (vanilla != null) {
            return vanilla;
        }
        MinecraftInstall.ResolvedVersion resolved = install == null ? null : install.resolveVersionLocal(id);
        return resolved == null || resolved.minecraftVersion == null ? null : resolved.minecraftVersion;
    }

    /** Points the Mods tab, mod install, diagnostics and log viewer at the active sandbox. */
    private void refreshInstanceTargets() {
        Instance instance = currentInstance();
        if (instance.dir().equals(activeInstanceDir) && instance.family().equals(activeFamily)) {
            return;
        }
        activeInstanceDir = instance.dir();
        activeFamily = instance.family();
        modManager = new ModManager(instance.dir());
        modsPanel.setGameDir(instance.dir());
        modrinthBrowser.setInstance(instance.dir().getFileName().toString());
        errorLog.setGameDir(instance.dir());
        refreshModState();
    }

    private Path diagnosticsGameDir() {
        return activeInstanceDir == null ? config.gameDirPath() : activeInstanceDir;
    }

    private record Instance(Path dir, String family) {
    }

    private void updateRamLabel() {
        if (ramLabel != null && ramSlider != null) {
            int ram = ramSlider.getValue();
            boolean high = ram > LauncherConfig.WARN_RAM_MB;
            ramLabel.setText(ram + " MB" + (high ? "  ⚠ >8 GB" : ""));
            ramLabel.setForeground(high ? new Color(0xFFD166) : UiTheme.MUTED);
        }
    }

    private void refreshJavaStatus() {
        int requiredMajor = requiredJavaMajor();
        new SwingWorker<JavaRuntime.Probe, Void>() {
            @Override
            protected JavaRuntime.Probe doInBackground() {
                return JavaRuntime.detect(config.javaPath, requiredMajor);
            }

            @Override
            protected void done() {
                try {
                    noteJavaProbe(get(), requiredMajor);
                } catch (Exception e) {
                    javaProbe = JavaRuntime.Probe.missing();
                }
                updateJavaLabel();
                updatePreflight();
            }
        }.execute();
    }

    /** Records which requirement and configured path a probe was computed for. */
    private void noteJavaProbe(JavaRuntime.Probe probe, int requiredMajor) {
        javaProbe = probe;
        probedRequiredJava = requiredMajor;
        probedJavaPath = config.javaPath;
    }

    private void updateJavaLabel() {
        if (javaStatusLabel == null) {
            return;
        }
        JavaRuntime.Probe probe = javaProbe;
        int required = requiredJavaMajor();
        boolean ok = probe.executable() != null && JavaRuntime.supports(probe.version(), required);
        String color = ok ? "#67E6AE" : "#FF8A8A";
        javaStatusLabel.setText("<html><div width='430' style='color:" + color + "'>"
                + html(probe.display(required)) + "</div></html>");
    }

    private void chooseJava() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Find Java executable");
        Path initial = null;
        try {
            if (!config.javaPath.isBlank()) {
                initial = Path.of(config.javaPath);
            }
        } catch (RuntimeException ignored) {
            // A stale/invalid setting simply starts the chooser in the default folder.
        }
        if (initial != null && Files.isRegularFile(initial)) {
            chooser.setSelectedFile(initial.toFile());
        }
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path chosen = chooser.getSelectedFile().toPath();
        if (!Files.isRegularFile(chosen)) {
            showError("Not a Java executable: " + chosen);
            return;
        }
        int required = requiredJavaMajor();
        JavaRuntime.Probe probe = JavaRuntime.probe(chosen.toString(), required);
        boolean ok = JavaRuntime.supports(probe.version(), required);
        if (!ok) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "This executable does not report Java " + required + " or newer:\n"
                            + probe.display(required)
                            + "\n\nSave it anyway?", "Java version check",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
        }
        config.javaPath = chosen.toString();
        config.save();
        noteJavaProbe(probe, required);
        updateJavaLabel();
        updatePreflight();
        setStatus("Java runtime set: " + probe.display(required), ok ? UiTheme.SUCCESS : UiTheme.DANGER_HOVER);
        console.appendSystem("Selected Java runtime: " + probe.display(required));
    }

    private void saveSettings() {
        MinecraftInstall.VersionEntry selectedVersion = selectedVersion();
        if (selectedVersion != null) {
            config.selectedVersion = selectedVersion.id;
        }
        if (ramSlider != null) {
            config.setRamMb(ramSlider.getValue());
        }
        if (jvmField != null) {
            config.jvmArgs = jvmField.getText();
        }
        if (modJarField != null) {
            config.modJarPath = modJarField.getText().trim();
        }
        if (gameDirField != null) {
            config.gameDir = gameDirField.getText().trim();
        }
        if (loaderCombo != null && loaderCombo.getSelectedItem() instanceof ModLoaderInstaller.Type type) {
            config.modLoader = type.name();
        }
        if (loaderVersionField != null) {
            config.loaderVersion = loaderVersionField.getText().trim();
        }
        if (autoInstallBox != null) {
            config.autoInstallLoader = autoInstallBox.isSelected();
        }
        if (clientIdField != null) {
            config.msClientId = clientIdField.getText().trim();
        }
        authService.setClientId(config.msClientId);
        config.save();
        updatePreflight();
    }

    /**
     * The launcher-wide "hacked client on/off" switch. It is mirrored on the Launch and Client tabs
     * and, at launch time, parks or restores any Phantom jar already sitting in the instance's
     * {@code mods/} folder so the switch also works after <strong>Install / Update</strong>.
     */
    private void setPhantomHacksEnabled(boolean enabled) {
        config.includePhantomHacks = enabled;
        updatingHacksToggle = true;
        try {
            if (launchHacksBox != null) launchHacksBox.setSelected(enabled);
            if (includePhantomHacksBox != null) includePhantomHacksBox.setSelected(enabled);
        } finally {
            updatingHacksToggle = false;
        }
        config.save();
        updatePreflight();
        setStatus(enabled ? "Phantom hacks enabled" : "Phantom hacks disabled — launching without cheats",
                enabled ? UiTheme.SUCCESS : UiTheme.MUTED);
        console.appendSystem(enabled
                ? "Phantom hacks ON: the Phantom client mod will be loaded at launch."
                : "Phantom hacks OFF: launching without the Phantom client mod.");
    }

    private void persistUi() {
        saveSettings();
    }

    private void applyGameDirChange() {
        applyGameDirChange(true);
    }

    /**
     * @param saveUiFields false when the caller has just copied a profile into both the widgets and the
     *        config, so that re-reading the (possibly stale) Version box cannot overwrite the profile
     */
    private void applyGameDirChange(boolean saveUiFields) {
        if (saveUiFields) {
            saveSettings();
        }
        install = new MinecraftInstall(config.gameDirPath(), console::appendSystem);
        loaderInstaller = new ModLoaderInstaller(config.gameDirPath(), console::appendSystem);
        activeInstanceDir = null; // force the sandbox targets to recompute for the new directory
        refreshVersions();
        console.appendSystem("Minecraft directory set to " + config.gameDirPath());
        updatePreflight();
    }

    private void setStatus(String message, Color color) {
        if (statusLabel != null) {
            statusLabel.setText(message);
            statusLabel.setForeground(color);
        }
    }

    private void setProgress(int percent, String message) {
        if (progressBar == null) {
            return;
        }
        LaunchProgress progress = LaunchProgress.of(percent, message);
        int value = Math.max(0, Math.min(100, progress.percent()));
        progressBar.setValue(value);
        progressBar.setString(progress.display());
        updateStageIndicators(progress.stage());
    }

    private void updateStageIndicators(String stage) {
        String s = stage == null ? "" : stage.toLowerCase();
        if (stageAuth == null) {
            return;
        }
        if (s.contains("account") || s.contains("refresh") || s.contains("sign")) {
            setStage(stageAuth, "● Account");
            setStage(stageFiles, "○ Verify and download files");
            setStage(stageNatives, "○ Extract natives");
            setStage(stageStart, "○ Start game");
        } else if (s.contains("check") || s.contains("download") || s.contains("resolving")
                || s.contains("loader")) {
            setStage(stageAuth, "✓ Account");
            setStage(stageFiles, "● Verify and download files");
            setStage(stageNatives, "○ Extract natives");
            setStage(stageStart, "○ Start game");
        } else if (s.contains("extract")) {
            setStage(stageAuth, "✓ Account");
            setStage(stageFiles, "✓ Verify and download files");
            setStage(stageNatives, "● Extract natives");
            setStage(stageStart, "○ Start game");
        } else if (s.contains("start") || s.contains("running")) {
            setStage(stageAuth, "✓ Account");
            setStage(stageFiles, "✓ Verify and download files");
            setStage(stageNatives, "✓ Extract natives");
            setStage(stageStart, "● Start game");
        } else if (launchState == LaunchState.IDLE) {
            setStage(stageAuth, "○ Account");
            setStage(stageFiles, "○ Verify and download files");
            setStage(stageNatives, "○ Extract natives");
            setStage(stageStart, "○ Start game");
        }
    }

    private static void setStage(JLabel label, String text) {
        label.setText(text);
        if (text.startsWith("●")) {
            label.setForeground(UiTheme.ACCENT);
        } else if (text.startsWith("✓")) {
            label.setForeground(UiTheme.SUCCESS);
        } else {
            label.setForeground(UiTheme.MUTED);
        }
    }

    private void showError(String message) {
        setStatus("Error", UiTheme.DANGER_HOVER);
        console.appendError(message);
        if (hintArea != null) {
            hintArea.setText("Error: " + message + "\n\n" + TROUBLESHOOTING);
        }
    }

    private void startLaunch() {
        if (launcher.isRunning() || launchState == LaunchState.PREPARING || launchState == LaunchState.STARTING) {
            showError("Minecraft is already launching or running.");
            return;
        }
        saveSettings();
        Path gameDir = config.gameDirPath();
        try {
            Files.createDirectories(gameDir);
        } catch (IOException e) {
            showError("Cannot create Minecraft directory " + gameDir + ": " + e.getMessage());
            return;
        }
        MinecraftInstall.VersionEntry selected = selectedVersion();
        if (selected == null || selected.id.isBlank()) {
            showError("Select a Minecraft version first.");
            showSection("Launch");
            return;
        }
        config.selectedVersion = selected.id;
        config.save();

        int requiredJava = requiredJavaMajor();
        JavaRuntime.Probe probe = javaProbe;
        boolean probeReusable = probe.executable() != null
                && JavaRuntime.supports(probe.version(), requiredJava)
                && requiredJava == probedRequiredJava
                && java.util.Objects.equals(config.javaPath, probedJavaPath);
        if (!probeReusable) {
            // Re-probe synchronously only when the cached probe does not already cover this
            // requirement; probing every candidate on the EDT can otherwise freeze the UI.
            probe = JavaRuntime.detect(config.javaPath, requiredJava);
            noteJavaProbe(probe, requiredJava);
        }
        javaProbe = probe;
        updateJavaLabel();
        updatePreflight();
        if (!JavaRuntime.supports(probe.version(), requiredJava)) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "No Java " + requiredJava + "+ runtime was found (or the selected one is too old):\n"
                            + probe.display(requiredJava)
                            + "\n\n" + selected.id + " needs Java " + requiredJava + ". Launch anyway?",
                    "Java runtime warning", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                setStatus("Launch cancelled: Java " + requiredJava + "+ required", UiTheme.MUTED);
                return;
            }
            console.appendSystem("Warning: launching without a verified Java " + requiredJava + "+ runtime.");
        }

        int launchRam = LauncherConfig.clampRam(config.ramMb);
        if (launchRam != config.ramMb) {
            config.setRamMb(launchRam);
            ramSlider.setValue(launchRam);
            config.save();
            console.appendSystem("RAM clamped to " + launchRam + " MB for this system.");
        }
        if (launchRam > LauncherConfig.WARN_RAM_MB) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "Allocating " + launchRam + " MB (>8 GB) can cause long pauses or fail on systems"
                            + " with less physical memory. Continue?",
                    "High RAM allocation", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                setStatus("Launch cancelled: reduce RAM", UiTheme.MUTED);
                return;
            }
        }

        if ((session == null || session.isExpired()) && (config.refreshToken == null || config.refreshToken.isBlank())) {
            showError("Not signed in. Use Account -> Sign in with Microsoft.");
            showSection("Account");
            return;
        }

        AtomicReference<String> launchJavaRef = new AtomicReference<>(probe.executable());
        launchButton.setEnabled(false);
        stopButton.setEnabled(true);
        launchState = LaunchState.PREPARING;
        lastProgressStage = "";
        setStatus("Preparing launch…", UiTheme.ACCENT);
        setProgress(0, "Preparing|Checking launch requirements");
        console.appendSystem("Preparing " + selected.id + " …");
        String extraJvm = config.jvmArgs;
        ModLoaderInstaller.Type loaderType = ModLoaderInstaller.Type.parse(config.modLoader);
        String requestedLoaderVersion = config.loaderVersion;
        String configuredModJar = config.modJarPath;
        boolean autoInstallLoader = config.autoInstallLoader;
        boolean includeHacks = config.includePhantomHacks;
        AtomicReference<String> launchVersion = new AtomicReference<>(config.selectedVersion);
        AtomicReference<AuthResult> refreshed = new AtomicReference<>();

        launchWorker = new SwingWorker<Integer, LaunchProgress>() {
            @Override
            protected Integer doInBackground() throws Exception {
                BooleanSupplier cancelled = () -> isCancelled() || Thread.currentThread().isInterrupted();
                ExecutorService authPool = null;
                Future<AuthResult> authFuture = null;
                try {
                    AuthResult usable = session;
                    if (usable == null || usable.isExpired()) {
                        publish(new LaunchProgress(2, "Account", "Refreshing Microsoft session"));
                        authPool = Executors.newSingleThreadExecutor(r -> {
                            Thread t = new Thread(r, "phantom-auth-refresh");
                            t.setDaemon(true);
                            return t;
                        });
                        authFuture = authPool.submit(() -> authService.refresh(config.refreshToken));
                    }

                    MinecraftInstall.Progress progress = (percent, message) ->
                            publish(LaunchProgress.of(percent, message));
                    if (autoInstallLoader && loaderType != ModLoaderInstaller.Type.NONE) {
                        publish(new LaunchProgress(1, "Loader", "Preparing " + loaderType.display()));
                        ModLoaderInstaller.Result loaderResult = loaderInstaller.ensureInstalled(
                                loaderType, install.resolveVersion(selected.id, progress).minecraftVersion,
                                requestedLoaderVersion, progress, cancelled, launchJavaRef.get());
                        launchVersion.set(loaderResult.versionId());
                        config.selectedVersion = loaderResult.versionId();
                        config.save();
                        SwingUtilities.invokeLater(() -> {
                            refreshVersions();
                            updatePreflight();
                        });
                    }
                    MinecraftInstall.ResolvedVersion resolved = install.resolveVersion(launchVersion.get(), progress);
                    // The version JSON's javaVersion field is authoritative; the id heuristic is only
                    // a pre-resolution hint (weekly snapshot ids cannot be mapped from their name).
                    int needed = resolved.requiredJavaMajor;
                    if (needed > requiredJava) {
                        JavaRuntime.Probe better = JavaRuntime.detect(config.javaPath, needed);
                        if (JavaRuntime.supports(better.version(), needed)) {
                            launchJavaRef.set(better.executable());
                            SwingUtilities.invokeLater(() -> noteJavaProbe(better, needed));
                            console.appendSystem(resolved.id + " needs Java " + needed
                                    + "+; switching to " + better.display(needed));
                        } else {
                            throw new IOException("Minecraft " + resolved.id + " needs Java " + needed
                                    + "+ but no suitable runtime was found (set one in Settings):\n"
                                    + better.display(needed));
                        }
                    }
                    if (usable == null || usable.isExpired()) {
                        usable = authFuture.get();
                        session = usable;
                        refreshed.set(usable);
                        config.refreshToken = usable.refreshToken;
                        config.save();
                        SwingUtilities.invokeLater(() -> {
                            updateAuthLabel();
                            updatePreflight();
                        });
                    }
                    // Each (Minecraft version, loader) runs in its own sandbox so mods, config, saves
                    // and options never leak between versions or loaders. Shared game data stays in the
                    // base directory; only --gameDir and the working directory move to the instance.
                    Path instanceDir = Instances.dir(install.gameDir(), resolved.minecraftVersion,
                            Instances.loaderFamily(resolved.id, resolved.mainClass));
                    Files.createDirectories(instanceDir);
                    publish(new LaunchProgress(34, "Instance", instanceDir.getFileName().toString()));
                    console.appendSystem("Sandbox instance: " + instanceDir);
                    console.appendSystem("Instance mods folder: " + instanceDir.resolve("mods"));
                    // The master switch must also cover a jar copied into mods/ by Install / Update.
                    // Parking (.phantom-off) is reversible; re-enabling restores only those jars.
                    // Phantom only has builds for specific versions; others launch without it.
                    boolean phantomSupported = PhantomMods.supports(resolved.minecraftVersion);
                    boolean injectHacks = includeHacks && phantomSupported;
                    PhantomMods.setEnabled(instanceDir, injectHacks, console::appendSystem);
                    if (!includeHacks) {
                        console.appendSystem("Phantom hacks are OFF: launching without the Phantom client mod.");
                    } else if (!phantomSupported) {
                        console.appendSystem("Phantom Client has no build for Minecraft "
                                + resolved.minecraftVersion + " (supported: "
                                + String.join(", ", PhantomMods.supportedVersions())
                                + "); launching without it.");
                    }
                    List<String> modArguments = FabricLaunchMods.prepare(instanceDir, resolved,
                            configuredModJar, extraJvm, progress, cancelled, injectHacks, console::appendSystem);
                    List<Path> launchMods = ForgeLaunchMods.prepare(instanceDir, resolved,
                            configuredModJar, injectHacks, console::appendSystem);
                    NeoForgeLaunchMods.prepare(instanceDir, resolved, configuredModJar, injectHacks, console::appendSystem);
                    MinecraftInstall.Preparation preparation = install.prepare(
                            resolved, usable, launchRam, extraJvm, progress, cancelled, launchJavaRef.get(), modArguments,
                            launchMods, instanceDir);
                    throwIfCancelled(cancelled);
                    launchState = LaunchState.STARTING;
                    publish(new LaunchProgress(99, "Starting", "Game process"));
                    launcher.start(preparation,
                            line -> appendGameLine(line),
                            line -> console.append(line, ConsolePanel.Kind.ERROR),
                            console::appendSystem);
                    launchState = LaunchState.RUNNING;
                    SwingUtilities.invokeLater(() -> {
                        stopButton.setEnabled(true);
                        setStatus("Minecraft running", UiTheme.SUCCESS);
                    });
                    return launcher.waitFor();
                } finally {
                    if (authFuture != null && !authFuture.isDone()) {
                        authFuture.cancel(true);
                    }
                    if (authPool != null) {
                        authPool.shutdownNow();
                    }
                }
            }

            @Override
            protected void process(List<LaunchProgress> chunks) {
                LaunchProgress last = chunks.get(chunks.size() - 1);
                LauncherApp.this.setProgress(last.percent(), last.display());
                if (!last.stage().equals(lastProgressStage) || last.percent() >= 99) {
                    console.appendSystem(last.display());
                    lastProgressStage = last.stage();
                }
            }

            @Override
            protected void done() {
                launchButton.setEnabled(true);
                stopButton.setEnabled(false);
                LauncherApp.this.setProgress(100, "Idle");
                launchState = LaunchState.IDLE;
                try {
                    int exit = get();
                    AuthResult result = refreshed.get();
                    if (result != null) {
                        updateAuthLabel();
                        updatePreflight();
                    }
                    setStatus("Game exited (code " + exit + ")", exit == 0 ? UiTheme.SUCCESS : UiTheme.MUTED);
                    console.appendSystem("Minecraft exited with code " + exit + ".");
                    errorLog.refresh();
                    if (exit != 0) {
                        hintArea.setText("Game exited with code " + exit + ".\n\n" + TROUBLESHOOTING);
                        showSection("Diagnostics");
                    }
                } catch (CancellationException e) {
                    setStatus("Launch cancelled", UiTheme.MUTED);
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    String message = cause.getMessage() == null
                            ? cause.getClass().getSimpleName() : cause.getMessage();
                    boolean cancelled = isCancelled()
                            || (cause instanceof IOException ioe && ioe.getMessage() != null
                            && ioe.getMessage().toLowerCase().contains("cancelled"));
                    if (cancelled) {
                        setStatus("Launch cancelled", UiTheme.MUTED);
                        console.appendSystem("Launch preparation cancelled.");
                    } else {
                        showSection(message.toLowerCase().contains("sign in")
                                || message.toLowerCase().contains("refresh") ? "Account" : "Launch");
                        showError("Launch failed: " + message);
                    }
                } finally {
                    updatePreflight();
                }
            }
        };
        launchWorker.execute();
    }

    private void stopLaunch() {
        if (launchWorker != null && !launchWorker.isDone()) {
            launchState = LaunchState.STOPPING;
            stopButton.setEnabled(false);
            launchWorker.cancel(true);
            launcher.stop(console::appendSystem);
            setStatus("Stopping launch…", UiTheme.MUTED);
            console.appendSystem("Launch/stop requested.");
            return;
        }
        if (launcher.isRunning()) {
            launchState = LaunchState.STOPPING;
            launcher.stop(console::appendSystem);
            setStatus("Stopping game…", UiTheme.MUTED);
        }
    }

    private static void throwIfCancelled(BooleanSupplier cancelled) throws IOException {
        if (cancelled != null && cancelled.getAsBoolean()) {
            throw new IOException("Launch preparation cancelled");
        }
    }

    private void appendGameLine(String line) {
        ConsolePanel.Kind kind = ConsolePanel.Kind.INFO;
        String lower = line.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("error") || lower.contains("exception") || lower.contains("fatal")) {
            kind = ConsolePanel.Kind.ERROR;
        } else if (lower.contains("warn") || lower.contains("deprecated")) {
            kind = ConsolePanel.Kind.WARN;
        } else if (lower.contains("done") || lower.contains("loaded")) {
            kind = ConsolePanel.Kind.SUCCESS;
        }
        console.append(line, kind);
    }

    private void startDeviceLogin() {
        if (authWorker != null && !authWorker.isDone()) {
            return;
        }
        if (loginButton == null || cancelAuthButton == null || authLabel == null
                || userCodeField == null || verificationField == null) {
            showSection("Account");
            return;
        }
        session = null;
        updateAuthLabel();
        loginButton.setEnabled(false);
        cancelAuthButton.setEnabled(true);
        authLabel.setText("Waiting for device code…");
        authLabel.setForeground(UiTheme.ACCENT);
        userCodeField.setText("—");
        verificationField.setText("—");

        authWorker = new SwingWorker<AuthResult, Void>() {
            @Override
            protected AuthResult doInBackground() throws Exception {
                return authService.loginDeviceCode(code -> SwingUtilities.invokeLater(() -> {
                    userCodeField.setText(code.userCode);
                    verificationField.setText(code.verificationUri);
                    authLabel.setText("Enter code " + code.userCode + " at " + code.verificationUri
                            + " within " + (code.expiresInSeconds / 60) + " minutes.");
                    authLabel.setForeground(UiTheme.ACCENT);
                    setStatus("Waiting for browser approval…", UiTheme.ACCENT);
                }));
            }

            @Override
            protected void done() {
                loginButton.setEnabled(true);
                cancelAuthButton.setEnabled(false);
                try {
                    AuthResult result = get();
                    session = result;
                    config.refreshToken = result.refreshToken;
                    config.save();
                    updateAuthLabel();
                    setStatus("Signed in as " + result.name, UiTheme.SUCCESS);
                    console.appendSystem("Signed in as " + result.name + " (" + result.uuid + ").");
                } catch (CancellationException e) {
                    authLabel.setText("Sign-in cancelled.");
                    authLabel.setForeground(UiTheme.MUTED);
                    setStatus("Sign-in cancelled", UiTheme.MUTED);
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    String message = cause.getMessage() == null
                            ? cause.getClass().getSimpleName() : cause.getMessage();
                    authLabel.setText("<html><div width='650' style='color:#FF8A8A'>Sign-in failed: "
                            + html(message) + "</div></html>");
                    setStatus("Sign-in failed", UiTheme.DANGER_HOVER);
                    console.appendError("Sign-in failed: " + message);
                }
            }
        };
        authWorker.execute();
    }

    private void cancelLogin() {
        authService.cancel();
        if (authWorker != null) {
            authWorker.cancel(true);
        }
        if (cancelAuthButton != null) {
            cancelAuthButton.setEnabled(false);
        }
        if (loginButton != null) {
            loginButton.setEnabled(true);
        }
        if (authLabel != null) {
            authLabel.setText("Sign-in cancelled.");
            authLabel.setForeground(UiTheme.MUTED);
        }
    }

    private void refreshSession(boolean interactive) {
        if (config.refreshToken.isBlank()) {
            if (interactive) {
                JOptionPane.showMessageDialog(this,
                        "No saved refresh token. Use Sign in with Microsoft first.",
                        "Not signed in", JOptionPane.INFORMATION_MESSAGE);
            }
            return;
        }
        if (refreshWorker != null && !refreshWorker.isDone()) {
            return;
        }
        if (refreshSessionButton != null) {
            refreshSessionButton.setEnabled(false);
        }
        if (interactive && authLabel != null) {
            authLabel.setText("Refreshing session…");
            authLabel.setForeground(UiTheme.ACCENT);
        }
        refreshWorker = new SwingWorker<AuthResult, Void>() {
            @Override
            protected AuthResult doInBackground() throws Exception {
                return authService.refresh(config.refreshToken);
            }

            @Override
            protected void done() {
                if (refreshSessionButton != null) {
                    refreshSessionButton.setEnabled(true);
                }
                try {
                    AuthResult result = get();
                    session = result;
                    config.refreshToken = result.refreshToken;
                    config.save();
                    updateAuthLabel();
                    if (interactive) {
                        setStatus("Session refreshed", UiTheme.SUCCESS);
                    }
                } catch (Exception e) {
                    session = null;
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    String message = cause.getMessage() == null
                            ? cause.getClass().getSimpleName() : cause.getMessage();
                    if (interactive) {
                        authLabel.setText("<html><div width='650' style='color:#FF8A8A'>Refresh failed: "
                                + html(message) + "</div></html>");
                        setStatus("Refresh failed", UiTheme.DANGER_HOVER);
                    }
                    console.appendError("Session refresh failed: " + message);
                    updateAuthLabel();
                }
            }
        };
        refreshWorker.execute();
    }

    private void signOut() {
        session = null;
        config.refreshToken = "";
        config.save();
        if (userCodeField != null) {
            userCodeField.setText("—");
        }
        if (verificationField != null) {
            verificationField.setText("—");
        }
        updateAuthLabel();
        setStatus("Signed out", UiTheme.MUTED);
    }

    private void updateAuthLabel() {
        if (authLabel == null) {
            return;
        }
        if (session != null && !session.isExpired()) {
            authLabel.setText("<html><div width='650' style='color:#67E6AE'>Signed in as <b>"
                    + html(session.name) + "</b> — UUID " + html(session.uuid) + "</div></html>");
            authLabel.setForeground(UiTheme.TEXT);
            if (accountChip != null) {
                UiTheme.updateChip(accountChip, "ACCOUNT  •  " + session.name, UiTheme.SUCCESS);
            }
        } else if (config.refreshToken != null && !config.refreshToken.isBlank()) {
            authLabel.setText("Saved refresh token found. Press Refresh session or Launch Minecraft.");
            authLabel.setForeground(UiTheme.MUTED);
            if (accountChip != null) {
                UiTheme.updateChip(accountChip, "ACCOUNT  •  Saved session", new Color(0xFFD166));
            }
        } else {
            authLabel.setText("Not signed in. No password is ever required.");
            authLabel.setForeground(UiTheme.MUTED);
            if (accountChip != null) {
                UiTheme.updateChip(accountChip, "ACCOUNT  •  Not signed in", UiTheme.MUTED);
            }
        }
        updatePreflight();
    }

    private void openVerificationPage() {
        if (verificationField == null) {
            showSection("Account");
            return;
        }
        String value = verificationField.getText();
        if (value.isBlank() || "—".equals(value)) {
            JOptionPane.showMessageDialog(this, "Sign in first to receive a verification URL.",
                    "No verification URL", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        try {
            ModManager.openUrl(value);
        } catch (Exception e) {
            showError("Could not open verification page: " + e.getMessage()
                    + ". Open this URL manually: " + value);
        }
    }

    private void openFile(Path file) {
        try {
            ModManager.open(file, false);
        } catch (Exception e) {
            showError("Could not open " + file + ": " + e.getMessage());
        }
    }

    private void refreshModState() {
        if (modWorker != null && !modWorker.isDone()) {
            return;
        }
        if (modStatusLabel == null || remoteVersionLabel == null || installModButton == null) {
            return;
        }
        modStatusLabel.setText("Checking installation…");
        remoteVersionLabel.setText("Checking latest version…");
        modWorker = new SwingWorker<ModManager.ModState, Void>() {
            @Override
            protected ModManager.ModState doInBackground() {
                return modManager.state();
            }

            @Override
            protected void done() {
                try {
                    ModManager.ModState state = get();
                    modStatusLabel.setText(state.message);
                    modStatusLabel.setForeground(switch (state.status) {
                        case NOT_INSTALLED -> UiTheme.MUTED;
                        case INSTALLED -> UiTheme.SUCCESS;
                        case UPDATE_AVAILABLE -> new Color(0xFFD166);
                    });
                    remoteVersionLabel.setText("Installed: " + (state.localVersion == null ? "none" : state.localVersion)
                            + " • Latest: " + (state.remoteVersion == null ? "offline/unknown" : state.remoteVersion));
                    installModButton.setText(state.status == ModManager.Status.UPDATE_AVAILABLE
                            ? "Update Phantom Client" : "Install Phantom Client");
                } catch (Exception e) {
                    modStatusLabel.setText("Could not check mod state: " + e.getMessage());
                    modStatusLabel.setForeground(UiTheme.DANGER_HOVER);
                }
            }
        };
        modWorker.execute();
    }

    private void installMod() {
        Path source = config.modJarPath.isBlank() ? null : Path.of(config.modJarPath);
        if (source == null || !Files.isRegularFile(source)) {
            source = chooseFile("Built Phantom Client jar", source);
            if (source == null) {
                return;
            }
            modJarField.setText(source.toString());
            config.modJarPath = source.toString();
            config.save();
        }
        Path chosen = source;
        installModButton.setEnabled(false);
        setStatus("Installing mod…", UiTheme.ACCENT);
        new SwingWorker<ModManager.InstallResult, Void>() {
            @Override
            protected ModManager.InstallResult doInBackground() throws Exception {
                return modManager.install(chosen);
            }

            @Override
            protected void done() {
                installModButton.setEnabled(true);
                try {
                    ModManager.InstallResult result = get();
                    setStatus("Installed " + result.destination.getFileName(), UiTheme.SUCCESS);
                    console.appendSystem("Installed mod jar: " + result.destination);
                    refreshModState();
                    modsPanel.refresh();
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    showError("Mod install failed: " + cause.getMessage());
                }
            }
        }.execute();
    }

    private void saveCurrentAsProfile() {
        String name = JOptionPane.showInputDialog(this, "Profile name:", "New profile",
                JOptionPane.QUESTION_MESSAGE);
        if (name == null || name.isBlank()) {
            return;
        }
        if (config.findProfile(name.trim()) != null) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "A profile named '" + name.trim() + "' already exists. Overwrite it?",
                    "Overwrite profile", JOptionPane.YES_NO_OPTION);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
        }
        saveSettings();
        config.upsertProfile(new LauncherConfig.Profile(name, config.selectedVersion,
                config.ramMb, config.jvmArgs, config.gameDir, config.modLoader,
                config.loaderVersion, config.autoInstallLoader, config.includePhantomHacks));
        config.save();
        refreshProfiles();
        setStatus("Profile saved: " + name.trim(), UiTheme.SUCCESS);
    }

    private void applyProfile() {
        String name = (String) profileCombo.getSelectedItem();
        LauncherConfig.Profile profile = config.findProfile(name);
        if (profile == null) {
            JOptionPane.showMessageDialog(this, "Select a profile first.", "No profile",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        config.gameDir = profile.gameDir;
        config.selectedVersion = profile.version;
        config.setRamMb(profile.ramMb);
        config.jvmArgs = profile.jvmArgs;
        config.modLoader = profile.modLoader == null || profile.modLoader.isBlank()
                ? "NONE" : profile.modLoader;
        config.loaderVersion = profile.loaderVersion == null ? "" : profile.loaderVersion;
        config.autoInstallLoader = profile.autoInstallLoader;
        config.includePhantomHacks = profile.includePhantomHacks;
        config.activeProfile = profile.name;
        config.save();
        setPhantomHacksEnabled(profile.includePhantomHacks);
        gameDirField.setText(config.gameDir);
        jvmField.setText(config.jvmArgs);
        ramSlider.setValue(LauncherConfig.clampRam(config.ramMb));
        updateRamLabel();
        loaderCombo.setSelectedItem(ModLoaderInstaller.Type.parse(config.modLoader));
        loaderVersionField.setText(config.loaderVersion);
        autoInstallBox.setSelected(config.autoInstallLoader);
        // The widget listeners above save whatever the Version box shows, which may still be the previous
        // directory's or loader's entry; the profile's own version wins.
        config.selectedVersion = profile.version;
        config.save();
        applyGameDirChange(false);
        setStatus("Applied profile: " + profile.name, UiTheme.SUCCESS);
    }

    private void deleteProfile() {
        String name = (String) profileCombo.getSelectedItem();
        if (name == null) {
            JOptionPane.showMessageDialog(this, "Select a profile first.", "No profile",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int answer = JOptionPane.showConfirmDialog(this, "Delete profile '" + name + "'?",
                "Delete profile", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
        if (answer == JOptionPane.YES_OPTION) {
            config.deleteProfile(name);
            config.save();
            refreshProfiles();
            setStatus("Deleted profile: " + name, UiTheme.MUTED);
        }
    }

    private Path chooseFile(String title, Path initial) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileFilter(new FileNameExtensionFilter("Jar files", "jar"));
        Path start = initial;
        if (start != null && Files.isRegularFile(start)) {
            chooser.setSelectedFile(start.toFile());
        } else if (start != null && Files.isDirectory(start)) {
            chooser.setCurrentDirectory(start.toFile());
        }
        return chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION
                ? chooser.getSelectedFile().toPath() : null;
    }

    private Path chooseDirectory(String title, Path initial) {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle(title);
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        if (initial != null) {
            Path start = Files.isDirectory(initial) ? initial : initial.getParent();
            if (start != null && Files.isDirectory(start)) {
                chooser.setCurrentDirectory(start.toFile());
            }
        }
        return chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION
                ? chooser.getSelectedFile().toPath() : null;
    }

    private static String html(String text) {
        return text == null ? "" : text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }

    private record InstallScan(List<MinecraftInstall.VersionEntry> entries, MinecraftInstall.NeoForgeInfo neoForge) {
    }
}
