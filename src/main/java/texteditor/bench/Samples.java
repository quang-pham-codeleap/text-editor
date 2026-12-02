package texteditor.bench;

import java.util.Arrays;
import texteditor.core.Work;

/** Per-operation measurements of one experiment configuration, summarised as median and p95. */
final class Samples {

    private final long[] nanos;
    private final long[] copied;
    private final long[] visited;
    private final long[] nodes;
    private final long[] comparisons;
    private final long[] moved;
    private int size;

    Samples(int capacity) {
        nanos = new long[capacity];
        copied = new long[capacity];
        visited = new long[capacity];
        nodes = new long[capacity];
        comparisons = new long[capacity];
        moved = new long[capacity];
    }

    void add(long time, Work work) {
        nanos[size] = time;
        copied[size] = work.charsCopied();
        visited[size] = work.charsVisited();
        nodes[size] = work.nodesVisited();
        comparisons[size] = work.comparisons();
        moved[size] = work.matchesMoved();
        size++;
    }

    void clear() {
        size = 0;
    }

    int size() {
        return size;
    }

    long medianNanos() {
        return percentile(nanos, 0.5);
    }

    long p95Nanos() {
        return percentile(nanos, 0.95);
    }

    long medianCopied() {
        return percentile(copied, 0.5);
    }

    long p95Copied() {
        return percentile(copied, 0.95);
    }

    long medianVisited() {
        return percentile(visited, 0.5);
    }

    long medianNodes() {
        return percentile(nodes, 0.5);
    }

    long p95Nodes() {
        return percentile(nodes, 0.95);
    }

    long medianComparisons() {
        return percentile(comparisons, 0.5);
    }

    long medianMoved() {
        return percentile(moved, 0.5);
    }

    /** Nearest-rank percentile of the first {@code size} values. */
    private long percentile(long[] values, double p) {
        if (size == 0) {
            return 0;
        }
        long[] sorted = Arrays.copyOf(values, size);
        Arrays.sort(sorted);
        int rank = (int) Math.ceil(p * size);
        return sorted[Math.max(0, rank - 1)];
    }
}
