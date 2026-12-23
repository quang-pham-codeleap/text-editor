package texteditor.core.buffer;

import texteditor.core.WorkCounter;

/**
 * One {@code char[]} with an empty gap at the place of the last edit:
 * {@code data[0, gapStart)} is the text before the gap and
 * {@code data[gapEnd, data.length)} the text after it.
 *
 * <ul>
 *   <li>insert, delete at the gap: O(1) amortized (a full gap grows by copying the text)</li>
 *   <li>moving the gap to another position: O(distance) characters copied</li>
 *   <li>charAt: O(1)</li>
 *   <li>line queries: O(n), a scan from the start (there is no line index)</li>
 * </ul>
 */
public final class GapBuffer extends ScannedBuffer {

    private static final int MIN_GAP = 64;

    private char[] data;
    private int gapStart;
    private int gapEnd;

    public GapBuffer(String text, WorkCounter work) {
        super(work);
        data = new char[text.length() + MIN_GAP];
        text.getChars(0, text.length(), data, 0);
        gapStart = text.length();
        gapEnd = data.length;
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
            data[gapStart + i] = text.charAt(i);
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
    public String substring(int start, int end) {
        Checks.range(start, end, length());
        char[] out = new char[end - start];
        for (int i = start; i < end; i++) {
            out[i - start] = at(i);
        }
        work.visited(end - start);
        return new String(out);
    }

    @Override
    public int length() {
        return data.length - gapLength();
    }

    @Override
    public long memoryBytes() {
        return 2L * data.length;
    }

    @Override
    public void checkInvariants() {
        if (gapStart < 0 || gapEnd < gapStart || gapEnd > data.length) {
            throw new IllegalStateException("gap " + gapStart + ".." + gapEnd + " does not fit the array");
        }
    }

    @Override
    protected char at(int position) {
        return data[position < gapStart ? position : position + gapLength()];
    }

    private int gapLength() {
        return gapEnd - gapStart;
    }

    /** Moves the gap so that it starts at {@code position}, copying the characters in between. */
    private void moveGap(int position) {
        if (position < gapStart) {
            int n = gapStart - position;
            System.arraycopy(data, position, data, gapEnd - n, n);
            gapStart -= n;
            gapEnd -= n;
            work.copied(n);
        } else if (position > gapStart) {
            int n = position - gapStart;
            System.arraycopy(data, gapEnd, data, gapStart, n);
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
        int capacity = Math.max(2 * data.length, length + needed + MIN_GAP);
        char[] bigger = new char[capacity];
        int tail = data.length - gapEnd;
        System.arraycopy(data, 0, bigger, 0, gapStart);
        System.arraycopy(data, gapEnd, bigger, capacity - tail, tail);
        work.copied(length);
        gapEnd = capacity - tail;
        data = bigger;
    }
}
