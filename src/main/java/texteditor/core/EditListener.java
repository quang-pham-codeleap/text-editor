package texteditor.core;

import texteditor.core.buffer.TextBuffer;

/** Something that follows the document, such as a search. */
public interface EditListener {

    /** The whole document was replaced (a file was loaded or the buffer implementation switched). */
    void reset(TextBuffer buffer);

    /**
     * {@code removed} characters at {@code position} were replaced by {@code added} new ones.
     * The buffer already holds the new text when this is called.
     */
    void replaced(int position, int removed, int added);
}
