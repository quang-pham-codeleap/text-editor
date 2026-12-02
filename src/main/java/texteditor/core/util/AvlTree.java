package texteditor.core.util;

/**
 * AVL balancing shared by the piece tree and the match tree.
 *
 * <p>Both trees are ordered by position, not by a key: each node stores a
 * length (a piece's length, or the distance to the previous match) and the
 * sum of those lengths over its subtree. A subclass says how to recompute
 * those sums ({@link #pull}) and how to check them ({@link #checkNode});
 * rotations, rebalancing and node removal live here. Rotations keep the
 * in-order sequence of nodes, so they never change what the tree means, only
 * which sums have to be recomputed.
 *
 * @param <N> the node type
 */
public abstract class AvlTree<N extends AvlNode<N>> {

    /** Root of the tree, or null when it is empty. */
    protected N root;

    private int checkedNodes;

    /** Recomputes the subtree sums of {@code n} from its own value and its children's sums. */
    protected abstract void pull(N n);

    /** Throws IllegalStateException when the sums stored in {@code n} disagree with its children. */
    protected abstract void checkNode(N n);

    protected static int height(AvlNode<?> n) {
        return n == null ? 0 : n.height;
    }

    /** Recomputes the height and sums of {@code n} after one of its children changed. O(1). */
    protected final void update(N n) {
        n.height = 1 + Math.max(height(n.left), height(n.right));
        pull(n);
    }

    /**
     * Updates {@code n} and rotates when its two subtrees differ in height by
     * more than one. Returns the new root of this subtree. O(1).
     */
    protected final N rebalance(N n) {
        update(n);
        int balance = height(n.left) - height(n.right);
        if (balance > 1) {
            if (height(n.left.left) < height(n.left.right)) {
                n.left = rotateLeft(n.left);
            }
            return rotateRight(n);
        }
        if (balance < -1) {
            if (height(n.right.right) < height(n.right.left)) {
                n.right = rotateRight(n.right);
            }
            return rotateLeft(n);
        }
        return n;
    }

    private N rotateRight(N y) {
        N x = y.left;
        y.left = x.right;
        x.right = y;
        update(y);
        update(x);
        return x;
    }

    private N rotateLeft(N x) {
        N y = x.right;
        x.right = y.left;
        y.left = x;
        update(x);
        update(y);
        return y;
    }

    /**
     * Unlinks {@code n} and returns the root of what is left of its subtree.
     * A node with two children is replaced by its in-order successor (the node
     * itself moves, no values are copied), so the order of the remaining nodes
     * is unchanged. O(log size).
     */
    protected final N remove(N n) {
        if (n.left == null) {
            return n.right;
        }
        if (n.right == null) {
            return n.left;
        }
        N successor = n.right;
        while (successor.left != null) {
            successor = successor.left;
        }
        successor.right = removeMin(n.right);
        successor.left = n.left;
        return rebalance(successor);
    }

    private N removeMin(N n) {
        if (n.left == null) {
            return n.right;
        }
        n.left = removeMin(n.left);
        return rebalance(n);
    }

    /**
     * Checks the height and balance of every node, and its sums through
     * {@link #checkNode}. Returns the number of nodes. O(size).
     */
    protected final int checkTree() {
        checkedNodes = 0;
        checkHeights(root);
        return checkedNodes;
    }

    private int checkHeights(N n) {
        if (n == null) {
            return 0;
        }
        int leftHeight = checkHeights(n.left);
        int rightHeight = checkHeights(n.right);
        if (n.height != 1 + Math.max(leftHeight, rightHeight)) {
            throw new IllegalStateException("stored height " + n.height + " is wrong");
        }
        if (Math.abs(leftHeight - rightHeight) > 1) {
            throw new IllegalStateException("node is out of balance: " + leftHeight + " vs " + rightHeight);
        }
        checkNode(n);
        checkedNodes++;
        return n.height;
    }
}
