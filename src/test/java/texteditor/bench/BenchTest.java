package texteditor.bench;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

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
}
