package texteditor.core.search;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import texteditor.core.WorkCounter;

class MatchListTest {

    static Stream<Function<WorkCounter, MatchList>> lists() {
        return Stream.of(SortedArrayMatchList::new, MatchTree::new);
    }

    private static void assertSameAs(TreeSet<Integer> expected, MatchList list) {
        list.checkInvariants();
        List<Integer> positions = new ArrayList<>(expected);
        assertEquals(positions.size(), list.size());
        assertArrayEquals(positions.stream().mapToInt(Integer::intValue).toArray(), list.toArray());
        for (int i = 0; i < positions.size(); i++) {
            assertEquals(positions.get(i), list.get(i));
        }
    }

    @ParameterizedTest
    @MethodSource("lists")
    void basicOperations(Function<WorkCounter, MatchList> factory) {
        MatchList list = factory.apply(new WorkCounter());
        for (int p : new int[] {40, 10, 30, 0, 20}) {
            list.add(p);
        }
        assertArrayEquals(new int[] {0, 10, 20, 30, 40}, list.toArray());
        assertEquals(2, list.indexAtOrAfter(15));
        assertEquals(2, list.indexAtOrAfter(20));
        assertEquals(5, list.indexAtOrAfter(41));
        assertEquals(0, list.indexAtOrAfter(-5));

        list.shiftFrom(20, 7);
        assertArrayEquals(new int[] {0, 10, 27, 37, 47}, list.toArray());
        list.removeRange(5, 30);
        assertArrayEquals(new int[] {0, 37, 47}, list.toArray());
        list.shiftFrom(37, -30);
        assertArrayEquals(new int[] {0, 7, 17}, list.toArray());
        list.removeRange(0, 1);
        assertArrayEquals(new int[] {7, 17}, list.toArray());
        assertThrows(IndexOutOfBoundsException.class, () -> list.get(2));
        list.setAll(new int[0]);
        assertEquals(0, list.size());
        list.checkInvariants();
    }

    /** Every small size, so that every shape of the last tree level is built, then edited. */
    @ParameterizedTest
    @MethodSource("lists")
    void setAllReplacesTheListAndLeavesItEditable(Function<WorkCounter, MatchList> factory) {
        MatchList list = factory.apply(new WorkCounter());
        for (int size = 0; size <= 70; size++) {
            TreeSet<Integer> expected = new TreeSet<>();
            for (int i = 0; i < size; i++) {
                expected.add(3 + 5 * i);
            }
            list.setAll(expected.stream().mapToInt(Integer::intValue).toArray());
            assertSameAs(expected, list);
            list.add(1);
            expected.add(1);
            list.removeRange(10, 30);
            expected.subSet(10, 30).clear();
            assertSameAs(expected, list);
        }
    }

    /** Random edits the way {@link Search} applies them: remove the broken matches, shift, add new ones. */
    @ParameterizedTest
    @MethodSource("lists")
    void randomEditsAgreeWithASortedSet(Function<WorkCounter, MatchList> factory) {
        Random random = new Random(3);
        MatchList list = factory.apply(new WorkCounter());
        TreeSet<Integer> expected = new TreeSet<>();
        for (int i = 0; i < 300; i++) {
            int p = random.nextInt(5_000);
            if (expected.add(p)) {
                list.add(p);
            }
        }
        assertSameAs(expected, list);

        for (int step = 0; step < 3_000; step++) {
            int m = 1 + random.nextInt(4);
            int position = random.nextInt(5_000);
            int removed = random.nextInt(3) == 0 ? 0 : random.nextInt(30);
            int added = random.nextInt(30);

            list.removeRange(position - m + 1, position + removed);
            expected.subSet(position - m + 1, position + removed).clear();

            list.shiftFrom(position + removed, added - removed);
            List<Integer> moved = new ArrayList<>(expected.tailSet(position + removed));
            expected.removeAll(moved);
            for (int p : moved) {
                expected.add(p + added - removed);
            }

            int newMatches = random.nextInt(3);
            for (int j = 0; j < newMatches && added > 0; j++) {
                int p = position - m + 1 + random.nextInt(added + m - 1);
                if (p >= 0 && expected.add(p)) {
                    list.add(p);
                }
            }

            if (!expected.isEmpty()) {
                int probe = random.nextInt(expected.last() + 2);
                Integer ceiling = expected.ceiling(probe);
                int index = ceiling == null ? expected.size() : expected.headSet(ceiling).size();
                assertEquals(index, list.indexAtOrAfter(probe));
            }
            if (step % 100 == 0) {
                assertSameAs(expected, list);
            }
        }
        assertSameAs(expected, list);
    }

    @Test
    void matchTreeShiftTouchesOnePathNotEveryMatch() {
        WorkCounter treeWork = new WorkCounter();
        WorkCounter arrayWork = new WorkCounter();
        MatchList tree = new MatchTree(treeWork);
        MatchList array = new SortedArrayMatchList(arrayWork);
        List<Integer> positions = new ArrayList<>();
        for (int i = 0; i < 10_000; i++) {
            positions.add(i * 10);
        }
        Collections.shuffle(positions, new Random(1));
        for (int p : positions) {
            tree.add(p);
            array.add(p);
        }
        treeWork.reset();
        arrayWork.reset();
        tree.shiftFrom(50, 3);
        array.shiftFrom(50, 3);
        assertArrayEquals(array.toArray(), tree.toArray());
        assertEquals(0, treeWork.snapshot(0).matchesMoved());
        assertEquals(9_995, arrayWork.snapshot(0).matchesMoved());
        long nodes = treeWork.snapshot(0).nodesVisited();
        assertTrue(nodes < 60, "match tree visited " + nodes + " nodes");
    }
}
