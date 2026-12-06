package phantom.launcher;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingWorker;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Dark, read-only browser for installed mod jars. Never loads mod classes. */
public final class ModsPanel extends JPanel {
    private static final String[] COLUMNS = {"Name", "Version", "Mod ID", "State", "Description"};
    private static final Pattern VERSION_SUFFIX = Pattern.compile("[-_](v?\\d[A-Za-z0-9._+-]*)$");
    private static final Pattern DISABLED_SUFFIX = Pattern.compile("(?i)\\.disabled(?:-\\d+)?$");
    private static final int MAX_METADATA_BYTES = 256 * 1024;

    private final ModTableModel model = new ModTableModel();
    private final JTable table;
    private final JTextField searchField = new JTextField(18);
    private final JLabel statusLabel = UiTheme.mutedLabel("");
    private final JButton toggleButton;

    private Path gameDir;
    private volatile List<ModEntry> entries = List.of();
    private SwingWorker<List<ModEntry>, Void> refreshWorker;

    public ModsPanel(Path gameDir) {
        this.gameDir = gameDir;
        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        table = new JTable(model);
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(28);
        table.setBackground(UiTheme.FIELD);
        table.setForeground(UiTheme.TEXT);
        table.setGridColor(UiTheme.BORDER);
        table.setSelectionBackground(UiTheme.ACCENT_DARK);
        table.setSelectionForeground(Color.WHITE);
        table.setDefaultRenderer(Object.class, new ModRenderer());
        table.getTableHeader().setBackground(UiTheme.PANEL_ALT);
        table.getTableHeader().setForeground(UiTheme.TEXT);
        table.getColumnModel().getColumn(0).setPreferredWidth(200);
        table.getColumnModel().getColumn(1).setPreferredWidth(150);
        table.getColumnModel().getColumn(2).setPreferredWidth(140);
        table.getColumnModel().getColumn(3).setPreferredWidth(90);
        table.getColumnModel().getColumn(4).setPreferredWidth(420);
        table.getSelectionModel().addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                updateToggleButton();
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.getViewport().setBackground(UiTheme.FIELD);

        UiTheme.styleField(searchField);
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                filterChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                filterChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                filterChanged();
            }
        });

        JButton refreshButton = UiTheme.secondaryButton("Refresh");
        refreshButton.addActionListener(e -> refresh());
        JButton openFolderButton = UiTheme.secondaryButton("Open Folder");
        openFolderButton.addActionListener(e -> openFolder());
        toggleButton = UiTheme.button("Enable / Disable");
        toggleButton.setEnabled(false);
        toggleButton.addActionListener(e -> toggleSelected());

        JPanel searchRow = new JPanel(new BorderLayout(6, 0));
        searchRow.setOpaque(false);
        JLabel searchLabel = new JLabel("Search");
        searchLabel.setForeground(UiTheme.MUTED);
        searchRow.add(searchLabel, BorderLayout.WEST);
        searchRow.add(searchField, BorderLayout.CENTER);

        JPanel buttons = new JPanel();
        buttons.setOpaque(false);
        buttons.setLayout(new BoxLayout(buttons, BoxLayout.X_AXIS));
        buttons.add(refreshButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(openFolderButton);
        buttons.add(Box.createHorizontalStrut(8));
        buttons.add(toggleButton);

        JPanel header = new JPanel(new BorderLayout(10, 6));
        header.setOpaque(false);
        header.add(searchRow, BorderLayout.WEST);
        header.add(buttons, BorderLayout.EAST);

        JPanel content = new JPanel(new BorderLayout(8, 8));
        content.setOpaque(false);
        content.add(header, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(statusLabel, BorderLayout.SOUTH);

        JPanel card = UiTheme.card("Installed mods (.jar / .zip, enabled and .disabled)");
        card.add(content, BorderLayout.CENTER);
        add(card, BorderLayout.CENTER);

        refresh();
    }

    public void setGameDir(Path gameDir) {
        this.gameDir = gameDir;
        refresh();
    }

    /** Last successfully scanned list, also used by the diagnostics helper. */
    public List<ModEntry> mods() {
        return entries;
    }

    /** Rescans the mods directory and (for Phantom Client) checks version.json. */
    public void refresh() {
        Path current = gameDir;
        if (refreshWorker != null && !refreshWorker.isDone()) {
            refreshWorker.cancel(true);
        }
        statusLabel.setText("Scanning " + (current == null ? "mods" : current.resolve("mods")) + "…");
        refreshWorker = new SwingWorker<List<ModEntry>, Void>() {
            @Override
            protected List<ModEntry> doInBackground() {
                List<ModEntry> found = scanMods(current == null ? null : current.resolve("mods"));
                if (isCancelled() || found.stream().noneMatch(ModEntry::phantom)) {
                    return found;
                }
                String remote = new ModManager(current).remoteVersion();
                List<ModEntry> updated = new ArrayList<>(found.size());
                for (ModEntry entry : found) {
                    if (entry.phantom() && remote != null
                            && ModManager.compareVersions(remote, entry.version()) != 0) {
                        updated.add(entry.withUpdate(remote));
                    } else {
                        updated.add(entry);
                    }
                }
                return updated;
            }

            @Override
            protected void done() {
                if (isCancelled()) {
                    return;
                }
                try {
                    entries = get();
                    model.setEntries(entries, searchField.getText());
                    updateToggleButton();
                    updateStatus();
                } catch (Exception e) {
                    statusLabel.setText("Could not scan mods: " + e.getMessage());
                    statusLabel.setForeground(UiTheme.DANGER_HOVER);
                }
            }
        };
        refreshWorker.execute();
    }

    /** Plain-text mod inventory for crash diagnostics. */
    public static String diagnosticsText(Path gameDir) {
        List<ModEntry> mods = scanMods(gameDir == null ? null : gameDir.resolve("mods"));
        if (mods.isEmpty()) {
            return "  (no mod jars found)";
        }
        StringBuilder out = new StringBuilder();
        for (ModEntry entry : mods) {
            out.append("  - ").append(entry.name())
                    .append(" [id: ").append(entry.modId()).append("] v").append(entry.version())
                    .append(" — ").append(entry.enabled() ? "enabled" : "disabled");
            if (entry.updateAvailable() != null) {
                out.append(" — update available: ").append(entry.updateAvailable());
            }
            out.append(" — ").append(entry.fileName()).append('\n');
        }
        return out.toString().stripTrailing();
    }

    /** Reads all .jar/.zip files in mods/, including files with a .disabled suffix. */
    public static List<ModEntry> scan(Path gameDir) {
        return scanMods(gameDir == null ? null : gameDir.resolve("mods"));
    }

    public static List<ModEntry> scanMods(Path modsDir) {
        List<ModEntry> result = new ArrayList<>();
        if (modsDir == null || !Files.isDirectory(modsDir)) {
            return result;
        }
        try (Stream<Path> stream = Files.list(modsDir)) {
            List<Path> files = stream.filter(Files::isRegularFile)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString().toLowerCase(Locale.ROOT)))
                    .toList();
            for (Path file : files) {
                String fileName = file.getFileName().toString();
                Matcher disabled = DISABLED_SUFFIX.matcher(fileName);
                boolean isDisabled = disabled.find();
                String base = DISABLED_SUFFIX.matcher(fileName).replaceFirst("");
                String lower = base.toLowerCase(Locale.ROOT);
                if (!lower.endsWith(".jar") && !lower.endsWith(".zip")) {
                    continue;
                }
                String stem = base.substring(0, base.length() - 4);
                Metadata meta = readMetadata(file);
                String name = firstNonBlank(meta.name(), stem);
                String version = firstNonBlank(meta.version(), filenameVersion(stem));
                String modId = firstNonBlank(meta.id(), stem);
                String description = meta.description() == null ? "" : meta.description();
                String haystack = (base + " " + name + " " + modId).toLowerCase(Locale.ROOT);
                result.add(new ModEntry(file, name, version, modId, !isDisabled, description,
                        haystack.contains("phantom"), null));
            }
        } catch (IOException ignored) {
            // Return the entries collected before the I/O failure.
        }
        return result;
    }

    private void filterChanged() {
        model.setFilter(searchField.getText());
        updateToggleButton();
    }

    private ModEntry selectedEntry() {
        int row = table.getSelectedRow();
        return row < 0 ? null : model.entryAt(table.convertRowIndexToModel(row));
    }

    private void updateToggleButton() {
        ModEntry selected = selectedEntry();
        toggleButton.setText(selected == null ? "Enable / Disable"
                : selected.enabled() ? "Disable" : "Enable");
        toggleButton.setEnabled(selected != null);
    }

    private void updateStatus() {
        long enabled = entries.stream().filter(ModEntry::enabled).count();
        long disabled = entries.size() - enabled;
        StringBuilder text = new StringBuilder(entries.size() + " mod file"
                + (entries.size() == 1 ? "" : "s") + " (" + enabled + " enabled, " + disabled + " disabled)");
        boolean update = false;
        for (ModEntry entry : entries) {
            if (entry.phantom()) {
                text.append(" • Phantom Client ").append(entry.version());
                if (entry.updateAvailable() != null) {
                    text.append(" — update available: ").append(entry.updateAvailable());
                    update = true;
                }
            }
        }
        text.append(" • Folder: ").append(gameDir == null ? "(mods)" : gameDir.resolve("mods"));
        statusLabel.setText(text.toString());
        statusLabel.setForeground(update ? new Color(0xFFD166) : UiTheme.MUTED);
    }

    private void openFolder() {
        try {
            ModManager.openFolder(gameDir == null ? null : gameDir.resolve("mods"));
        } catch (Exception e) {
            statusLabel.setText("Could not open mods folder: " + e.getMessage());
            statusLabel.setForeground(UiTheme.DANGER_HOVER);
        }
    }

    /** Appends or removes .disabled, never overwriting an existing target name. */
    private void toggleSelected() {
        ModEntry selected = selectedEntry();
        if (selected == null) {
            return;
        }
        Path source = selected.file();
        boolean disabling = selected.enabled();
        Path target;
        if (disabling) {
            String name = source.getFileName().toString();
            target = source.resolveSibling(name + ".disabled");
            int suffix = 1;
            while (Files.exists(target)) {
                target = source.resolveSibling(name + ".disabled-" + suffix++);
            }
        } else {
            String name = DISABLED_SUFFIX.matcher(source.getFileName().toString()).replaceFirst("");
            target = source.resolveSibling(name);
            if (Files.exists(target)) {
                JOptionPane.showMessageDialog(this,
                        "Cannot enable " + source.getFileName() + ": " + target.getFileName() + " already exists.",
                        "Mod name conflict", JOptionPane.WARNING_MESSAGE);
                return;
            }
        }
        try {
            Files.move(source, target);
            statusLabel.setText((disabling ? "Disabled " : "Enabled ") + selected.name()
                    + " → " + target.getFileName());
            statusLabel.setForeground(UiTheme.SUCCESS);
            refresh();
        } catch (IOException e) {
            statusLabel.setText("Could not toggle " + source.getFileName() + ": " + e.getMessage());
            statusLabel.setForeground(UiTheme.DANGER_HOVER);
        }
    }

    private static Metadata readMetadata(Path file) {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            List<? extends ZipEntry> entries = Collections.list(zip.entries());
            ZipEntry entry = findEntry(entries, "neoforge.mods.toml");
            if (entry != null) {
                return parseToml(readEntry(zip, entry));
            }
            entry = findEntry(entries, "mods.toml");
            if (entry != null) {
                return parseToml(readEntry(zip, entry));
            }
            entry = findEntry(entries, "quilt.mod.json");
            if (entry != null) {
                return parseQuilt(readEntry(zip, entry));
            }
            entry = findEntry(entries, "fabric.mod.json");
            if (entry != null) {
                return parseFabric(readEntry(zip, entry));
            }
        } catch (IOException | RuntimeException ignored) {
            // Unreadable or non-zip files fall back to their filename.
        }
        return Metadata.EMPTY;
    }

    private static ZipEntry findEntry(List<? extends ZipEntry> entries, String fileName) {
        String target = fileName.toLowerCase(Locale.ROOT);
        for (ZipEntry entry : entries) {
            if (entry.isDirectory()) {
                continue;
            }
            String name = entry.getName().toLowerCase(Locale.ROOT);
            if (name.equals(target) || name.endsWith("/" + target)) {
                return entry;
            }
        }
        return null;
    }

    private static String readEntry(ZipFile zip, ZipEntry entry) throws IOException {
        try (InputStream in = zip.getInputStream(entry)) {
            return new String(in.readNBytes(MAX_METADATA_BYTES), StandardCharsets.UTF_8);
        }
    }

    /** Minimal TOML reader for the first [[mods]] table of NeoForge/Forge metadata. */
    private static Metadata parseToml(String text) {
        List<String> lines = text.lines().toList();
        Map<String, String> values = new LinkedHashMap<>();
        boolean inMods = false;
        int[] index = {0};
        while (index[0] < lines.size()) {
            String line = lines.get(index[0]++).trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (line.startsWith("[[") && line.endsWith("]]")) {
                String header = line.substring(2, line.length() - 2).trim();
                boolean modsTable = "mods".equals(header) || "mod".equals(header);
                if (modsTable && inMods) {
                    break;
                }
                inMods = modsTable;
                continue;
            }
            if (line.startsWith("[") && line.endsWith("]")) {
                inMods = false;
                continue;
            }
            if (!inMods) {
                continue;
            }
            int equals = line.indexOf('=');
            if (equals <= 0) {
                continue;
            }
            String key = line.substring(0, equals).trim();
            String value = tomlValue(stripComment(line.substring(equals + 1).trim()), lines, index);
            values.put(key, value);
        }
        return new Metadata(usable(values.get("modId")),
                firstNonBlank(usable(values.get("displayName")), usable(values.get("name"))),
                usable(values.get("version")), usable(values.get("description")));
    }

    private static String stripComment(String raw) {
        char quote = 0;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (quote == 0 && (c == '"' || c == '\'')) {
                quote = c;
            } else if (c == quote) {
                quote = 0;
            } else if (c == '#' && quote == 0) {
                return raw.substring(0, i).trim();
            }
        }
        return raw.trim();
    }

    private static String tomlValue(String raw, List<String> lines, int[] index) {
        if (raw.isEmpty()) {
            return "";
        }
        if (raw.startsWith("\"\"\"") || raw.startsWith("'''")) {
            String delimiter = raw.substring(0, 3);
            String rest = raw.substring(3);
            int close = rest.indexOf(delimiter);
            if (close >= 0) {
                return rest.substring(0, close);
            }
            StringBuilder value = new StringBuilder(rest);
            while (index[0] < lines.size()) {
                String next = lines.get(index[0]++);
                close = next.indexOf(delimiter);
                if (close >= 0) {
                    value.append('\n').append(next, 0, close);
                    break;
                }
                value.append('\n').append(next);
            }
            return value.toString().strip();
        }
        if (raw.length() >= 2 && raw.charAt(0) == '"' && raw.charAt(raw.length() - 1) == '"') {
            return unescape(raw.substring(1, raw.length() - 1));
        }
        if (raw.length() >= 2 && raw.charAt(0) == '\'' && raw.charAt(raw.length() - 1) == '\'') {
            return raw.substring(1, raw.length() - 1);
        }
        return raw.replaceFirst(",\\s*$", "").trim();
    }

    private static String unescape(String value) {
        StringBuilder out = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '\\' && i + 1 < value.length()) {
                char next = value.charAt(++i);
                switch (next) {
                    case 'n' -> out.append('\n');
                    case 'r' -> out.append('\r');
                    case 't' -> out.append('\t');
                    default -> out.append(next);
                }
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private static Metadata parseFabric(String text) {
        try {
            Map<String, Object> root = Json.object(Json.parse(text));
            return new Metadata(usable(Json.string(root, "id", "")), usable(Json.string(root, "name", "")),
                    usable(Json.string(root, "version", "")), usable(Json.string(root, "description", "")));
        } catch (RuntimeException e) {
            return Metadata.EMPTY;
        }
    }

    private static Metadata parseQuilt(String text) {
        try {
            Map<String, Object> root = Json.object(Json.parse(text));
            Map<String, Object> loader = Json.object(root, "quilt_loader");
            Map<String, Object> metadata = Json.object(loader, "metadata");
            return new Metadata(usable(Json.string(loader, "id", "")), usable(Json.string(metadata, "name", "")),
                    usable(Json.string(loader, "version", "")), usable(Json.string(metadata, "description", "")));
        } catch (RuntimeException e) {
            return Metadata.EMPTY;
        }
    }

    private static String filenameVersion(String stem) {
        Matcher matcher = VERSION_SUFFIX.matcher(stem);
        if (!matcher.find()) {
            return "";
        }
        String version = matcher.group(1);
        return version.startsWith("v") ? version.substring(1) : version;
    }

    private static String firstNonBlank(String first, String fallback) {
        return first != null && !first.isBlank() ? first : fallback;
    }

    /** Build-time placeholders such as ${version} are not usable display metadata. */
    private static String usable(String value) {
        return value != null && !value.isBlank() && !value.contains("${") ? value : "";
    }

    private static final class ModTableModel extends AbstractTableModel {
        private List<ModEntry> all = List.of();
        private List<ModEntry> visible = List.of();

        void setEntries(List<ModEntry> entries, String filter) {
            all = entries == null ? List.of() : List.copyOf(entries);
            applyFilter(filter);
        }

        void setFilter(String filter) {
            applyFilter(filter);
        }

        private void applyFilter(String filter) {
            String query = filter == null ? "" : filter.trim().toLowerCase(Locale.ROOT);
            if (query.isEmpty()) {
                visible = all;
            } else {
                List<ModEntry> matches = new ArrayList<>();
                for (ModEntry entry : all) {
                    String haystack = (entry.name() + " " + entry.modId() + " " + entry.description())
                            .toLowerCase(Locale.ROOT);
                    if (haystack.contains(query)) {
                        matches.add(entry);
                    }
                }
                visible = matches;
            }
            fireTableDataChanged();
        }

        ModEntry entryAt(int row) {
            return row >= 0 && row < visible.size() ? visible.get(row) : null;
        }

        @Override
        public int getRowCount() {
            return visible.size();
        }

        @Override
        public int getColumnCount() {
            return COLUMNS.length;
        }

        @Override
        public String getColumnName(int column) {
            return COLUMNS[column];
        }

        @Override
        public boolean isCellEditable(int row, int column) {
            return false;
        }

        @Override
        public Object getValueAt(int row, int column) {
            ModEntry entry = visible.get(row);
            return switch (column) {
                case 0 -> entry.name() + (entry.phantom() ? " ★" : "");
                case 1 -> entry.version() + (entry.updateAvailable() == null ? ""
                        : " (update available: " + entry.updateAvailable() + ")");
                case 2 -> entry.modId();
                case 3 -> entry.enabled() ? "Enabled" : "Disabled";
                default -> entry.description();
            };
        }
    }

    private final class ModRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable table, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            Component component = super.getTableCellRendererComponent(table, value, selected, focused, row, column);
            if (row < 0 || row >= table.getRowCount()) {
                return component;
            }
            ModEntry entry = model.entryAt(table.convertRowIndexToModel(row));
            if (selected) {
                component.setBackground(UiTheme.ACCENT_DARK);
                component.setForeground(Color.WHITE);
            } else if (entry != null && entry.updateAvailable() != null) {
                component.setBackground(new Color(0x3A3324));
                component.setForeground(new Color(0xFFE0A3));
            } else if (entry != null && entry.phantom()) {
                component.setBackground(new Color(0x222C3F));
                component.setForeground(UiTheme.TEXT);
            } else {
                component.setBackground(row % 2 == 0 ? UiTheme.FIELD : new Color(0x17171D));
                component.setForeground(UiTheme.TEXT);
            }
            if (column == 0 && entry != null && entry.phantom()) {
                setFont(getFont().deriveFont(Font.BOLD));
            } else {
                setFont(getFont().deriveFont(Font.PLAIN));
            }
            setToolTipText(entry == null ? null : entry.fileName() + " — " + entry.description());
            return component;
        }
    }

    private record Metadata(String id, String name, String version, String description) {
        private static final Metadata EMPTY = new Metadata("", "", "", "");
    }

    /** One mod file as shown in the table. */
    public record ModEntry(Path file, String name, String version, String modId, boolean enabled,
                           String description, boolean phantom, String updateAvailable) {
        public String fileName() {
            return file.getFileName().toString();
        }

        ModEntry withUpdate(String remote) {
            return new ModEntry(file, name, version, modId, enabled, description, phantom, remote);
        }
    }
}
