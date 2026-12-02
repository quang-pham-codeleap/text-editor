package texteditor.core.buffer;

/**
 * Reads a buffer front to back from a given position. It is valid until the
 * next edit. Search and drawing use it, so a piece structure pays for finding
 * the start position once and then walks the pieces in order.
 */
public interface CharReader {

    boolean hasNext();

    /** Returns the next character; throws IndexOutOfBoundsException at the end of the text. */
    char next();

    /** Position of the character the next call to {@link #next()} returns. */
    int position();
}
