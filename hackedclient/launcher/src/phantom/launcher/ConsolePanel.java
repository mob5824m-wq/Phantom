package phantom.launcher;

import javax.swing.BorderFactory;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTextPane;
import javax.swing.SwingUtilities;
import javax.swing.text.AttributeSet;
import javax.swing.text.BadLocationException;
import javax.swing.text.SimpleAttributeSet;
import javax.swing.text.StyleConstants;
import javax.swing.text.StyledDocument;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;

/** Live, colour-coded game output. Safe to append from process threads. */
public final class ConsolePanel extends JPanel {
    public enum Kind {
        INFO(new Color(0xD6D9E0)),
        ERROR(new Color(0xFF6B6B)),
        WARN(new Color(0xFFD166)),
        SUCCESS(new Color(0x67E6AE)),
        SYSTEM(new Color(0x7AA2F7));

        private final Color color;

        Kind(Color color) {
            this.color = color;
        }
    }

    private static final int MAX_PARAGRAPHS = 3000;

    private final JTextPane pane = new JTextPane();
    private final StyledDocument document;
    private final AttributeSet[] attributes = new AttributeSet[Kind.values().length];

    public ConsolePanel() {
        setLayout(new BorderLayout());
        setBackground(UiTheme.PANEL);
        setBorder(BorderFactory.createEmptyBorder(8, 8, 8, 8));

        pane.setEditable(false);
        pane.setOpaque(true);
        pane.setBackground(new Color(0x111216));
        pane.setForeground(Kind.INFO.color);
        pane.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        pane.setCaretColor(new Color(0x7AA2F7));
        document = pane.getStyledDocument();
        for (Kind kind : Kind.values()) {
            SimpleAttributeSet set = new SimpleAttributeSet();
            StyleConstants.setForeground(set, kind.color);
            StyleConstants.setFontFamily(set, Font.MONOSPACED);
            StyleConstants.setFontSize(set, 12);
            attributes[kind.ordinal()] = set;
        }
        JScrollPane scroll = new JScrollPane(pane);
        scroll.setBorder(BorderFactory.createLineBorder(UiTheme.BORDER));
        scroll.getViewport().setBackground(new Color(0x111216));
        add(scroll, BorderLayout.CENTER);
        append("Phantom Launcher console ready.", Kind.SYSTEM);
    }

    public void append(String line, Kind kind) {
        if (line == null) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            try {
                document.insertString(document.getLength(), line + "\n", attributes[kind.ordinal()]);
                trim();
                pane.setCaretPosition(document.getLength());
            } catch (BadLocationException ignored) {
                // Cannot append after the document changed concurrently; ignore this line.
            }
        });
    }

    public void appendSystem(String line) {
        append(line, Kind.SYSTEM);
    }

    public void appendError(String line) {
        append(line, Kind.ERROR);
    }

    public void clear() {
        SwingUtilities.invokeLater(() -> {
            try {
                document.remove(0, document.getLength());
            } catch (BadLocationException ignored) {
                // Empty document.
            }
        });
    }

    public String text() {
        try {
            return document.getText(0, document.getLength());
        } catch (BadLocationException e) {
            return "";
        }
    }

    private void trim() {
        int paragraphs = document.getDefaultRootElement().getElementCount();
        if (paragraphs > MAX_PARAGRAPHS) {
            int removeTo = document.getDefaultRootElement().getElement(paragraphs - MAX_PARAGRAPHS).getStartOffset();
            try {
                document.remove(0, removeTo);
            } catch (BadLocationException ignored) {
                // Leave the console as-is.
            }
        }
    }
}
