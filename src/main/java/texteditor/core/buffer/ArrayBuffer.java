package texteditor.core.buffer;

import texteditor.core.WorkCounter;

/**
 * Baseline: the whole document in one {@code char[]}, with free space only at
 * the end. Every insert or delete shifts everything after the edit.
 *
 * <ul>
 *   <li>insert, delete: O(n − position) characters copied (O(n) when the array grows)</li>
 *   <li>charAt: O(1)</li>
 *   <li>line queries: O(n), a scan from the start (there is no line index)</li>
 * </ul>
 */
public final class ArrayBuffer implements TextBuffer {

    private static final int SLACK = 64;

    private final WorkCounter work;
    private char[] data;
    private int length;

    public ArrayBuffer(String text, WorkCounter work) {
        this.work = work;
        data = new char[text.length() + SLACK];
        text.getChars(0, text.length(), data, 0);
        length = text.length();
    }

    @Override
    public void insert(int position, CharSequence text) {
        Checks.position(position, length);
        int n = text.length();
        if (n == 0) {
            return;
        }
        if (length + n > data.length) {
            grow(length + n);
        }
        System.arraycopy(data, position, data, position + n, length - position);
        work.copied(length - position);
        for (int i = 0; i < n; i++) {
            data[position + i] = text.charAt(i);
        }
        work.copied(n);
        length += n;
    }

    /** Doubles the array, copying the whole text. */
    private void grow(int needed) {
        char[] bigger = new char[Math.max(2 * data.length, needed + SLACK)];
        System.arraycopy(data, 0, bigger, 0, length);
        work.copied(length);
        data = bigger;
    }

    @Override
    public void delete(int position, int count) {
        Checks.range(position, position + count, length);
        int tail = length - position - count;
        System.arraycopy(data, position + count, data, position, tail);
        work.copied(tail);
        length -= count;
    }

    @Override
    public char charAt(int position) {
        Checks.index(position, length);
        work.visited(1);
        return data[position];
    }

    @Override
    public String substring(int start, int end) {
        Checks.range(start, end, length);
        work.visited(end - start);
        return new String(data, start, end - start);
    }

    @Override
    public int length() {
        return length;
    }

    @Override
    public int lineCount() {
        int newlines = 0;
        for (int i = 0; i < length; i++) {
            if (data[i] == '\n') {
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
        int seen = 0;
        for (int i = 0; i < length; i++) {
            if (data[i] == '\n' && ++seen == line) {
                work.visited(i + 1);
                return i + 1;
            }
        }
        work.visited(length);
        throw new IndexOutOfBoundsException("line " + line + " outside 0.." + seen);
    }

    @Override
    public int lineOf(int position) {
        Checks.position(position, length);
        int newlines = 0;
        for (int i = 0; i < position; i++) {
            if (data[i] == '\n') {
                newlines++;
            }
        }
        work.visited(position);
        return newlines;
    }

    @Override
    public CharReader reader(int position) {
        Checks.position(position, length);
        return new CharReader() {
            private int next = position;

            @Override
            public boolean hasNext() {
                return next < length;
            }

            @Override
            public char next() {
                if (next >= length) {
                    throw Checks.endOfText();
                }
                work.visited(1);
                return data[next++];
            }

            @Override
            public int position() {
                return next;
            }
        };
    }

    @Override
    public int pieceCount() {
        return 0;
    }

    @Override
    public long memoryBytes() {
        return 2L * data.length;
    }
}
