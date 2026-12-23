package texteditor.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import texteditor.core.buffer.BufferKind;

class BenchTest {

    @Test
    void verifyPassesWhenAllBuffersAgree() {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        boolean ok = Bench.verify(20_000, 2_000, 5, new PrintStream(bytes, true, StandardCharsets.UTF_8));
        assertTrue(ok, bytes.toString(StandardCharsets.UTF_8));
        assertTrue(bytes.toString(StandardCharsets.UTF_8).startsWith("verify ok"));
    }

    @Test
    void firstDifferenceFindsTheFirstMismatch() {
        assertEquals(-1, Bench.firstDifference("abc", "abc"));
        assertEquals(1, Bench.firstDifference("abc", "axc"));
        assertEquals(2, Bench.firstDifference("ab", "abc"));
    }

    @Test
    void generatedDocumentsHaveTheRequestedShape() {
        assertEquals(100_000, DocGen.words(1, 100_000).length());
        assertEquals(DocGen.words(9, 5_000), DocGen.words(9, 5_000));
        String planted = DocGen.planted(4, 50_000, "zebra", 25);
        assertEquals(50_000, planted.length());
        assertEquals(25, planted.split("zebra", -1).length - 1);
    }

    @Test
    void csvReadsBackWhatItWrote(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("a.csv");
        try (Csv csv = new Csv(file, "name", "value")) {
            csv.row("a,b\n\"c\"", 1);
            csv.row("", "");
        }
        assertEquals(List.of(Map.of("name", "a,b\n\"c\"", "value", "1"), Map.of("name", "", "value", "")),
                Csv.read(file));
    }

    @Test
    void chartsAreDrawnFromTheCsvFiles(@TempDir Path dir) throws IOException {
        try (Csv csv = new Csv(dir.resolve("edit-latency.csv"), "size", "buffer", "position", "operation",
                "median_ns")) {
            for (BufferKind kind : BufferKind.values()) {
                csv.row(10_000, kind.label(), "random", "insert", 0); // a coarse clock
                csv.row(100_000, kind.label(), "random", "insert", 500);
            }
        }
        try (Csv csv = new Csv(dir.resolve("long-session.csv"), "buffer", "edits_done", "median_nodes_visited")) {
            csv.row(BufferKind.PIECE_TABLE.label(), 1_000, 400);
            csv.row(BufferKind.PIECE_TREE.label(), 1_000, 30);
        }
        try (Csv csv = new Csv(dir.resolve("matchers.csv"), "text", "query_length", "matcher",
                "comparisons_per_char")) {
            csv.row("a…ab", 4, "Naive", "3.994");
            csv.row("a…ab", 4, "KMP", "1.996");
        }
        List<Path> charts = Charts.drawAll(dir);
        assertEquals(3, charts.size());
        for (Path chart : charts) {
            assertEquals(1920, ImageIO.read(chart.toFile()).getWidth());
        }
    }
}
