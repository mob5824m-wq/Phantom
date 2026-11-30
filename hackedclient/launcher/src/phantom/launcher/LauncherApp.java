package phantom.launcher;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JComboBox;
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
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.event.ChangeEvent;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicReference;

/** Standalone Phantom Client launcher UI. */
public final class LauncherApp extends JFrame {
    private static final String TROUBLESHOOTING = """
            Troubleshooting:
            • Sign in with Microsoft in the Account tab; a browser device-code page is used, never a password form.
            • Choose the same Minecraft directory that contains versions/, assets/ and mods/.
            • Select a NeoForge 1.21.1 version if you want to load Phantom Client.
            • Allocate 4–8 GB RAM for modded Minecraft and close other heavy applications.
            • Java 21+ is detected from JAVA_HOME/PATH; use Find Java… on this tab to override it.
            • The Mods tab lists jars/zips, including .disabled files, and can toggle them.
            • If a download fails, check the network and press Launch again; verified files are reused.
            • If the game crashes, use Logs -> Copy Diagnostics (the refresh token is redacted).
            """;

    private final LauncherConfig config = LauncherConfig.load();
    private AuthService authService;
    private final ConsolePanel console = new ConsolePanel();
    private final ErrorLogPanel errorLog;
    private final ModsPanel modsPanel;
    private final Launcher launcher = new Launcher();

    private volatile AuthResult session;
    private volatile JavaRuntime.Probe javaProbe = JavaRuntime.Probe.missing();
    private MinecraftInstall install;
    private ModManager modManager;

    private final JTabbedPane tabs = new JTabbedPane();
    private JComboBox<MinecraftInstall.VersionEntry> versionCombo;
    private JComboBox<String> profileCombo;
    private JTextField gameDirField;
    private JTextField jvmField;
    private JTextField modJarField;
    private JTextField userCodeField;
    private JTextField verificationField;
    private JSlider ramSlider;
    private JLabel ramLabel;
    private JLabel javaStatusLabel;
    private JLabel statusLabel;
    private JLabel neoForgeLabel;
    private JLabel authLabel;
    private JLabel modStatusLabel;
    private JLabel remoteVersionLabel;
    private JTextArea hintArea;
    private JProgressBar progressBar;
    private JButton launchButton;
    private JButton stopButton;
    private JButton loginButton;
    private JButton cancelAuthButton;
    private JButton refreshSessionButton;
    private JButton installModButton;

    private SwingWorker<AuthResult, Void> authWorker;
    private SwingWorker<AuthResult, Void> refreshWorker;
    private SwingWorker<ModManager.ModState, Void> modWorker;
    private SwingWorker<Integer, LaunchUpdate> launchWorker;

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            UiTheme.install();
            new LauncherApp().setVisible(true);
        });
    }

    private LauncherApp() {
        super("Phantom Client Launcher");
        authService = new AuthService(config.msClientId);
        install = new MinecraftInstall(config.gameDirPath(), console::appendSystem);
        modManager = new ModManager(config.gameDirPath());
        errorLog = new ErrorLogPanel(config.gameDirPath());
        modsPanel = new ModsPanel(config.gameDirPath());
        errorLog.setDiagnosticsSupplier(() -> new ErrorLogPanel.DiagnosticsContext(
                config.diagnosticsJson(),
                javaProbe.display(),
                selectedVersion() == null ? config.selectedVersion : selectedVersion().id,
                config.ramMb,
                config.gameDirPath()));

        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);
        setSize(1040, 760);
        setMinimumSize(new Dimension(900, 640));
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
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBackground(UiTheme.BG);
        root.setBorder(BorderFactory.createEmptyBorder(14, 14, 14, 14));

        UiTheme.LogoPanel logo = new UiTheme.LogoPanel();
        root.add(logo, BorderLayout.NORTH);

        tabs.setOpaque(false);
        tabs.addTab("Launch", buildLaunchTab());
        tabs.addTab("Account", buildAccountTab());
        tabs.addTab("Client", buildClientTab());
        tabs.addTab("Mods", modsPanel);
        tabs.addTab("Profiles", buildProfilesTab());
        tabs.addTab("Console", buildConsoleTab());
        tabs.addTab("Logs", buildLogsTab());
        root.add(tabs, BorderLayout.CENTER);
        add(root, BorderLayout.CENTER);
    }

    private JComponent buildLaunchTab() {
        JPanel tab = new JPanel(new BorderLayout(12, 12));
        tab.setBackground(UiTheme.BG);

        JPanel form = UiTheme.card("Launch settings");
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
        versionCombo.addActionListener(e -> saveSettings());

        gameDirField = textField(config.gameDir, 26);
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

        jvmField = textField(config.jvmArgs, 30);
        jvmField.addFocusListener(new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                saveSettings();
            }
        });

        javaStatusLabel = UiTheme.mutedLabel("Checking Java runtime…");
        JButton findJavaButton = UiTheme.secondaryButton("Find Java…");
        findJavaButton.addActionListener(e -> chooseJava());

        neoForgeLabel = UiTheme.mutedLabel(detectNeoForgeText());
        JPanel grid = new JPanel(new GridBagLayout());
        grid.setOpaque(false);
        addRow(grid, 0, "Version", versionCombo);
        addRow(grid, 1, "NeoForge", neoForgeLabel);
        addRow(grid, 2, "Minecraft directory", withButton(gameDirField, browseGameDir));
        addRow(grid, 3, "RAM", withLabel(ramSlider, ramLabel));
        addRow(grid, 4, "Extra JVM arguments", jvmField);
        addRow(grid, 5, "Java runtime", withButton(javaStatusLabel, findJavaButton));
        form.add(grid, BorderLayout.CENTER);
        tab.add(form, BorderLayout.NORTH);

        JPanel actions = UiTheme.card("Launch");
        statusLabel = new JLabel("Ready");
        statusLabel.setForeground(UiTheme.TEXT);
        progressBar = new JProgressBar(0, 100);
        progressBar.setStringPainted(true);
        progressBar.setForeground(UiTheme.ACCENT);
        launchButton = UiTheme.button("Launch Minecraft");
        stopButton = UiTheme.dangerButton("Stop");
        stopButton.setEnabled(false);
        launchButton.addActionListener(e -> startLaunch());
        stopButton.addActionListener(e -> {
            launcher.stop(console::appendSystem);
            setStatus("Stopping game…", UiTheme.MUTED);
        });

        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(launchButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(stopButton);
        buttons.add(Box.createHorizontalGlue());
        buttons.add(statusLabel);

        JPanel actionGrid = new JPanel(new GridBagLayout());
        actionGrid.setOpaque(false);
        GridBagConstraints c = baseConstraints();
        c.gridx = 0;
        c.gridy = 0;
        c.weightx = 1;
        c.fill = GridBagConstraints.HORIZONTAL;
        actionGrid.add(progressBar, c);
        c.gridy = 1;
        c.insets = new Insets(12, 0, 0, 0);
        actionGrid.add(buttons, c);
        actions.add(actionGrid, BorderLayout.CENTER);
        tab.add(actions, BorderLayout.CENTER);

        JPanel help = UiTheme.card("Troubleshooting");
        hintArea = new JTextArea(TROUBLESHOOTING);
        hintArea.setEditable(false);
        hintArea.setLineWrap(true);
        hintArea.setWrapStyleWord(true);
        hintArea.setOpaque(false);
        hintArea.setBackground(UiTheme.PANEL);
        hintArea.setForeground(UiTheme.MUTED);
        hintArea.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        help.add(new JScrollPane(hintArea), BorderLayout.CENTER);
        tab.add(help, BorderLayout.SOUTH);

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
                ModManager.openFolder(modManager.clientConfigDir());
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
                "Profiles store version, RAM, JVM arguments and game directory in launcher.json."));
        card.add(grid, BorderLayout.CENTER);
        wrapper.add(card, BorderLayout.NORTH);
        return wrapper;
    }

    private JPanel buildConsoleTab() {
        JPanel tab = new JPanel(new BorderLayout(8, 8));
        tab.setBackground(UiTheme.BG);
        tab.add(console, BorderLayout.CENTER);
        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        JButton clear = UiTheme.secondaryButton("Clear console");
        clear.addActionListener(e -> console.clear());
        JButton copy = UiTheme.secondaryButton("Copy console");
        copy.addActionListener(e -> {
            Toolkit.getDefaultToolkit().getSystemClipboard()
                    .setContents(new StringSelection(console.text()), null);
            setStatus("Console copied", UiTheme.SUCCESS);
        });
        buttons.add(clear);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(copy);
        tab.add(buttons, BorderLayout.SOUTH);
        return tab;
    }

    private JPanel buildLogsTab() {
        JPanel tab = new JPanel(new BorderLayout(8, 8));
        tab.setBackground(UiTheme.BG);
        tab.add(errorLog, BorderLayout.CENTER);
        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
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
        buttons.add(openCrash);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(refresh);
        tab.add(buttons, BorderLayout.SOUTH);
        return tab;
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
        String previous = config.selectedVersion;
        List<MinecraftInstall.VersionEntry> entries = install.detectVersions();
        versionCombo.removeAllItems();
        for (MinecraftInstall.VersionEntry entry : entries) {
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
        neoForgeLabel.setText(detectNeoForgeText());
    }

    private String detectNeoForgeText() {
        String text = install.detectNeoForge().summary();
        return "<html>" + html(text) + "</html>";
    }

    private void refreshProfiles() {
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

    private void updateRamLabel() {
        if (ramLabel != null && ramSlider != null) {
            int ram = ramSlider.getValue();
            boolean high = ram > LauncherConfig.WARN_RAM_MB;
            ramLabel.setText(ram + " MB" + (high ? "  ⚠ >8 GB" : ""));
            ramLabel.setForeground(high ? new Color(0xFFD166) : UiTheme.MUTED);
        }
    }

    private void refreshJavaStatus() {
        new SwingWorker<JavaRuntime.Probe, Void>() {
            @Override
            protected JavaRuntime.Probe doInBackground() {
                return JavaRuntime.detect(config.javaPath);
            }

            @Override
            protected void done() {
                try {
                    javaProbe = get();
                } catch (Exception e) {
                    javaProbe = JavaRuntime.Probe.missing();
                }
                updateJavaLabel();
            }
        }.execute();
    }

    private void updateJavaLabel() {
        if (javaStatusLabel == null) {
            return;
        }
        JavaRuntime.Probe probe = javaProbe;
        String color = probe.valid() ? "#67E6AE" : "#FF8A8A";
        javaStatusLabel.setText("<html><div width='430' style='color:" + color + "'>"
                + html(probe.display()) + "</div></html>");
    }

    private void chooseJava() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Find Java executable (Java 21 or newer)");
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
        JavaRuntime.Probe probe = JavaRuntime.probe(chosen.toString());
        if (!probe.valid()) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "This executable does not report Java 21 or newer:\n" + probe.display()
                            + "\n\nSave it anyway?", "Java version check",
                    JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                return;
            }
        }
        config.javaPath = chosen.toString();
        config.save();
        javaProbe = probe;
        updateJavaLabel();
        setStatus("Java runtime set: " + probe.display(), probe.valid() ? UiTheme.SUCCESS : UiTheme.DANGER_HOVER);
        console.appendSystem("Selected Java runtime: " + probe.display());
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
        authService.setClientId(config.msClientId);
        config.save();
    }

    private void persistUi() {
        saveSettings();
    }

    private void applyGameDirChange() {
        saveSettings();
        install = new MinecraftInstall(config.gameDirPath(), console::appendSystem);
        modManager = new ModManager(config.gameDirPath());
        errorLog.setGameDir(config.gameDirPath());
        modsPanel.setGameDir(config.gameDirPath());
        refreshVersions();
        refreshModState();
        console.appendSystem("Minecraft directory set to " + config.gameDirPath());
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
        int value = Math.max(0, Math.min(100, percent));
        progressBar.setValue(value);
        progressBar.setString(message == null ? value + "%" : message);
    }

    private void showError(String message) {
        setStatus("Error", UiTheme.DANGER_HOVER);
        console.appendError(message);
        if (hintArea != null) {
            hintArea.setText("Error: " + message + "\n\n" + TROUBLESHOOTING);
        }
    }

    private void startLaunch() {
        if (launcher.isRunning() || (launchWorker != null && !launchWorker.isDone())) {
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
            return;
        }
        config.selectedVersion = selected.id;
        config.save();

        JavaRuntime.Probe probe = JavaRuntime.detect(config.javaPath);
        javaProbe = probe;
        updateJavaLabel();
        if (!probe.valid()) {
            int answer = JOptionPane.showConfirmDialog(this,
                    "No Java 21+ runtime was found (or the selected one is too old):\n" + probe.display()
                            + "\n\nMinecraft 1.21.1 needs Java 21. Launch anyway?",
                    "Java runtime warning", JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE);
            if (answer != JOptionPane.YES_OPTION) {
                setStatus("Launch cancelled: Java 21+ required", UiTheme.MUTED);
                return;
            }
            console.appendSystem("Warning: launching without a verified Java 21+ runtime.");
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
        String launchJava = probe.executable();

        launchButton.setEnabled(false);
        stopButton.setEnabled(false);
        setStatus("Preparing launch…", UiTheme.ACCENT);
        setProgress(0, "Preparing…");
        console.appendSystem("Preparing " + selected.id + " …");
        String extraJvm = config.jvmArgs;
        String versionId = config.selectedVersion;
        AtomicReference<AuthResult> refreshed = new AtomicReference<>();

        launchWorker = new SwingWorker<Integer, LaunchUpdate>() {
            @Override
            protected Integer doInBackground() throws Exception {
                AuthResult usable = session;
                if (usable == null || usable.isExpired()) {
                    publish(new LaunchUpdate(1, "Refreshing Microsoft session…"));
                    usable = authService.refresh(config.refreshToken);
                    session = usable;
                    refreshed.set(usable);
                    config.refreshToken = usable.refreshToken;
                    config.save();
                }
                MinecraftInstall.Progress progress = (percent, message) ->
                        publish(new LaunchUpdate(percent, message));
                MinecraftInstall.ResolvedVersion resolved = install.resolveVersion(versionId, progress);
                MinecraftInstall.Preparation preparation = install.prepare(
                        resolved, usable, launchRam, extraJvm, progress, () -> false, launchJava);
                SwingUtilities.invokeLater(() -> stopButton.setEnabled(true));
                publish(new LaunchUpdate(99, "Starting process…"));
                launcher.start(preparation,
                        line -> appendGameLine(line),
                        line -> console.append(line, ConsolePanel.Kind.ERROR),
                        console::appendSystem);
                return launcher.waitFor();
            }

            @Override
            protected void process(List<LaunchUpdate> chunks) {
                LaunchUpdate last = chunks.get(chunks.size() - 1);
                LauncherApp.this.setProgress(last.percent, last.message);
                console.appendSystem(last.message);
            }

            @Override
            protected void done() {
                launchButton.setEnabled(true);
                stopButton.setEnabled(false);
                LauncherApp.this.setProgress(100, "Idle");
                try {
                    int exit = get();
                    AuthResult result = refreshed.get();
                    if (result != null) {
                        updateAuthLabel();
                    }
                    setStatus("Game exited (code " + exit + ")", exit == 0 ? UiTheme.SUCCESS : UiTheme.MUTED);
                    console.appendSystem("Minecraft exited with code " + exit + ".");
                    errorLog.refresh();
                    if (exit != 0) {
                        hintArea.setText("Game exited with code " + exit + ".\n\n" + TROUBLESHOOTING);
                    }
                } catch (CancellationException e) {
                    setStatus("Launch cancelled", UiTheme.MUTED);
                } catch (Exception e) {
                    tabs.setSelectedIndex(0);
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    String message = cause.getMessage() == null
                            ? cause.getClass().getSimpleName() : cause.getMessage();
                    showError("Launch failed: " + message);
                    if (message.toLowerCase().contains("refresh")
                            || message.toLowerCase().contains("sign in")) {
                        tabs.setSelectedIndex(1);
                    }
                }
            }
        };
        launchWorker.execute();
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
        cancelAuthButton.setEnabled(false);
        loginButton.setEnabled(true);
        authLabel.setText("Sign-in cancelled.");
        authLabel.setForeground(UiTheme.MUTED);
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
        refreshSessionButton.setEnabled(false);
        if (interactive) {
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
                refreshSessionButton.setEnabled(true);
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
        userCodeField.setText("—");
        verificationField.setText("—");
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
        } else if (config.refreshToken != null && !config.refreshToken.isBlank()) {
            authLabel.setText("Saved refresh token found. Press Refresh session or Launch Minecraft.");
            authLabel.setForeground(UiTheme.MUTED);
        } else {
            authLabel.setText("Not signed in. No password is ever required.");
            authLabel.setForeground(UiTheme.MUTED);
        }
    }

    private void openVerificationPage() {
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
                config.ramMb, config.jvmArgs, config.gameDir));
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
        config.activeProfile = profile.name;
        config.save();
        gameDirField.setText(config.gameDir);
        jvmField.setText(config.jvmArgs);
        ramSlider.setValue(LauncherConfig.clampRam(config.ramMb));
        updateRamLabel();
        applyGameDirChange();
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

    private record LaunchUpdate(int percent, String message) {
    }
}
