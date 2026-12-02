package texteditor.ui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.IOException;
import javax.swing.JComponent;
import javax.swing.JViewport;
import javax.swing.Scrollable;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import texteditor.core.Editor;
import texteditor.core.buffer.CharReader;
import texteditor.core.buffer.TextBuffer;
import texteditor.core.search.Search;

/**
 * The text area, drawn by hand from our buffer. Only the visible lines are
 * read: one {@code lineStart} call for the first visible line, then one
 * sequential reader through the rest. The document never lives in a Swing
 * text component.
 */
@SuppressWarnings("serial") // Swing components are never serialized here
final class EditorView extends JComponent implements Scrollable {

    private static final int PAD = 6;
    private static final int TAB_WIDTH = 4;
    private static final Color BACKGROUND = Color.WHITE;
    private static final Color TEXT = new Color(0x1F2328);
    private static final Color SELECTION = new Color(0xB4D5FE);
    private static final Color MATCH = new Color(0xFFF0A0);
    private static final Color CURRENT_MATCH = new Color(0xFFB454);
    private static final Color CARET = new Color(0x1F2328);
    private static final int MENU = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    private static final boolean MAC = MENU == InputEvent.META_DOWN_MASK;

    private final Editor editor;
    private final EditorWindow window;
    private final int lineHeight;
    private final int charWidth;
    private final int ascent;
    private int widestColumns = 80; // widest line seen so far, for the horizontal scroll range

    EditorView(Editor editor, EditorWindow window) {
        this.editor = editor;
        this.window = window;
        setFont(new Font(Font.MONOSPACED, Font.PLAIN, 14));
        FontMetrics metrics = getFontMetrics(getFont());
        lineHeight = metrics.getHeight();
        charWidth = metrics.charWidth('m');
        ascent = metrics.getAscent();
        setOpaque(true);
        setFocusable(true);
        setFocusTraversalKeysEnabled(false); // Tab is text, not focus traversal
        addKeyListener(new Keys());
        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                editor.moveTo(positionAt(e.getX(), e.getY()), e.isShiftDown());
                window.commandDone(false);
            }
        });
    }

    /** Called after a new document was loaded. */
    void documentReplaced() {
        widestColumns = 80;
    }

    // ---- geometry

    private static int nextColumn(int column, char c) {
        return c == '\t' ? (column / TAB_WIDTH + 1) * TAB_WIDTH : column + 1;
    }

    /** Visual column of each character of a line (tabs expanded), with one extra entry for the line end. */
    private static int[] columns(String line) {
        int[] columns = new int[line.length() + 1];
        int column = 0;
        for (int i = 0; i < line.length(); i++) {
            columns[i] = column;
            column = nextColumn(column, line.charAt(i));
        }
        columns[line.length()] = column;
        return columns;
    }

    private static String expandTabs(String line, int[] columns) {
        if (line.indexOf('\t') < 0) {
            return line;
        }
        StringBuilder out = new StringBuilder(columns[line.length()]);
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '\t') {
                out.append(" ".repeat(columns[i + 1] - columns[i]));
            } else {
                out.append(c);
            }
        }
        return out.toString();
    }

    private int positionAt(int x, int y) {
        TextBuffer buffer = editor.buffer();
        int line = Math.max(0, Math.min(buffer.lineCount() - 1, (y - PAD) / lineHeight));
        int start = buffer.lineStart(line);
        String text = buffer.substring(start, buffer.lineEnd(line));
        double target = (x - PAD) / (double) charWidth;
        int column = 0;
        for (int i = 0; i < text.length(); i++) {
            int next = nextColumn(column, text.charAt(i));
            if (target < (column + next) / 2.0) {
                return start + i;
            }
            column = next;
        }
        return start + text.length();
    }

    /** Scrolls so that the cursor is visible. */
    void scrollToCaret() {
        TextBuffer buffer = editor.buffer();
        int cursor = editor.cursor();
        int line = buffer.lineOf(cursor);
        int start = buffer.lineStart(line);
        String before = buffer.substring(start, cursor);
        int column = columns(before)[before.length()];
        if (column + 2 > widestColumns) {
            widestColumns = column + 2;
            revalidate();
        }
        scrollRectToVisible(new Rectangle(PAD + (column - 2) * charWidth, PAD + line * lineHeight,
                4 * charWidth, lineHeight));
    }

    private int pageLines() {
        return Math.max(1, getVisibleRect().height / lineHeight - 1);
    }

    @Override
    public Dimension getPreferredSize() {
        return new Dimension(2 * PAD + widestColumns * charWidth,
                2 * PAD + editor.buffer().lineCount() * lineHeight);
    }

    // ---- painting

    @Override
    protected void paintComponent(Graphics graphics) {
        Graphics2D g = (Graphics2D) graphics.create();
        try {
            paintText(g);
        } finally {
            g.dispose();
        }
    }

    private void paintText(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        Rectangle clip = g.getClipBounds();
        if (clip == null) {
            clip = new Rectangle(0, 0, getWidth(), getHeight());
        }
        g.setColor(BACKGROUND);
        g.fillRect(clip.x, clip.y, clip.width, clip.height);

        TextBuffer buffer = editor.buffer();
        int first = Math.max(0, (clip.y - PAD) / lineHeight);
        int last = Math.min(buffer.lineCount() - 1, (clip.y + clip.height - PAD) / lineHeight);
        if (first > last) {
            return;
        }

        // Read the visible lines: one lineStart lookup, then one reader front to back.
        int count = last - first + 1;
        int[] starts = new int[count];
        String[] lines = new String[count];
        int[][] columns = new int[count][];
        CharReader reader = buffer.reader(buffer.lineStart(first));
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < count; i++) {
            starts[i] = reader.position();
            line.setLength(0);
            while (reader.hasNext()) {
                char c = reader.next();
                if (c == '\n') {
                    break;
                }
                line.append(c);
            }
            lines[i] = line.toString();
            columns[i] = columns(lines[i]);
        }
        int visibleEnd = starts[count - 1] + lines[count - 1].length();

        // Match highlights, then the selection on top (unless the selection is the current match).
        Search search = editor.search();
        int m = search.queryLength();
        int current = m > 0 ? editor.currentMatch() - 1 : -1;
        if (m > 0) {
            int k = search.count();
            for (int i = search.indexAtOrAfter(Math.max(0, starts[0] - m + 1)); i < k; i++) {
                int p = search.position(i);
                if (p > visibleEnd) {
                    break;
                }
                fillSpan(g, first, starts, lines, columns, p, p + m, i == current ? CURRENT_MATCH : MATCH);
            }
        }
        if (editor.hasSelection() && current < 0) {
            fillSpan(g, first, starts, lines, columns, editor.selectionStart(), editor.selectionEnd(), SELECTION);
        }

        // Text, only the columns inside the clip.
        g.setColor(TEXT);
        g.setFont(getFont());
        int firstColumn = Math.max(0, (clip.x - PAD) / charWidth - 1);
        int lastColumn = (clip.x + clip.width - PAD) / charWidth + 2;
        int widest = widestColumns;
        for (int i = 0; i < count; i++) {
            String visual = expandTabs(lines[i], columns[i]);
            widest = Math.max(widest, visual.length() + 2);
            int to = Math.min(visual.length(), lastColumn);
            if (firstColumn < to) {
                g.drawString(visual.substring(firstColumn, to), PAD + firstColumn * charWidth,
                        PAD + (first + i) * lineHeight + ascent);
            }
        }
        if (widest > widestColumns) {
            widestColumns = widest;
            SwingUtilities.invokeLater(this::revalidate);
        }

        // Caret.
        int cursor = editor.cursor();
        int caretLine = buffer.lineOf(cursor);
        if (caretLine >= first && caretLine <= last) {
            int i = caretLine - first;
            int x = PAD + columns[i][cursor - starts[i]] * charWidth;
            g.setColor(CARET);
            g.fillRect(x - 1, PAD + caretLine * lineHeight, 2, lineHeight);
        }
    }

    /** Fills the background of the characters in [from, to) on the visible lines. */
    private void fillSpan(Graphics2D g, int first, int[] starts, String[] lines, int[][] columns,
                          int from, int to, Color color) {
        g.setColor(color);
        for (int i = 0; i < starts.length; i++) {
            int lineStart = starts[i];
            int lineEnd = lineStart + lines[i].length();
            if (to <= lineStart || from > lineEnd) {
                continue;
            }
            int a = Math.max(from, lineStart) - lineStart;
            int b = Math.min(to, lineEnd) - lineStart;
            int x1 = PAD + columns[i][a] * charWidth;
            int x2 = PAD + columns[i][b] * charWidth;
            if (to > lineEnd) {
                x2 += charWidth / 2; // the span includes the line break
            }
            if (x2 > x1) {
                g.fillRect(x1, PAD + (first + i) * lineHeight, x2 - x1, lineHeight);
            }
        }
    }

    // ---- keyboard

    private final class Keys extends KeyAdapter {

        @Override
        public void keyPressed(KeyEvent e) {
            boolean shift = e.isShiftDown();
            boolean menu = (e.getModifiersEx() & MENU) != 0;
            boolean textChanged = false;
            switch (e.getKeyCode()) {
                case KeyEvent.VK_LEFT -> {
                    if (menu && MAC) {
                        editor.moveLineStart(shift);
                    } else {
                        editor.moveLeft(shift);
                    }
                }
                case KeyEvent.VK_RIGHT -> {
                    if (menu && MAC) {
                        editor.moveLineEnd(shift);
                    } else {
                        editor.moveRight(shift);
                    }
                }
                case KeyEvent.VK_UP -> {
                    if (menu && MAC) {
                        editor.moveDocumentStart(shift);
                    } else {
                        editor.moveLines(-1, shift);
                    }
                }
                case KeyEvent.VK_DOWN -> {
                    if (menu && MAC) {
                        editor.moveDocumentEnd(shift);
                    } else {
                        editor.moveLines(1, shift);
                    }
                }
                case KeyEvent.VK_HOME -> {
                    if (menu) {
                        editor.moveDocumentStart(shift);
                    } else {
                        editor.moveLineStart(shift);
                    }
                }
                case KeyEvent.VK_END -> {
                    if (menu) {
                        editor.moveDocumentEnd(shift);
                    } else {
                        editor.moveLineEnd(shift);
                    }
                }
                case KeyEvent.VK_PAGE_UP -> editor.moveLines(-pageLines(), shift);
                case KeyEvent.VK_PAGE_DOWN -> editor.moveLines(pageLines(), shift);
                case KeyEvent.VK_BACK_SPACE -> {
                    editor.backspace();
                    textChanged = true;
                }
                case KeyEvent.VK_DELETE -> {
                    editor.deleteForward();
                    textChanged = true;
                }
                case KeyEvent.VK_Z -> {
                    if (!menu) {
                        return;
                    }
                    if (shift) {
                        editor.redo();
                    } else {
                        editor.undo();
                    }
                    textChanged = true;
                }
                case KeyEvent.VK_Y -> {
                    if (!menu) {
                        return;
                    }
                    editor.redo();
                    textChanged = true;
                }
                case KeyEvent.VK_V -> {
                    if (!menu) {
                        return;
                    }
                    paste();
                    textChanged = true;
                }
                case KeyEvent.VK_X -> {
                    if (!menu) {
                        return;
                    }
                    copy();
                    editor.deleteSelection();
                    textChanged = true;
                }
                case KeyEvent.VK_C -> {
                    if (!menu) {
                        return;
                    }
                    copy();
                }
                case KeyEvent.VK_A -> {
                    if (!menu) {
                        return;
                    }
                    editor.selectAll();
                }
                default -> {
                    return; // not ours: typed characters arrive in keyTyped, Ctrl+F/O go to the window
                }
            }
            e.consume();
            window.commandDone(textChanged);
        }

        @Override
        public void keyTyped(KeyEvent e) {
            if (e.isControlDown() || e.isMetaDown()) {
                return;
            }
            char c = e.getKeyChar();
            if (c == '\r') {
                c = '\n';
            }
            if (c == KeyEvent.CHAR_UNDEFINED || c == 127 || (c < ' ' && c != '\n' && c != '\t')) {
                return; // Backspace, Delete, Escape and other control characters
            }
            e.consume();
            editor.type(c);
            window.commandDone(true);
        }
    }

    private void paste() {
        try {
            Object data = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            if (data instanceof String text) {
                editor.insert(text);
            }
        } catch (UnsupportedFlavorException | IOException | IllegalStateException ignored) {
            // clipboard empty, busy or not text: nothing to paste
        }
    }

    private void copy() {
        if (editor.hasSelection()) {
            StringSelection selection = new StringSelection(editor.selectedText());
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
        }
    }

    // ---- Scrollable

    @Override
    public Dimension getPreferredScrollableViewportSize() {
        return new Dimension(2 * PAD + 90 * charWidth, 2 * PAD + 32 * lineHeight);
    }

    @Override
    public int getScrollableUnitIncrement(Rectangle visible, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL ? lineHeight : 4 * charWidth;
    }

    @Override
    public int getScrollableBlockIncrement(Rectangle visible, int orientation, int direction) {
        return orientation == SwingConstants.VERTICAL
                ? Math.max(lineHeight, visible.height - lineHeight)
                : Math.max(charWidth, visible.width - 4 * charWidth);
    }

    @Override
    public boolean getScrollableTracksViewportWidth() {
        return getParent() instanceof JViewport viewport && viewport.getWidth() > getPreferredSize().width;
    }

    @Override
    public boolean getScrollableTracksViewportHeight() {
        return getParent() instanceof JViewport viewport && viewport.getHeight() > getPreferredSize().height;
    }
}
