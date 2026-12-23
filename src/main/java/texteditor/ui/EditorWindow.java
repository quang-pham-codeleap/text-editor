package texteditor.ui;

import java.awt.BorderLayout;
import java.awt.Desktop;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import javax.swing.AbstractAction;
import javax.swing.JComponent;
import javax.swing.JFrame;
import javax.swing.JScrollPane;
import javax.swing.KeyStroke;
import javax.swing.SwingUtilities;
import javax.swing.WindowConstants;
import texteditor.core.Editor;

/**
 * One window: the editor view in a scroll pane, the stats panel on the right,
 * the find bar at the bottom. The UI only talks to {@link Editor}.
 */
public final class EditorWindow {

    private final Editor editor;
    private final JFrame frame = new JFrame();
    private final EditorView view;
    private final JScrollPane scroll;
    private final FindBar findBar;
    private final StatsPanel stats;
    private final FileCommands files;

    private EditorWindow(Editor editor, TextFile file) {
        this.editor = editor;
        view = new EditorView(editor, this);
        scroll = new JScrollPane(view);
        findBar = new FindBar(editor, this);
        stats = new StatsPanel(editor, this);
        files = new FileCommands(editor, file, frame);

        frame.setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        frame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                if (files.confirmDiscard()) {
                    System.exit(0);
                }
            }
        });
        handleQuit();
        frame.add(scroll, BorderLayout.CENTER);
        frame.add(stats, BorderLayout.EAST);
        frame.add(findBar, BorderLayout.SOUTH);
        bindWindowKeys();
        frame.setSize(1120, 740);
        frame.setLocationRelativeTo(null);
        refreshPanels();
    }

    /**
     * Opens a window on {@code editor}, which holds the text of {@code file},
     * or on a new document if {@code file} is null. Call on the Swing event thread.
     */
    public static void open(Editor editor, TextFile file) {
        EditorWindow window = new EditorWindow(editor, file);
        window.frame.setVisible(true);
        window.view.requestFocusInWindow();
    }

    private void bindWindowKeys() {
        bind(KeyEvent.VK_F, "find", findBar::open);
        bind(KeyEvent.VK_O, "open", this::openFile);
        bind(KeyEvent.VK_S, "save", this::saveFile);
    }

    /** Runs {@code command} on Ctrl (Cmd on macOS) + {@code key}, wherever the focus is in the window. */
    private void bind(int key, String name, Runnable command) {
        int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        JComponent root = frame.getRootPane();
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key, menu), name);
        root.getActionMap().put(name, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                command.run();
            }
        });
    }

    /** Cmd+Q on macOS exits without a window-closing event, so it needs its own check. */
    private void handleQuit() {
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
            Desktop.getDesktop().setQuitHandler((e, response) -> {
                if (files.confirmDiscard()) {
                    response.performQuit();
                } else {
                    response.cancelQuit();
                }
            });
        }
    }

    private void refreshTitle() {
        frame.setTitle("Text editor — " + files.documentName() + (editor.isModified() ? " (unsaved changes)" : ""));
    }

    // ---- called by the parts of the window

    /** After a command: grow or shrink the view if the text changed, follow the cursor, repaint. */
    void commandDone(boolean textChanged) {
        if (textChanged) {
            view.invalidate();
            scroll.validate(); // lay out now, so the view already has its new size when we scroll
        }
        view.scrollToCaret();
        view.repaint();
        refreshPanels();
    }

    void searchChanged() {
        view.repaint();
        refreshPanels();
    }

    void bufferSwitched() {
        view.repaint();
        refreshPanels();
        view.requestFocusInWindow();
    }

    void focusText() {
        view.requestFocusInWindow();
    }

    private void refreshPanels() {
        refreshTitle();
        findBar.refresh();
        stats.refresh();
    }

    private void saveFile() {
        files.save();
        refreshPanels();
    }

    private void openFile() {
        boolean opened = files.open();
        refreshPanels(); // even if cancelled: the old document may have been saved first
        if (!opened) {
            return;
        }
        view.documentReplaced();
        view.invalidate();
        scroll.validate();
        SwingUtilities.invokeLater(() -> {
            scroll.getViewport().setViewPosition(new Point(0, 0));
            view.requestFocusInWindow();
        });
        view.repaint();
    }
}
