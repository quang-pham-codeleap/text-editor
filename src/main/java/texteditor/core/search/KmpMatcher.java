package texteditor.core.search;

import texteditor.core.WorkCounter;
import texteditor.core.buffer.CharReader;
import texteditor.core.buffer.TextBuffer;

/**
 * Knuth–Morris–Pratt. After a mismatch it falls back inside the query (using
 * the failure table) instead of stepping back in the text, so it reads each
 * character once and fits a forward-only reader. At most 2n comparisons for
 * the scan plus 2m for the table: O(n + m).
 */
public final class KmpMatcher implements Matcher {

    @Override
    public String name() {
        return "KMP";
    }

    @Override
    public void scan(TextBuffer text, int from, int to, char[] query, MatchSink sink, WorkCounter work) {
        int m = query.length;
        if (m == 0 || to - from < m) {
            return;
        }
        int[] fail = failureTable(query, work);
        CharReader reader = text.reader(from);
        int matched = 0; // length of the longest query prefix that ends at the current character
        for (int p = from; p < to; p++) {
            char c = reader.next();
            while (true) {
                work.compared();
                if (query[matched] == c) {
                    matched++;
                    break;
                }
                if (matched == 0) {
                    break;
                }
                matched = fail[matched - 1];
            }
            if (matched == m) {
                sink.found(p - m + 1);
                matched = fail[m - 1]; // keep the overlap, so overlapping matches are found
            }
        }
    }

    /**
     * fail[i] = length of the longest proper prefix of query[0..i] that is
     * also a suffix of it. O(m).
     */
    static int[] failureTable(char[] query, WorkCounter work) {
        int[] fail = new int[query.length];
        int k = 0;
        for (int i = 1; i < query.length; i++) {
            while (true) {
                work.compared();
                if (query[i] == query[k]) {
                    k++;
                    break;
                }
                if (k == 0) {
                    break;
                }
                k = fail[k - 1];
            }
            fail[i] = k;
        }
        return fail;
    }
}
