package texteditor.bench;

import java.util.Arrays;
import java.util.Random;

/** Generated test documents. Same seed, same text. */
public final class DocGen {

    /** No word contains a 'z', so a planted "zebra" is the only one in the text. */
    private static final String[] WORDS = {
        "alpha", "beta", "gamma", "delta", "epsilon", "lorem", "ipsum", "dolor", "sit", "amet",
        "piece", "tree", "table", "buffer", "gap", "search", "match", "undo", "redo", "cursor",
        "line", "text", "editor", "node", "array", "list", "stack", "queue", "hash", "graph",
    };

    private DocGen() {
    }

    /** Random words from a small vocabulary, in lines of 40–80 characters, cut to exactly {@code length}. */
    public static String words(long seed, int length) {
        Random random = new Random(seed);
        StringBuilder out = new StringBuilder(length + 16);
        int lineLength = 0;
        int lineTarget = 40 + random.nextInt(41);
        while (out.length() < length) {
            String word = WORDS[random.nextInt(WORDS.length)];
            if (lineLength > 0) {
                if (lineLength + 1 + word.length() > lineTarget) {
                    out.append('\n');
                    lineLength = 0;
                    lineTarget = 40 + random.nextInt(41);
                } else {
                    out.append(' ');
                    lineLength++;
                }
            }
            out.append(word);
            lineLength += word.length();
        }
        out.setLength(length);
        return out.toString();
    }

    /** {@link #words} text of {@code length} characters with exactly {@code count} copies of {@code query} planted at random places. */
    public static String planted(long seed, int length, String query, int count) {
        int fillerLength = length - count * query.length();
        if (fillerLength < 0) {
            throw new IllegalArgumentException("document too short for " + count + " copies of the query");
        }
        String filler = words(seed, fillerLength);
        Random random = new Random(seed + 1);
        int[] cuts = new int[count];
        for (int i = 0; i < count; i++) {
            cuts[i] = random.nextInt(fillerLength + 1);
        }
        Arrays.sort(cuts);
        StringBuilder out = new StringBuilder(length);
        int previous = 0;
        for (int cut : cuts) {
            out.append(filler, previous, cut).append(query);
            previous = cut;
        }
        out.append(filler, previous, fillerLength);
        return out.toString();
    }

    /** "aaa…ab" repeated: the worst case for the naive matcher with a query like "aaab". */
    public static String adversarial(int length, int period) {
        char[] out = new char[length];
        for (int i = 0; i < length; i++) {
            out[i] = (i + 1) % period == 0 ? 'b' : 'a';
        }
        return new String(out);
    }
}
