package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MemoryDataViewTest {

    @Test
    void absentKeyReturnsFallback() {
        DataView view = new MemoryDataView();
        assertEquals(7, view.getInt("missing", 7));
        assertEquals("d", view.getString("missing", "d"));
        assertEquals(3L, view.getLong("missing", 3L));
        assertTrue(view.getBoolean("missing", true));
        assertEquals((byte) 2, view.getByte("missing", (byte) 2));
        assertNull(view.child("missing"));
        assertTrue(view.children("missing").isEmpty());
        assertEquals(0, view.childCount("missing"));
    }

    @Test
    void wrongTypeThrowsInsteadOfSilentlyDefaulting() {
        DataView view = new MemoryDataView();
        view.putString("name", "botania");
        // 这是刻意的：把"存档损坏"读成 0 会变成"网络莫名其妙空了"，比直接报错难查
        assertThrows(IllegalStateException.class, () -> view.getInt("name", 0));
        assertThrows(IllegalStateException.class, () -> view.getBoolean("name", false));

        view.putInt("count", 5);
        assertThrows(IllegalStateException.class, () -> view.getString("count", ""));
        assertThrows(IllegalStateException.class, () -> view.child("count"));
    }

    @Test
    void scalarRoundTrip() {
        DataView view = new MemoryDataView();
        view.putByte("b", (byte) -3);
        view.putInt("i", -4);
        view.putLong("l", Long.MIN_VALUE);
        view.putString("s", "x");
        view.putBoolean("z", true);

        assertEquals((byte) -3, view.getByte("b", (byte) 0));
        assertEquals(-4, view.getInt("i", 0));
        assertEquals(Long.MIN_VALUE, view.getLong("l", 0L));
        assertEquals("x", view.getString("s", ""));
        assertTrue(view.getBoolean("z", false));
    }

    @Test
    void longArrayIsCopiedBothWays() {
        DataView view = new MemoryDataView();
        long[] source = new long[]{1L, 2L, 3L};
        view.putLongs("keys", source);
        source[0] = 99L;
        assertArrayEquals(new long[]{1L, 2L, 3L}, view.getLongs("keys", null));

        long[] read = view.getLongs("keys", null);
        read[0] = 42L;
        assertArrayEquals(new long[]{1L, 2L, 3L}, view.getLongs("keys", null));
    }

    @Test
    void keysPreserveInsertionOrder() {
        DataView view = new MemoryDataView();
        view.putInt("c", 1);
        view.putInt("a", 2);
        view.putInt("b", 3);
        assertArrayEquals(new String[]{"c", "a", "b"}, view.keys());

        view.remove("a");
        assertArrayEquals(new String[]{"c", "b"}, view.keys());
        assertFalse(view.contains("a"));
    }

    @Test
    void childCreateAndOverwrite() {
        DataView view = new MemoryDataView();
        DataView child = view.createChild("settings");
        child.putInt("rate", 5);
        assertEquals(5, view.child("settings").getInt("rate", 0));

        DataView replaced = view.createChild("settings");
        assertEquals(0, replaced.getInt("rate", 0), "createChild 应当覆盖旧内容");
    }

    @Test
    void childListAppendAndCount() {
        DataView view = new MemoryDataView();
        view.appendChild("nodes").putString("id", "a");
        view.appendChild("nodes").putString("id", "b");

        assertEquals(2, view.childCount("nodes"));
        List<DataView> children = view.children("nodes");
        assertEquals("a", children.get(0).getString("id", ""));
        assertEquals("b", children.get(1).getString("id", ""));

        // 返回的列表不可修改
        assertThrows(UnsupportedOperationException.class, () -> children.add(new MemoryDataView()));
    }

    @Test
    void copyIsDeepAndIndependent() {
        DataView view = new MemoryDataView();
        view.putInt("n", 1);
        view.createChild("child").putInt("x", 2);
        view.appendChild("list").putInt("y", 3);
        view.putLongs("arr", new long[]{7L});

        DataView copy = view.copy();
        copy.putInt("n", 99);
        copy.child("child").putInt("x", 98);
        copy.children("list").get(0).putInt("y", 97);
        long[] copyArr = copy.getLongs("arr", null);
        copyArr[0] = 96L;

        assertEquals(1, view.getInt("n", 0));
        assertEquals(2, view.child("child").getInt("x", 0));
        assertEquals(3, view.children("list").get(0).getInt("y", 0));
        assertArrayEquals(new long[]{7L}, view.getLongs("arr", null));
    }

    @Test
    void rejectsNullOrEmptyKeys() {
        DataView view = new MemoryDataView();
        assertThrows(NullPointerException.class, () -> view.putInt(null, 1));
        assertThrows(IllegalArgumentException.class, () -> view.putInt("", 1));
        assertThrows(NullPointerException.class, () -> view.putString("k", null));
        assertThrows(NullPointerException.class, () -> view.putLongs("k", null));
    }

    @Test
    void nestedChildrenWork() {
        DataView root = new MemoryDataView();
        DataView level1 = root.createChild("a");
        DataView level2 = level1.createChild("b");
        level2.putString("deep", "value");

        assertNotNull(root.child("a"));
        assertEquals("value", root.child("a").child("b").getString("deep", ""));
    }
}
