package texteditor.core;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import texteditor.bench.DocGen;
import texteditor.bench.EditScript;
import texteditor.core.buffer.BufferKind;
import texteditor.core.buffer.PieceTree;
import texteditor.core.buffer.TextBuffer;
import texteditor.core.search.MatchTree;
import texteditor.core.search.NaiveMatcher;
import texteditor.core.search.Search;
import texteditor.core.search.SortedArrayMatchList;

/**
 * Seeded random replay against a StringBuilder reference model (spec section 7):
 * 10,000 mixed edits at the start, middle, end and random positions of a
 * 100,000-character document, then undo everything and redo everything.
 *
 * <p>After every edit, undo and redo: the text equals the reference, both
 * match lists (match tree with KMP in the editor, sorted array with the naive
 * matcher as a second listener) equal a full naive search of the reference,
 * and both AVL trees pass their invariant check.
 */
class ReplayTest {

    private static final int SIZE = 100_000;
    private static final int EDITS = 10_000;
    private static final String QUERY = "al";

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void tenThousandEditsThenUndoAndRedoEverything(BufferKind kind) {
        String original = DocGen.words(2026, SIZE);
        EditScript.Op[] ops = EditScript.mixed(12, SIZE, EDITS);

        Editor editor = new Editor(kind, original);
        editor.setQuery(QUERY);
        WorkCounter shadowWork = new WorkCounter();
        Search shadow = new Search(new NaiveMatcher(), new SortedArrayMatchList(shadowWork), shadowWork);
        editor.addListener(shadow);
        shadow.setQuery(QUERY);

        StringBuilder reference = new StringBuilder(original);
        String[] removed = new String[ops.length];
        check(editor, shadow, reference, "start");

        for (int i = 0; i < ops.length; i++) {
            EditScript.Op op = ops[i];
            op.applyTo(editor);
            removed[i] = op.applyTo(reference);
            check(editor, shadow, reference, "edit " + i);
        }
        String finalText = reference.toString();
        assertEquals(EDITS, editor.history().undoDepth());

        for (int i = ops.length - 1; i >= 0; i--) {
            EditScript.Op op = ops[i];
            editor.undo();
            reference.replace(op.position(), op.position() + op.text().length(), removed[i]);
            check(editor, shadow, reference, "undo of edit " + i);
        }
        assertFalse(editor.undo());
        assertEquals(original, editor.text());

        for (int i = 0; i < ops.length; i++) {
            EditScript.Op op = ops[i];
            editor.redo();
            reference.replace(op.position(), op.position() + removed[i].length(), op.text());
            check(editor, shadow, reference, "redo of edit " + i);
        }
        assertFalse(editor.redo());
        assertEquals(finalText, editor.text());
    }

    private static void check(Editor editor, Search shadow, StringBuilder reference, String step) {
        TextBuffer buffer = editor.buffer();
        assertEquals(reference.length(), buffer.length(), step);
        assertEquals(reference.toString(), buffer.text(), step);

        int[] expected = naiveSearch(reference, QUERY);
        assertArrayEquals(expected, editor.search().matches().toArray(), "match tree after " + step);
        assertArrayEquals(expected, shadow.matches().toArray(), "sorted array after " + step);

        ((MatchTree) editor.search().matches()).checkInvariants();
        if (buffer instanceof PieceTree tree) {
            tree.checkInvariants();
        }
    }

    /** Every start position of {@code query} in the reference text, overlapping ones included. */
    private static int[] naiveSearch(StringBuilder text, String query) {
        int count = 0;
        int[] found = new int[16];
        for (int p = text.indexOf(query); p >= 0; p = text.indexOf(query, p + 1)) {
            if (count == found.length) {
                found = java.util.Arrays.copyOf(found, 2 * count);
            }
            found[count++] = p;
        }
        return java.util.Arrays.copyOf(found, count);
    }
}
