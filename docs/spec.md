# Text editor: high-level spec

DSA course project, catalog topic **Responsive Text Editor and Search Core** (`../../materials/project_catalog.pdf`, pages 13–14). Draft, 2026-12-01; updated 2026-12-02.

## 1. Goal

A minimal desktop text editor in Java with a Swing window. The window is not the point. The point is the text engine underneath: how the text is stored so that insert, delete, undo/redo and search stay fast as the document grows, with the cost of every operation measured and shown.

## 2. Requirements

- Insert, delete, replace selection, undo, redo, search and find-next in a working editor GUI.
- Exact character order and cursor position across edits at the start, middle and end of a large document.
- Undo/redo history that survives long edit sequences. The catalog asks us to state what a new edit does to the redo history. Our rule: it clears it (section 5).
- Find all occurrences and move between them, still correct after the document changes.
- Show the work each edit does (characters visited, copied or moved), not only that it feels fast.
- GUI: cursor, undo/redo, find-next, live match highlights, and panels reporting edit work, search work and history usage.
- Testing: replay at least 10,000 mixed edits on a 100,000-character document, then undo/redo, against a reference model. Measure edit latency by position, search latency and history memory.

Non-goals: menus, toolbars, tabs, multiple files, syntax highlighting, word wrap, regex search, themes, mouse dragging (click to place the cursor is enough).

## 3. UI

One window, three elements, driven by the keyboard.

```
+---------------------------------------------+--------------------------+
|  editor view (our own drawing)              | Buffer [Piece tree  v]   |
|  alpha beta [alpha] gamma ...               | Last edit                |
|  ...                                        | . op, position, time     |
|                                             | . chars copied/visited   |
|                                             | . pieces/nodes visited   |
|                                             | Search                   |
|                                             | . matches, time          |
|                                             | History                  |
|                                             | . undo/redo depth, bytes |
+---------------------------------------------+--------------------------+
| Find [alpha         ]  2 of 2                                          |
+------------------------------------------------------------------------+
```

| Element | Swing parts | Job |
|---|---|---|
| Editor view | custom `JComponent` in a `JScrollPane` | draws only the visible lines, read from our buffer: text, cursor, selection, match highlights |
| Find bar | `JTextField` + `JLabel` | the query and "match i of k" |
| Stats panel | `JComboBox` + labels | picks the buffer implementation; shows work and time of the last edit and search, and history size |

The document must never live in a `JTextArea` or `JTextPane`. Those keep their own copy of the text in Swing's gap buffer, so our structure would no longer be doing the work. The find field is fine: it only holds the query.

| Key (Cmd on macOS) | Action |
|---|---|
| typing, Backspace, Delete, Ctrl+V | insert or delete at the cursor; replaces the selection if there is one |
| arrows, Home/End, PgUp/PgDn, click | move the cursor |
| Shift + movement | extend the selection |
| Ctrl+Z / Ctrl+Shift+Z | undo / redo |
| Ctrl+F, Enter, Shift+Enter, Esc | open find, next match, previous match, back to the text |
| Ctrl+O | open a file |

## 4. Architecture

```
core/        no Swing; our own data structures, no java.util collections
  buffer/    TextBuffer interface and its four implementations
  history/   undo and redo stacks of edit records
  search/    matchers and the two match lists (sorted array, match tree)
  Editor     one entry point: buffer + cursor + selection + history + search + work counters
ui/          Swing: window, editor view, find bar, stats panel
bench/       headless command line: replay, verify (all four buffers end with the same text), benchmark, write CSV
```

A keypress becomes one `Editor` command. The command edits the buffer, records the undo step, updates the matches and the work counters. The view then repaints the visible lines and the stats. The UI calls only `Editor`. Switching the dropdown loads the same text into another implementation.

## 5. Core

### Text buffer

One interface: insert, delete, char at, substring, length, line count, start of line k, line of a position, and a sequential reader that can start at any position (search uses it, and so does the rescan after an edit). Every call adds to a work counter.

| Implementation | Idea | Insert/delete | Char at | Role |
|---|---|---|---|---|
| Array buffer | one `char[]`, shift on every edit | O(n) | O(1) | baseline |
| Gap buffer | `char[]` with an empty gap at the cursor | O(1) amortized at the gap (a full gap grows by copying the text), O(distance) to move it | O(1) | second baseline; also compare with Swing's `GapContent` |
| Piece table | read-only original buffer, append-only add buffer, linked list of pieces pointing into them | O(p) to find the piece, then O(1) | O(p) | the catalog's illustration |
| Piece tree | the same pieces in an AVL tree; each node stores its subtree's length and newline count | O(log p) | O(log p) | final structure |

n = characters, p = pieces. The newline counts let the piece tree find the start of any line in O(log p), so the view can draw line 5,000 without scanning from the top.

That only works if the newlines inside one piece can be counted without scanning it. An opened file starts as a single piece of 100,000 characters, and every split has to know how many newlines fall on each side. So both piece structures keep a line-start array for the original buffer and one for the add buffer (it only grows, like the add buffer itself). Counting the newlines in any slice of a piece is then a binary search in that array: O(log n) per split instead of a scan of the piece.

### History

- Two stacks, undo and redo, of edit records: "inserted text at position" or "deleted text at position". Undo applies the inverse. Replace selection is one record (a delete plus an insert).
- A new edit clears the redo stack. Redo records hold positions in the text as it was before the new edit, so after it they can point to the wrong place. History stays one straight line, as in most editors; there is no undo tree.
- Consecutive typed characters merge into one record until the cursor moves or another command runs.
- Records hold the edited text only, not copies of the document, so memory grows with the amount edited rather than with document size × number of edits. A copy-per-edit history is the baseline for the experiment.

### Search

- Two matchers: naive scan (baseline) and KMP. Both read through the sequential reader, so a match can cross piece boundaries. KMP never steps back in the text, so it fits a forward-only reader. Boyer–Moore–Horspool is left out: it compares each window right to left and jumps ahead, which needs random access or a window buffer.
- Case-sensitive literal text. Every start position counts, overlapping matches included. An empty query matches nothing.

### Match list

The matches are kept in position order, k = number of matches, m = query length. Two implementations sit behind one interface:

| Implementation | Idea | Find-next, "match i of k" | Shift after an edit |
|---|---|---|---|
| Sorted array | positions in a sorted array | O(log k), binary search | O(k): every later position changes, and adding or removing a match moves the rest of the array |
| Match tree | AVL tree with one node per match | O(log k) | O(log k) |

In the match tree a node stores its distance from the previous match, not its position. Each node also stores its subtree's sum of distances and its subtree's size. A match's position is the sum of the distances up to it, added up on the way down; "match i of k" comes from the subtree sizes. Moving every match after an edit by L characters means changing one node's distance, the first match after the edit, and the sums on its path to the root. Removing a node adds its distance to the next node's. Rotations don't change the order, so the distances stay valid and only the sums are recomputed. It has the same shape as the piece tree (an AVL tree whose nodes hold a length and their subtree's sum), so the two can share the balancing code.

After an edit:

1. Remove the matches the edit broke: those that overlap the deleted text or span the insertion point.
2. Shift the matches after the edit by +L for an insert or −L for a delete.
3. Rescan the inserted text plus m − 1 characters on each side, and add the matches found.

That's exact because whether position i matches depends only on the characters from i to i + m − 1. Undo and redo are edits too, so they update the matches the same way. Cost with the match tree: O(L + m) characters rescanned, O(log k) for the shift and O(log k) for each match removed or added, against O(n) for a full re-search.

### Work counters

Per operation: time in nanoseconds, characters copied, characters visited, pieces or nodes visited. Overall: history records and bytes, buffer bytes. The stats panel shows them; the bench writes them to CSV.

## 6. Decisions to state in the report

- Text is Java `char`s; files are read as UTF-8; `\r\n` becomes `\n` on load.
- A new edit clears redo. A typing run is one undo step; replace selection is one undo step.
- Search semantics as in section 5.

## 7. Testing and experiments

Correctness:

- One test suite runs against all four implementations through the interface.
- Seeded random replay: 10,000 mixed inserts, deletes and replacements at the start, middle, end and random positions of a 100,000-character document, checked against a `StringBuilder` reference model (in tests only). Then undo everything (must equal the original) and redo everything (must equal the final text).
- After every edit, undo and redo in the replay, both match lists equal a full naive search of the current text, and both AVL trees (piece tree, match tree) pass an invariant check: balance, heights and subtree sums.
- The catalog example: `alpha beta alpha`, replace `beta` with `gamma`, undo, so searching `alpha` finds positions 0 and 11; redo gives `alpha gamma alpha`.

Before timing anything, the bench verifies: it runs the same seeded replay on all four buffers and checks that they end with the same text. If they don't, it stops and prints the first position where they differ, so no wrong implementation gets timed. The `StringBuilder` reference stays in the tests.

Experiments (run headless, after JVM warm-up runs; report median and p95):

| Question | Vary | Measure |
|---|---|---|
| Which edits get slow as the text grows? | document size 10k / 100k / 1M; edit position; implementation | time, characters copied |
| What does a long editing session do to the pieces? | 10,000 scattered edits; piece list vs piece tree | pieces, nodes visited per edit |
| How much does a smarter matcher save? | naive vs KMP; query length; number of matches | time, characters visited |
| Is incremental match update worth it? | full re-search vs incremental with the sorted array vs incremental with the match tree; number of matches k (e.g. 10 vs 10,000) | time, characters visited, matches moved or nodes visited |
| What does history cost? | edit records vs a copy per edit | bytes after N edits |

## 8. Demo (from the catalog)

1. Open a 100,000-character file and search for a repeated word.
2. Insert text near the start, delete it, undo, redo, find the next match. The stats panel shows the work of each step.
3. Switch the dropdown from array buffer to piece tree and repeat one edit near the start: compare characters copied.

## 9. Build order

1. Array buffer, history and the reference replay test, headless.
2. The Swing window on top of it.
3. Gap buffer, piece table with line-start arrays, search with the sorted-array match list.
4. Piece tree with line index; match tree; incremental match update.
5. Benchmarks, charts, report.

Tooling: Java 17+, Maven wrapper and JUnit 5, the same setup as `wayfinder/`.
