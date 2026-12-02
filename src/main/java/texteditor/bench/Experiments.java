package texteditor.bench;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Random;
import javax.swing.text.BadLocationException;
import javax.swing.text.GapContent;
import texteditor.core.Editor;
import texteditor.core.WorkCounter;
import texteditor.core.buffer.BufferKind;
import texteditor.core.buffer.TextBuffer;
import texteditor.core.history.CopyHistory;
import texteditor.core.search.KmpMatcher;
import texteditor.core.search.MatchTree;
import texteditor.core.search.Matcher;
import texteditor.core.search.NaiveMatcher;
import texteditor.core.search.Search;
import texteditor.core.search.SortedArrayMatchList;

/**
 * The five experiments of spec section 7. Each prints a table and writes one
 * CSV file; every row reports the median and the 95th percentile over many
 * repetitions, measured after a JVM warm-up.
 */
final class Experiments {

    /** Sizes and repetition counts. */
    record Config(int[] editSizes, int editOps, int sessionSize, int sessionEdits,
                  int matcherSize, int matcherRepeats,
                  int updateSize, int[] updateMatches, int updateEdits,
                  int[] historySizes, int[] historyEdits) {

        static Config full() {
            return new Config(new int[] {10_000, 100_000, 1_000_000}, 1_000, 100_000, 10_000,
                    1_000_000, 15,
                    1_000_000, new int[] {10, 10_000}, 1_000,
                    new int[] {10_000, 100_000}, new int[] {100, 1_000, 10_000});
        }

        static Config quick() {
            return new Config(new int[] {10_000, 100_000}, 200, 100_000, 2_000,
                    100_000, 5,
                    100_000, new int[] {10, 1_000}, 200,
                    new int[] {10_000}, new int[] {100, 1_000});
        }
    }

    private enum Where { START, MIDDLE, END, RANDOM }

    private static final String PAYLOAD = "12345678";
    private static final String SWING_GAP_CONTENT = "Swing GapContent";
    private static final long COPY_HISTORY_LIMIT_BYTES = 512L * 1024 * 1024;

    private final Config config;
    private final Path outDir;
    private final PrintStream out;
    private final WorkCounter work = new WorkCounter();

    Experiments(Config config, Path outDir, PrintStream out) {
        this.config = config;
        this.outDir = outDir;
        this.out = out;
    }

    void runAll() throws IOException {
        warmUp();
        editLatency();
        longSession();
        matchers();
        matchUpdate();
        historyCost();
    }

    private void section(String title) {
        out.println();
        out.println("== " + title);
    }

    private static String micros(long nanos) {
        return String.format(Locale.ROOT, "%.2f", nanos / 1e3);
    }

    // ---- warm-up

    /** Runs every code path for a while so the JIT has compiled it before anything is timed. */
    private void warmUp() {
        out.print("Warming up the JVM ... ");
        out.flush();
        String document = DocGen.words(1, 100_000);
        EditScript.Op[] ops = EditScript.mixed(2, document.length(), 4_000);
        for (BufferKind kind : BufferKind.values()) {
            Editor editor = new Editor(kind, document);
            editor.setQuery("alpha");
            for (EditScript.Op op : ops) {
                op.applyTo(editor);
            }
            int steps = 0;
            while (editor.undo()) {
                steps++;
            }
            while (editor.redo()) {
                steps--;
            }
            if (steps != 0) {
                throw new IllegalStateException("undo and redo counts differ during warm-up");
            }
            new NaiveMatcher().scan(editor.buffer(), 0, editor.length(), "alpha".toCharArray(), p -> { }, work);
        }
        EditTarget swing = target(SWING_GAP_CONTENT, document);
        Random random = new Random(3);
        for (int i = 0; i < 20_000; i++) {
            int position = random.nextInt(swing.length() + 1);
            swing.insert(position, PAYLOAD);
            swing.delete(position, PAYLOAD.length());
        }
        out.println("done");
    }

    // ---- 1. edit latency

    /** Something that can be edited: one of our buffers, or Swing's GapContent for comparison. */
    private interface EditTarget {
        int length();

        void insert(int position, String text);

        void delete(int position, int count);

        /** False for GapContent, which has no work counters. */
        boolean counted();
    }

    private EditTarget target(String name, String document) {
        for (BufferKind kind : BufferKind.values()) {
            if (kind.label().equals(name)) {
                TextBuffer buffer = kind.create(document, work);
                return new EditTarget() {
                    @Override
                    public int length() {
                        return buffer.length();
                    }

                    @Override
                    public void insert(int position, String text) {
                        buffer.insert(position, text);
                    }

                    @Override
                    public void delete(int position, int count) {
                        buffer.delete(position, count);
                    }

                    @Override
                    public boolean counted() {
                        return true;
                    }
                };
            }
        }
        GapContent content = new GapContent(document.length() + 64);
        try {
            content.insertString(0, document);
        } catch (BadLocationException e) {
            throw new IllegalStateException(e);
        }
        return new EditTarget() {
            @Override
            public int length() {
                return content.length() - 1; // GapContent always ends with an implied '\n'
            }

            @Override
            public void insert(int position, String text) {
                try {
                    content.insertString(position, text);
                } catch (BadLocationException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            public void delete(int position, int count) {
                try {
                    content.remove(position, count);
                } catch (BadLocationException e) {
                    throw new IllegalStateException(e);
                }
            }

            @Override
            public boolean counted() {
                return false;
            }
        };
    }

    private void editLatency() throws IOException {
        section("1. Which edits get slow as the text grows? (insert then delete " + PAYLOAD.length()
                + " chars, " + config.editOps() + " times per row; times in µs)");
        out.printf("%-10s %-17s %-7s %10s %10s %11s %10s %10s %11s%n", "size", "buffer", "where",
                "ins med", "ins p95", "ins copied", "del med", "del p95", "del copied");
        String[] targets = {BufferKind.ARRAY.label(), BufferKind.GAP.label(), BufferKind.PIECE_TABLE.label(),
            BufferKind.PIECE_TREE.label(), SWING_GAP_CONTENT};
        try (Csv csv = new Csv(outDir.resolve("edit-latency.csv"), "size", "buffer", "position", "operation",
                "median_ns", "p95_ns", "median_chars_copied", "p95_chars_copied", "median_nodes_visited")) {
            for (int size : config.editSizes()) {
                String document = DocGen.words(11, size);
                for (String name : targets) {
                    for (Where where : Where.values()) {
                        EditTarget target = target(name, document);
                        Samples inserts = new Samples(config.editOps());
                        Samples deletes = new Samples(config.editOps());
                        Random random = new Random(5);
                        for (int i = 0; i < config.editOps(); i++) {
                            int n = target.length();
                            int position = switch (where) {
                                case START -> 0;
                                case MIDDLE -> n / 2;
                                case END -> n;
                                case RANDOM -> random.nextInt(n + 1);
                            };
                            work.reset();
                            long start = System.nanoTime();
                            target.insert(position, PAYLOAD);
                            long time = System.nanoTime() - start;
                            inserts.add(time, work.snapshot(time));

                            work.reset();
                            start = System.nanoTime();
                            target.delete(position, PAYLOAD.length());
                            time = System.nanoTime() - start;
                            deletes.add(time, work.snapshot(time));
                        }
                        boolean counted = target.counted();
                        String position = where.name().toLowerCase(Locale.ROOT);
                        for (int op = 0; op < 2; op++) {
                            Samples s = op == 0 ? inserts : deletes;
                            csv.row(size, name, position, op == 0 ? "insert" : "delete", s.medianNanos(), s.p95Nanos(),
                                    counted ? s.medianCopied() : "", counted ? s.p95Copied() : "",
                                    counted ? s.medianNodes() : "");
                        }
                        out.printf("%,-10d %-17s %-7s %10s %10s %,11d %10s %10s %,11d%n", size, name, position,
                                micros(inserts.medianNanos()), micros(inserts.p95Nanos()), inserts.medianCopied(),
                                micros(deletes.medianNanos()), micros(deletes.p95Nanos()), deletes.medianCopied());
                    }
                }
            }
        }
        out.println("(Swing GapContent has no work counters; its copied column shows 0.)");
    }

    // ---- 2. long session

    private void longSession() throws IOException {
        int size = config.sessionSize();
        int edits = config.sessionEdits();
        section("2. What does a long editing session do to the pieces? (" + String.format(Locale.ROOT, "%,d", edits)
                + " scattered edits on " + String.format(Locale.ROOT, "%,d", size) + " chars; per-edit values over each block)");
        out.printf("%-12s %8s %8s %11s %11s %10s %10s%n", "buffer", "edits", "pieces", "nodes med", "nodes p95",
                "µs med", "µs p95");
        String document = DocGen.words(12, size);
        EditScript.Op[] ops = EditScript.scattered(13, size, edits);
        int block = Math.max(1, edits / 10);
        try (Csv csv = new Csv(outDir.resolve("long-session.csv"), "buffer", "edits_done", "pieces",
                "median_nodes_visited", "p95_nodes_visited", "median_ns", "p95_ns")) {
            for (BufferKind kind : new BufferKind[] {BufferKind.PIECE_TABLE, BufferKind.PIECE_TREE}) {
                TextBuffer buffer = kind.create(document, work);
                Samples samples = new Samples(block);
                for (int i = 0; i < ops.length; i++) {
                    work.reset();
                    long start = System.nanoTime();
                    ops[i].applyTo(buffer);
                    long time = System.nanoTime() - start;
                    samples.add(time, work.snapshot(time));
                    if (samples.size() == block || i + 1 == ops.length) {
                        csv.row(kind.label(), i + 1, buffer.pieceCount(), samples.medianNodes(), samples.p95Nodes(),
                                samples.medianNanos(), samples.p95Nanos());
                        out.printf("%-12s %,8d %,8d %,11d %,11d %10s %10s%n", kind.label(), i + 1, buffer.pieceCount(),
                                samples.medianNodes(), samples.p95Nodes(), micros(samples.medianNanos()),
                                micros(samples.p95Nanos()));
                        samples.clear();
                    }
                }
            }
        }
    }

    // ---- 3. matchers

    private void matchers() throws IOException {
        int size = config.matcherSize();
        section("3. How much does a smarter matcher save? (full scan of " + String.format(Locale.ROOT, "%,d", size)
                + " chars in a piece tree, " + config.matcherRepeats() + " runs per row)");
        out.printf("%-6s %-16s %4s %9s %-6s %10s %10s %13s %9s%n", "text", "query", "m", "matches", "algo",
                "µs med", "µs p95", "comparisons", "per char");
        String words = DocGen.words(21, size);
        String worstCase = DocGen.adversarial(size, 1000);
        String[][] cases = {
            {"words", "e"},
            {"words", "al"},
            {"words", "alpha"},
            {"words", "gamma delta"},
            {"words", words.substring(size / 2, size / 2 + 32)},
            {"a…ab", "a".repeat(3) + "b"},
            {"a…ab", "a".repeat(15) + "b"},
            {"a…ab", "a".repeat(63) + "b"},
        };
        Matcher[] matchers = {new NaiveMatcher(), new KmpMatcher()};
        try (Csv csv = new Csv(outDir.resolve("matchers.csv"), "text", "query", "query_length", "matches", "matcher",
                "median_ns", "p95_ns", "chars_read", "comparisons", "comparisons_per_char")) {
            for (String[] c : cases) {
                String text = c[0].equals("words") ? words : worstCase;
                TextBuffer buffer = BufferKind.PIECE_TREE.create(text, work);
                char[] query = c[1].toCharArray();
                for (Matcher matcher : matchers) {
                    Samples samples = new Samples(config.matcherRepeats());
                    int[] found = new int[1];
                    for (int r = 0; r < 3; r++) { // unmeasured runs, so this loop is compiled before we time it
                        matcher.scan(buffer, 0, buffer.length(), query, p -> found[0]++, work);
                    }
                    for (int r = 0; r < config.matcherRepeats(); r++) {
                        found[0] = 0;
                        work.reset();
                        long start = System.nanoTime();
                        matcher.scan(buffer, 0, buffer.length(), query, p -> found[0]++, work);
                        long time = System.nanoTime() - start;
                        samples.add(time, work.snapshot(time));
                    }
                    double perChar = samples.medianComparisons() / (double) text.length();
                    csv.row(c[0], c[1], query.length, found[0], matcher.name(), samples.medianNanos(),
                            samples.p95Nanos(), samples.medianVisited(), samples.medianComparisons(),
                            String.format(Locale.ROOT, "%.3f", perChar));
                    out.printf("%-6s %-16s %4d %,9d %-6s %10s %10s %,13d %9.2f%n", c[0], shorten(c[1]), query.length,
                            found[0], matcher.name(), micros(samples.medianNanos()), micros(samples.p95Nanos()),
                            samples.medianComparisons(), perChar);
                }
            }
        }
    }

    private static String shorten(String query) {
        String shown = query.replace("\n", "⏎");
        return shown.length() <= 16 ? shown : shown.substring(0, 15) + "…";
    }

    // ---- 4. incremental match update

    private void matchUpdate() throws IOException {
        int size = config.updateSize();
        String query = "zebra";
        section("4. Is incremental match update worth it? (" + config.updateEdits() + " random edits on "
                + String.format(Locale.ROOT, "%,d", size) + " chars, query \"" + query + "\"; times in µs)");
        out.printf("%-8s %-28s %10s %10s %12s %11s %10s%n", "matches", "strategy", "µs med", "µs p95",
                "chars read", "moved", "nodes");
        String[] names = {"full re-search", "incremental + sorted array", "incremental + match tree"};
        try (Csv csv = new Csv(outDir.resolve("match-update.csv"), "initial_matches", "final_matches", "strategy",
                "median_ns", "p95_ns", "median_chars_read", "median_comparisons", "median_matches_moved",
                "median_nodes_visited")) {
            for (int k : config.updateMatches()) {
                TextBuffer buffer = BufferKind.PIECE_TREE.create(DocGen.planted(31, size, query, k), work);
                Search[] searches = {
                    new Search(new KmpMatcher(), new SortedArrayMatchList(work), work),
                    new Search(new KmpMatcher(), new SortedArrayMatchList(work), work),
                    new Search(new KmpMatcher(), new MatchTree(work), work),
                };
                Samples[] samples = new Samples[searches.length];
                for (int s = 0; s < searches.length; s++) {
                    searches[s].reset(buffer);
                    searches[s].setQuery(query);
                    samples[s] = new Samples(config.updateEdits());
                }
                Random random = new Random(32);
                for (int i = 0; i < config.updateEdits(); i++) {
                    int n = buffer.length();
                    boolean insert = i % 2 == 0;
                    int removed = insert ? 0 : Math.min(5, n);
                    int position = random.nextInt(n - removed + 1);
                    String text = insert ? (i % 10 == 0 ? query : EditScript.randomText(random, 5)) : "";
                    if (removed > 0) {
                        buffer.delete(position, removed);
                    }
                    if (!text.isEmpty()) {
                        buffer.insert(position, text);
                    }
                    for (int s = 0; s < searches.length; s++) {
                        work.reset();
                        long start = System.nanoTime();
                        if (s == 0) {
                            searches[s].rescanAll();
                        } else {
                            searches[s].replaced(position, removed, text.length());
                        }
                        long time = System.nanoTime() - start;
                        samples[s].add(time, work.snapshot(time));
                    }
                }
                int[] expected = searches[0].matches().toArray();
                for (int s = 1; s < searches.length; s++) {
                    if (!Arrays.equals(expected, searches[s].matches().toArray())) {
                        throw new IllegalStateException(names[s] + " disagrees with the full re-search");
                    }
                }
                for (int s = 0; s < searches.length; s++) {
                    Samples x = samples[s];
                    csv.row(k, expected.length, names[s], x.medianNanos(), x.p95Nanos(), x.medianVisited(),
                            x.medianComparisons(), x.medianMoved(), x.medianNodes());
                    out.printf("%,-8d %-28s %10s %10s %,12d %,11d %,10d%n", k, names[s], micros(x.medianNanos()),
                            micros(x.p95Nanos()), x.medianVisited(), x.medianMoved(), x.medianNodes());
                }
            }
        }
    }

    // ---- 5. history memory

    private void historyCost() throws IOException {
        section("5. What does history cost? (bytes after N mixed edits)");
        out.printf("%-10s %8s %15s %15s %8s %10s%n", "document", "edits", "records", "copy per edit", "stored",
                "ratio");
        try (Csv csv = new Csv(outDir.resolve("history.csv"), "document_chars", "edits", "record_history_bytes",
                "copy_history_bytes", "copies_stored", "ratio")) {
            for (int size : config.historySizes()) {
                String document = DocGen.words(41, size);
                for (int edits : config.historyEdits()) {
                    Editor editor = new Editor(BufferKind.PIECE_TREE, document);
                    EditScript.Op[] ops = EditScript.mixed(42, size, edits);
                    boolean store = 2L * size * edits <= COPY_HISTORY_LIMIT_BYTES;
                    CopyHistory copies = new CopyHistory();
                    long copyBytes = 0;
                    for (EditScript.Op op : ops) {
                        if (store) {
                            copies.record(editor.text());
                        } else {
                            copyBytes += CopyHistory.bytesFor(editor.length()); // same formula, without allocating
                        }
                        op.applyTo(editor);
                    }
                    if (store) {
                        copyBytes = copies.bytes();
                    }
                    long recordBytes = editor.history().bytes();
                    double ratio = copyBytes / (double) recordBytes;
                    csv.row(size, edits, recordBytes, copyBytes, store ? "yes" : "no (computed)",
                            String.format(Locale.ROOT, "%.1f", ratio));
                    out.printf("%,-10d %,8d %,15d %,15d %8s %10.1f%n", size, edits, recordBytes, copyBytes,
                            store ? "yes" : "computed", ratio);
                }
            }
        }
    }
}
