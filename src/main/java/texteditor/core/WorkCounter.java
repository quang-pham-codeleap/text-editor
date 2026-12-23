package texteditor.core;

/**
 * Counts the work one operation does. The buffer, the matchers and the match
 * lists all add to the same counter. To measure a step, call {@link #start()},
 * run it, and call {@link #stop()} for its {@link Work}.
 */
public final class WorkCounter {

    private long charsCopied;
    private long charsVisited;
    private long nodesVisited;
    private long comparisons;
    private long matchesMoved;
    private long startNanos;

    /** Characters written or moved inside an array (shifting, growing, appending). */
    public void copied(long chars) {
        charsCopied += chars;
    }

    /** Characters read. */
    public void visited(long chars) {
        charsVisited += chars;
    }

    /** One piece, tree node or array slot looked at while searching for a position. */
    public void node() {
        nodesVisited++;
    }

    /** One character comparison made by a matcher. */
    public void compared() {
        comparisons++;
    }

    /** Match positions moved or rewritten in a match list. */
    public void moved(long matches) {
        matchesMoved += matches;
    }

    /** Starts measuring a step: resets the counts, then starts the clock. */
    public void start() {
        reset();
        startNanos = System.nanoTime();
    }

    /** Stops the clock and returns the time and counts since {@link #start()}. */
    public Work stop() {
        return snapshot(System.nanoTime() - startNanos);
    }

    public void reset() {
        charsCopied = 0;
        charsVisited = 0;
        nodesVisited = 0;
        comparisons = 0;
        matchesMoved = 0;
    }

    /** The counts so far, together with the time the caller measured. */
    public Work snapshot(long nanos) {
        return new Work(nanos, charsCopied, charsVisited, nodesVisited, comparisons, matchesMoved);
    }
}
