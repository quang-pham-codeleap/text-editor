package texteditor.core;

/** The work and time of one operation, as counted by a {@link WorkCounter}. */
public record Work(long nanos, long charsCopied, long charsVisited, long nodesVisited,
                   long comparisons, long matchesMoved) {
}
