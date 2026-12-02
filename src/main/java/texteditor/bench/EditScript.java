package texteditor.bench;

import java.util.Random;
import texteditor.core.Editor;
import texteditor.core.buffer.TextBuffer;

/** Seeded sequences of edits, so every buffer (and the tests' reference model) gets exactly the same ones. */
public final class EditScript {

    private static final int MAX_CHUNK = 20;

    private EditScript() {
    }

    /** At {@code position}, remove {@code removeCount} characters and insert {@code text}. */
    public record Op(int position, int removeCount, String text) {

        public void applyTo(Editor editor) {
            editor.edit(position, removeCount, text);
        }

        public void applyTo(TextBuffer buffer) {
            if (removeCount > 0) {
                buffer.delete(position, removeCount);
            }
            if (!text.isEmpty()) {
                buffer.insert(position, text);
            }
        }

        /** Applies the edit to a reference string and returns the removed text. */
        public String applyTo(StringBuilder reference) {
            String removed = reference.substring(position, position + removeCount);
            reference.replace(position, position + removeCount, text);
            return removed;
        }
    }

    /**
     * Inserts, deletes and replacements of 1–20 characters, a third each,
     * spread evenly over the start, the middle, the end and random positions.
     */
    public static Op[] mixed(long seed, int initialLength, int count) {
        return generate(seed, initialLength, count, false);
    }

    /** The same mix of operations, all at uniformly random positions. */
    public static Op[] scattered(long seed, int initialLength, int count) {
        return generate(seed, initialLength, count, true);
    }

    private static Op[] generate(long seed, int initialLength, int count, boolean scattered) {
        Random random = new Random(seed);
        Op[] ops = new Op[count];
        int length = initialLength;
        for (int i = 0; i < count; i++) {
            int kind = length == 0 ? 0 : random.nextInt(3); // 0 insert, 1 delete, 2 replace
            int region = scattered ? 3 : random.nextInt(4); // start, middle, end, random
            int limit = kind == 0 ? length : length - 1;    // a delete needs a character at the position
            int position = switch (region) {
                case 0 -> random.nextInt(Math.min(limit, 16) + 1);
                case 1 -> Math.max(0, Math.min(limit, limit / 2 + random.nextInt(33) - 16));
                case 2 -> limit - random.nextInt(Math.min(limit, 16) + 1);
                default -> random.nextInt(limit + 1);
            };
            int remove = kind == 0 ? 0 : 1 + random.nextInt(Math.min(MAX_CHUNK, length - position));
            String text = kind == 1 ? "" : randomText(random, 1 + random.nextInt(MAX_CHUNK));
            ops[i] = new Op(position, remove, text);
            length += text.length() - remove;
        }
        return ops;
    }

    /** Lower-case letters with some spaces and newlines. */
    static String randomText(Random random, int length) {
        char[] out = new char[length];
        for (int i = 0; i < length; i++) {
            int r = random.nextInt(100);
            out[i] = r < 5 ? '\n' : r < 20 ? ' ' : (char) ('a' + random.nextInt(26));
        }
        return new String(out);
    }
}
