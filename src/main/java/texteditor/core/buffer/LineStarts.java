package texteditor.core.buffer;

import texteditor.core.util.IntList;

/**
 * Sorted positions where lines start in one of the piece buffers: 0, and
 * i + 1 for every '\n' at i. It only grows, like the add buffer.
 *
 * <p>With it, the newlines inside any slice of the buffer are counted by two
 * binary searches instead of a scan: O(log n) per piece split.
 */
final class LineStarts {

    private final IntList starts = new IntList();

    LineStarts() {
        starts.add(0);
    }

    /** Records the line starts after each '\n' in text[from, to). Call in increasing order of position. */
    void scan(char[] text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (text[i] == '\n') {
                starts.add(i + 1);
            }
        }
    }

    /** Number of line starts ≤ x. Binary search, O(log n). */
    int countAtMost(int x) {
        int lo = 0;
        int hi = starts.size();
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (starts.get(mid) <= x) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    /** Newlines in [from, to), which are the line starts in (from, to]. O(log n). */
    int newlines(int from, int to) {
        return countAtMost(to) - countAtMost(from);
    }

    /** The j-th line start (j ≥ 1) after {@code from}: one past the j-th '\n' at or after from. O(log n). */
    int startAfter(int from, int j) {
        return starts.get(countAtMost(from) + j - 1);
    }

    long memoryBytes() {
        return starts.memoryBytes();
    }
}
