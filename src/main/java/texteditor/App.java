package texteditor;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Arrays;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.UnsupportedLookAndFeelException;
import texteditor.bench.Bench;
import texteditor.core.Editor;
import texteditor.core.buffer.BufferKind;
import texteditor.ui.EditorWindow;

/**
 * Entry point.
 *
 * <pre>
 *   java -jar text-editor.jar [file]        open the editor window
 *   java -jar text-editor.jar bench ...     headless verify / benchmarks (see "bench help")
 * </pre>
 */
public final class App {

    private App() {
    }

    public static void main(String[] args) throws IOException {
        if (args.length > 0 && args[0].equals("bench")) {
            Bench.main(Arrays.copyOfRange(args, 1, args.length));
            return;
        }
        String text = "";
        String name = "untitled";
        if (args.length > 0) {
            Path file = Path.of(args[0]);
            text = EditorWindow.readUtf8(file);
            name = file.getFileName().toString();
        }
        String initialText = text;
        String initialName = name;
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (ReflectiveOperationException | UnsupportedLookAndFeelException ignored) {
                // keep the default look and feel
            }
            EditorWindow.open(new Editor(BufferKind.PIECE_TREE, initialText), initialName);
        });
    }
}
