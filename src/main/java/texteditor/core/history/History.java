package texteditor.core.history;

import texteditor.core.util.ArrayStack;

/**
 * Undo and redo as two stacks of {@link Edit} records.
 *
 * <ul>
 *   <li>A new edit goes on the undo stack and clears the redo stack: redo
 *       records hold positions in the text as it was before the new edit, so
 *       they could point to the wrong place afterwards. History is one straight
 *       line; there is no undo tree.</li>
 *   <li>Undo moves the top record to the redo stack, redo moves it back.</li>
 * </ul>
 * Memory grows with the amount of text edited, not with the document size.
 */
public final class History {

    private final ArrayStack<Edit> undo = new ArrayStack<>();
    private final ArrayStack<Edit> redo = new ArrayStack<>();
    private long undoBytes;
    private long redoBytes;

    /** Pushes a new edit and clears redo. O(1) amortized, plus O(r) to drop r redo records. */
    public void record(Edit edit) {
        undo.push(edit);
        undoBytes += edit.bytes();
        redo.clear();
        redoBytes = 0;
    }

    /** The most recent undoable edit, or null. */
    public Edit last() {
        return undo.isEmpty() ? null : undo.peek();
    }

    /** Adds a typed character to the most recent edit (consecutive typing is one undo step). */
    public void extendLast(char c) {
        undo.peek().append(c);
        undoBytes += 2;
    }

    /** Moves the most recent edit to the redo stack and returns it, or returns null if there is none. */
    public Edit undo() {
        if (undo.isEmpty()) {
            return null;
        }
        Edit edit = undo.pop();
        undoBytes -= edit.bytes();
        redo.push(edit);
        redoBytes += edit.bytes();
        return edit;
    }

    /** Moves the most recently undone edit back to the undo stack and returns it, or null. */
    public Edit redo() {
        if (redo.isEmpty()) {
            return null;
        }
        Edit edit = redo.pop();
        redoBytes -= edit.bytes();
        undo.push(edit);
        undoBytes += edit.bytes();
        return edit;
    }

    public int undoDepth() {
        return undo.size();
    }

    public int redoDepth() {
        return redo.size();
    }

    public int records() {
        return undo.size() + redo.size();
    }

    /** Estimated bytes held by all records. */
    public long bytes() {
        return undoBytes + redoBytes;
    }

    public void clear() {
        undo.clear();
        redo.clear();
        undoBytes = 0;
        redoBytes = 0;
    }
}
