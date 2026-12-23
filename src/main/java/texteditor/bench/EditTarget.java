package texteditor.bench;

import javax.swing.text.BadLocationException;
import javax.swing.text.GapContent;
import texteditor.core.buffer.TextBuffer;

/** Something that can be edited: one of our buffers, or Swing's GapContent for comparison. */
interface EditTarget {

    int length();

    void insert(int position, String text);

    void delete(int position, int count);

    /** False for GapContent, which has no work counters. */
    boolean counted();

    static EditTarget of(TextBuffer buffer) {
        return new EditTarget() {
            @Override
            public int length() {
                return buffer.length();
            }

            @Override
            public void insert(int position, String text) {
                buffer.insert(position, text);
            }

            @Override
            public void delete(int position, int count) {
                buffer.delete(position, count);
            }

            @Override
            public boolean counted() {
                return true;
            }
        };
    }

    static EditTarget swingGapContent(String document) {
        GapContent content = new GapContent(document.length() + 64);
        EditTarget target = new EditTarget() {
            @Override
            public int length() {
                return content.length() - 1; // GapContent always ends with an implied '\n'
            }

            @Override
            public void insert(int position, String text) {
                try {
                    content.insertString(position, text);
                } catch (BadLocationException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            public void delete(int position, int count) {
                try {
                    content.remove(position, count);
                } catch (BadLocationException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            public boolean counted() {
                return false;
            }
        };
        target.insert(0, document);
        return target;
    }
}
