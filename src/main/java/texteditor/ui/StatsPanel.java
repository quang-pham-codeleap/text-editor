package texteditor.ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;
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
import texteditor.core.buffer.BufferKind;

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

    private final List<Row> rows = new ArrayList<>();

    /** A label and where its text comes from. */
    private record Row(JLabel label, Supplier<String> value) {
    }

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
        addRow("length", () -> Format.count(editor.buffer().length()));
        addRow("lines", () -> Format.count(editor.buffer().lineCount()));
        addRow("pieces", () -> editor.buffer().pieceCount() > 0 ? Format.count(editor.buffer().pieceCount()) : NONE);
        addRow("memory", () -> Format.bytes(editor.buffer().memoryBytes()));

        add(header("Last edit"));
        addEditRow("operation", EditStats::operation);
        addEditRow("position", edit -> Format.count(edit.position()));
        addEditRow("removed / added",
                edit -> "-" + Format.count(edit.removed()) + " / +" + Format.count(edit.inserted()));
        addEditRow("time", edit -> Format.nanos(edit.work().nanos()));
        addEditRow("chars copied", edit -> Format.count(edit.work().charsCopied()));
        addEditRow("chars visited", edit -> Format.count(edit.work().charsVisited()));
        addEditRow("pieces/nodes visited", edit -> Format.count(edit.work().nodesVisited()));

        add(header("Search"));
        addSearchRow("operation", SearchStats::operation);
        addSearchRow("matches", search -> Format.count(search.matches()));
        addSearchRow("time", search -> Format.nanos(search.work().nanos()));
        addSearchRow("chars read", search -> Format.count(search.work().charsVisited()));
        addSearchRow("comparisons", search -> Format.count(search.work().comparisons()));
        addSearchRow("nodes visited", search -> Format.count(search.work().nodesVisited()));
        addSearchRow("matches moved", search -> Format.count(search.work().matchesMoved()));

        add(header("History"));
        addRow("undo depth", () -> Format.count(editor.history().undoDepth()));
        addRow("redo depth", () -> Format.count(editor.history().redoDepth()));
        addRow("memory", () -> Format.bytes(editor.history().bytes()));
        add(Box.createVerticalGlue());
    }

    void refresh() {
        for (Row row : rows) {
            row.label.setText(row.value.get());
        }
    }

    private void addRow(String name, Supplier<String> value) {
        JLabel label = valueLabel();
        rows.add(new Row(label, value));
        add(row(name, label));
    }

    /** A row about the last edit; shows a dash while there is none. */
    private void addEditRow(String name, Function<EditStats, String> value) {
        addRow(name, () -> editor.lastEdit() == null ? NONE : value.apply(editor.lastEdit()));
    }

    /** A row about the last search; shows a dash while there is none. */
    private void addSearchRow(String name, Function<SearchStats, String> value) {
        addRow(name, () -> editor.lastSearch() == null ? NONE : value.apply(editor.lastSearch()));
    }

    private static JLabel valueLabel() {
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
}
