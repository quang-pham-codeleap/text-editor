# Text editor

A small Swing editor whose text engine is written from scratch: four interchangeable buffers, undo/redo stacks, naive and KMP search with incrementally updated match lists, and work counters on every operation.

## Quick start

Requirements: JDK 17 or newer. The Maven wrapper downloads Maven on first use.

```sh
./mvnw package                                        # compile, run the tests, build the jar
java -jar target/text-editor-0.1.0-SNAPSHOT.jar       # open the editor (empty document)
java -jar target/text-editor-0.1.0-SNAPSHOT.jar FILE  # open a file
java -jar target/text-editor-0.1.0-SNAPSHOT.jar bench gen 100000 sample.txt   # a 100,000-character test file
java -jar target/text-editor-0.1.0-SNAPSHOT.jar bench run                     # verify, then all experiments
java -jar target/text-editor-0.1.0-SNAPSHOT.jar bench charts                  # draw charts from the results
./mvnw test                                           # tests only (about 30 s, mostly the replay test)
```

## Keys

Cmd on macOS, Ctrl elsewhere.

| Key | Action |
|---|---|
| typing, Enter, Tab, Backspace, Delete | insert or delete at the cursor; replaces the selection if there is one |
| Ctrl+V / Ctrl+C / Ctrl+X | paste / copy / cut |
| arrows, Home/End, PgUp/PgDn, click | move the cursor (macOS: Cmd+Left/Right = line start/end, Cmd+Up/Down = document start/end) |
| Ctrl+Home / Ctrl+End | document start / end |
| Shift + any movement, Shift+click | extend the selection; Ctrl+A selects all |
| Ctrl+Z / Ctrl+Shift+Z (or Ctrl+Y) | undo / redo |
| Ctrl+F, Enter, Shift+Enter, Esc | open find, next match, previous match, back to the text |
| Ctrl+O | open a file |
| Ctrl+S | save; asks for a file name if there is none |

Opening another file, closing the window or quitting asks first if there are unsaved changes.

The dropdown at the top of the stats panel switches the buffer implementation; the same text is loaded into the other structure and the history stays valid.

## Layout

```
src/main/java/texteditor/
├── App.java                 entry point: GUI, or "bench ..." for the command line
├── core/                    no Swing, no java.util
│   ├── Editor.java          the one entry point: buffer + cursor + selection + history + search + counters
│   ├── WorkCounter.java     chars copied / visited, nodes visited, comparisons, matches moved
│   ├── buffer/              TextBuffer, ArrayBuffer, GapBuffer, PieceTable, PieceTree,
│   │                        ScannedBuffer (line scans and reader shared by the array and gap buffers),
│   │                        TextStore + LineStarts (original and add buffers with their line-start arrays)
│   ├── history/             Edit records, History (undo/redo stacks), CopyHistory (baseline)
│   ├── search/              NaiveMatcher, KmpMatcher, SortedArrayMatchList, MatchTree, Search (incremental update)
│   └── util/                AvlTree (balancing shared by PieceTree and MatchTree), ArrayStack, IntList
├── ui/                      EditorWindow, EditorView (draws visible lines from the buffer), EditorKeys (key → command),
│                            FindBar, StatsPanel, FileCommands (open, save and their dialogs), TextFile (reading and writing)
└── bench/                   Bench (CLI), Experiments, EditTarget (what edit-latency times), EditScript (seeded edits), DocGen (test documents),
                             Charts (PNG files from the CSV files)
src/test/java/texteditor/    one buffer suite for all four implementations, matcher and match-list tests,
                             editor behaviour, the 10,000-edit replay, saving, bench checks
```

The UI calls only `Editor`. The document never lives in a Swing text component; the find field holds only the query.

## Decisions

- Text is Java `char`s; files are read as UTF-8 (bad bytes become U+FFFD, a byte order mark is dropped); `\r\n` becomes `\n` on load and on paste, and saving writes `\r\n` again if the file used it. A file that is not valid UTF-8 is never overwritten without asking: Ctrl+S asks for a file name instead.
- A new edit clears redo. A typing run is one undo step until a newline is typed, the cursor moves, the text is saved or another command runs; replacing the selection is one undo step (and a typing run that starts by replacing the selection stays in that step).
- Search is case-sensitive literal text; every start counts, overlapping matches included; an empty query matches nothing.

Implementation choices:

- **Typing into a piece structure** extends the last piece when it ends exactly where the add buffer ended, so a typed word is one piece, not one per character.
- **The naive matcher** keeps the last m characters in a ring buffer, because the reader only goes forward. It makes the same comparisons as the textbook version that steps back.
- **Work counted.** "Chars visited" are characters read; "comparisons" are the matchers' character comparisons; "nodes visited" are pieces, tree nodes or binary-search probes; "matches moved" are match positions moved or rewritten in the sorted array. Binary searches in the line-start arrays are not counted. Reading the removed text for the undo record counts as part of the edit.
- **Memory** is estimated: arrays at 2 bytes per char slot, 4 per int, plus a fixed size per piece, node or history record.

## Tests

`./mvnw test` runs 127 tests:

- `TextBufferTest`: one suite for all four buffers through the interface (edits at start, middle and end, line index, readers, bounds, 2,000 random edits against a `StringBuilder`, work counts).
- `ReplayTest`: per buffer, 10,000 seeded mixed edits on a 100,000-character document, then undo everything (must equal the original) and redo everything (must equal the final text). After every edit, undo and redo, it checks the full text against the reference, checks both match lists (match tree + KMP inside the editor, sorted array + naive as a second listener) against a full search of the reference, and runs the AVL invariant checks of the piece tree and the match tree.
- `EditorTest`: a basic search example (`alpha beta alpha`), history rules, find next/previous, cursor movement, buffer switching.
- `TextFileTest`: line endings, byte order mark and malformed bytes when opening and saving.
- `MatcherTest`, `MatchListTest`, `BenchTest`.

## Bench

`bench run` first runs `verify` (the same seeded replay on all four buffers; if their final texts differ it prints the first differing position and stops), warms up the JVM, then runs five experiments. Each prints a table and writes a CSV to `bench-results/` with the median and the 95th percentile:

| File | Question |
|---|---|
| `edit-latency.csv` | edit time and chars copied by document size (10k/100k/1M), position and buffer, plus Swing's `GapContent` |
| `long-session.csv` | pieces and nodes visited per edit over 10,000 scattered edits, piece table vs piece tree |
| `matchers.csv` | naive vs KMP: time and comparisons by query length, on normal text and on the worst case `aaa…ab` |
| `match-update.csv` | full re-search vs incremental update with the sorted array or the match tree, for 10 vs 10,000 matches |
| `history.csv` | bytes after N edits: edit records vs a full copy per edit |

`bench charts` draws three PNG charts from those files, next to them: `insert-time.png`, `long-session.png` and `worst-case-search.png`.

`bench run --quick` uses smaller sizes. `bench verify --size N --edits N --seed N` runs only the check. The full run takes well under a minute.

## Try it

1. `bench gen 100000 sample.txt`, then open it (Ctrl+O, or pass it on the command line) and search for `alpha`.
2. Ctrl+Home, type a few characters, Backspace, Ctrl+Z, Ctrl+Shift+Z, then Enter in the find field. The stats panel shows each step's work.
3. Switch the dropdown to **Array buffer**, type one character near the start, and note chars copied (about 100,000). Switch to **Piece tree** and repeat (1).

## Not done

Out of scope: no menus, tabs, multiple files, syntax highlighting, word wrap, regex or themes. There is no mouse dragging; Shift+click extends the selection. Tabs are drawn as spaces to the next multiple of 4. Drawing assumes every character is one monospace cell, so wide characters (such as CJK) misalign the cursor.
