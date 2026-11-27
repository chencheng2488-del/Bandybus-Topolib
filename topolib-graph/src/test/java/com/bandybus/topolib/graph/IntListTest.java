package com.bandybus.topolib.graph;

import org.junit.jupiter.api.Test;

import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IntListTest {

    @Test
    void startsEmpty() {
        IntList list = new IntList();
        assertEquals(0, list.size());
        assertTrue(list.isEmpty());
        assertArrayEquals(new int[0], list.toArray());
    }

    @Test
    void growsPastInitialCapacity() {
        IntList list = new IntList(1);
        for (int i = 0; i < 1000; i++) {
            list.add(i);
        }
        assertEquals(1000, list.size());
        for (int i = 0; i < 1000; i++) {
            assertEquals(i, list.get(i));
        }
    }

    @Test
    void rejectsNegativeCapacity() {
        assertThrows(IllegalArgumentException.class, () -> new IntList(-1));
    }

    @Test
    void getOutOfRangeThrows() {
        IntList list = new IntList();
        list.add(7);
        assertThrows(IndexOutOfBoundsException.class, () -> list.get(-1));
        assertThrows(IndexOutOfBoundsException.class, () -> list.get(1));
    }

    @Test
    void setReplacesInPlace() {
        IntList list = new IntList();
        list.add(1);
        list.add(2);
        list.set(0, 9);
        assertEquals(9, list.get(0));
        assertEquals(2, list.get(1));
        assertThrows(IndexOutOfBoundsException.class, () -> list.set(2, 0));
    }

    @Test
    void removeValueKeepsRelativeOrder() {
        IntList list = new IntList();
        for (int value : new int[]{10, 20, 30, 20, 40}) {
            list.add(value);
        }
        assertTrue(list.removeValue(20));
        assertArrayEquals(new int[]{10, 30, 20, 40}, list.toArray());
        assertTrue(list.removeValue(20));
        assertArrayEquals(new int[]{10, 30, 40}, list.toArray());
        assertFalse(list.removeValue(999));
    }

    @Test
    void removeValueOnEmptyIsFalse() {
        assertFalse(new IntList().removeValue(1));
    }

    @Test
    void removeLastOnEmptyThrows() {
        assertThrows(NoSuchElementException.class, () -> new IntList().removeLast());
    }

    @Test
    void removeLastReturnsTail() {
        IntList list = new IntList();
        list.add(1);
        list.add(2);
        assertEquals(2, list.removeLast());
        assertEquals(1, list.size());
    }

    @Test
    void containsAndClear() {
        IntList list = new IntList();
        list.add(5);
        assertTrue(list.contains(5));
        assertFalse(list.contains(6));
        list.clear();
        assertTrue(list.isEmpty());
    }

    @Test
    void addAllFromOther() {
        IntList a = new IntList();
        a.add(1);
        a.add(2);
        IntList b = new IntList();
        b.add(3);
        b.add(4);
        a.addAll(b);
        assertArrayEquals(new int[]{1, 2, 3, 4}, a.toArray());
        // 另一方不受影响
        assertArrayEquals(new int[]{3, 4}, b.toArray());
        // 加空列表无副作用
        a.addAll(new IntList());
        assertEquals(4, a.size());
    }

    @Test
    void addAllFromItselfDuplicatesContent() {
        IntList list = new IntList();
        list.add(1);
        list.add(2);
        list.addAll(list);
        assertArrayEquals(new int[]{1, 2, 1, 2}, list.toArray());
    }

    @Test
    void toArrayIsIndependentCopy() {
        IntList list = new IntList();
        list.add(1);
        int[] copy = list.toArray();
        copy[0] = 99;
        assertEquals(1, list.get(0));
    }
}
