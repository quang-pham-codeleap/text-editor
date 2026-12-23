package texteditor.ui;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import texteditor.core.Editor;
import texteditor.core.buffer.BufferKind;

class TextFileTest {

    @TempDir
    Path dir;

    /** Opens the file, saves it unchanged through the editor, and returns the text it was read as. */
    private String openAndSave(Path path) throws IOException {
        TextFile.Loaded loaded = TextFile.read(path);
        loaded.file().write(new Editor(BufferKind.PIECE_TREE, loaded.text()).text());
        return loaded.text();
    }

    @Test
    void savingKeepsTheLineEndings() throws IOException {
        Path path = dir.resolve("a.txt");
        for (String content : new String[] {"a\nb\n", "a\r\nb\r\n", "", "caf\u00e9 \ud83d\ude00"}) {
            Files.writeString(path, content);
            openAndSave(path);
            assertEquals(content, Files.readString(path));
        }
    }

    @Test
    void aByteOrderMarkIsDropped() throws IOException {
        Path path = dir.resolve("bom.txt");
        Files.writeString(path, "\uFEFFhello");
        assertEquals("hello", openAndSave(path));
        assertTrue(TextFile.read(path).file().exact());
        assertEquals("hello", Files.readString(path));
    }

    @Test
    void malformedBytesAreReportedAndNotTouched() throws IOException {
        Path path = dir.resolve("latin1.txt");
        byte[] bytes = {'c', 'a', 'f', (byte) 0xE9};
        Files.write(path, bytes);
        TextFile.Loaded loaded = TextFile.read(path);
        assertEquals("caf\uFFFD", loaded.text());
        assertFalse(loaded.file().exact());
        assertArrayEquals(bytes, Files.readAllBytes(path));
    }
}
