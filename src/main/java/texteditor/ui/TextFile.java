package texteditor.ui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

/**
 * The file a document came from or is saved to, as UTF-8.
 *
 * @param windowsLineEndings the file used "\r\n"; the editor works with "\n", saving writes "\r\n" again
 * @param exact              false if reading replaced malformed bytes, so saving over the file would lose them
 */
public record TextFile(Path path, boolean windowsLineEndings, boolean exact) {

    private static final String BYTE_ORDER_MARK = "\uFEFF";

    /** A file together with the text read from it. */
    public record Loaded(TextFile file, String text) {
    }

    /** Reads a text file as UTF-8 (malformed bytes become U+FFFD) and drops a byte order mark. */
    public static Loaded read(Path path) throws IOException {
        byte[] bytes = Files.readAllBytes(path);
        String text = new String(bytes, StandardCharsets.UTF_8);
        boolean exact = Arrays.equals(bytes, text.getBytes(StandardCharsets.UTF_8));
        if (text.startsWith(BYTE_ORDER_MARK)) {
            text = text.substring(1);
        }
        return new Loaded(new TextFile(path, text.contains("\r\n"), exact), text);
    }

    /** Replaces the file's content with {@code text}. */
    public void write(String text) throws IOException {
        String content = windowsLineEndings ? text.replace("\n", "\r\n") : text;
        Files.write(path, content.getBytes(StandardCharsets.UTF_8));
    }

    public String name() {
        return path.getFileName().toString();
    }
}
