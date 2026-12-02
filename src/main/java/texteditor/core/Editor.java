package texteditor.core;

import texteditor.core.buffer.BufferKind;
import texteditor.core.buffer.TextBuffer;
import texteditor.core.history.Edit;
import texteditor.core.history.History;
import texteditor.core.search.KmpMatcher;
import texteditor.core.search.MatchTree;
import texteditor.core.search.Search;

/**
 * The one entry point of the core: buffer + cursor + selection + history +
 * search + work counters. A keypress in the UI becomes one call here; the call
 * edits the buffer, records the undo step, updates the matches and keeps the
 * work of each part for the stats panel.
 *
 * <p>Rules (spec section 6): a new edit clears redo; consecutive typed
 * characters are one undo step until the cursor moves or another command
 * runs; replacing the selection is one undo step; "\r\n" becomes "\n".
 */
public final class Editor {

    private final WorkCounter work = new WorkCounter();
    private final History history = new History();
    private final Search search = new Search(new KmpMatcher(), new MatchTree(work), work);
    private EditListener[] listeners = new EditListener[0];

    private BufferKind kind;
    private TextBuffer buffer;
    private int cursor;
    private int anchor;           // the other end of the selection; equal to cursor when nothing is selected
    private int goalColumn = -1;  // column that up/down movement tries to keep, -1 when unset
    private boolean typingRun;    // true while the last command was a typed character

    private EditStats lastEdit;
    private SearchStats lastSearch;

    public Editor(BufferKind kind, String text) {
        this.kind = kind;
        load(text);
    }

    // ---- document

    /** Replaces the document with {@code text} and forgets the history. */
    public void load(String text) {
        buffer = kind.create(normalize(text), work);
        history.clear();
        cursor = 0;
        anchor = 0;
        goalColumn = -1;
        typingRun = false;
        lastEdit = null;
        resetSearch();
    }

    /** Loads the same text into another buffer implementation. Cursor and history stay valid. */
    public void switchBuffer(BufferKind newKind) {
        if (newKind == kind) {
            return;
        }
        String text = buffer.text();
        kind = newKind;
        buffer = newKind.create(text, work);
        typingRun = false;
        lastEdit = null;
        resetSearch();
    }

    /** Adds a listener that follows every edit, such as a second search in a test. */
    public void addListener(EditListener listener) {
        EditListener[] bigger = new EditListener[listeners.length + 1];
        System.arraycopy(listeners, 0, bigger, 0, listeners.length);
        bigger[listeners.length] = listener;
        listeners = bigger;
        listener.reset(buffer);
    }

    private static String normalize(String text) {
        return text.indexOf('\r') < 0 ? text : text.replace("\r\n", "\n");
    }

    // ---- editing commands

    /** A typed character: inserts it at the cursor or replaces the selection. */
    public void type(char c) {
        if (c == '\r') {
            c = '\n';
        }
        Edit last = history.last();
        if (typingRun && !hasSelection() && last != null && last.end() == cursor) {
            change("type", cursor, 0, String.valueOf(c));
            history.extendLast(c);
            cursor++;
            anchor = cursor;
        } else {
            replaceRange(selectionStart(), selectionLength(), String.valueOf(c), hasSelection() ? "replace" : "type");
        }
        typingRun = true;
    }

    /** Pasted text: inserted at the cursor or in place of the selection, as one undo step. */
    public void insert(String text) {
        text = normalize(text);
        if (text.isEmpty() && !hasSelection()) {
            return;
        }
        replaceRange(selectionStart(), selectionLength(), text, hasSelection() ? "replace" : "insert");
    }

    /** Deletes the selection, or the character before the cursor. */
    public void backspace() {
        if (hasSelection()) {
            deleteSelection();
        } else if (cursor > 0) {
            replaceRange(cursor - 1, 1, "", "delete");
        }
    }

    /** Deletes the selection, or the character after the cursor. */
    public void deleteForward() {
        if (hasSelection()) {
            deleteSelection();
        } else if (cursor < buffer.length()) {
            replaceRange(cursor, 1, "", "delete");
        }
    }

    public void deleteSelection() {
        if (hasSelection()) {
            replaceRange(selectionStart(), selectionLength(), "", "delete");
        }
    }

    /**
     * Replaces {@code removeCount} characters at {@code position} with
     * {@code text} as one undo step and puts the cursor after it. The bench
     * and the tests drive the editor through this call.
     */
    public void edit(int position, int removeCount, String text) {
        if (removeCount == 0 && text.isEmpty()) {
            return;
        }
        replaceRange(position, removeCount, normalize(text), removeCount == 0 ? "insert" : text.isEmpty() ? "delete" : "replace");
    }

    /** Undoes the most recent edit. Returns false if there was nothing to undo. */
    public boolean undo() {
        Edit edit = history.undo();
        if (edit == null) {
            return false;
        }
        change("undo", edit.position(), edit.insertedLength(), edit.deleted());
        moveCaret(edit.position() + edit.deleted().length());
        return true;
    }

    /** Redoes the most recently undone edit. Returns false if there was nothing to redo. */
    public boolean redo() {
        Edit edit = history.redo();
        if (edit == null) {
            return false;
        }
        String inserted = edit.inserted();
        change("redo", edit.position(), edit.deleted().length(), inserted);
        moveCaret(edit.position() + inserted.length());
        return true;
    }

    private void replaceRange(int position, int removeCount, String text, String operation) {
        String removed = change(operation, position, removeCount, text);
        history.record(new Edit(position, removed, text));
        moveCaret(position + text.length());
    }

    /**
     * Applies one change to the buffer, then to the matches, and keeps the
     * time and work of each part. Returns the removed text.
     */
    private String change(String operation, int position, int removeCount, String text) {
        work.reset();
        long start = System.nanoTime();
        String removed = removeCount > 0 ? buffer.substring(position, position + removeCount) : "";
        if (removeCount > 0) {
            buffer.delete(position, removeCount);
        }
        if (!text.isEmpty()) {
            buffer.insert(position, text);
        }
        long nanos = System.nanoTime() - start;
        lastEdit = new EditStats(operation, position, removeCount, text.length(), work.snapshot(nanos), buffer.pieceCount());

        work.reset();
        start = System.nanoTime();
        search.replaced(position, removeCount, text.length());
        nanos = System.nanoTime() - start;
        if (search.queryLength() > 0) {
            lastSearch = new SearchStats("update", search.count(), work.snapshot(nanos));
        }
        for (EditListener listener : listeners) {
            listener.replaced(position, removeCount, text.length());
        }
        return removed;
    }

    // ---- cursor and selection

    private void moveCaret(int position) {
        cursor = position;
        anchor = position;
        goalColumn = -1;
        typingRun = false;
    }

    /** Puts the cursor at {@code position}; with {@code extend} the selection grows from its anchor. */
    public void moveTo(int position, boolean extend) {
        cursor = Math.max(0, Math.min(buffer.length(), position));
        if (!extend) {
            anchor = cursor;
        }
        goalColumn = -1;
        typingRun = false;
    }

    public void moveLeft(boolean extend) {
        if (hasSelection() && !extend) {
            moveTo(selectionStart(), false);
        } else {
            moveTo(cursor - 1, extend);
        }
    }

    public void moveRight(boolean extend) {
        if (hasSelection() && !extend) {
            moveTo(selectionEnd(), false);
        } else {
            moveTo(cursor + 1, extend);
        }
    }

    /** Moves {@code delta} lines down (negative: up), keeping the column where possible. */
    public void moveLines(int delta, boolean extend) {
        int line = buffer.lineOf(cursor);
        int column = goalColumn >= 0 ? goalColumn : cursor - buffer.lineStart(line);
        int target = Math.max(0, Math.min(buffer.lineCount() - 1, line + delta));
        int start = buffer.lineStart(target);
        int end = buffer.lineEnd(target);
        moveTo(Math.min(start + column, end), extend);
        goalColumn = column;
    }

    public void moveLineStart(boolean extend) {
        moveTo(buffer.lineStart(buffer.lineOf(cursor)), extend);
    }

    public void moveLineEnd(boolean extend) {
        moveTo(buffer.lineEnd(buffer.lineOf(cursor)), extend);
    }

    public void moveDocumentStart(boolean extend) {
        moveTo(0, extend);
    }

    public void moveDocumentEnd(boolean extend) {
        moveTo(buffer.length(), extend);
    }

    public void selectAll() {
        anchor = 0;
        cursor = buffer.length();
        goalColumn = -1;
        typingRun = false;
    }

    public String selectedText() {
        return buffer.substring(selectionStart(), selectionEnd());
    }

    // ---- search

    /** Sets the query and searches the whole document. */
    public void setQuery(String query) {
        work.reset();
        long start = System.nanoTime();
        search.setQuery(query);
        long nanos = System.nanoTime() - start;
        lastSearch = new SearchStats("search", search.count(), work.snapshot(nanos));
    }

    private void resetSearch() {
        work.reset();
        long start = System.nanoTime();
        search.reset(buffer);
        long nanos = System.nanoTime() - start;
        lastSearch = search.queryLength() > 0 ? new SearchStats("search", search.count(), work.snapshot(nanos)) : null;
        for (EditListener listener : listeners) {
            listener.reset(buffer);
        }
    }

    /** Selects the next match after the current one or after the cursor, wrapping around. */
    public boolean findNext() {
        int count = search.count();
        if (count == 0) {
            return false;
        }
        int from = hasSelection() ? selectionStart() + 1 : cursor;
        int index = search.indexAtOrAfter(from);
        selectMatch(index == count ? 0 : index);
        return true;
    }

    /** Selects the match before the current one or before the cursor, wrapping around. */
    public boolean findPrevious() {
        int count = search.count();
        if (count == 0) {
            return false;
        }
        int index = search.indexAtOrAfter(hasSelection() ? selectionStart() : cursor) - 1;
        selectMatch(index < 0 ? count - 1 : index);
        return true;
    }

    private void selectMatch(int index) {
        int position = search.position(index);
        anchor = position;
        cursor = position + search.queryLength();
        goalColumn = -1;
        typingRun = false;
    }

    /** The "i" of "match i of k": 1-based index of the match that is selected, or 0 if none is. */
    public int currentMatch() {
        int m = search.queryLength();
        if (m == 0 || selectionLength() != m) {
            return 0;
        }
        int index = search.indexAtOrAfter(selectionStart());
        return index < search.count() && search.position(index) == selectionStart() ? index + 1 : 0;
    }

    // ---- state

    public TextBuffer buffer() {
        return buffer;
    }

    public BufferKind kind() {
        return kind;
    }

    public String text() {
        return buffer.text();
    }

    public int length() {
        return buffer.length();
    }

    public int cursor() {
        return cursor;
    }

    public boolean hasSelection() {
        return cursor != anchor;
    }

    public int selectionStart() {
        return Math.min(cursor, anchor);
    }

    public int selectionEnd() {
        return Math.max(cursor, anchor);
    }

    public int selectionLength() {
        return selectionEnd() - selectionStart();
    }

    public History history() {
        return history;
    }

    public Search search() {
        return search;
    }

    /** Work of the last edit, or null if there was none since the document was loaded. */
    public EditStats lastEdit() {
        return lastEdit;
    }

    /** Work of the last search or match update, or null. */
    public SearchStats lastSearch() {
        return lastSearch;
    }
}
