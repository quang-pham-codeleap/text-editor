package texteditor.ui;

import java.awt.BorderLayout;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.event.ActionEvent;
import java.awt.event.KeyEvent;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.swing.AbstractAction;
import javax.swing.InputMap;
import javax.swing.JComponent;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JOptionPane;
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
    private File lastDirectory;

    private EditorWindow(Editor editor, String name) {
        this.editor = editor;
        view = new EditorView(editor, this);
        scroll = new JScrollPane(view);
        findBar = new FindBar(editor, this);
        stats = new StatsPanel(editor, this);

        frame.setDefaultCloseOperation(WindowConstants.EXIT_ON_CLOSE);
        frame.add(scroll, BorderLayout.CENTER);
        frame.add(stats, BorderLayout.EAST);
        frame.add(findBar, BorderLayout.SOUTH);
        bindWindowKeys();
        setTitle(name);
        frame.setSize(1120, 740);
        frame.setLocationRelativeTo(null);
        refreshPanels();
    }

    /** Opens a window on {@code editor}. Call on the Swing event thread. */
    public static void open(Editor editor, String name) {
        EditorWindow window = new EditorWindow(editor, name);
        window.frame.setVisible(true);
        window.view.requestFocusInWindow();
    }

    /** Reads a text file as UTF-8 (malformed bytes become U+FFFD) and drops a byte order mark. */
    public static String readUtf8(Path path) throws IOException {
        String text = new String(Files.readAllBytes(path), StandardCharsets.UTF_8);
        return text.startsWith("﻿") ? text.substring(1) : text;
    }

    private void bindWindowKeys() {
        int menu = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
        InputMap keys = frame.getRootPane().getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_F, menu), "find");
        keys.put(KeyStroke.getKeyStroke(KeyEvent.VK_O, menu), "open");
        frame.getRootPane().getActionMap().put("find", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                findBar.open();
            }
        });
        frame.getRootPane().getActionMap().put("open", new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                openFile();
            }
        });
    }

    private void setTitle(String name) {
        frame.setTitle("Text editor — " + name);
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
        findBar.refresh();
        stats.refresh();
    }

    private void openFile() {
        JFileChooser chooser = new JFileChooser(lastDirectory);
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        File file = chooser.getSelectedFile();
        lastDirectory = file.getParentFile();
        try {
            editor.load(readUtf8(file.toPath()));
        } catch (IOException | OutOfMemoryError e) {
            JOptionPane.showMessageDialog(frame, "Could not open " + file.getName() + ": " + e.getMessage(),
                    "Open", JOptionPane.ERROR_MESSAGE);
            return;
        }
        setTitle(file.getName());
        view.documentReplaced();
        view.invalidate();
        scroll.validate();
        SwingUtilities.invokeLater(() -> {
            scroll.getViewport().setViewPosition(new Point(0, 0));
            view.requestFocusInWindow();
        });
        view.repaint();
        refreshPanels();
    }
}
