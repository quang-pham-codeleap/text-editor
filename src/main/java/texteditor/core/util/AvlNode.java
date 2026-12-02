package texteditor.core.util;

/**
 * A node of an {@link AvlTree}. Subclasses add the value they store and the
 * sums of that value over their subtree.
 *
 * @param <N> the concrete node type
 */
public abstract class AvlNode<N extends AvlNode<N>> {
    public N left;
    public N right;
    /** Height of the subtree rooted here; a leaf has height 1. */
    public int height = 1;
}
