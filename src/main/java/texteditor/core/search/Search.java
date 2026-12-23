package texteditor.core.search;

import texteditor.core.EditListener;
import texteditor.core.WorkCounter;
import texteditor.core.buffer.TextBuffer;
import texteditor.core.util.IntList;

/**
 * The current query and its matches, kept correct while the text changes.
 *
 * <p>After an edit that replaces {@code removed} characters at p with
 * {@code added} new ones (m = query length):
 * <ol>
 *   <li>remove the matches the edit broke: those starting in
 *       [p − m + 1, p + removed), which overlap the deleted text or span the
 *       edit point;</li>
 *   <li>shift the matches at or after p + removed by added − removed;</li>
 *   <li>rescan the inserted text plus m − 1 characters on each side and add
 *       the matches found.</li>
 * </ol>
 * That is exact because whether position i matches depends only on the
 * characters i to i + m − 1. Cost with the match tree: O(added + m)
 * characters read and O(log k) per match moved, removed or added, instead of
 * O(n) for a full search.
 */
public final class Search implements EditListener {

    private final Matcher matcher;
    private final MatchList matches;
    private final WorkCounter work;
    private TextBuffer buffer;
    private char[] query = new char[0];

    public Search(Matcher matcher, MatchList matches, WorkCounter work) {
        this.matcher = matcher;
        this.matches = matches;
        this.work = work;
    }

    /** Points the search at a new buffer and searches it from scratch. */
    @Override
    public void reset(TextBuffer buffer) {
        this.buffer = buffer;
        rescanAll();
    }

    /** Sets the query and searches the whole buffer. O(n + m) with KMP. */
    public void setQuery(String text) {
        query = text.toCharArray();
        rescanAll();
    }

    /** Throws the matches away and searches the whole buffer again. */
    public void rescanAll() {
        IntList found = new IntList(); // the matcher reports in order, so the list can be built in one go
        if (buffer != null) {
            scan(0, buffer.length(), found::add);
        }
        matches.setAll(found.toArray());
    }

    @Override
    public void replaced(int position, int removed, int added) {
        int m = query.length;
        if (m == 0 || (removed == 0 && added == 0)) {
            return;
        }
        matches.removeRange(position - m + 1, position + removed);
        matches.shiftFrom(position + removed, added - removed);
        scan(position - m + 1, position + added + m - 1, matches::add);
    }

    private void scan(int from, int to, MatchSink sink) {
        int m = query.length;
        from = Math.max(0, from);
        to = Math.min(buffer.length(), to);
        if (m > 0 && to - from >= m) {
            matcher.scan(buffer, from, to, query, sink, work);
        }
    }

    public String query() {
        return new String(query);
    }

    public int queryLength() {
        return query.length;
    }

    public int count() {
        return matches.size();
    }

    /** Position of match {@code index}. */
    public int position(int index) {
        return matches.get(index);
    }

    /** Index of the first match at or after {@code position}; {@link #count()} if none. */
    public int indexAtOrAfter(int position) {
        return matches.indexAtOrAfter(position);
    }

    public MatchList matches() {
        return matches;
    }

    public Matcher matcher() {
        return matcher;
    }
}
