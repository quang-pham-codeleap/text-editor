package texteditor.bench;

import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import texteditor.core.Editor;
import texteditor.core.buffer.BufferKind;

/**
 * Headless command line: verify the buffers, run the experiments, generate
 * test documents. Started with {@code java -jar text-editor.jar bench ...}.
 */
public final class Bench {

    private Bench() {
    }

    public static void main(String[] args) throws IOException {
        String command = args.length > 0 && !args[0].startsWith("-") ? args[0] : "run";
        int firstOption = args.length > 0 && !args[0].startsWith("-") ? 1 : 0;
        Options options;
        try {
            options = new Options(args, firstOption);
        } catch (IllegalArgumentException e) {
            System.err.println(e.getMessage());
            usage(System.err);
            System.exit(2);
            return;
        }
        switch (command) {
            case "run" -> System.exit(run(options) ? 0 : 1);
            case "verify" -> System.exit(verify(options.size, options.edits, options.seed, System.out) ? 0 : 1);
            case "charts" -> System.exit(charts(options) ? 0 : 1);
            case "gen" -> gen(options);
            case "help" -> usage(System.out);
            default -> {
                System.err.println("unknown command '" + command + "'");
                usage(System.err);
                System.exit(2);
            }
        }
    }

    private static void usage(PrintStream out) {
        out.println("""
                Usage: java -jar text-editor.jar bench [command] [options]

                Commands:
                  run      verify, then run all experiments and write CSV files (default)
                           --quick        smaller sizes, about a tenth of the time
                           --out DIR      where the CSV files go (default bench-results)
                  charts   draw PNG charts from the CSV files of an earlier run
                           --out DIR      where the CSV files are and the charts go (default bench-results)
                  verify   replay the same seeded edits on all four buffers and compare the results
                           --size N       document length (default 100000)
                           --edits N      number of edits (default 10000)
                           --seed N       random seed (default 2026)
                  gen N FILE   write a generated document of N characters to FILE (--seed N)
                  help     this text""");
    }

    /**
     * Runs the same seeded replay on all four buffers and checks that they end
     * with the same text. Prints the first position where two differ.
     */
    public static boolean verify(int size, int edits, long seed, PrintStream out) {
        String document = DocGen.words(seed, size);
        EditScript.Op[] ops = EditScript.mixed(seed, size, edits);
        BufferKind[] kinds = BufferKind.values();
        String[] results = new String[kinds.length];
        for (int k = 0; k < kinds.length; k++) {
            Editor editor = new Editor(kinds[k], document);
            for (EditScript.Op op : ops) {
                op.applyTo(editor);
            }
            results[k] = editor.text();
        }
        for (int k = 1; k < kinds.length; k++) {
            int diff = firstDifference(results[0], results[k]);
            if (diff >= 0) {
                out.printf("verify FAILED: %s and %s differ at position %,d (lengths %,d and %,d)%n",
                        kinds[0].label(), kinds[k].label(), diff, results[0].length(), results[k].length());
                return false;
            }
        }
        out.printf("verify ok: %,d edits on a %,d-character document; all %d buffers end with the same %,d characters%n",
                edits, size, kinds.length, results[0].length());
        return true;
    }

    /** First index where a and b differ, or -1 if they are equal. */
    static int firstDifference(String a, String b) {
        int n = Math.min(a.length(), b.length());
        for (int i = 0; i < n; i++) {
            if (a.charAt(i) != b.charAt(i)) {
                return i;
            }
        }
        return a.length() == b.length() ? -1 : n;
    }

    private static boolean run(Options options) throws IOException {
        if (!verify(options.size, options.edits, options.seed, System.out)) {
            System.out.println("Nothing timed: the buffers disagree, fix them first.");
            return false;
        }
        Experiments.Config config = options.quick ? Experiments.Config.quick() : Experiments.Config.full();
        new Experiments(config, options.out, System.out).runAll();
        System.out.println();
        System.out.println("CSV files written to " + options.out.toAbsolutePath());
        return true;
    }

    private static boolean charts(Options options) throws IOException {
        try {
            for (Path chart : Charts.drawAll(options.out)) {
                System.out.println("wrote " + chart);
            }
            return true;
        } catch (NoSuchFileException e) {
            System.err.println("missing " + e.getFile() + "; run \"bench run\" first");
            return false;
        }
    }

    private static void gen(Options options) throws IOException {
        if (options.positional.size() != 2) {
            throw new IllegalArgumentException("usage: bench gen <characters> <file>");
        }
        int length = Integer.parseInt(options.positional.get(0));
        Path file = Path.of(options.positional.get(1));
        Files.writeString(file, DocGen.words(options.seed, length), StandardCharsets.UTF_8);
        System.out.printf("wrote %,d characters to %s%n", length, file);
    }

    private static final class Options {
        int size = 100_000;
        int edits = 10_000;
        long seed = 2026;
        boolean quick;
        Path out = Path.of("bench-results");
        final List<String> positional = new ArrayList<>();

        Options(String[] args, int from) {
            for (int i = from; i < args.length; i++) {
                String arg = args[i];
                switch (arg) {
                    case "--size" -> size = Integer.parseInt(value(args, ++i, arg));
                    case "--edits" -> edits = Integer.parseInt(value(args, ++i, arg));
                    case "--seed" -> seed = Long.parseLong(value(args, ++i, arg));
                    case "--out" -> out = Path.of(value(args, ++i, arg));
                    case "--quick" -> quick = true;
                    default -> {
                        if (arg.startsWith("--")) {
                            throw new IllegalArgumentException("unknown option " + arg);
                        }
                        positional.add(arg);
                    }
                }
            }
        }

        private static String value(String[] args, int i, String option) {
            if (i >= args.length) {
                throw new IllegalArgumentException(option + " needs a value");
            }
            return args[i];
        }
    }
}
