package texteditor.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import texteditor.core.buffer.BufferKind;

class EditorTest {

    private static void type(Editor editor, String text) {
        for (char c : text.toCharArray()) {
            editor.type(c);
        }
    }

    private static void select(Editor editor, int from, int to) {
        editor.moveTo(from, false);
        editor.moveTo(to, true);
    }

    /** A basic example: {@code alpha beta alpha}. */
    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void basicExample(BufferKind kind) {
        Editor editor = new Editor(kind, "alpha beta alpha");
        editor.setQuery("alpha");
        select(editor, 6, 10);
        editor.insert("gamma");
        assertEquals("alpha gamma alpha", editor.text());
        assertArrayEquals(new int[] {0, 12}, editor.search().matches().toArray());

        assertTrue(editor.undo());
        assertEquals("alpha beta alpha", editor.text());
        assertArrayEquals(new int[] {0, 11}, editor.search().matches().toArray());

        assertTrue(editor.redo());
        assertEquals("alpha gamma alpha", editor.text());
        assertArrayEquals(new int[] {0, 12}, editor.search().matches().toArray());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void aTypingRunIsOneUndoStep(BufferKind kind) {
        Editor editor = new Editor(kind, "");
        type(editor, "hello");
        assertEquals(1, editor.history().undoDepth());
        assertEquals(5, editor.cursor());
        editor.undo();
        assertEquals("", editor.text());
        assertEquals(0, editor.cursor());
        editor.redo();
        assertEquals("hello", editor.text());
        assertEquals(5, editor.cursor());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void aNewlineEndsTheTypingRun(BufferKind kind) {
        Editor editor = new Editor(kind, "");
        type(editor, "one\ntwo\nthree");
        assertEquals(3, editor.history().undoDepth());
        editor.undo();
        assertEquals("one\ntwo\n", editor.text());
        editor.undo();
        assertEquals("one\n", editor.text());
        editor.redo();
        editor.redo();
        assertEquals("one\ntwo\nthree", editor.text());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void modifiedFollowsSaveUndoAndRedo(BufferKind kind) {
        Editor editor = new Editor(kind, "text");
        assertFalse(editor.isModified());
        type(editor, "ab");
        assertTrue(editor.isModified());
        editor.markSaved();
        assertFalse(editor.isModified());
        type(editor, "c"); // a new undo step, so undo can return to the saved text
        assertTrue(editor.isModified());
        editor.undo();
        assertEquals("abtext", editor.text());
        assertFalse(editor.isModified());
        editor.undo();
        assertTrue(editor.isModified());
        editor.redo();
        assertFalse(editor.isModified());
        editor.undo();
        type(editor, "ab"); // the saved step is gone, even though the text is the same
        assertTrue(editor.isModified());
        editor.load("new");
        assertFalse(editor.isModified());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void movingTheCursorEndsTheTypingRun(BufferKind kind) {
        Editor editor = new Editor(kind, "");
        type(editor, "ab");
        editor.moveLeft(false);
        editor.moveRight(false);
        type(editor, "cd");
        assertEquals(2, editor.history().undoDepth());
        editor.undo();
        assertEquals("ab", editor.text());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void aNewEditClearsRedo(BufferKind kind) {
        Editor editor = new Editor(kind, "one two");
        editor.edit(3, 4, "");
        editor.undo();
        assertEquals(1, editor.history().redoDepth());
        editor.edit(0, 0, ">");
        assertEquals(0, editor.history().redoDepth());
        assertFalse(editor.redo());
        assertEquals(">one two", editor.text());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void replacingTheSelectionIsOneUndoStep(BufferKind kind) {
        Editor editor = new Editor(kind, "keep this, drop that");
        select(editor, 11, 20);
        editor.type('X');
        assertEquals("keep this, X", editor.text());
        assertEquals(1, editor.history().undoDepth());
        editor.undo();
        assertEquals("keep this, drop that", editor.text());
        assertEquals(20, editor.cursor());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void backspaceAndDelete(BufferKind kind) {
        Editor editor = new Editor(kind, "abc");
        editor.moveTo(1, false);
        editor.backspace();
        assertEquals("bc", editor.text());
        assertEquals(0, editor.cursor());
        editor.backspace(); // nothing before the cursor
        editor.deleteForward();
        assertEquals("c", editor.text());
        editor.moveDocumentEnd(false);
        editor.deleteForward(); // nothing after the cursor
        assertEquals("c", editor.text());
        assertEquals(2, editor.history().undoDepth());
        editor.undo();
        editor.undo();
        assertEquals("abc", editor.text());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void findNextAndPreviousWrapAround(BufferKind kind) {
        Editor editor = new Editor(kind, "ab ab ab");
        editor.setQuery("ab");
        assertEquals(3, editor.search().count());
        assertEquals(0, editor.currentMatch());
        editor.findNext();
        assertEquals(1, editor.currentMatch());
        assertEquals("ab", editor.selectedText());
        editor.findNext();
        assertEquals(2, editor.currentMatch());
        assertEquals(3, editor.selectionStart());
        editor.findNext();
        editor.findNext();
        assertEquals(1, editor.currentMatch()); // wrapped
        editor.findPrevious();
        assertEquals(3, editor.currentMatch()); // wrapped back
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void findNextStepsThroughOverlappingMatches(BufferKind kind) {
        Editor editor = new Editor(kind, "aaaa");
        editor.setQuery("aa");
        editor.findNext();
        editor.findNext();
        assertEquals(1, editor.selectionStart());
        editor.findNext();
        assertEquals(2, editor.selectionStart());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void matchesFollowEditsUndoAndRedo(BufferKind kind) {
        Editor editor = new Editor(kind, "xx ab xx");
        editor.setQuery("ab");
        editor.moveTo(0, false);
        type(editor, "a");
        editor.moveTo(1, false);
        type(editor, "b");          // "abxx ab xx"
        assertArrayEquals(new int[] {0, 5}, editor.search().matches().toArray());
        editor.edit(5, 1, "");      // "abxx b xx": breaks the second match
        assertArrayEquals(new int[] {0}, editor.search().matches().toArray());
        editor.undo();
        assertArrayEquals(new int[] {0, 5}, editor.search().matches().toArray());
        editor.undo();
        editor.undo();
        assertEquals("xx ab xx", editor.text());
        assertArrayEquals(new int[] {3}, editor.search().matches().toArray());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void upAndDownKeepTheColumn(BufferKind kind) {
        Editor editor = new Editor(kind, "abcdef\nab\nabcdef");
        editor.moveTo(5, false);
        editor.moveLines(1, false);
        assertEquals(9, editor.cursor());   // end of the short line
        editor.moveLines(1, false);
        assertEquals(15, editor.cursor());  // back to column 5
        editor.moveLines(-5, false);
        assertEquals(5, editor.cursor());   // clamped to the first line
        editor.moveLineEnd(false);
        assertEquals(6, editor.cursor());
        editor.moveLineStart(true);
        assertEquals("abcdef", editor.selectedText());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void switchingTheBufferKeepsTextCursorAndHistory(BufferKind kind) {
        Editor editor = new Editor(kind, "hello");
        editor.moveTo(5, false);
        type(editor, " world");
        editor.setQuery("o");
        for (BufferKind other : BufferKind.values()) {
            editor.switchBuffer(other);
            assertEquals("hello world", editor.text());
            assertEquals(11, editor.cursor());
            assertEquals(2, editor.search().count());
        }
        editor.undo();
        assertEquals("hello", editor.text());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void loadTurnsWindowsLineEndingsIntoNewlines(BufferKind kind) {
        Editor editor = new Editor(kind, "a\r\nb\r\n");
        assertEquals("a\nb\n", editor.text());
        assertEquals(3, editor.buffer().lineCount());
        editor.insert("x\r\ny");
        assertEquals("x\nya\nb\n", editor.text());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void lastEditReportsTheWork(BufferKind kind) {
        Editor editor = new Editor(kind, "x".repeat(1_000));
        editor.edit(0, 0, "abc");
        EditStats stats = editor.lastEdit();
        assertEquals("insert", stats.operation());
        assertEquals(3, stats.inserted());
        long copied = stats.work().charsCopied();
        if (kind == BufferKind.ARRAY) {
            assertEquals(1_003, copied);
        } else if (kind == BufferKind.GAP) {
            assertEquals(1_003, copied); // the gap starts at the end and moves to the front
        } else {
            assertEquals(3, copied);
        }
    }
}
