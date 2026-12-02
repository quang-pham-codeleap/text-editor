package texteditor.core.util;

/**
 * A stack on a growable array. Push and pop are O(1) amortized.
 *
 * @param <T> element type
 */
public final class ArrayStack<T> {

    private Object[] items = new Object[16];
    private int size;

    public void push(T item) {
        if (size == items.length) {
            Object[] bigger = new Object[2 * items.length];
            System.arraycopy(items, 0, bigger, 0, size);
            items = bigger;
        }
        items[size++] = item;
    }

    public T pop() {
        T top = peek();
        items[--size] = null;
        return top;
    }

    @SuppressWarnings("unchecked")
    public T peek() {
        if (size == 0) {
            throw new IllegalStateException("stack is empty");
        }
        return (T) items[size - 1];
    }

    public boolean isEmpty() {
        return size == 0;
    }

    public int size() {
        return size;
    }

    /** Removes everything. O(size), to let the items be garbage collected. */
    public void clear() {
        for (int i = 0; i < size; i++) {
            items[i] = null;
        }
        size = 0;
    }
}
