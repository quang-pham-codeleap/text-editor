package texteditor.core.history;

/**
 * One undo step: at {@link #position()}, the text {@link #deleted()} was
 * replaced by {@link #inserted()}. A plain insert has nothing deleted, a plain
 * delete inserts nothing, and replacing the selection fills both.
 *
 * <p>Undo removes the inserted text and puts the deleted text back; redo does
 * the opposite. The record holds only the edited text, never a copy of the
 * document.
 */
public final class Edit {

    /** Estimated bytes per record besides the text: object headers, fields, the two strings. */
    static final int OVERHEAD_BYTES = 64;

    private final int position;
    private final String deleted;
    private final StringBuilder inserted;

    public Edit(int position, String deleted, String inserted) {
        this.position = position;
        this.deleted = deleted;
        this.inserted = new StringBuilder(inserted);
    }

    public int position() {
        return position;
    }

    public String deleted() {
        return deleted;
    }

    public String inserted() {
        return inserted.toString();
    }

    public int insertedLength() {
        return inserted.length();
    }

    /** Position just past the inserted text: where the cursor was after this edit. */
    public int end() {
        return position + inserted.length();
    }

    /** Adds one more typed character to the inserted text (a typing run). */
    void append(char c) {
        inserted.append(c);
    }

    long bytes() {
        return OVERHEAD_BYTES + 2L * (deleted.length() + inserted.length());
    }
}
