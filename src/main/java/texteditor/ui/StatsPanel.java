package texteditor.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.SwingConstants;
import texteditor.core.EditStats;
import texteditor.core.Editor;
import texteditor.core.SearchStats;
import texteditor.core.Work;
import texteditor.core.buffer.BufferKind;
import texteditor.core.buffer.TextBuffer;
import texteditor.core.history.History;

/**
 * Picks the buffer implementation and shows the work of the last edit, the
 * last search step, and the size of the history.
 */
@SuppressWarnings("serial") // Swing components are never serialized here
final class StatsPanel extends JPanel {

    private static final Font VALUE_FONT = new Font(Font.MONOSPACED, Font.PLAIN, 12);
    private static final String NONE = "–";

    private final Editor editor;
    private final JComboBox<BufferKind> buffers = new JComboBox<>(BufferKind.values());

    private final JLabel length = value();
    private final JLabel lines = value();
    private final JLabel pieces = value();
    private final JLabel bufferMemory = value();

    private final JLabel editOperation = value();
    private final JLabel editPosition = value();
    private final JLabel editChange = value();
    private final JLabel editTime = value();
    private final JLabel editCopied = value();
    private final JLabel editVisited = value();
    private final JLabel editNodes = value();

    private final JLabel searchOperation = value();
    private final JLabel searchMatches = value();
    private final JLabel searchTime = value();
    private final JLabel searchRead = value();
    private final JLabel searchCompared = value();
    private final JLabel searchNodes = value();
    private final JLabel searchMoved = value();

    private final JLabel undoDepth = value();
    private final JLabel redoDepth = value();
    private final JLabel historyMemory = value();

    StatsPanel(Editor editor, EditorWindow window) {
        this.editor = editor;
        setLayout(new BoxLayout(this, BoxLayout.Y_AXIS));
        setBorder(BorderFactory.createEmptyBorder(8, 12, 8, 12));
        setPreferredSize(new Dimension(270, 10));

        buffers.setSelectedItem(editor.kind());
        buffers.setFocusable(false); // keep the keyboard in the text
        buffers.setAlignmentX(Component.LEFT_ALIGNMENT);
        buffers.setMaximumSize(new Dimension(Integer.MAX_VALUE, buffers.getPreferredSize().height));
        buffers.addActionListener(e -> {
            editor.switchBuffer((BufferKind) buffers.getSelectedItem());
            window.bufferSwitched();
        });

        add(header("Buffer"));
        add(buffers);
        add(row("length", length));
        add(row("lines", lines));
        add(row("pieces", pieces));
        add(row("memory", bufferMemory));

        add(header("Last edit"));
        add(row("operation", editOperation));
        add(row("position", editPosition));
        add(row("removed / added", editChange));
        add(row("time", editTime));
        add(row("chars copied", editCopied));
        add(row("chars visited", editVisited));
        add(row("pieces/nodes visited", editNodes));

        add(header("Search"));
        add(row("operation", searchOperation));
        add(row("matches", searchMatches));
        add(row("time", searchTime));
        add(row("chars read", searchRead));
        add(row("comparisons", searchCompared));
        add(row("nodes visited", searchNodes));
        add(row("matches moved", searchMoved));

        add(header("History"));
        add(row("undo depth", undoDepth));
        add(row("redo depth", redoDepth));
        add(row("memory", historyMemory));
        add(Box.createVerticalGlue());
    }

    private static JLabel value() {
        JLabel label = new JLabel(NONE);
        label.setFont(VALUE_FONT);
        label.setHorizontalAlignment(SwingConstants.RIGHT);
        return label;
    }

    private static JComponent header(String title) {
        JLabel label = new JLabel(title);
        label.setFont(label.getFont().deriveFont(Font.BOLD));
        label.setBorder(BorderFactory.createEmptyBorder(12, 0, 4, 0));
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        return label;
    }

    private static JComponent row(String name, JLabel value) {
        JPanel row = new JPanel(new BorderLayout(8, 0));
        row.setOpaque(false);
        row.add(new JLabel(name), BorderLayout.WEST);
        row.add(value, BorderLayout.EAST);
        row.setAlignmentX(Component.LEFT_ALIGNMENT);
        row.setMaximumSize(new Dimension(Integer.MAX_VALUE, row.getPreferredSize().height));
        return row;
    }

    void refresh() {
        TextBuffer buffer = editor.buffer();
        length.setText(Format.count(buffer.length()));
        lines.setText(Format.count(buffer.lineCount()));
        pieces.setText(buffer.pieceCount() > 0 ? Format.count(buffer.pieceCount()) : NONE);
        bufferMemory.setText(Format.bytes(buffer.memoryBytes()));

        EditStats edit = editor.lastEdit();
        if (edit == null) {
            for (JLabel label : new JLabel[] {editOperation, editPosition, editChange, editTime,
                    editCopied, editVisited, editNodes}) {
                label.setText(NONE);
            }
        } else {
            Work work = edit.work();
            editOperation.setText(edit.operation());
            editPosition.setText(Format.count(edit.position()));
            editChange.setText("-" + Format.count(edit.removed()) + " / +" + Format.count(edit.inserted()));
            editTime.setText(Format.nanos(work.nanos()));
            editCopied.setText(Format.count(work.charsCopied()));
            editVisited.setText(Format.count(work.charsVisited()));
            editNodes.setText(Format.count(work.nodesVisited()));
        }

        SearchStats search = editor.lastSearch();
        if (search == null) {
            for (JLabel label : new JLabel[] {searchOperation, searchMatches, searchTime, searchRead,
                    searchCompared, searchNodes, searchMoved}) {
                label.setText(NONE);
            }
        } else {
            Work work = search.work();
            searchOperation.setText(search.operation());
            searchMatches.setText(Format.count(search.matches()));
            searchTime.setText(Format.nanos(work.nanos()));
            searchRead.setText(Format.count(work.charsVisited()));
            searchCompared.setText(Format.count(work.comparisons()));
            searchNodes.setText(Format.count(work.nodesVisited()));
            searchMoved.setText(Format.count(work.matchesMoved()));
        }

        History history = editor.history();
        undoDepth.setText(Format.count(history.undoDepth()));
        redoDepth.setText(Format.count(history.redoDepth()));
        historyMemory.setText(Format.bytes(history.bytes()));
    }
}
