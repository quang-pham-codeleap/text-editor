package texteditor.ui;

import java.awt.FlowLayout;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import texteditor.core.Editor;

/**
 * The query field and "match i of k". The field only holds the query; the
 * document is searched through the editor, live on every keystroke.
 * Enter: next match, Shift+Enter: previous, Esc: back to the text.
 */
@SuppressWarnings("serial") // Swing components are never serialized here
final class FindBar extends JPanel {

    private final Editor editor;
    private final JTextField field = new JTextField(28);
    private final JLabel status = new JLabel(" ");

    FindBar(Editor editor, EditorWindow window) {
        super(new FlowLayout(FlowLayout.LEFT, 8, 4));
        this.editor = editor;
        add(new JLabel("Find"));
        add(field);
        add(status);

        field.getDocument().addDocumentListener(new DocumentListener() {
            @Override
            public void insertUpdate(DocumentEvent e) {
                queryChanged();
            }

            @Override
            public void removeUpdate(DocumentEvent e) {
                queryChanged();
            }

            @Override
            public void changedUpdate(DocumentEvent e) {
                queryChanged();
            }

            private void queryChanged() {
                editor.setQuery(field.getText());
                window.searchChanged();
            }
        });

        field.addKeyListener(new KeyAdapter() {
            @Override
            public void keyPressed(KeyEvent e) {
                if (e.getKeyCode() == KeyEvent.VK_ENTER) {
                    if (e.isShiftDown()) {
                        editor.findPrevious();
                    } else {
                        editor.findNext();
                    }
                    e.consume();
                    window.commandDone(false);
                } else if (e.getKeyCode() == KeyEvent.VK_ESCAPE) {
                    e.consume();
                    window.focusText();
                }
            }
        });
    }

    /** Ctrl+F: focus the field with its text selected. */
    void open() {
        field.requestFocusInWindow();
        field.selectAll();
    }

    void refresh() {
        int count = editor.search().count();
        int current = editor.currentMatch();
        if (editor.search().queryLength() == 0) {
            status.setText(" ");
        } else if (count == 0) {
            status.setText("no matches");
        } else if (current > 0) {
            status.setText(Format.count(current) + " of " + Format.count(count));
        } else {
            status.setText(Format.count(count) + (count == 1 ? " match" : " matches"));
        }
    }
}
