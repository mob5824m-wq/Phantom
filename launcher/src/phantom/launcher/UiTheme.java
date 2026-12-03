package phantom.launcher;

import javax.swing.BorderFactory;
import javax.swing.ButtonModel;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import javax.swing.UIManager;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.GradientPaint;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;

/** Manually built dark, FlatLaf-inspired theme and branded components. */
public final class UiTheme {
    public static final Color BG = new Color(0x131318);
    public static final Color PANEL = new Color(0x1C1C22);
    public static final Color PANEL_ALT = new Color(0x24242C);
    public static final Color FIELD = new Color(0x111116);
    public static final Color BORDER = new Color(0x33333D);
    public static final Color ACCENT = new Color(0x7AA2F7);
    public static final Color ACCENT_DARK = new Color(0x4B6FBF);
    public static final Color TEXT = new Color(0xE6E8EE);
    public static final Color MUTED = new Color(0x9A9EAC);
    public static final Color DANGER = new Color(0xB24A54);
    public static final Color DANGER_HOVER = new Color(0xD45D68);
    public static final Color SUCCESS = new Color(0x4E9C7A);

    private UiTheme() {
    }

    public static void install() {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
        } catch (Exception ignored) {
            // The cross-platform look is always available in a full JDK.
        }
        UIManager.put("Panel.background", PANEL);
        UIManager.put("OptionPane.background", PANEL);
        UIManager.put("OptionPane.messageForeground", TEXT);
        UIManager.put("Label.foreground", TEXT);
        UIManager.put("TextField.background", FIELD);
        UIManager.put("TextField.foreground", TEXT);
        UIManager.put("TextField.caretForeground", ACCENT);
        UIManager.put("TextArea.background", FIELD);
        UIManager.put("TextArea.foreground", TEXT);
        UIManager.put("TextPane.background", FIELD);
        UIManager.put("TextPane.foreground", TEXT);
        UIManager.put("PasswordField.background", FIELD);
        UIManager.put("PasswordField.foreground", TEXT);
        UIManager.put("ComboBox.background", FIELD);
        UIManager.put("ComboBox.foreground", TEXT);
        UIManager.put("ComboBox.selectionBackground", ACCENT_DARK);
        UIManager.put("ComboBox.selectionForeground", Color.WHITE);
        UIManager.put("Button.background", PANEL_ALT);
        UIManager.put("Button.foreground", TEXT);
        UIManager.put("Button.border", BorderFactory.createEmptyBorder(8, 12, 8, 12));
        UIManager.put("TabbedPane.background", BG);
        UIManager.put("TabbedPane.foreground", MUTED);
        UIManager.put("TabbedPane.selectedForeground", ACCENT);
        UIManager.put("TabbedPane.contentAreaColor", PANEL);
        UIManager.put("TabbedPane.borderColor", BORDER);
        UIManager.put("Slider.foreground", ACCENT);
        UIManager.put("ProgressBar.foreground", ACCENT);
        UIManager.put("ProgressBar.background", FIELD);
        UIManager.put("ProgressBar.selectionForeground", TEXT);
        UIManager.put("ScrollPane.background", PANEL);
        UIManager.put("Viewport.background", FIELD);
        UIManager.put("ToolTip.background", PANEL_ALT);
        UIManager.put("ToolTip.foreground", TEXT);
        UIManager.put("MenuBar.background", PANEL);
        UIManager.put("Menu.background", PANEL);
        UIManager.put("Menu.foreground", TEXT);
        UIManager.put("MenuItem.background", PANEL);
        UIManager.put("MenuItem.foreground", TEXT);
        UIManager.put("FileChooser.background", PANEL);
        UIManager.put("FileChooser.foreground", TEXT);
    }

    public static JButton button(String text) {
        return new ModernButton(text, ACCENT_DARK, ACCENT);
    }

    public static JButton secondaryButton(String text) {
        return new ModernButton(text, PANEL_ALT, new Color(0x33333F));
    }

    public static JButton dangerButton(String text) {
        return new ModernButton(text, DANGER, DANGER_HOVER);
    }

    public static JPanel card(String title) {
        JPanel panel = new JPanel(new BorderLayout(10, 10));
        panel.setBackground(PANEL);
        panel.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER, 1, true),
                BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        if (title != null && !title.isBlank()) {
            JLabel heading = new JLabel(title);
            heading.setFont(heading.getFont().deriveFont(Font.BOLD, 14f));
            heading.setForeground(ACCENT);
            panel.add(heading, BorderLayout.NORTH);
        }
        return panel;
    }

    public static JLabel mutedLabel(String text) {
        JLabel label = new JLabel(text);
        label.setForeground(MUTED);
        return label;
    }

    public static NavButton navButton(String text) {
        return new NavButton(text);
    }

    public static JLabel chip(String text, Color color) {
        JLabel label = new JLabel(text);
        updateChip(label, text, color);
        return label;
    }

    public static void updateChip(JLabel label, String text, Color color) {
        label.setText(text);
        label.setForeground(color);
        label.setOpaque(true);
        label.setBackground(PANEL_ALT);
        label.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(color, 1, true),
                BorderFactory.createEmptyBorder(4, 9, 4, 9)));
        label.setFont(label.getFont().deriveFont(Font.PLAIN, 11f));
    }

    public static void styleField(JComponent component) {
        component.setBackground(FIELD);
        component.setForeground(TEXT);
        component.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(BORDER),
                BorderFactory.createEmptyBorder(6, 8, 6, 8)));
    }

    /** A rounded, hover-aware button drawn with plain Java2D. */
    private static final class ModernButton extends JButton {
        private final Color base;
        private final Color hover;

        ModernButton(String text, Color base, Color hover) {
            super(text);
            this.base = base;
            this.hover = hover;
            setOpaque(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setForeground(Color.WHITE);
            setFont(getFont().deriveFont(Font.BOLD, 12f));
            setBorder(BorderFactory.createEmptyBorder(9, 16, 9, 16));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    repaint();
                }
            });
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                ButtonModel model = getModel();
                Color fill = !isEnabled() ? new Color(0x3A3A42)
                        : model.isPressed() ? base.darker() : model.isRollover() ? hover : base;
                g.setColor(fill);
                g.fill(new RoundRectangle2D.Float(0, 0, getWidth(), getHeight(), 12, 12));
            } finally {
                g.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    /** Sidebar navigation button with a persistent active state. */
    public static final class NavButton extends JButton {
        private boolean active;

        NavButton(String text) {
            super(text);
            setOpaque(false);
            setContentAreaFilled(false);
            setFocusPainted(false);
            setForeground(TEXT);
            setHorizontalAlignment(SwingConstants.LEFT);
            setFont(getFont().deriveFont(Font.BOLD, 13f));
            setBorder(BorderFactory.createEmptyBorder(11, 14, 11, 14));
            addMouseListener(new MouseAdapter() {
                @Override
                public void mouseEntered(MouseEvent e) {
                    repaint();
                }

                @Override
                public void mouseExited(MouseEvent e) {
                    repaint();
                }
            });
        }

        public void setActive(boolean active) {
            if (this.active != active) {
                this.active = active;
                setForeground(active ? Color.WHITE : TEXT);
                repaint();
            }
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                if (active) {
                    g.setColor(ACCENT_DARK);
                    g.fill(new RoundRectangle2D.Float(1, 1, getWidth() - 2, getHeight() - 2, 10, 10));
                } else if (getModel().isRollover()) {
                    g.setColor(PANEL_ALT);
                    g.fill(new RoundRectangle2D.Float(1, 1, getWidth() - 2, getHeight() - 2, 10, 10));
                }
            } finally {
                g.dispose();
            }
            super.paintComponent(graphics);
        }
    }

    /** Programmatic Phantom Client branding: a glowing ghost and wordmark. */
    public static final class LogoPanel extends JPanel {
        public LogoPanel() {
            setOpaque(false);
            setPreferredSize(new java.awt.Dimension(420, 84));
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            super.paintComponent(graphics);
            Graphics2D g = (Graphics2D) graphics.create();
            try {
                g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                int w = getWidth();
                int h = getHeight();
                g.setPaint(new GradientPaint(0, 0, new Color(0x24243A), w, h, BG));
                g.fill(new RoundRectangle2D.Float(0, 0, w, h, 18, 18));

                float cx = 54;
                float cy = 52;
                g.setPaint(new GradientPaint(cx - 24, cy - 30, ACCENT, cx + 24, cy + 30, new Color(0x9D7BFF)));
                g.fill(new Ellipse2D.Float(cx - 24, cy - 32, 48, 48));
                g.fill(new Arc2D.Float(cx - 24, cy - 2, 48, 52, 180, 180, Arc2D.CHORD));
                g.setColor(FIELD);
                g.fill(new Ellipse2D.Float(cx - 11, cy - 14, 7, 10));
                g.fill(new Ellipse2D.Float(cx + 4, cy - 14, 7, 10));

                FontMetrics titleMetrics = g.getFontMetrics(getFont().deriveFont(Font.BOLD, 28f));
                g.setFont(getFont().deriveFont(Font.BOLD, 28f));
                g.setColor(TEXT);
                g.drawString("PHANTOM", 100, 48);
                g.setFont(getFont().deriveFont(Font.PLAIN, 12f));
                g.setColor(MUTED);
                g.drawString("CLIENT  •  1.21.1 / 26.3 / 1.8.9  •  FABRIC / FORGE / NEOFORGE", 101, 70);

                g.setColor(ACCENT);
                g.setStroke(new BasicStroke(2f));
                g.draw(new RoundRectangle2D.Float(0, 0, w, h, 18, 18));
                if (titleMetrics.stringWidth("PHANTOM") + 110 > w) {
                    // Narrow panels simply clip the wordmark; no layout exception is thrown.
                    g.setColor(PANEL);
                }
            } finally {
                g.dispose();
            }
        }
    }
}
