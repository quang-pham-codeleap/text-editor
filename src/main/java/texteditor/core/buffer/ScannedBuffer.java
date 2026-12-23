package texteditor.core.buffer;

import texteditor.core.WorkCounter;

/**
 * What the two buffers without pieces share. They have no line index, so every
 * line query scans from the start: O(n). A subclass stores the characters and
 * says where to find one ({@link #at}).
 */
abstract class ScannedBuffer implements TextBuffer {

    protected final WorkCounter work;

    protected ScannedBuffer(WorkCounter work) {
        this.work = work;
    }

    /** The character at {@code position}, without a bounds check and without counting it. O(1). */
    protected abstract char at(int position);

    @Override
    public final char charAt(int position) {
        Checks.index(position, length());
        work.visited(1);
        return at(position);
    }

    @Override
    public final int lineCount() {
        return newlinesBefore(length()) + 1;
    }

    @Override
    public final int lineStart(int line) {
        if (line < 0) {
            throw new IndexOutOfBoundsException("line " + line + " is negative");
        }
        if (line == 0) {
            return 0;
        }
        int length = length();
        int seen = 0;
        for (int i = 0; i < length; i++) {
            if (at(i) == '\n' && ++seen == line) {
                work.visited(i + 1);
                return i + 1;
            }
        }
        work.visited(length);
        throw new IndexOutOfBoundsException("line " + line + " outside 0.." + seen);
    }

    @Override
    public final int lineOf(int position) {
        Checks.position(position, length());
        return newlinesBefore(position);
    }

    @Override
    public final CharReader reader(int position) {
        Checks.position(position, length());
        return new ScanReader(position);
    }

    @Override
    public final int pieceCount() {
        return 0;
    }

    private int newlinesBefore(int end) {
        int newlines = 0;
        for (int i = 0; i < end; i++) {
            if (at(i) == '\n') {
                newlines++;
            }
        }
        work.visited(end);
        return newlines;
    }

    private final class ScanReader implements CharReader {
        private int next;

        ScanReader(int position) {
            next = position;
        }

        @Override
        public boolean hasNext() {
            return next < length();
        }

        @Override
        public char next() {
            if (!hasNext()) {
                throw Checks.endOfText();
            }
            work.visited(1);
            return at(next++);
        }

        @Override
        public int position() {
            return next;
        }
    }
}
