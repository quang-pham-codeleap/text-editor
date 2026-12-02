package texteditor.core.buffer;

import texteditor.core.WorkCounter;

/** The four buffer implementations, in the order the spec introduces them. */
public enum BufferKind {
    ARRAY("Array buffer"),
    GAP("Gap buffer"),
    PIECE_TABLE("Piece table"),
    PIECE_TREE("Piece tree");

    private final String label;

    BufferKind(String label) {
        this.label = label;
    }

    /** A new buffer of this kind holding {@code text}, reporting to {@code work}. */
    public TextBuffer create(String text, WorkCounter work) {
        return switch (this) {
            case ARRAY -> new ArrayBuffer(text, work);
            case GAP -> new GapBuffer(text, work);
            case PIECE_TABLE -> new PieceTable(text, work);
            case PIECE_TREE -> new PieceTree(text, work);
        };
    }

    public String label() {
        return label;
    }

    @Override
    public String toString() {
        return label;
    }
}
