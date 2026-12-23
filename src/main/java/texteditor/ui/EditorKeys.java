package texteditor.ui;

import java.awt.Toolkit;
import java.awt.datatransfer.DataFlavor;
import java.awt.datatransfer.StringSelection;
import java.awt.datatransfer.UnsupportedFlavorException;
import java.awt.event.InputEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.io.IOException;
import java.util.function.IntSupplier;
import texteditor.core.Editor;

/**
 * Turns the keys pressed in the text area into calls on {@link Editor}, and
 * tells the window after each one. Copy, cut and paste use the system
 * clipboard. Ctrl+F, Ctrl+O and Ctrl+S are left to the window.
 */
final class EditorKeys extends KeyAdapter {

    private static final int MENU = Toolkit.getDefaultToolkit().getMenuShortcutKeyMaskEx();
    private static final boolean MAC = MENU == InputEvent.META_DOWN_MASK;

    private final Editor editor;
    private final EditorWindow window;
    private final IntSupplier pageLines;

    /** @param pageLines how many lines Page Up and Page Down move */
    EditorKeys(Editor editor, EditorWindow window, IntSupplier pageLines) {
        this.editor = editor;
        this.window = window;
        this.pageLines = pageLines;
    }

    @Override
    public void keyPressed(KeyEvent e) {
        int key = e.getKeyCode();
        boolean shift = e.isShiftDown();
        boolean menu = (e.getModifiersEx() & MENU) != 0;
        if (move(key, menu, shift) || (menu && selectOrCopy(key))) {
            done(e, false);
        } else if (delete(key) || (menu && changeText(key, shift))) {
            done(e, true);
        }
        // Anything else is not ours: typed characters arrive in keyTyped.
    }

    @Override
    public void keyTyped(KeyEvent e) {
        if (e.isControlDown() || e.isMetaDown()) {
            return;
        }
        char c = e.getKeyChar();
        if (c == '\r') {
            c = '\n';
        }
        if (c == KeyEvent.CHAR_UNDEFINED || c == 127 || (c < ' ' && c != '\n' && c != '\t')) {
            return; // Backspace, Delete, Escape and other control characters
        }
        editor.type(c);
        done(e, true);
    }

    private void done(KeyEvent e, boolean textChanged) {
        e.consume();
        window.commandDone(textChanged);
    }

    // Each method below runs the command for a key and returns true, or returns false if it has none.

    private boolean move(int key, boolean menu, boolean shift) {
        if (menu && MAC) {
            switch (key) {
                case KeyEvent.VK_LEFT -> editor.moveLineStart(shift);
                case KeyEvent.VK_RIGHT -> editor.moveLineEnd(shift);
                case KeyEvent.VK_UP -> editor.moveDocumentStart(shift);
                case KeyEvent.VK_DOWN -> editor.moveDocumentEnd(shift);
                default -> {
                    return moveAnywhere(key, true, shift);
                }
            }
            return true;
        }
        return moveAnywhere(key, menu, shift);
    }

    /** The movement keys that work the same on every system. */
    private boolean moveAnywhere(int key, boolean menu, boolean shift) {
        switch (key) {
            case KeyEvent.VK_LEFT -> editor.moveLeft(shift);
            case KeyEvent.VK_RIGHT -> editor.moveRight(shift);
            case KeyEvent.VK_UP -> editor.moveLines(-1, shift);
            case KeyEvent.VK_DOWN -> editor.moveLines(1, shift);
            case KeyEvent.VK_PAGE_UP -> editor.moveLines(-pageLines.getAsInt(), shift);
            case KeyEvent.VK_PAGE_DOWN -> editor.moveLines(pageLines.getAsInt(), shift);
            case KeyEvent.VK_HOME -> {
                if (menu) {
                    editor.moveDocumentStart(shift);
                } else {
                    editor.moveLineStart(shift);
                }
            }
            case KeyEvent.VK_END -> {
                if (menu) {
                    editor.moveDocumentEnd(shift);
                } else {
                    editor.moveLineEnd(shift);
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean selectOrCopy(int key) {
        switch (key) {
            case KeyEvent.VK_A -> editor.selectAll();
            case KeyEvent.VK_C -> copy();
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean delete(int key) {
        switch (key) {
            case KeyEvent.VK_BACK_SPACE -> editor.backspace();
            case KeyEvent.VK_DELETE -> editor.deleteForward();
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean changeText(int key, boolean shift) {
        switch (key) {
            case KeyEvent.VK_Z -> {
                if (shift) {
                    editor.redo();
                } else {
                    editor.undo();
                }
            }
            case KeyEvent.VK_Y -> editor.redo();
            case KeyEvent.VK_V -> paste();
            case KeyEvent.VK_X -> {
                copy();
                editor.deleteSelection();
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void paste() {
        try {
            Object data = Toolkit.getDefaultToolkit().getSystemClipboard().getData(DataFlavor.stringFlavor);
            if (data instanceof String text) {
                editor.insert(text);
            }
        } catch (UnsupportedFlavorException | IOException | IllegalStateException ignored) {
            // clipboard empty, busy or not text: nothing to paste
        }
    }

    private void copy() {
        if (editor.hasSelection()) {
            StringSelection selection = new StringSelection(editor.selectedText());
            Toolkit.getDefaultToolkit().getSystemClipboard().setContents(selection, selection);
        }
    }
}
