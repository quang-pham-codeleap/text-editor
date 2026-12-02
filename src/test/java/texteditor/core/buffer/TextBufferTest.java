package texteditor.core.buffer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import texteditor.core.Work;
import texteditor.core.WorkCounter;

/** One suite, run against all four implementations through the interface. */
class TextBufferTest {

    private static TextBuffer create(BufferKind kind, String text) {
        return kind.create(text, new WorkCounter());
    }

    /** Checks everything the interface promises against a plain string. */
    private static void assertSameAs(String expected, TextBuffer buffer) {
        assertEquals(expected.length(), buffer.length());
        assertEquals(expected, buffer.text());
        List<Integer> starts = lineStarts(expected);
        assertEquals(starts.size(), buffer.lineCount());
        for (int line = 0; line < starts.size(); line++) {
            assertEquals(starts.get(line), buffer.lineStart(line), "start of line " + line);
        }
        for (int p = 0; p <= expected.length(); p++) {
            assertEquals(lineOf(starts, p), buffer.lineOf(p), "line of position " + p);
        }
        if (buffer instanceof PieceTree tree) {
            tree.checkInvariants();
        }
        if (buffer instanceof PieceTable table) {
            table.checkInvariants();
        }
    }

    private static List<Integer> lineStarts(String text) {
        List<Integer> starts = new ArrayList<>();
        starts.add(0);
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '\n') {
                starts.add(i + 1);
            }
        }
        return starts;
    }

    private static int lineOf(List<Integer> starts, int position) {
        int line = 0;
        while (line + 1 < starts.size() && starts.get(line + 1) <= position) {
            line++;
        }
        return line;
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void emptyDocumentHasOneEmptyLine(BufferKind kind) {
        TextBuffer buffer = create(kind, "");
        assertSameAs("", buffer);
        assertEquals(0, buffer.lineEnd(0));
        assertFalse(buffer.reader(0).hasNext());
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void insertsAtStartMiddleAndEnd(BufferKind kind) {
        TextBuffer buffer = create(kind, "hello world");
        buffer.insert(0, ">> ");
        buffer.insert(buffer.length(), "!");
        buffer.insert(8, "XYZ");
        assertSameAs(">> helloXYZ world!", buffer);
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void typingAppendsOneCharacterAtATime(BufferKind kind) {
        TextBuffer buffer = create(kind, "ab");
        String typed = "hello\nworld";
        for (int i = 0; i < typed.length(); i++) {
            buffer.insert(1 + i, typed.substring(i, i + 1));
        }
        assertSameAs("ahello\nworldb", buffer);
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void deletesAcrossSeveralPieces(BufferKind kind) {
        TextBuffer buffer = create(kind, "0123456789");
        buffer.insert(3, "abc");
        buffer.insert(8, "XY");      // 012abc34XY56789
        buffer.delete(2, 9);         // removes "2abc34XY5"
        assertSameAs("016789", buffer);
        buffer.delete(0, buffer.length());
        assertSameAs("", buffer);
        buffer.insert(0, "again");
        assertSameAs("again", buffer);
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void lineIndexFollowsEdits(BufferKind kind) {
        TextBuffer buffer = create(kind, "ab\ncd\n\nef\n");
        assertSameAs("ab\ncd\n\nef\n", buffer);
        assertEquals(2, buffer.lineEnd(0));
        assertEquals(6, buffer.lineEnd(2));
        assertEquals(10, buffer.lineEnd(4));
        buffer.insert(4, "\nX\n");   // splits "cd"
        assertSameAs("ab\nc\nX\nd\n\nef\n", buffer);
        buffer.delete(2, 4);         // removes "\nc\nX", joining lines
        assertSameAs("ab\nd\n\nef\n", buffer);
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void readerStartsAnywhereAndCrossesPieces(BufferKind kind) {
        TextBuffer buffer = create(kind, "abcdef");
        buffer.insert(3, "123");     // abc123def
        buffer.insert(0, ">");       // >abc123def
        String text = buffer.text();
        for (int start = 0; start <= text.length(); start++) {
            CharReader reader = buffer.reader(start);
            StringBuilder read = new StringBuilder();
            while (reader.hasNext()) {
                assertEquals(start + read.length(), reader.position());
                read.append(reader.next());
            }
            assertEquals(text.substring(start), read.toString());
            assertThrows(IndexOutOfBoundsException.class, reader::next);
        }
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void rejectsPositionsOutsideTheText(BufferKind kind) {
        TextBuffer buffer = create(kind, "abc\ndef");
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.insert(-1, "x"));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.insert(8, "x"));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.delete(6, 2));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.delete(0, -1));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.charAt(7));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.substring(2, 1));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.lineStart(2));
        assertThrows(IndexOutOfBoundsException.class, () -> buffer.lineOf(8));
        assertSameAs("abc\ndef", buffer);
    }

    @ParameterizedTest
    @EnumSource(BufferKind.class)
    void randomEditsMatchAStringBuilder(BufferKind kind) {
        Random random = new Random(kind.ordinal() + 17);
        StringBuilder reference = new StringBuilder("first line\nsecond line\nthird");
        TextBuffer buffer = create(kind, reference.toString());
        for (int step = 0; step < 2_000; step++) {
            int length = reference.length();
            if (length > 0 && random.nextInt(5) < 2) {
                int position = random.nextInt(length);
                int count = 1 + random.nextInt(Math.min(8, length - position));
                buffer.delete(position, count);
                reference.delete(position, position + count);
            } else {
                int position = random.nextInt(length + 1);
                String text = randomText(random, 1 + random.nextInt(6));
                buffer.insert(position, text);
                reference.insert(position, text);
            }
            assertEquals(reference.toString(), buffer.text(), "after step " + step);
            if (reference.length() > 0) {
                int i = random.nextInt(reference.length());
                assertEquals(reference.charAt(i), buffer.charAt(i));
            }
            if (step % 50 == 0) {
                assertSameAs(reference.toString(), buffer);
            }
        }
        assertSameAs(reference.toString(), buffer);
    }

    private static String randomText(Random random, int length) {
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < length; i++) {
            int r = random.nextInt(10);
            out.append(r == 0 ? '\n' : (char) ('a' + random.nextInt(3)));
        }
        return out.toString();
    }

    // ---- work counters

    private static Work insertWork(BufferKind kind, String document, int position, String text) {
        WorkCounter work = new WorkCounter();
        TextBuffer buffer = kind.create(document, work);
        work.reset();
        buffer.insert(position, text);
        return work.snapshot(0);
    }

    @Test
    void arrayBufferShiftsEverythingAfterTheEdit() {
        String document = "x".repeat(1_000);
        assertEquals(1_000 + 3, insertWork(BufferKind.ARRAY, document, 0, "abc").charsCopied());
        assertEquals(500 + 3, insertWork(BufferKind.ARRAY, document, 500, "abc").charsCopied());
        assertEquals(3, insertWork(BufferKind.ARRAY, document, 1_000, "abc").charsCopied());
    }

    @Test
    void gapBufferCopiesOnlyTheDistanceTheGapMoves() {
        String document = "x".repeat(1_000);
        // the gap starts at the end of the text
        assertEquals(3, insertWork(BufferKind.GAP, document, 1_000, "abc").charsCopied());
        assertEquals(400 + 3, insertWork(BufferKind.GAP, document, 600, "abc").charsCopied());
    }

    @Test
    void pieceStructuresCopyOnlyTheInsertedText() {
        String document = "x".repeat(1_000);
        for (BufferKind kind : new BufferKind[] {BufferKind.PIECE_TABLE, BufferKind.PIECE_TREE}) {
            assertEquals(3, insertWork(kind, document, 0, "abc").charsCopied(), kind.label());
            assertEquals(3, insertWork(kind, document, 500, "abc").charsCopied(), kind.label());
        }
    }

    @Test
    void typingExtendsTheLastPieceInsteadOfAddingOne() {
        for (BufferKind kind : new BufferKind[] {BufferKind.PIECE_TABLE, BufferKind.PIECE_TREE}) {
            TextBuffer buffer = create(kind, "0123456789");
            buffer.insert(5, "a");
            assertEquals(3, buffer.pieceCount(), kind.label());
            buffer.insert(6, "b");
            buffer.insert(7, "c");
            assertEquals(3, buffer.pieceCount(), kind.label());
            assertEquals("01234abc56789", buffer.text());
        }
    }

    @Test
    void pieceTreeFindsLinesWithoutScanningTheText() {
        WorkCounter work = new WorkCounter();
        StringBuilder document = new StringBuilder();
        for (int i = 0; i < 20_000; i++) {
            document.append("line ").append(i).append('\n');
        }
        TextBuffer tree = BufferKind.PIECE_TREE.create(document.toString(), work);
        for (int i = 0; i < 200; i++) {
            tree.insert(i * 500, "edit\n");
        }
        work.reset();
        int start = tree.lineStart(15_000);
        assertEquals(0, work.snapshot(0).charsVisited());
        assertTrue(work.snapshot(0).nodesVisited() < 40, "visited " + work.snapshot(0).nodesVisited() + " nodes");
        assertEquals(15_000, tree.lineOf(start));
        assertEquals(tree.text().length(), tree.length());
    }
}
