package texteditor.core.buffer;

import texteditor.core.WorkCounter;

/**
 * Piece table: the text is a doubly linked list of pieces, each pointing to a
 * slice of the original buffer or the add buffer ({@link TextStore}). Edits
 * never move text; they split, shorten or add pieces.
 *
 * <ul>
 *   <li>insert, delete: O(p) to walk to the piece, then O(1) relinking and
 *       O(log n) to count the newlines on each side of a split</li>
 *   <li>charAt: O(p)</li>
 *   <li>lineStart, lineOf: O(p + log n), using the newline count stored in each piece</li>
 * </ul>
 * p = pieces, n = characters.
 */
public final class PieceTable implements TextBuffer {

    private static final int PIECE_BYTES = 40;

    private static final class Piece {
        boolean inAdd;
        int start;
        int length;
        int newlines;
        Piece prev;
        Piece next;
    }

    private final WorkCounter work;
    private final TextStore store;
    private final Piece head = new Piece(); // sentinels: the pieces are head.next .. tail.prev
    private final Piece tail = new Piece();
    private int length;
    private int newlines;
    private int pieces;
    private int foundStart; // set by pieceAt: document position where the found piece starts

    public PieceTable(String text, WorkCounter work) {
        this.work = work;
        store = new TextStore(text);
        head.next = tail;
        tail.prev = head;
        if (!text.isEmpty()) {
            Piece first = newPiece(false, 0, text.length());
            linkAfter(head, first);
            length = text.length();
            newlines = first.newlines;
        }
    }

    private Piece newPiece(boolean inAdd, int start, int length) {
        Piece p = new Piece();
        p.inAdd = inAdd;
        p.start = start;
        p.length = length;
        p.newlines = store.newlines(inAdd, start, start + length);
        return p;
    }

    private void linkAfter(Piece before, Piece p) {
        p.prev = before;
        p.next = before.next;
        before.next.prev = p;
        before.next = p;
        pieces++;
    }

    private void unlink(Piece p) {
        p.prev.next = p.next;
        p.next.prev = p.prev;
        pieces--;
    }

    /** Cuts {@code p} after {@code offset} characters and returns the new right part, linked after p. */
    private Piece split(Piece p, int offset) {
        Piece right = newPiece(p.inAdd, p.start + offset, p.length - offset);
        p.length = offset;
        p.newlines -= right.newlines;
        linkAfter(p, right);
        return right;
    }

    /**
     * Walks to the piece holding {@code position} (its start ≤ position < its
     * end) and sets {@link #foundStart}. Returns the tail sentinel when
     * position == length. O(p).
     */
    private Piece pieceAt(int position) {
        Piece p = head.next;
        int start = 0;
        while (p != tail) {
            work.node();
            if (position < start + p.length) {
                break;
            }
            start += p.length;
            p = p.next;
        }
        foundStart = start;
        return p;
    }

    @Override
    public void insert(int position, CharSequence text) {
        Checks.position(position, length);
        int n = text.length();
        if (n == 0) {
            return;
        }
        int addStart = store.append(text, work);
        Piece inserted = newPiece(true, addStart, n);
        Piece p = pieceAt(position);
        int offset = position - foundStart;
        if (offset == 0) {
            Piece before = p.prev;
            if (before != head && before.inAdd && before.start + before.length == addStart) {
                // Typing: the piece just before the cursor ends where the add buffer ended, so extend it.
                before.length += n;
                before.newlines += inserted.newlines;
            } else {
                linkAfter(before, inserted);
            }
        } else {
            split(p, offset);
            linkAfter(p, inserted);
        }
        length += n;
        newlines += inserted.newlines;
    }

    @Override
    public void delete(int position, int count) {
        Checks.range(position, position + count, length);
        if (count == 0) {
            return;
        }
        Piece p = pieceAt(position);
        int offset = position - foundStart;
        if (offset > 0) {
            p = split(p, offset);
        }
        int remaining = count;
        int removedNewlines = 0;
        while (remaining > 0) {
            work.node();
            if (p.length <= remaining) {
                remaining -= p.length;
                removedNewlines += p.newlines;
                unlink(p);
                p = p.next;
            } else {
                int cut = store.newlines(p.inAdd, p.start, p.start + remaining);
                p.start += remaining;
                p.length -= remaining;
                p.newlines -= cut;
                removedNewlines += cut;
                remaining = 0;
            }
        }
        length -= count;
        newlines -= removedNewlines;
    }

    @Override
    public char charAt(int position) {
        Checks.index(position, length);
        Piece p = pieceAt(position);
        work.visited(1);
        return store.charAt(p.inAdd, p.start + position - foundStart);
    }

    @Override
    public String substring(int start, int end) {
        Checks.range(start, end, length);
        char[] out = new char[end - start];
        CharReader reader = reader(start);
        for (int i = 0; i < out.length; i++) {
            out[i] = reader.next();
        }
        return new String(out);
    }

    @Override
    public int length() {
        return length;
    }

    @Override
    public int lineCount() {
        return newlines + 1;
    }

    @Override
    public int lineStart(int line) {
        Checks.line(line, lineCount());
        if (line == 0) {
            return 0;
        }
        int start = 0;
        int seen = 0;
        for (Piece p = head.next; p != tail; p = p.next) {
            work.node();
            if (seen + p.newlines >= line) {
                return start + store.lineStartAfter(p.inAdd, p.start, line - seen) - p.start;
            }
            seen += p.newlines;
            start += p.length;
        }
        throw new IllegalStateException("line count out of sync with the pieces");
    }

    @Override
    public int lineOf(int position) {
        Checks.position(position, length);
        int start = 0;
        int seen = 0;
        for (Piece p = head.next; p != tail; p = p.next) {
            work.node();
            if (position < start + p.length) {
                return seen + store.newlines(p.inAdd, p.start, p.start + position - start);
            }
            seen += p.newlines;
            start += p.length;
        }
        return seen;
    }

    @Override
    public CharReader reader(int position) {
        Checks.position(position, length);
        Piece first = pieceAt(position);
        int firstOffset = position - foundStart;
        return new CharReader() {
            private Piece piece = first;
            private int offset = firstOffset;
            private int next = position;

            @Override
            public boolean hasNext() {
                return next < length;
            }

            @Override
            public char next() {
                if (!hasNext()) {
                    throw Checks.endOfText();
                }
                char c = store.charAt(piece.inAdd, piece.start + offset);
                work.visited(1);
                next++;
                if (++offset == piece.length) {
                    piece = piece.next;
                    offset = 0;
                    work.node();
                }
                return c;
            }

            @Override
            public int position() {
                return next;
            }
        };
    }

    @Override
    public int pieceCount() {
        return pieces;
    }

    @Override
    public long memoryBytes() {
        return store.memoryBytes() + (long) pieces * PIECE_BYTES;
    }

    /** Checks links, piece lengths and the stored newline counts. O(p log n). For tests. */
    public void checkInvariants() {
        int count = 0;
        int totalLength = 0;
        int totalNewlines = 0;
        for (Piece p = head.next; p != tail; p = p.next) {
            if (p.next.prev != p) {
                throw new IllegalStateException("broken link after piece " + count);
            }
            if (p.length <= 0) {
                throw new IllegalStateException("empty piece " + count);
            }
            if (p.newlines != store.newlines(p.inAdd, p.start, p.start + p.length)) {
                throw new IllegalStateException("wrong newline count in piece " + count);
            }
            count++;
            totalLength += p.length;
            totalNewlines += p.newlines;
        }
        if (count != pieces || totalLength != length || totalNewlines != newlines) {
            throw new IllegalStateException("totals out of sync with the pieces");
        }
    }
}
