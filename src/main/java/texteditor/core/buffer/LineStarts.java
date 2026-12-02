package texteditor.core.buffer;

/**
 * Sorted positions where lines start in one of the piece buffers: 0, and
 * i + 1 for every '\n' at i. It only grows, like the add buffer.
 *
 * <p>With it, the newlines inside any slice of the buffer are counted by two
 * binary searches instead of a scan: O(log n) per piece split.
 */
final class LineStarts {

    private int[] starts = new int[16];
    private int size = 1; // starts[0] = 0

    /** Records the line starts after each '\n' in text[from, to). Call in increasing order of position. */
    void scan(char[] text, int from, int to) {
        for (int i = from; i < to; i++) {
            if (text[i] == '\n') {
                add(i + 1);
            }
        }
    }

    private void add(int start) {
        if (size == starts.length) {
            int[] bigger = new int[2 * starts.length];
            System.arraycopy(starts, 0, bigger, 0, size);
            starts = bigger;
        }
        starts[size++] = start;
    }

    /** Number of line starts ≤ x. Binary search, O(log n). */
    int countAtMost(int x) {
        int lo = 0;
        int hi = size;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (starts[mid] <= x) {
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
        return starts[countAtMost(from) + j - 1];
    }

    long memoryBytes() {
        return 4L * starts.length;
    }
}
