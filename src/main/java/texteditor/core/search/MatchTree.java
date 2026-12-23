package texteditor.core.search;

import texteditor.core.WorkCounter;
import texteditor.core.util.AvlNode;
import texteditor.core.util.AvlTree;

/**
 * Match positions in an AVL tree, one node per match, in position order.
 *
 * <p>A node does not store its position. It stores its distance from the
 * previous match (the first match: its distance from 0), plus the sum of the
 * distances and the number of nodes in its subtree. A match's position is the
 * sum of the distances up to and including it, added up on the way down.
 * That makes a shift cheap: moving every match after an edit by L changes
 * one distance (the first match after the edit) and the sums on its path to
 * the root. Rotations keep the order, so the distances stay valid and only
 * the sums are recomputed. Same shape as the piece tree (a length per node and
 * its subtree's sum), so both use {@link AvlTree}.
 *
 * <ul>
 *   <li>get, indexAtOrAfter: O(log k)</li>
 *   <li>add, shiftFrom: O(log k)</li>
 *   <li>setAll: O(k), built balanced from the sorted positions, without rotations</li>
 *   <li>removeRange: O((r + 1) log k) to remove r matches</li>
 * </ul>
 */
public final class MatchTree extends AvlTree<MatchTree.Node> implements MatchList {

    static final class Node extends AvlNode<Node> {
        int distance;      // position minus the previous match's position
        int totalDistance; // sum of distance over the subtree
        int size;          // nodes in the subtree

        Node(int distance) {
            this.distance = distance;
            this.totalDistance = distance;
            this.size = 1;
        }
    }

    private final WorkCounter work;
    private int removedDistance; // set by removeAt

    public MatchTree(WorkCounter work) {
        this.work = work;
    }

    @Override
    public String name() {
        return "Match tree";
    }

    @Override
    public int size() {
        return size(root);
    }

    @Override
    public int get(int index) {
        if (index < 0 || index >= size()) {
            throw new IndexOutOfBoundsException("match " + index + " outside 0.." + (size() - 1));
        }
        Node n = root;
        int base = 0; // position of the match just before n's subtree
        while (true) {
            work.node();
            int leftSize = size(n.left);
            if (index < leftSize) {
                n = n.left;
            } else {
                base += sum(n.left) + n.distance;
                if (index == leftSize) {
                    return base;
                }
                index -= leftSize + 1;
                n = n.right;
            }
        }
    }

    @Override
    public int indexAtOrAfter(int position) {
        Node n = root;
        int base = 0;
        int rank = 0;
        int result = size();
        while (n != null) {
            work.node();
            int here = base + sum(n.left) + n.distance;
            if (here >= position) {
                result = rank + size(n.left);
                n = n.left;
            } else {
                base = here;
                rank += size(n.left) + 1;
                n = n.right;
            }
        }
        return result;
    }

    @Override
    public void add(int position) {
        int index = indexAtOrAfter(position);
        int previous = index > 0 ? get(index - 1) : 0;
        int distance = position - previous;
        root = insertAt(root, index, new Node(distance));
        if (index + 1 < size()) {
            root = addDistance(root, index + 1, -distance); // the next match is now closer to its predecessor
        }
    }

    @Override
    public void removeRange(int from, int to) {
        if (from >= to) {
            return;
        }
        int i = indexAtOrAfter(from);
        int j = indexAtOrAfter(to);
        int carried = 0;
        for (int r = i; r < j; r++) {
            root = removeAt(root, i);
            carried += removedDistance;
        }
        if (carried != 0 && i < size()) {
            root = addDistance(root, i, carried); // the next match now measures from further back
        }
    }

    @Override
    public void shiftFrom(int position, int delta) {
        int i = indexAtOrAfter(position);
        if (delta != 0 && i < size()) {
            root = addDistance(root, i, delta);
        }
    }

    @Override
    public void setAll(int[] sorted) {
        root = build(sorted, 0, sorted.length);
    }

    /** A balanced tree of sorted[from, to): the middle match is the root, each half a subtree. */
    private Node build(int[] sorted, int from, int to) {
        if (from == to) {
            return null;
        }
        work.node();
        int middle = (from + to) >>> 1;
        Node n = new Node(middle == 0 ? sorted[0] : sorted[middle] - sorted[middle - 1]);
        n.left = build(sorted, from, middle);
        n.right = build(sorted, middle + 1, to);
        update(n);
        return n;
    }

    @Override
    public int[] toArray() {
        int[] out = new int[size()];
        collect(root, 0, out, 0);
        return out;
    }

    @Override
    public void checkInvariants() {
        checkTree();
        int[] positions = toArray();
        for (int i = 0; i < positions.length; i++) {
            if (positions[i] < 0 || (i > 0 && positions[i] <= positions[i - 1])) {
                throw new IllegalStateException("distances do not give increasing positions at match " + i);
            }
        }
    }

    @Override
    protected void pull(Node n) {
        n.size = size(n.left) + 1 + size(n.right);
        n.totalDistance = sum(n.left) + n.distance + sum(n.right);
    }

    @Override
    protected void checkNode(Node n) {
        if (n.size != size(n.left) + 1 + size(n.right)) {
            throw new IllegalStateException("wrong subtree size");
        }
        if (n.totalDistance != sum(n.left) + n.distance + sum(n.right)) {
            throw new IllegalStateException("wrong subtree distance sum");
        }
    }

    /** In-order walk; {@code base} is the position before this subtree. Returns the next free index. */
    private int collect(Node n, int base, int[] out, int index) {
        if (n == null) {
            return index;
        }
        index = collect(n.left, base, out, index);
        int here = base + sum(n.left) + n.distance;
        out[index++] = here;
        return collect(n.right, here, out, index);
    }

    private Node insertAt(Node n, int index, Node node) {
        if (n == null) {
            return node;
        }
        work.node();
        int leftSize = size(n.left);
        if (index <= leftSize) {
            n.left = insertAt(n.left, index, node);
        } else {
            n.right = insertAt(n.right, index - leftSize - 1, node);
        }
        return rebalance(n);
    }

    private Node removeAt(Node n, int index) {
        work.node();
        int leftSize = size(n.left);
        if (index < leftSize) {
            n.left = removeAt(n.left, index);
        } else if (index == leftSize) {
            removedDistance = n.distance;
            return remove(n);
        } else {
            n.right = removeAt(n.right, index - leftSize - 1);
        }
        return rebalance(n);
    }

    private Node addDistance(Node n, int index, int delta) {
        work.node();
        int leftSize = size(n.left);
        if (index < leftSize) {
            n.left = addDistance(n.left, index, delta);
        } else if (index == leftSize) {
            n.distance += delta;
        } else {
            n.right = addDistance(n.right, index - leftSize - 1, delta);
        }
        pull(n);
        return n;
    }

    private static int size(Node n) {
        return n == null ? 0 : n.size;
    }

    private static int sum(Node n) {
        return n == null ? 0 : n.totalDistance;
    }
}
