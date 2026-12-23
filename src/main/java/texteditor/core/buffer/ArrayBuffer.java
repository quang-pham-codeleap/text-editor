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
public final class ArrayBuffer extends ScannedBuffer {

    private static final int SLACK = 64;

    private char[] data;
    private int length;

    public ArrayBuffer(String text, WorkCounter work) {
        super(work);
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

    @Override
    public void delete(int position, int count) {
        Checks.range(position, position + count, length);
        int tail = length - position - count;
        System.arraycopy(data, position + count, data, position, tail);
        work.copied(tail);
        length -= count;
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
    public long memoryBytes() {
        return 2L * data.length;
    }

    @Override
    public void checkInvariants() {
        if (length < 0 || length > data.length) {
            throw new IllegalStateException("length " + length + " does not fit the array");
        }
    }

    @Override
    protected char at(int position) {
        return data[position];
    }

    /** Doubles the array, copying the whole text. */
    private void grow(int needed) {
        char[] bigger = new char[Math.max(2 * data.length, needed + SLACK)];
        System.arraycopy(data, 0, bigger, 0, length);
        work.copied(length);
        data = bigger;
    }
}
