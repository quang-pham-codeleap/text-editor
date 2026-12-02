package texteditor.core.buffer;

import texteditor.core.WorkCounter;

/**
 * One {@code char[]} with an empty gap at the place of the last edit:
 * {@code buf[0, gapStart)} is the text before the gap and
 * {@code buf[gapEnd, buf.length)} the text after it.
 *
 * <ul>
 *   <li>insert, delete at the gap: O(1) amortized (a full gap grows by copying the text)</li>
 *   <li>moving the gap to another position: O(distance) characters copied</li>
 *   <li>charAt: O(1)</li>
 *   <li>line queries: O(n), a scan from the start (there is no line index)</li>
 * </ul>
 */
public final class GapBuffer implements TextBuffer {

    private static final int MIN_GAP = 64;

    private final WorkCounter work;
    private char[] buf;
    private int gapStart;
    private int gapEnd;

    public GapBuffer(String text, WorkCounter work) {
        this.work = work;
        buf = new char[text.length() + MIN_GAP];
        text.getChars(0, text.length(), buf, 0);
        gapStart = text.length();
        gapEnd = buf.length;
    }

    private int gapLength() {
        return gapEnd - gapStart;
    }

    /** Index in {@code buf} of the character at {@code position}. */
    private int physical(int position) {
        return position < gapStart ? position : position + gapLength();
    }

    /** Moves the gap so that it starts at {@code position}, copying the characters in between. */
    private void moveGap(int position) {
        if (position < gapStart) {
            int n = gapStart - position;
            System.arraycopy(buf, position, buf, gapEnd - n, n);
            gapStart -= n;
            gapEnd -= n;
            work.copied(n);
        } else if (position > gapStart) {
            int n = position - gapStart;
            System.arraycopy(buf, gapEnd, buf, gapStart, n);
            gapStart += n;
            gapEnd += n;
            work.copied(n);
        }
    }

    /** Makes the gap at least {@code needed} long by copying the text into a bigger array. */
    private void ensureGap(int needed) {
        if (gapLength() >= needed) {
            return;
        }
        int length = length();
        int capacity = Math.max(2 * buf.length, length + needed + MIN_GAP);
        char[] bigger = new char[capacity];
        int tail = buf.length - gapEnd;
        System.arraycopy(buf, 0, bigger, 0, gapStart);
        System.arraycopy(buf, gapEnd, bigger, capacity - tail, tail);
        work.copied(length);
        gapEnd = capacity - tail;
        buf = bigger;
    }

    @Override
    public void insert(int position, CharSequence text) {
        Checks.position(position, length());
        int n = text.length();
        if (n == 0) {
            return;
        }
        moveGap(position);
        ensureGap(n);
        for (int i = 0; i < n; i++) {
            buf[gapStart + i] = text.charAt(i);
        }
        gapStart += n;
        work.copied(n);
    }

    @Override
    public void delete(int position, int count) {
        Checks.range(position, position + count, length());
        if (count == 0) {
            return;
        }
        moveGap(position);
        gapEnd += count;
    }

    @Override
    public char charAt(int position) {
        Checks.index(position, length());
        work.visited(1);
        return buf[physical(position)];
    }

    @Override
    public String substring(int start, int end) {
        Checks.range(start, end, length());
        char[] out = new char[end - start];
        for (int i = start; i < end; i++) {
            out[i - start] = buf[physical(i)];
        }
        work.visited(end - start);
        return new String(out);
    }

    @Override
    public int length() {
        return buf.length - gapLength();
    }

    @Override
    public int lineCount() {
        int length = length();
        int newlines = 0;
        for (int i = 0; i < length; i++) {
            if (buf[physical(i)] == '\n') {
                newlines++;
            }
        }
        work.visited(length);
        return newlines + 1;
    }

    @Override
    public int lineStart(int line) {
        if (line < 0) {
            throw new IndexOutOfBoundsException("line " + line + " is negative");
        }
        if (line == 0) {
            return 0;
        }
        int length = length();
        int seen = 0;
        for (int i = 0; i < length; i++) {
            if (buf[physical(i)] == '\n' && ++seen == line) {
                work.visited(i + 1);
                return i + 1;
            }
        }
        work.visited(length);
        throw new IndexOutOfBoundsException("line " + line + " outside 0.." + seen);
    }

    @Override
    public int lineOf(int position) {
        Checks.position(position, length());
        int newlines = 0;
        for (int i = 0; i < position; i++) {
            if (buf[physical(i)] == '\n') {
                newlines++;
            }
        }
        work.visited(position);
        return newlines;
    }

    @Override
    public CharReader reader(int position) {
        Checks.position(position, length());
        return new CharReader() {
            private int next = position;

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
                return buf[physical(next++)];
            }

            @Override
            public int position() {
                return next;
            }
        };
    }

    /** Where the gap currently is. */
    public int gapPosition() {
        return gapStart;
    }

    @Override
    public int pieceCount() {
        return 0;
    }

    @Override
    public long memoryBytes() {
        return 2L * buf.length;
    }
}
