package texteditor.core;

/**
 * What the last edit did to the buffer.
 *
 * @param operation type, insert, delete, replace, undo or redo
 * @param position  where the edit happened
 * @param removed   characters removed
 * @param inserted  characters inserted
 * @param work      time and work of the buffer calls, including reading the removed text for the history
 * @param pieces    pieces in the buffer afterwards, 0 for buffers without pieces
 */
public record EditStats(String operation, int position, int removed, int inserted, Work work, int pieces) {
}
