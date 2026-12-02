package texteditor.bench;

import java.io.Closeable;
import java.io.IOException;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Writes one CSV file (RFC 4180 quoting). */
final class Csv implements Closeable {

    private final PrintWriter out;

    Csv(Path file, String... header) throws IOException {
        Path parent = file.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        out = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8));
        row((Object[]) header);
    }

    void row(Object... values) {
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                line.append(',');
            }
            String value = values[i] == null ? "" : values[i].toString();
            if (value.indexOf(',') >= 0 || value.indexOf('"') >= 0 || value.indexOf('\n') >= 0) {
                value = '"' + value.replace("\"", "\"\"") + '"';
            }
            line.append(value);
        }
        out.println(line);
    }

    @Override
    public void close() {
        out.close();
    }
}
