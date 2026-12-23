package texteditor.core.search;

import texteditor.core.WorkCounter;

/**
 * Match positions in a sorted int array.
 *
 * <ul>
 *   <li>get: O(1); indexAtOrAfter: O(log k) binary search</li>
 *   <li>add, removeRange: O(k), the rest of the array moves</li>
 *   <li>shiftFrom: O(k), every later position is rewritten</li>
 * </ul>
 * Probes of the binary search count as nodes visited, moved or rewritten
 * positions as matches moved.
 */
public final class SortedArrayMatchList implements MatchList {

    private final WorkCounter work;
    private int[] positions = new int[16];
    private int size;

    public SortedArrayMatchList(WorkCounter work) {
        this.work = work;
    }

    @Override
    public String name() {
        return "Sorted array";
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public int get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("match " + index + " outside 0.." + (size - 1));
        }
        return positions[index];
    }

    @Override
    public int indexAtOrAfter(int position) {
        int lo = 0;
        int hi = size;
        while (lo < hi) {
            work.node();
            int mid = (lo + hi) >>> 1;
            if (positions[mid] < position) {
                lo = mid + 1;
            } else {
                hi = mid;
            }
        }
        return lo;
    }

    @Override
    public void add(int position) {
        int i = indexAtOrAfter(position);
        if (size == positions.length) {
            int[] bigger = new int[2 * positions.length];
            System.arraycopy(positions, 0, bigger, 0, size);
            positions = bigger;
        }
        System.arraycopy(positions, i, positions, i + 1, size - i);
        work.moved(size - i);
        positions[i] = position;
        size++;
    }

    @Override
    public void removeRange(int from, int to) {
        if (from >= to) {
            return;
        }
        int i = indexAtOrAfter(from);
        int j = indexAtOrAfter(to);
        if (i == j) {
            return;
        }
        System.arraycopy(positions, j, positions, i, size - j);
        work.moved(size - j);
        size -= j - i;
    }

    @Override
    public void shiftFrom(int position, int delta) {
        if (delta == 0) {
            return;
        }
        int i = indexAtOrAfter(position);
        for (int k = i; k < size; k++) {
            positions[k] += delta;
        }
        work.moved(size - i);
    }

    @Override
    public void setAll(int[] sorted) {
        positions = new int[Math.max(16, sorted.length)];
        System.arraycopy(sorted, 0, positions, 0, sorted.length);
        size = sorted.length;
    }

    @Override
    public int[] toArray() {
        int[] out = new int[size];
        System.arraycopy(positions, 0, out, 0, size);
        return out;
    }

    @Override
    public void checkInvariants() {
        for (int i = 1; i < size; i++) {
            if (positions[i - 1] >= positions[i]) {
                throw new IllegalStateException("positions out of order at index " + i);
            }
        }
    }
}
