package texteditor.core.history;

import texteditor.core.util.ArrayStack;

/**
 * Baseline for the history experiment: before every edit, keep a full copy of
 * the document. Undo is just "go back to the previous copy", but memory grows
 * with document size × number of edits.
 */
public final class CopyHistory {

    /** Estimated bytes per copy besides its characters. */
    static final int OVERHEAD_BYTES = 40;

    private final ArrayStack<String> copies = new ArrayStack<>();
    private long bytes;

    /** Bytes one copy of a document of {@code length} characters takes. */
    public static long bytesFor(int length) {
        return OVERHEAD_BYTES + 2L * length;
    }

    /** Keeps a copy of the document as it is before an edit. */
    public void record(String documentBeforeEdit) {
        copies.push(documentBeforeEdit);
        bytes += bytesFor(documentBeforeEdit.length());
    }

    /** Returns the document as it was before the most recent edit, or null if there is none. */
    public String undo() {
        if (copies.isEmpty()) {
            return null;
        }
        String copy = copies.pop();
        bytes -= bytesFor(copy.length());
        return copy;
    }

    public int records() {
        return copies.size();
    }

    public long bytes() {
        return bytes;
    }
}
