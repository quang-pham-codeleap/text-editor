package texteditor.core.util;

/** A growable int array. Adding at the end is O(1) amortized. */
public final class IntList {

    private int[] items = new int[16];
    private int size;

    public void add(int value) {
        if (size == items.length) {
            int[] bigger = new int[2 * items.length];
            System.arraycopy(items, 0, bigger, 0, size);
            items = bigger;
        }
        items[size++] = value;
    }

    public int get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index " + index + " outside 0.." + (size - 1));
        }
        return items[index];
    }

    public int size() {
        return size;
    }

    /** The values in a new array. O(size). */
    public int[] toArray() {
        int[] out = new int[size];
        System.arraycopy(items, 0, out, 0, size);
        return out;
    }

    /** Bytes of the array, unused slots included. */
    public long memoryBytes() {
        return 4L * items.length;
    }
}
