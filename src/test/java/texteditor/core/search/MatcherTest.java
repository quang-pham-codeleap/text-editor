package texteditor.core.search;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import texteditor.core.WorkCounter;
import texteditor.core.buffer.BufferKind;
import texteditor.core.buffer.TextBuffer;

class MatcherTest {

    static Stream<Matcher> matchers() {
        return Stream.of(new NaiveMatcher(), new KmpMatcher());
    }

    private static List<Integer> find(Matcher matcher, TextBuffer text, int from, int to, String query) {
        List<Integer> found = new ArrayList<>();
        matcher.scan(text, from, to, query.toCharArray(), found::add, new WorkCounter());
        return found;
    }

    private static List<Integer> find(Matcher matcher, String text, String query) {
        TextBuffer buffer = BufferKind.ARRAY.create(text, new WorkCounter());
        return find(matcher, buffer, 0, buffer.length(), query);
    }

    /** Every start position, checked with String.startsWith. */
    private static List<Integer> bruteForce(String text, String query, int from, int to) {
        List<Integer> found = new ArrayList<>();
        if (query.isEmpty()) {
            return found;
        }
        for (int p = from; p + query.length() <= to; p++) {
            if (text.startsWith(query, p)) {
                found.add(p);
            }
        }
        return found;
    }

    @ParameterizedTest
    @MethodSource("matchers")
    void findsOverlappingMatches(Matcher matcher) {
        assertEquals(List.of(0, 1, 2), find(matcher, "aaaa", "aa"));
        assertEquals(List.of(0, 2, 4), find(matcher, "abababa", "aba"));
    }

    @ParameterizedTest
    @MethodSource("matchers")
    void emptyQueryOrShortTextMatchesNothing(Matcher matcher) {
        assertEquals(List.of(), find(matcher, "abc", ""));
        assertEquals(List.of(), find(matcher, "ab", "abc"));
        assertEquals(List.of(), find(matcher, "", "a"));
    }

    @ParameterizedTest
    @MethodSource("matchers")
    void isCaseSensitiveAndLiteral(Matcher matcher) {
        assertEquals(List.of(5), find(matcher, "Alphaalpha", "alpha"));
        assertEquals(List.of(1), find(matcher, "a.*b", ".*"));
    }

    @ParameterizedTest
    @MethodSource("matchers")
    void agreesWithBruteForceOnRandomTexts(Matcher matcher) {
        Random random = new Random(7);
        for (int trial = 0; trial < 300; trial++) {
            String text = randomString(random, random.nextInt(300), 2 + random.nextInt(2));
            String query = randomString(random, 1 + random.nextInt(6), 2);
            TextBuffer buffer = BufferKind.PIECE_TREE.create(text, new WorkCounter());
            int from = text.isEmpty() ? 0 : random.nextInt(text.length());
            int to = from + random.nextInt(text.length() - from + 1);
            assertEquals(bruteForce(text, query, from, to), find(matcher, buffer, from, to, query),
                    "text=" + text + " query=" + query + " window=" + from + ".." + to);
        }
    }

    @ParameterizedTest
    @MethodSource("matchers")
    void matchesCrossPieceBoundaries(Matcher matcher) {
        for (BufferKind kind : new BufferKind[] {BufferKind.PIECE_TABLE, BufferKind.PIECE_TREE}) {
            TextBuffer buffer = kind.create("al gamma pha", new WorkCounter());
            buffer.delete(2, 7);           // "alpha", from two pieces of the original
            buffer.insert(5, " al");
            buffer.insert(8, "pha");       // "alpha alpha", the second one from the add buffer
            assertEquals("alpha alpha", buffer.text());
            assertTrue(buffer.pieceCount() >= 3);
            assertEquals(List.of(0, 6), find(matcher, buffer, 0, buffer.length(), "alpha"), kind.label());
        }
    }

    @Test
    void kmpComparesAtMostTwicePerCharacterWhereNaiveDoesMTimes() {
        String text = "a".repeat(10_000);
        String query = "a".repeat(49) + "b";
        TextBuffer buffer = BufferKind.ARRAY.create(text, new WorkCounter());

        WorkCounter kmp = new WorkCounter();
        new KmpMatcher().scan(buffer, 0, text.length(), query.toCharArray(), p -> { }, kmp);
        WorkCounter naive = new WorkCounter();
        new NaiveMatcher().scan(buffer, 0, text.length(), query.toCharArray(), p -> { }, naive);

        long kmpComparisons = kmp.snapshot(0).comparisons();
        long naiveComparisons = naive.snapshot(0).comparisons();
        assertTrue(kmpComparisons <= 2L * text.length() + 2L * query.length(), "KMP made " + kmpComparisons);
        assertEquals((long) (text.length() - query.length() + 1) * query.length(), naiveComparisons);
    }

    private static String randomString(Random random, int length, int alphabet) {
        char[] out = new char[length];
        for (int i = 0; i < length; i++) {
            out[i] = (char) ('a' + random.nextInt(alphabet));
        }
        return new String(out);
    }
}
