package texteditor.core.search;

/**
 * The positions of all matches, in increasing order, with no duplicates.
 * Two implementations: {@link SortedArrayMatchList} and {@link MatchTree}.
 */
public interface MatchList {

    String name();

    int size();

    /** Position of the match with index {@code index} (0-based, in position order). */
    int get(int index);

    /** Index of the first match at or after {@code position}; {@link #size()} if there is none. */
    int indexAtOrAfter(int position);

    /** Adds a match at {@code position}, which must not be in the list yet. */
    void add(int position);

    /** Removes every match with from ≤ position < to. */
    void removeRange(int from, int to);

    /**
     * Adds {@code delta} to every match at or after {@code position}. The
     * caller makes sure the order stays strict: no match may land on or
     * before an earlier one.
     */
    void shiftFrom(int position, int delta);

    /** Replaces the whole list with {@code sorted}, which is in increasing order without duplicates. O(k). */
    void setAll(int[] sorted);

    /** All positions in order. O(k). */
    int[] toArray();

    /** Checks the internal structure; throws IllegalStateException if it is broken. For tests. */
    void checkInvariants();
}
