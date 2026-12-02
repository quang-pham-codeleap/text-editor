package texteditor.core.search;

/** Receives match positions from a {@link Matcher}, in increasing order. */
@FunctionalInterface
public interface MatchSink {
    void found(int position);
}
