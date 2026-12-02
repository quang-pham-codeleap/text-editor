package texteditor.core;

/**
 * What the last search step did.
 *
 * @param operation "search" for a full scan, "update" for the incremental update after an edit
 * @param matches   number of matches afterwards
 * @param work      time and work of the step
 */
public record SearchStats(String operation, int matches, Work work) {
}
