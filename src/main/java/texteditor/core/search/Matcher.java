package texteditor.core.search;

import texteditor.core.WorkCounter;
import texteditor.core.buffer.TextBuffer;

/**
 * Finds a literal, case-sensitive query in part of a buffer. Every start
 * position counts, overlapping matches included; an empty query matches
 * nothing.
 */
public interface Matcher {

    String name();

    /**
     * Reports, in increasing order, every position p with from ≤ p and
     * p + query.length ≤ to where the text equals the query. Reads
     * text[from, to) exactly once, front to back, through a
     * {@link texteditor.core.buffer.CharReader}, so a match may cross piece
     * boundaries. Character comparisons are added to {@code work}.
     */
    void scan(TextBuffer text, int from, int to, char[] query, MatchSink sink, WorkCounter work);
}
