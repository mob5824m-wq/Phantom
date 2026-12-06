package phantom.launcher;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JEditorPane;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import javax.swing.AbstractCellEditor;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.event.HyperlinkEvent;
import javax.swing.event.HyperlinkListener;
import javax.swing.event.ListSelectionEvent;
import javax.swing.event.ListSelectionListener;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.TableCellEditor;
import javax.swing.table.TableCellRenderer;
import javax.swing.table.TableColumn;
import javax.swing.text.html.HTMLEditorKit;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.event.ActionEvent;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Dark-themed browser for searching and installing mods from Modrinth.
 * Uses the Modrinth API v2 (https://api.modrinth.com/v2).
 * Never loads mod classes; only metadata and download files.
 */
public final class ModrinthBrowser extends JPanel {
    private static final String[] SEARCH_COLS = {"Name", "Downloads", "Game versions", "Loaders", "Description", "Download"};
    private static final String[] LOADER_OPTIONS = {"", "fabric", "forge", "quilt", "neoforge"};

    private final Path instancesDir;
    private final AtomicReference<String> currentInstance = new AtomicReference<>("");
    private final JTextField searchField = new JTextField(22);
    private final JComboBox<String> versionCombo = new JComboBox<>();
    private final JComboBox<String> loaderCombo = new JComboBox<>(LOADER_OPTIONS);
    private final JButton searchButton = UiTheme.button("Search");
    private final SearchTableModel model = new SearchTableModel();
    private final JTable table = new JTable(model);
    private final JLabel statusLabel = UiTheme.mutedLabel("Search Modrinth to browse mods");
    private final JLabel detailTitle = UiTheme.mutedLabel("Select a mod to view details");
    private final JTextArea detailDesc = new JTextArea(4, 40);
    private final JEditorPane detailBody = new JEditorPane();
    private final JComboBox<ModrinthApi.VersionSummary> versionCombo2 = new JComboBox<>();
    private final JButton downloadButton = UiTheme.button("Download");
    private final JLabel downloadProgressLabel = UiTheme.mutedLabel("");
    private final JProgressBar downloadProgress = new JProgressBar(0, 100);
    private final JButton openFolderButton = UiTheme.secondaryButton("Open mods folder");
    private final JLabel targetLabel = UiTheme.mutedLabel("");

    private Path currentModsDir;
    private SwingWorker<List<ModrinthApi.SearchHit>, Void> searchWorker;
    private SwingWorker<ModrinthApi.ModDetails, Void> detailWorker;
    private SwingWorker<Void, Long> downloadWorker;
    private volatile List<ModrinthApi.SearchHit> hits = List.of();

    public ModrinthBrowser(Path instancesDir) {
        this.instancesDir = instancesDir;
        setLayout(new BorderLayout(10, 10));
        setBackground(UiTheme.BG);
        setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));

        // ── Search bar ──────────────────────────────────────────────────────────
        UiTheme.styleField(searchField);
        searchField.addActionListener(e -> doSearch());
        searchButton.addActionListener(e -> doSearch());

        versionCombo.setPrototypeDisplayValue("1.21.1");
        loaderCombo.setPrototypeDisplayValue("neoforge");
        loaderCombo.setToolTipText("Filter by mod loader (Fabric, Forge, Quilt, NeoForge)");

        JPanel filterRow = new JPanel(new BorderLayout(6, 0));
        filterRow.setOpaque(false);
        filterRow.add(searchField, BorderLayout.CENTER);
        filterRow.add(searchButton, BorderLayout.EAST);

        JPanel filtersRow = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 0));
        filtersRow.setOpaque(false);
        JLabel vl = new JLabel("Version:");
        vl.setForeground(UiTheme.MUTED);
        JLabel ll = new JLabel("Loader:");
        ll.setForeground(UiTheme.MUTED);
        // FlowLayout: BorderLayout allows only one component per region, which used to hide both labels.
        filtersRow.add(vl);
        filtersRow.add(versionCombo);
        filtersRow.add(Box.createHorizontalStrut(12));
        filtersRow.add(ll);
        filtersRow.add(loaderCombo);

        JPanel searchPanel = new JPanel(new BorderLayout(6, 6));
        searchPanel.setOpaque(false);
        searchPanel.add(filterRow, BorderLayout.NORTH);
        searchPanel.add(filtersRow, BorderLayout.SOUTH);

        // ── Results table ───────────────────────────────────────────────────────
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        table.setAutoCreateRowSorter(true);
        table.setRowHeight(30);
        table.setBackground(UiTheme.FIELD);
        table.setForeground(UiTheme.TEXT);
        table.setGridColor(UiTheme.BORDER);
        table.setSelectionBackground(UiTheme.ACCENT_DARK);
        table.setSelectionForeground(Color.WHITE);
        table.setDefaultRenderer(Object.class, new SearchRenderer());
        table.getColumnModel().getColumn(0).setPreferredWidth(200);
        table.getColumnModel().getColumn(1).setPreferredWidth(80);
        table.getColumnModel().getColumn(2).setPreferredWidth(130);
        table.getColumnModel().getColumn(3).setPreferredWidth(100);
        table.getColumnModel().getColumn(4).setPreferredWidth(330);
        // Per-row Download button column.
        TableColumn downloadColumn = table.getColumnModel().getColumn(5);
        downloadColumn.setMinWidth(90);
        downloadColumn.setMaxWidth(110);
        downloadColumn.setCellRenderer(new DownloadButtonRenderer());
        downloadColumn.setCellEditor(new DownloadButtonEditor());
        table.getSelectionModel().addListSelectionListener(new ListSelectionListener() {
            @Override
            public void valueChanged(ListSelectionEvent e) {
                if (!e.getValueIsAdjusting()) {
                    loadDetailsForSelected();
                }
            }
        });

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.getViewport().setBackground(UiTheme.FIELD);

        // ── Details panel ──────────────────────────────────────────────────────
        JPanel detailCard = UiTheme.card("Mod details");
        detailCard.setLayout(new BorderLayout(8, 8));
        detailTitle.setFont(detailTitle.getFont().deriveFont(Font.BOLD, 14f));
        detailTitle.setForeground(UiTheme.TEXT);
        detailDesc.setEditable(false);
        detailDesc.setOpaque(false);
        detailDesc.setForeground(UiTheme.MUTED);
        detailDesc.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        detailDesc.setLineWrap(true);
        detailDesc.setWrapStyleWord(true);

        JScrollPane bodyScroll = new JScrollPane(detailBody);
        bodyScroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER, 1, true));
        bodyScroll.setPreferredSize(new Dimension(600, 110));
        detailBody.setEditable(false);
        detailBody.setOpaque(false);
        detailBody.setBackground(UiTheme.PANEL);
        detailBody.setForeground(UiTheme.TEXT);
        detailBody.setEditorKit(new HTMLEditorKit());
        detailBody.addHyperlinkListener(new HyperlinkListener() {
            @Override
            public void hyperlinkUpdate(HyperlinkEvent e) {
                if (e.getEventType() == HyperlinkEvent.EventType.ACTIVATED) {
                    try {
                        java.awt.Desktop.getDesktop().browse(e.getURL().toURI());
                    } catch (Exception ignored) {}
                }
            }
        });

        downloadButton.setEnabled(false);
        downloadButton.addActionListener(this::downloadSelected);
        downloadProgress.setStringPainted(false);
        downloadProgress.setVisible(false);
        openFolderButton.addActionListener(e -> openModsFolder());

        JPanel downloadBar = new JPanel(new BorderLayout(6, 0));
        downloadBar.setOpaque(false);
        downloadBar.add(versionCombo2, BorderLayout.WEST);
        downloadBar.add(downloadButton, BorderLayout.CENTER);
        JPanel progressPanel = new JPanel(new BorderLayout(4, 0));
        progressPanel.setOpaque(false);
        progressPanel.add(downloadProgressLabel, BorderLayout.NORTH);
        progressPanel.add(downloadProgress, BorderLayout.SOUTH);
        downloadBar.add(progressPanel, BorderLayout.EAST);
        downloadBar.add(openFolderButton, BorderLayout.AFTER_LINE_ENDS);

        JPanel detailTop = new JPanel(new BorderLayout(8, 4));
        detailTop.setOpaque(false);
        detailTop.add(detailTitle, BorderLayout.NORTH);
        detailTop.add(detailDesc, BorderLayout.CENTER);

        JPanel detailBottom = new JPanel(new BorderLayout(0, 6));
        detailBottom.setOpaque(false);
        detailBottom.add(downloadBar, BorderLayout.NORTH);
        detailBottom.add(bodyScroll, BorderLayout.CENTER);

        detailCard.add(detailTop, BorderLayout.NORTH);
        detailCard.add(detailBottom, BorderLayout.CENTER);

        // ── Layout ─────────────────────────────────────────────────────────────
        JPanel topSection = new JPanel(new BorderLayout(8, 8));
        topSection.setOpaque(false);
        topSection.add(searchPanel, BorderLayout.NORTH);
        topSection.add(scroll, BorderLayout.CENTER);
        JPanel southRow = new JPanel(new BorderLayout(8, 0));
        southRow.setOpaque(false);
        southRow.add(statusLabel, BorderLayout.WEST);
        southRow.add(targetLabel, BorderLayout.EAST);
        topSection.add(southRow, BorderLayout.SOUTH);

        add(topSection, BorderLayout.CENTER);
        add(detailCard, BorderLayout.SOUTH);
    }

    /** Points the browser at an instance: preselects its version and loader, and targets its mods folder. */
    public void setInstance(String instanceName) {
        currentInstance.set(instanceName);
        versionCombo.removeAllItems();
        versionCombo.addItem("");
        if (instanceName == null || instanceName.isBlank()) {
            loaderCombo.setSelectedItem("");
            currentModsDir = null;
            targetLabel.setText("No instance selected — pick a version and loader on the Launch tab.");
            return;
        }
        int dash = instanceName.lastIndexOf('-');
        String version = dash > 0 ? instanceName.substring(0, dash) : instanceName;
        String family = dash > 0 ? instanceName.substring(dash + 1) : "";
        versionCombo.addItem(version);
        versionCombo.setSelectedItem(version);
        String loaderFilter = switch (family) {
            case "fabric", "forge", "neoforge", "quilt" -> family;
            default -> "";
        };
        loaderCombo.setSelectedItem(loaderFilter);
        currentModsDir = instancesDir.resolve(instanceName).resolve("mods");
        targetLabel.setText("Downloads go to: " + currentModsDir);
    }

    // ─── Search ───────────────────────────────────────────────────────────────

    private void doSearch() {
        String rawQuery = searchField.getText().trim();
        if (rawQuery.isBlank()) {
            hits = List.of();
            model.setHits(List.of(), "");
            statusLabel.setText("Enter a search term to browse Modrinth mods");
            return;
        }
        final String query = rawQuery;
        String rawGameVersion = (String) versionCombo.getSelectedItem();
        final String gameVersion = (rawGameVersion == null || rawGameVersion.isBlank()) ? null : rawGameVersion;
        String rawLoader = (String) loaderCombo.getSelectedItem();
        final String loader = (rawLoader == null || rawLoader.isBlank()) ? null : rawLoader;

        if (searchWorker != null && !searchWorker.isDone()) {
            searchWorker.cancel(true);
        }
        statusLabel.setText("Searching Modrinth for \"" + query + "\"…");
        searchWorker = new SwingWorker<>() {
            @Override
            protected List<ModrinthApi.SearchHit> doInBackground() throws Exception {
                return ModrinthApi.search(query, gameVersion, loader, 40, 0);
            }

            @Override
            protected void done() {
                if (isCancelled()) return;
                try {
                    hits = get();
                    model.setHits(hits, query);
                    String msg = hits.isEmpty()
                            ? "No results for \"" + query + "\" on Modrinth"
                            : hits.size() + " result" + (hits.size() == 1 ? "" : "s") + " for \"" + query + "\"";
                    statusLabel.setText(msg);
                } catch (Exception e) {
                    hits = List.of();
                    model.setHits(List.of(), query);
                    statusLabel.setText("Search failed: " + e.getMessage());
                }
            }
        };
        searchWorker.execute();
    }

    // ─── Details ───────────────────────────────────────────────────────────────

    private void loadDetailsForSelected() {
        int row = table.getSelectedRow();
        if (row < 0) return;
        ModrinthApi.SearchHit hit = model.hitAt(table.convertRowIndexToModel(row));
        if (hit == null) return;

        if (detailWorker != null && !detailWorker.isDone()) {
            detailWorker.cancel(true);
        }
        detailTitle.setText(hit.title());
        detailDesc.setText(hit.description());
        detailBody.setText("");
        versionCombo2.removeAllItems();
        downloadButton.setEnabled(false);

        detailWorker = new SwingWorker<>() {
            @Override
            protected ModrinthApi.ModDetails doInBackground() {
                return ModrinthApi.mod(hit.id());
            }

            @Override
            protected void done() {
                if (isCancelled()) return;
                try {
                    ModrinthApi.ModDetails mod = get();
                    if (mod == null) return;
                    SwingUtilities.invokeLater(() -> {
                        String body = mod.body();
                        if (body == null || body.isBlank()) {
                            detailBody.setText("<html><body><p style='color:#888'>No additional description.</p></body></html>");
                        } else {
                            String cleaned = body
                                    // Only relative URLs are rebased; absolute links (github.com, ...)
                                    // must keep their target and protocol-relative "//host" needs https.
                                    .replace(" href=\"//", " href=\"https://")
                                    .replace(" href=\"/", " target=\"_blank\" href=\"https://modrinth.com/")
                                    .replace("src=\"//", "src=\"https://")
                                    .replace("src=\"/", "src=\"https://modrinth.com/");
                            detailBody.setText("<html><body style='background:#1e1e2e;color:#c0c0c0;padding:8px'>" + cleaned + "</body></html>");
                        }
                        loadVersions(hit.id());
                    });
                } catch (Exception ignored) {}
            }
        };
        detailWorker.execute();
    }

    private void loadVersions(String projectId) {
        String rawGameVersion = (String) versionCombo.getSelectedItem();
        final String gameVersion = (rawGameVersion == null || rawGameVersion.isBlank()) ? null : rawGameVersion;
        String rawLoader = (String) loaderCombo.getSelectedItem();
        final String loader = (rawLoader == null || rawLoader.isBlank()) ? null : rawLoader;

        SwingWorker<List<ModrinthApi.VersionSummary>, Void> vWorker = new SwingWorker<>() {
            @Override
            protected List<ModrinthApi.VersionSummary> doInBackground() {
                return ModrinthApi.versions(projectId, gameVersion, loader);
            }

            @Override
            protected void done() {
                if (isCancelled()) return;
                try {
                    List<ModrinthApi.VersionSummary> vers = get();
                    versionCombo2.removeAllItems();
                    for (ModrinthApi.VersionSummary v : vers) {
                        versionCombo2.addItem(v);
                    }
                    if (!vers.isEmpty()) {
                        versionCombo2.setSelectedIndex(0);
                        downloadButton.setEnabled(true);
                    }
                } catch (Exception ignored) {}
            }
        };
        vWorker.execute();
    }

    // ─── Download ───────────────────────────────────────────────────────────────

    private boolean isDownloading() {
        return downloadWorker != null && !downloadWorker.isDone();
    }

    /** Downloads the newest version matching the current filters, for a row's Download button. */
    private void downloadLatest(int modelRow) {
        ModrinthApi.SearchHit hit = model.hitAt(modelRow);
        if (hit == null) {
            return;
        }
        if (isDownloading()) {
            JOptionPane.showMessageDialog(this, "A download is already in progress.",
                    "Busy", JOptionPane.WARNING_MESSAGE);
            return;
        }
        if (currentModsDir == null) {
            JOptionPane.showMessageDialog(this,
                    "No instance is selected. Pick a version and loader on the Launch tab first.",
                    "No instance", JOptionPane.WARNING_MESSAGE);
            return;
        }
        statusLabel.setText("Looking up the latest version of " + hit.title() + "…");
        String rawGameVersion = (String) versionCombo.getSelectedItem();
        final String gameVersion = (rawGameVersion == null || rawGameVersion.isBlank()) ? null : rawGameVersion;
        String rawLoader = (String) loaderCombo.getSelectedItem();
        final String loader = (rawLoader == null || rawLoader.isBlank()) ? null : rawLoader;
        new SwingWorker<List<ModrinthApi.VersionSummary>, Void>() {
            @Override
            protected List<ModrinthApi.VersionSummary> doInBackground() {
                return ModrinthApi.versions(hit.id(), gameVersion, loader);
            }

            @Override
            protected void done() {
                try {
                    List<ModrinthApi.VersionSummary> vers = get();
                    if (vers.isEmpty()) {
                        statusLabel.setText("No version of " + hit.title()
                                + " matches the selected version/loader filters.");
                        return;
                    }
                    startDownload(vers.get(0));
                } catch (Exception ex) {
                    statusLabel.setText("Could not look up versions: " + ex.getMessage());
                }
            }
        }.execute();
    }

    /** Shared download machinery: shows progress in the detail card and status area. */
    private void startDownload(ModrinthApi.VersionSummary version) {
        if (currentModsDir == null) {
            JOptionPane.showMessageDialog(this,
                    "No instance is selected. Switch to the Launch tab and choose a version.",
                    "No instance", JOptionPane.WARNING_MESSAGE);
            return;
        }
        try {
            Files.createDirectories(currentModsDir);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Cannot create mods directory: " + ex.getMessage(),
                    "I/O Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        downloadButton.setEnabled(false);
        downloadProgress.setVisible(true);
        Path targetDir = currentModsDir;
        String fileName = version.fileName();
        downloadProgressLabel.setText("Downloading " + fileName + "…");
        downloadProgressLabel.setForeground(UiTheme.ACCENT);
        downloadProgress.setValue(0);

        Consumer<Long> progressConsumer = bytes -> SwingUtilities.invokeLater(() -> {
            downloadProgressLabel.setText("Downloading " + fileName + " — " + formatBytes(bytes));
        });

        downloadWorker = new SwingWorker<>() {
            @Override
            protected Void doInBackground() throws Exception {
                ModrinthApi.downloadVersion(version, targetDir, progressConsumer, () -> isCancelled());
                return null;
            }

            @Override
            protected void done() {
                downloadProgress.setVisible(false);
                downloadButton.setEnabled(true);
                if (isCancelled()) {
                    downloadProgressLabel.setText("Download cancelled");
                    return;
                }
                try {
                    get();
                    downloadProgressLabel.setText("Downloaded " + fileName + " to " + targetDir);
                    downloadProgressLabel.setForeground(UiTheme.SUCCESS);
                    table.repaint();
                } catch (Exception ex) {
                    downloadProgressLabel.setText("Download failed: " + ex.getMessage());
                    downloadProgressLabel.setForeground(UiTheme.DANGER_HOVER);
                    table.repaint();
                    JOptionPane.showMessageDialog(ModrinthBrowser.this,
                            "Download failed: " + ex.getMessage(),
                            "Download error", JOptionPane.ERROR_MESSAGE);
                }
            }
        };
        downloadWorker.execute();
    }

    /** Downloads the exact version picked in the details card. */
    private void downloadSelected(ActionEvent e) {
        if (isDownloading()) {
            return;
        }
        ModrinthApi.VersionSummary version = (ModrinthApi.VersionSummary) versionCombo2.getSelectedItem();
        if (version == null) {
            return;
        }
        startDownload(version);
    }

    private void openModsFolder() {
        if (currentModsDir == null) return;
        try {
            Files.createDirectories(currentModsDir);
            ModManager.openFolder(currentModsDir);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this,
                    "Cannot open mods folder: " + ex.getMessage(),
                    "I/O Error", JOptionPane.ERROR_MESSAGE);
        }
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024));
        return String.format("%.2f GB", bytes / (1024.0 * 1024 * 1024));
    }

    // ─── Table model ─────────────────────────────────────────────────────────

    /** Renders the per-row Download button. */
    private final class DownloadButtonRenderer implements TableCellRenderer {
        private final JButton button = new JButton("Download");

        @Override
        public Component getTableCellRendererComponent(JTable t, Object value, boolean selected,
                                                       boolean focused, int row, int column) {
            button.setEnabled(currentModsDir != null && !isDownloading());
            button.setFont(button.getFont().deriveFont(Font.PLAIN, 11f));
            return button;
        }
    }

    /** Click handler for the per-row Download button. */
    private final class DownloadButtonEditor extends AbstractCellEditor implements TableCellEditor {
        private final JButton button = new JButton("Download");
        private int modelRow = -1;

        DownloadButtonEditor() {
            button.setFont(button.getFont().deriveFont(Font.PLAIN, 11f));
            button.addActionListener(e -> {
                int row = modelRow;
                modelRow = -1;
                fireEditingStopped();
                if (row >= 0) {
                    downloadLatest(row);
                }
            });
        }

        @Override
        public Component getTableCellEditorComponent(JTable t, Object value, boolean selected,
                                                     int viewRow, int column) {
            modelRow = t.convertRowIndexToModel(viewRow);
            return button;
        }

        @Override
        public Object getCellEditorValue() {
            return "";
        }
    }

    private final class SearchTableModel extends AbstractTableModel {
        private List<ModrinthApi.SearchHit> all = List.of();
        private List<ModrinthApi.SearchHit> visible = List.of();
        private String filter = "";

        void setHits(List<ModrinthApi.SearchHit> hits, String filter) {
            this.filter = filter;
            all = hits == null ? List.of() : List.copyOf(hits);
            applyFilter();
        }

        private void applyFilter() {
            String q = filter.trim().toLowerCase(Locale.ROOT);
            if (q.isEmpty()) {
                visible = all;
            } else {
                List<ModrinthApi.SearchHit> matches = new ArrayList<>();
                for (ModrinthApi.SearchHit h : all) {
                    if (h.title().toLowerCase(Locale.ROOT).contains(q)
                            || h.description().toLowerCase(Locale.ROOT).contains(q)
                            || String.join(" ", h.categories()).toLowerCase(Locale.ROOT).contains(q)) {
                        matches.add(h);
                    }
                }
                visible = matches;
            }
            fireTableDataChanged();
        }

        ModrinthApi.SearchHit hitAt(int modelRow) {
            return modelRow >= 0 && modelRow < visible.size() ? visible.get(modelRow) : null;
        }

        @Override public int getRowCount() { return visible.size(); }
        @Override public int getColumnCount() { return SEARCH_COLS.length; }
        @Override public String getColumnName(int c) { return SEARCH_COLS[c]; }
        @Override public boolean isCellEditable(int r, int c) { return c == 5; }

        @Override
        public Object getValueAt(int row, int col) {
            ModrinthApi.SearchHit h = visible.get(row);
            return switch (col) {
                case 0 -> h.title();
                case 1 -> formatDownloads(h.downloads());
                case 2 -> h.gameVersions() != null && h.gameVersions().size() <= 3
                        ? String.join(", ", h.gameVersions())
                        : (h.gameVersions() == null || h.gameVersions().isEmpty()
                        ? "" : h.gameVersions().get(0) + " +" + (h.gameVersions().size() - 1));
                case 3 -> h.categories() != null ? String.join(", ", h.categories()) : "";
                case 5 -> "";
                default -> h.description();
            };
        }

        private static String formatDownloads(long d) {
            if (d >= 1_000_000) return String.format("%.1fM", d / 1_000_000.0);
            if (d >= 1_000) return String.format("%.1fK", d / 1_000.0);
            return String.valueOf(d);
        }
    }

    private final class SearchRenderer extends DefaultTableCellRenderer {
        @Override
        public Component getTableCellRendererComponent(JTable t, Object val, boolean sel,
                                                        boolean focus, int row, int col) {
            Component c = super.getTableCellRendererComponent(t, val, sel, focus, row, col);
            if (sel) {
                c.setBackground(UiTheme.ACCENT_DARK);
                c.setForeground(Color.WHITE);
            } else {
                c.setBackground(row % 2 == 0 ? UiTheme.FIELD : new Color(0x17171D));
                c.setForeground(UiTheme.TEXT);
            }
            setFont(getFont().deriveFont(col == 0 ? Font.BOLD : Font.PLAIN));
            setToolTipText(val == null ? null : val.toString());
            return c;
        }
    }
}
