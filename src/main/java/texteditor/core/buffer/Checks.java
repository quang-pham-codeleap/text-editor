package texteditor.core.buffer;

/** Argument checks shared by the buffers. */
final class Checks {

    private Checks() {
    }

    /** 0 ≤ position ≤ length: a place between characters. */
    static void position(int position, int length) {
        if (position < 0 || position > length) {
            throw new IndexOutOfBoundsException("position " + position + " outside 0.." + length);
        }
    }

    /** 0 ≤ index < length: a character. */
    static void index(int index, int length) {
        if (index < 0 || index >= length) {
            throw new IndexOutOfBoundsException("index " + index + " outside 0.." + (length - 1));
        }
    }

    /** 0 ≤ start ≤ end ≤ length. */
    static void range(int start, int end, int length) {
        if (start < 0 || end < start || end > length) {
            throw new IndexOutOfBoundsException("range " + start + ".." + end + " outside 0.." + length);
        }
    }

    static void line(int line, int lineCount) {
        if (line < 0 || line >= lineCount) {
            throw new IndexOutOfBoundsException("line " + line + " outside 0.." + (lineCount - 1));
        }
    }

    static IndexOutOfBoundsException endOfText() {
        return new IndexOutOfBoundsException("reader is at the end of the text");
    }
}
