package texteditor.core.search;

import texteditor.core.WorkCounter;
import texteditor.core.buffer.CharReader;
import texteditor.core.buffer.TextBuffer;

/**
 * Baseline: try every start position and compare the query left to right
 * until the first mismatch. O(n·m) comparisons in the worst case (text
 * "aaaa…", query "aa…ab").
 *
 * <p>The textbook version steps back in the text for every new start. Our
 * reader only goes forward, so the last m characters are kept in a ring
 * buffer and compared from there; the number of comparisons is the same.
 */
public final class NaiveMatcher implements Matcher {

    @Override
    public String name() {
        return "Naive";
    }

    @Override
    public void scan(TextBuffer text, int from, int to, char[] query, MatchSink sink, WorkCounter work) {
        int m = query.length;
        if (m == 0 || to - from < m) {
            return;
        }
        char[] window = new char[m]; // window[(p - from) % m] holds the character at p
        CharReader reader = text.reader(from);
        for (int end = from; end < to; end++) {
            window[(end - from) % m] = reader.next();
            int start = end - m + 1;
            if (start < from) {
                continue;
            }
            int j = 0;
            while (j < m) {
                work.compared();
                if (window[(start - from + j) % m] != query[j]) {
                    break;
                }
                j++;
            }
            if (j == m) {
                sink.found(start);
            }
        }
    }
}
