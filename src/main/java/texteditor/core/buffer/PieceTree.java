package texteditor.core.buffer;

import texteditor.core.WorkCounter;
import texteditor.core.util.AvlNode;
import texteditor.core.util.AvlTree;

/**
 * Piece tree: the pieces of a {@link PieceTable} kept in an AVL tree, in
 * document order. Each node also stores the total length and the total
 * newline count of its subtree, so a descent from the root finds the piece
 * holding a position, or the piece holding the k-th newline, in O(log p).
 *
 * <ul>
 *   <li>insert: O(log p) for the split and the new node, plus O(log n) to count newlines</li>
 *   <li>delete: O((r + 1) log p) when it removes r whole pieces</li>
 *   <li>charAt, lineStart, lineOf: O(log p + log n)</li>
 * </ul>
 * p = pieces, n = characters.
 */
public final class PieceTree extends AvlTree<PieceTree.Node> implements TextBuffer {

    private static final int NODE_BYTES = 48;

    static final class Node extends AvlNode<Node> {
        final boolean inAdd;
        int start;
        int length;
        int newlines;
        int totalLength;   // sum of length over the subtree
        int totalNewlines; // sum of newlines over the subtree

        Node(boolean inAdd, int start, int length, int newlines) {
            this.inAdd = inAdd;
            this.start = start;
            this.length = length;
            this.newlines = newlines;
            this.totalLength = length;
            this.totalNewlines = newlines;
        }
    }

    private final WorkCounter work;
    private final TextStore store;
    private int pieces;
    private int foundOffset;   // set by find: offset of the position inside the found piece
    private int removedLength; // set by removeAt: length of the removed piece

    public PieceTree(String text, WorkCounter work) {
        this.work = work;
        store = new TextStore(text);
        if (!text.isEmpty()) {
            root = new Node(false, 0, text.length(), store.newlines(false, 0, text.length()));
            pieces = 1;
        }
    }

    private static int len(Node n) {
        return n == null ? 0 : n.totalLength;
    }

    private static int nl(Node n) {
        return n == null ? 0 : n.totalNewlines;
    }

    @Override
    protected void pull(Node n) {
        n.totalLength = len(n.left) + n.length + len(n.right);
        n.totalNewlines = nl(n.left) + n.newlines + nl(n.right);
    }

    @Override
    protected void checkNode(Node n) {
        if (n.length <= 0) {
            throw new IllegalStateException("empty piece");
        }
        if (n.newlines != store.newlines(n.inAdd, n.start, n.start + n.length)) {
            throw new IllegalStateException("wrong newline count in a piece");
        }
        if (n.totalLength != len(n.left) + n.length + len(n.right)) {
            throw new IllegalStateException("wrong subtree length");
        }
        if (n.totalNewlines != nl(n.left) + n.newlines + nl(n.right)) {
            throw new IllegalStateException("wrong subtree newline count");
        }
    }

    /** Checks balance, heights, subtree sums and the piece count. O(p log n). For tests. */
    public void checkInvariants() {
        int nodes = checkTree();
        if (nodes != pieces) {
            throw new IllegalStateException("piece count " + pieces + " but the tree has " + nodes + " nodes");
        }
    }

    // ---- editing

    @Override
    public void insert(int position, CharSequence text) {
        Checks.position(position, length());
        int n = text.length();
        if (n == 0) {
            return;
        }
        int addStart = store.append(text, work);
        int added = store.newlines(true, addStart, addStart + n);
        if (position > 0) {
            Node before = find(position - 1);
            if (foundOffset == before.length - 1 && before.inAdd && before.start + before.length == addStart) {
                // Typing: the piece just before the cursor ends where the add buffer ended, so extend it.
                root = grow(root, position - 1, n, added);
                return;
            }
        }
        root = splitAt(root, position);
        root = insertAt(root, position, new Node(true, addStart, n, added));
        pieces++;
    }

    @Override
    public void delete(int position, int count) {
        Checks.range(position, position + count, length());
        if (count == 0) {
            return;
        }
        root = splitAt(root, position);
        root = splitAt(root, position + count);
        int remaining = count;
        while (remaining > 0) {
            root = removeAt(root, position);
            remaining -= removedLength;
            pieces--;
        }
    }

    /** The node holding {@code position} (0 ≤ position < length); sets {@link #foundOffset}. */
    private Node find(int position) {
        Node n = root;
        while (n != null) {
            work.node();
            int leftLength = len(n.left);
            if (position < leftLength) {
                n = n.left;
            } else if (position < leftLength + n.length) {
                foundOffset = position - leftLength;
                return n;
            } else {
                position -= leftLength + n.length;
                n = n.right;
            }
        }
        throw new IllegalStateException("position past the end of the tree");
    }

    /** Adds {@code extra} characters and newlines to the piece holding {@code position}. */
    private Node grow(Node n, int position, int extra, int extraNewlines) {
        work.node();
        int leftLength = len(n.left);
        if (position < leftLength) {
            n.left = grow(n.left, position, extra, extraNewlines);
        } else if (position < leftLength + n.length) {
            n.length += extra;
            n.newlines += extraNewlines;
        } else {
            n.right = grow(n.right, position - leftLength - n.length, extra, extraNewlines);
        }
        update(n);
        return n;
    }

    /**
     * Makes {@code position} a piece boundary: if it falls strictly inside a
     * piece, that piece keeps its left part and the right part becomes a new
     * node right after it.
     */
    private Node splitAt(Node n, int position) {
        if (n == null) {
            return null;
        }
        work.node();
        int leftLength = len(n.left);
        if (position < leftLength) {
            n.left = splitAt(n.left, position);
        } else if (position == leftLength) {
            return n; // already a boundary
        } else if (position < leftLength + n.length) {
            int offset = position - leftLength;
            int rightNewlines = store.newlines(n.inAdd, n.start + offset, n.start + n.length);
            Node right = new Node(n.inAdd, n.start + offset, n.length - offset, rightNewlines);
            n.length = offset;
            n.newlines -= rightNewlines;
            n.right = insertFirst(n.right, right);
            pieces++;
        } else {
            n.right = splitAt(n.right, position - leftLength - n.length);
        }
        return rebalance(n);
    }

    /** Inserts {@code node} before everything else in the subtree. */
    private Node insertFirst(Node n, Node node) {
        if (n == null) {
            return node;
        }
        work.node();
        n.left = insertFirst(n.left, node);
        return rebalance(n);
    }

    /** Inserts {@code node} at {@code position}, which must be a piece boundary. */
    private Node insertAt(Node n, int position, Node node) {
        if (n == null) {
            return node;
        }
        work.node();
        int leftLength = len(n.left);
        if (position <= leftLength) {
            n.left = insertAt(n.left, position, node);
        } else {
            n.right = insertAt(n.right, position - leftLength - n.length, node);
        }
        return rebalance(n);
    }

    /** Removes the piece that starts at {@code position}; sets {@link #removedLength}. */
    private Node removeAt(Node n, int position) {
        work.node();
        int leftLength = len(n.left);
        if (position < leftLength) {
            n.left = removeAt(n.left, position);
        } else if (position == leftLength) {
            removedLength = n.length;
            return remove(n);
        } else {
            n.right = removeAt(n.right, position - leftLength - n.length);
        }
        return rebalance(n);
    }

    // ---- reading

    @Override
    public char charAt(int position) {
        Checks.index(position, length());
        Node n = find(position);
        work.visited(1);
        return store.charAt(n.inAdd, n.start + foundOffset);
    }

    @Override
    public String substring(int start, int end) {
        Checks.range(start, end, length());
        char[] out = new char[end - start];
        CharReader reader = reader(start);
        for (int i = 0; i < out.length; i++) {
            out[i] = reader.next();
        }
        return new String(out);
    }

    @Override
    public int length() {
        return len(root);
    }

    @Override
    public int lineCount() {
        return nl(root) + 1;
    }

    /**
     * Descends to the piece holding the line-th newline, skipping whole
     * subtrees by their newline counts, then finds the newline inside the
     * piece with a binary search in the line-start array.
     */
    @Override
    public int lineStart(int line) {
        Checks.line(line, lineCount());
        if (line == 0) {
            return 0;
        }
        Node n = root;
        int base = 0;
        int k = line;
        while (n != null) {
            work.node();
            int leftNewlines = nl(n.left);
            if (k <= leftNewlines) {
                n = n.left;
            } else if (k <= leftNewlines + n.newlines) {
                int inPiece = store.lineStartAfter(n.inAdd, n.start, k - leftNewlines) - n.start;
                return base + len(n.left) + inPiece;
            } else {
                k -= leftNewlines + n.newlines;
                base += len(n.left) + n.length;
                n = n.right;
            }
        }
        throw new IllegalStateException("line count out of sync with the tree");
    }

    @Override
    public int lineOf(int position) {
        Checks.position(position, length());
        Node n = root;
        int line = 0;
        while (n != null) {
            work.node();
            int leftLength = len(n.left);
            if (position < leftLength) {
                n = n.left;
            } else {
                line += nl(n.left);
                int offset = position - leftLength;
                if (offset < n.length) {
                    return line + store.newlines(n.inAdd, n.start, n.start + offset);
                }
                line += n.newlines;
                position = offset - n.length;
                n = n.right;
            }
        }
        return line;
    }

    @Override
    public CharReader reader(int position) {
        Checks.position(position, length());
        return new TreeReader(position);
    }

    /**
     * In-order walk from a position. The stack holds the ancestors still to be
     * visited; an AVL tree of up to 2^31 nodes is less than 46 levels deep.
     */
    private final class TreeReader implements CharReader {
        private final Node[] stack = new Node[64];
        private int top;
        private Node current;
        private int offset;
        private int next;

        TreeReader(int position) {
            next = position;
            Node n = root;
            int pos = position;
            while (n != null) {
                work.node();
                int leftLength = len(n.left);
                if (pos < leftLength) {
                    stack[top++] = n;
                    n = n.left;
                } else if (pos < leftLength + n.length) {
                    current = n;
                    offset = pos - leftLength;
                    return;
                } else {
                    pos -= leftLength + n.length;
                    n = n.right;
                }
            }
        }

        @Override
        public boolean hasNext() {
            return current != null;
        }

        @Override
        public char next() {
            if (current == null) {
                throw Checks.endOfText();
            }
            char c = store.charAt(current.inAdd, current.start + offset);
            work.visited(1);
            next++;
            if (++offset == current.length) {
                advance();
            }
            return c;
        }

        private void advance() {
            Node n = current.right;
            while (n != null) {
                work.node();
                stack[top++] = n;
                n = n.left;
            }
            current = top > 0 ? stack[--top] : null;
            offset = 0;
        }

        @Override
        public int position() {
            return next;
        }
    }

    @Override
    public int pieceCount() {
        return pieces;
    }

    @Override
    public long memoryBytes() {
        return store.memoryBytes() + (long) pieces * NODE_BYTES;
    }
}
