package phantom.launcher;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.SwingWorker;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.awt.event.ActionEvent;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.stream.Stream;

/** Shows recent ERROR/Exception lines from latest.log and crash reports. */
public final class ErrorLogPanel extends JPanel {
    private static final int MAX_LINES = 250;
    private static final int LOG_TAIL_LINES = 80;
    private static final int CRASH_TAIL_LINES = 250;

    private final JTextArea area = new JTextArea();
    private final JLabel statusLabel = UiTheme.mutedLabel("");
    private Supplier<DiagnosticsContext> diagnosticsSupplier;

    private Path gameDir;

    public ErrorLogPanel(Path gameDir) {
        this.gameDir = gameDir;
        this.diagnosticsSupplier = () -> DiagnosticsContext.unknown(gameDir);
        setLayout(new BorderLayout(8, 8));
        setBackground(UiTheme.PANEL);
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        area.setEditable(false);
        area.setLineWrap(false);
        area.setWrapStyleWord(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        area.setBackground(new Color(0x111216));
        area.setForeground(new Color(0xFFB4B4));
        area.setCaretColor(UiTheme.ACCENT);

        JScrollPane scroll = new JScrollPane(area);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        add(scroll, BorderLayout.CENTER);

        JButton refresh = UiTheme.button("Refresh errors");
        refresh.addActionListener((ActionEvent e) -> refresh());
        JButton copyDiagnostics = UiTheme.secondaryButton("Copy Diagnostics");
        copyDiagnostics.addActionListener(e -> createDiagnostics(false, null));
        JButton saveDiagnostics = UiTheme.secondaryButton("Save Diagnostics…");
        saveDiagnostics.addActionListener(e -> chooseDiagnosticsFile());

        JPanel buttons = new JPanel();
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.setOpaque(false);
        buttons.add(refresh);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(copyDiagnostics);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(saveDiagnostics);
        buttons.add(Box.createHorizontalGlue());
        buttons.add(statusLabel);
        add(buttons, BorderLayout.SOUTH);
        refresh();
    }

    /** Supplies the current launcher settings; read when Copy/Save Diagnostics is pressed. */
    public void setDiagnosticsSupplier(Supplier<DiagnosticsContext> supplier) {
        this.diagnosticsSupplier = supplier == null ? () -> DiagnosticsContext.unknown(gameDir) : supplier;
    }

    /** The exact text used by Copy/Save Diagnostics; handy for tests and manual checks. */
    public String diagnosticsText() {
        return buildDiagnostics();
    }

    public void copyDiagnostics() {
        createDiagnostics(false, null);
    }

    public void saveDiagnostics(Path target) {
        if (target != null) {
            createDiagnostics(true, target);
        }
    }

    public void setGameDir(Path gameDir) {
        this.gameDir = gameDir;
        refresh();
    }

    public Path latestCrashReport() {
        if (gameDir == null) {
            return null;
        }
        Path dir = gameDir.resolve("crash-reports");
        if (!Files.isDirectory(dir)) {
            return null;
        }
        try (Stream<Path> stream = Files.list(dir)) {
            return stream.filter(Files::isRegularFile)
                    .max(Comparator.comparingLong(path -> path.toFile().lastModified()))
                    .orElse(null);
        } catch (IOException ignored) {
            return null;
        }
    }

    public void refresh() {
        Path currentGameDir = gameDir;
        new SwingWorker<List<String>, Void>() {
            @Override
            protected List<String> doInBackground() {
                List<String> result = new ArrayList<>();
                if (currentGameDir == null) {
                    return result;
                }
                List<Path> files = new ArrayList<>();
                Path latest = currentGameDir.resolve("logs").resolve("latest.log");
                if (Files.isRegularFile(latest)) {
                    files.add(latest);
                }
                Path crashDir = currentGameDir.resolve("crash-reports");
                if (Files.isDirectory(crashDir)) {
                    try (Stream<Path> stream = Files.list(crashDir)) {
                        stream.filter(Files::isRegularFile)
                                .sorted(Comparator.comparingLong((Path path) -> path.toFile().lastModified()).reversed())
                                .limit(3)
                                .forEach(files::add);
                    } catch (IOException ignored) {
                        // No crash reports available.
                    }
                }
                for (Path file : files) {
                    try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (isErrorLine(line)) {
                                result.add(file.getFileName() + ": " + line);
                                if (result.size() >= MAX_LINES) {
                                    return result;
                                }
                            }
                        }
                    } catch (IOException ignored) {
                        // Skip unreadable logs.
                    }
                }
                return result;
            }

            @Override
            protected void done() {
                try {
                    List<String> lines = get();
                    if (lines.isEmpty()) {
                        area.setText("No recent errors found in logs/latest.log or crash-reports.\n"
                                + "Launch the game and refresh after an error occurs.");
                    } else {
                        area.setText(String.join("\n", lines));
                    }
                } catch (Exception e) {
                    area.setText("Could not read logs: " + e.getMessage());
                }
            }
        }.execute();
    }

    private void chooseDiagnosticsFile() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Save diagnostics as text");
        chooser.setSelectedFile(new File("phantom-diagnostics.txt"));
        chooser.setFileFilter(new FileNameExtensionFilter("Text files", "txt"));
        if (chooser.showSaveDialog(this) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        Path target = chooser.getSelectedFile().toPath();
        String name = target.getFileName().toString();
        if (!name.toLowerCase(Locale.ROOT).endsWith(".txt")) {
            target = target.resolveSibling(name + ".txt");
        }
        createDiagnostics(true, target);
    }

    private void createDiagnostics(boolean save, Path target) {
        statusLabel.setText("Assembling diagnostics…");
        statusLabel.setForeground(UiTheme.MUTED);
        new SwingWorker<String, Void>() {
            @Override
            protected String doInBackground() {
                return buildDiagnostics();
            }

            @Override
            protected void done() {
                try {
                    String text = get();
                    if (save) {
                        Files.writeString(target, text, StandardCharsets.UTF_8);
                        statusLabel.setText("Diagnostics saved to " + target);
                    } else {
                        Toolkit.getDefaultToolkit().getSystemClipboard()
                                .setContents(new StringSelection(text), null);
                        statusLabel.setText("Diagnostics copied (" + text.length() + " chars, token redacted)");
                    }
                    statusLabel.setForeground(UiTheme.SUCCESS);
                } catch (Exception e) {
                    Throwable cause = e.getCause() == null ? e : e.getCause();
                    statusLabel.setText("Diagnostics failed: " + cause.getMessage());
                    statusLabel.setForeground(UiTheme.DANGER_HOVER);
                }
            }
        }.execute();
    }

    private String buildDiagnostics() {
        DiagnosticsContext context = diagnosticsSupplier.get();
        StringBuilder out = new StringBuilder(4096);
        out.append("Phantom Client Launcher diagnostics\n");
        out.append("Generated: ").append(LocalDateTime.now()).append('\n');
        out.append("Platform: ").append(System.getProperty("os.name", "?"))
                .append(' ').append(System.getProperty("os.version", ""))
                .append(" / ").append(System.getProperty("os.arch", "")).append('\n');

        out.append("\n== Launcher config (refresh token redacted) ==\n")
                .append(nullToEmpty(context.configJson())).append('\n');
        out.append("\n== Detected Java runtime ==\n")
                .append(nullToEmpty(context.javaInfo())).append('\n');
        out.append("\n== Selected version / RAM ==\nVersion: ")
                .append(nullToEmpty(context.version())).append("\nRAM: ")
                .append(context.ramMb()).append(" MB\n");
        out.append("\n== Installed mods ==\n")
                .append(ModsPanel.diagnosticsText(context.gameDir())).append('\n');

        Path log = context.gameDir() == null ? null : context.gameDir().resolve("logs").resolve("latest.log");
        out.append("\n== logs/latest.log (last ").append(LOG_TAIL_LINES).append(" lines) ==\n")
                .append(readTail(log, LOG_TAIL_LINES));

        Path crash = latestCrashReport();
        out.append("\n== Newest crash report ==");
        if (crash == null) {
            out.append("\n  (none found)\n");
        } else {
            out.append(" ").append(crash.getFileName()).append('\n')
                    .append(readTail(crash, CRASH_TAIL_LINES));
        }
        return out.toString();
    }

    private static String readTail(Path file, int limit) {
        if (file == null || !Files.isRegularFile(file)) {
            return "  (not found)\n";
        }
        Deque<String> tail = new ArrayDeque<>();
        try (BufferedReader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (tail.size() == limit) {
                    tail.removeFirst();
                }
                tail.addLast(line);
            }
        } catch (IOException e) {
            return "  (unreadable: " + e.getMessage() + ")\n";
        }
        if (tail.isEmpty()) {
            return "  (empty)\n";
        }
        StringBuilder out = new StringBuilder();
        for (String line : tail) {
            out.append(line).append('\n');
        }
        return out.toString();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static boolean isErrorLine(String line) {
        String lower = line.toLowerCase(Locale.ROOT);
        return lower.contains("error") || lower.contains("exception")
                || lower.contains("caused by") || lower.contains("fatal");
    }

    /** Everything the launcher knows that is useful in a crash report, except secrets. */
    public record DiagnosticsContext(String configJson, String javaInfo, String version,
                                     int ramMb, Path gameDir) {
        public static DiagnosticsContext unknown(Path gameDir) {
            return new DiagnosticsContext("(unavailable)", "(unavailable)", "(unknown)", 0, gameDir);
        }
    }
}
