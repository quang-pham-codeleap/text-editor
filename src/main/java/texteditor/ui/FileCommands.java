package texteditor.ui;

import java.awt.Component;
import java.io.File;
import java.io.IOException;
import javax.swing.JFileChooser;
import javax.swing.JOptionPane;
import texteditor.core.Editor;

/**
 * Open and save, with their dialogs. Knows which file the document belongs to
 * and never drops unsaved changes without asking.
 */
final class FileCommands {

    private final Editor editor;
    private final Component parent; // the dialogs appear over it
    private TextFile file;          // null while the document has no file
    private File lastDirectory;

    FileCommands(Editor editor, TextFile file, Component parent) {
        this.editor = editor;
        this.file = file;
        this.parent = parent;
    }

    String documentName() {
        return file == null ? "untitled" : file.name();
    }

    /** Asks for a file and loads it into the editor. Returns false if the document is still the old one. */
    boolean open() {
        if (!confirmDiscard()) {
            return false;
        }
        JFileChooser chooser = new JFileChooser(lastDirectory);
        if (chooser.showOpenDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return false;
        }
        File chosen = chooser.getSelectedFile();
        lastDirectory = chosen.getParentFile();
        try {
            TextFile.Loaded loaded = TextFile.read(chosen.toPath());
            editor.load(loaded.text());
            file = loaded.file();
            return true;
        } catch (IOException | OutOfMemoryError e) {
            showError("Open", "Could not open " + chosen.getName() + ": " + e.getMessage());
            return false;
        }
    }

    /** Asks what to do with unsaved changes. Returns true if the document may be closed. */
    boolean confirmDiscard() {
        if (!editor.isModified()) {
            return true;
        }
        String[] options = {"Save", "Don't save", "Cancel"};
        int choice = JOptionPane.showOptionDialog(parent, "Save the changes to " + documentName() + "?",
                "Unsaved changes", JOptionPane.DEFAULT_OPTION, JOptionPane.WARNING_MESSAGE, null, options, options[0]);
        return switch (choice) {
            case 0 -> save();
            case 1 -> true;
            default -> false; // Cancel, or the dialog was closed
        };
    }

    /** Saves to the document's file, or asks for one. Returns false if nothing was saved. */
    boolean save() {
        TextFile target = file != null && file.exact() ? file : chooseTarget();
        if (target == null) {
            return false;
        }
        try {
            target.write(editor.text());
        } catch (IOException e) {
            showError("Save", "Could not save " + target.name() + ": " + e.getMessage());
            return false;
        }
        file = target;
        editor.markSaved();
        return true;
    }

    /** Asks where to save, and again before replacing an existing file. Returns null if cancelled. */
    private TextFile chooseTarget() {
        if (file != null) {
            JOptionPane.showMessageDialog(parent, file.name() + " is not valid UTF-8, so some characters were replaced "
                    + "when it was opened.\nSave to a new file to keep the original.", "Save",
                    JOptionPane.WARNING_MESSAGE);
        }
        JFileChooser chooser = new JFileChooser(lastDirectory);
        if (chooser.showSaveDialog(parent) != JFileChooser.APPROVE_OPTION) {
            return null;
        }
        File chosen = chooser.getSelectedFile();
        if (chosen.exists() && JOptionPane.showConfirmDialog(parent, "Replace " + chosen.getName() + "?", "Save",
                JOptionPane.YES_NO_OPTION, JOptionPane.WARNING_MESSAGE) != JOptionPane.YES_OPTION) {
            return null;
        }
        lastDirectory = chosen.getParentFile();
        return new TextFile(chosen.toPath(), file != null && file.windowsLineEndings(), true);
    }

    private void showError(String title, String message) {
        JOptionPane.showMessageDialog(parent, message, title, JOptionPane.ERROR_MESSAGE);
    }
}
