package texteditor.core.buffer;

import texteditor.core.WorkCounter;

/**
 * The two buffers a piece structure points into: the original text, which is
 * never changed, and the add buffer, which only grows. Each has a
 * {@link LineStarts} array so a piece can count its newlines without scanning.
 */
final class TextStore {

    private final char[] original;
    private final LineStarts originalLines = new LineStarts();
    private char[] added = new char[256];
    private int addedLength;
    private final LineStarts addedLines = new LineStarts();

    TextStore(String text) {
        original = text.toCharArray();
        originalLines.scan(original, 0, original.length);
    }

    /**
     * Appends {@code text} to the add buffer and returns the offset where it
     * starts. O(L) amortized; the add buffer doubles when it is full.
     */
    int append(CharSequence text, WorkCounter work) {
        int n = text.length();
        if (addedLength + n > added.length) {
            char[] bigger = new char[Math.max(2 * added.length, addedLength + n)];
            System.arraycopy(added, 0, bigger, 0, addedLength);
            work.copied(addedLength);
            added = bigger;
        }
        int start = addedLength;
        for (int i = 0; i < n; i++) {
            added[start + i] = text.charAt(i);
        }
        work.copied(n);
        addedLines.scan(added, start, start + n);
        addedLength = start + n;
        return start;
    }

    int addedLength() {
        return addedLength;
    }

    char charAt(boolean inAdd, int index) {
        return inAdd ? added[index] : original[index];
    }

    /** Newlines in [from, to) of one buffer. O(log n). */
    int newlines(boolean inAdd, int from, int to) {
        return lines(inAdd).newlines(from, to);
    }

    /** Offset of the j-th line start (j ≥ 1) after {@code from} in one buffer. O(log n). */
    int lineStartAfter(boolean inAdd, int from, int j) {
        return lines(inAdd).startAfter(from, j);
    }

    private LineStarts lines(boolean inAdd) {
        return inAdd ? addedLines : originalLines;
    }

    long memoryBytes() {
        return 2L * (original.length + added.length) + originalLines.memoryBytes() + addedLines.memoryBytes();
    }
}
