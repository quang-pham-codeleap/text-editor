package texteditor.core.buffer;

/**
 * The text of the document. Four implementations ({@link BufferKind}) store it
 * differently; every call adds what it did to the buffer's work counter.
 *
 * <p>Positions are character offsets, 0 to {@link #length()}. Lines are
 * separated by '\n'; a document with k newlines has k + 1 lines, so the empty
 * document has one empty line.
 */
public interface TextBuffer {

    /** Inserts {@code text} so that it starts at {@code position}. */
    void insert(int position, CharSequence text);

    /** Removes {@code count} characters starting at {@code position}. */
    void delete(int position, int count);

    char charAt(int position);

    /** The characters in [start, end). */
    default String substring(int start, int end) {
        Checks.range(start, end, length());
        char[] out = new char[end - start];
        CharReader reader = reader(start);
        for (int i = 0; i < out.length; i++) {
            out[i] = reader.next();
        }
        return new String(out);
    }

    int length();

    int lineCount();

    /** Position of the first character of line {@code line} (0-based). */
    int lineStart(int line);

    /** The line that holds {@code position}; position == length() is on the last line. */
    int lineOf(int position);

    /** A reader that returns the characters from {@code position} to the end, one at a time. */
    CharReader reader(int position);

    /** Number of pieces, or 0 for buffers that have none. */
    int pieceCount();

    /** Estimated bytes the buffer holds on to, slack and bookkeeping included. */
    long memoryBytes();

    /** Checks the internal structure; throws IllegalStateException if it is broken. For tests. */
    void checkInvariants();

    /** The whole document. */
    default String text() {
        return substring(0, length());
    }

    /** Position just past the last character of {@code line}, before its '\n' if it has one. */
    default int lineEnd(int line) {
        return line + 1 < lineCount() ? lineStart(line + 1) - 1 : length();
    }
}
