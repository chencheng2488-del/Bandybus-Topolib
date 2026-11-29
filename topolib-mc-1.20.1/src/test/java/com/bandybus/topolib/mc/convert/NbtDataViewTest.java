package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.DataView;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证 NBT 适配层与内存实现的行为一致。
 *
 * <p>这个类是整个存档路径上最容易出错的地方：NBT 的 {@code CompoundTag} 用哈希表存键、
 * 类型不匹配时的默认行为是"返回空"而不是报错。测试刻意把这两点都压住。</p>
 */
class NbtDataViewTest {

    private static NbtDataView view() {
        return new NbtDataView(new CompoundTag());
    }

    @Test
    void absentKeyReturnsFallback() {
        DataView view = view();
        assertEquals(7, view.getInt("missing", 7));
        assertEquals("d", view.getString("missing", "d"));
        assertTrue(view.getBoolean("missing", true));
        assertNull(view.child("missing"));
        assertTrue(view.children("missing").isEmpty());
        assertEquals(0, view.childCount("missing"));
    }

    @Test
    void wrongTypeThrowsInsteadOfSilentlyDefaulting() {
        DataView view = view();
        view.putString("name", "botania");
        assertThrows(IllegalStateException.class, () -> view.getInt("name", 0));
        assertThrows(IllegalStateException.class, () -> view.child("name"));

        view.putInt("count", 3);
        assertThrows(IllegalStateException.class, () -> view.getString("count", ""));
    }

    @Test
    void scalarRoundTrip() {
        DataView view = view();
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
    void longArrayRoundTrip() {
        DataView view = view();
        view.putLongs("keys", new long[]{1L, -2L, 3L});
        assertArrayEquals(new long[]{1L, -2L, 3L}, view.getLongs("keys", null));
    }

    @Test
    void longArrayIsCopied() {
        DataView view = view();
        long[] source = new long[]{1L, 2L};
        view.putLongs("keys", source);
        source[0] = 99L;
        assertArrayEquals(new long[]{1L, 2L}, view.getLongs("keys", null));
    }

    @Test
    void keysPreserveInsertionOrder() {
        DataView view = view();
        view.putInt("c", 1);
        view.putInt("a", 2);
        view.putInt("b", 3);

        String[] keys = view.keys();
        assertEquals(3, keys.length);
        assertEquals("c", keys[0], "NBT 自己用哈希表存键，顺序必须由适配层维持");
        assertEquals("a", keys[1]);
        assertEquals("b", keys[2]);

        view.remove("a");
        assertFalse(view.contains("a"));
        assertEquals(2, view.keys().length);
    }

    @Test
    void childCreateAndAppend() {
        DataView view = view();
        DataView child = view.createChild("settings");
        child.putInt("rate", 5);
        assertEquals(5, view.child("settings").getInt("rate", 0));

        view.appendChild("nodes").putString("id", "a");
        view.appendChild("nodes").putString("id", "b");
        assertEquals(2, view.childCount("nodes"));
        List<DataView> children = view.children("nodes");
        assertEquals("a", children.get(0).getString("id", ""));
        assertEquals("b", children.get(1).getString("id", ""));
        assertThrows(UnsupportedOperationException.class, () -> children.add(view()));
    }

    @Test
    void appendChildRefusesToOverwriteNonList() {
        DataView view = view();
        view.putString("nodes", "not a list");
        assertThrows(IllegalStateException.class, () -> view.appendChild("nodes"));
        assertEquals("not a list", view.getString("nodes", ""), "拒绝后原值必须还在");
    }

    @Test
    void copyIsDeepAndIndependent() {
        DataView view = view();
        view.putInt("n", 1);
        view.createChild("child").putInt("x", 2);
        view.appendChild("list").putInt("y", 3);

        DataView copy = view.copy();
        copy.putInt("n", 99);
        copy.child("child").putInt("x", 98);
        copy.children("list").get(0).putInt("y", 97);

        assertEquals(1, view.getInt("n", 0));
        assertEquals(2, view.child("child").getInt("x", 0));
        assertEquals(3, view.children("list").get(0).getInt("y", 0));
    }

    @Test
    void copyKeyPreservesTypeAndNesting() {
        NbtDataView source = view();
        source.putString("marker", "keep");
        source.createChild("nested").putInt("deep", 42);
        CompoundTag listTag = new CompoundTag();
        ListTag list = new ListTag();
        CompoundTag item = new CompoundTag();
        item.putInt("k", 1);
        list.add(item);
        listTag.put("items", list);
        NbtDataView listSource = new NbtDataView(listTag);

        NbtDataView target = view();
        target.copyKey(source, "marker");
        target.copyKey(source, "nested");
        target.copyKey(listSource, "items");
        target.copyKey(source, "absent");

        assertEquals("keep", target.getString("marker", ""));
        assertEquals(42, target.child("nested").getInt("deep", 0));
        assertEquals(1, target.childCount("items"));
        assertFalse(target.contains("absent"));
    }

    @Test
    void copyKeyRejectsForeignImplementations() {
        NbtDataView target = view();
        DataView foreign = new com.bandybus.topolib.api.MemoryDataView();
        assertThrows(IllegalArgumentException.class, () -> target.copyKey(foreign, "x"));
    }

    @Test
    void rejectsNullOrEmptyKeys() {
        DataView view = view();
        assertThrows(NullPointerException.class, () -> view.putInt(null, 1));
        assertThrows(IllegalArgumentException.class, () -> view.putInt("", 1));
        assertThrows(NullPointerException.class, () -> view.putString("k", null));
        assertThrows(NullPointerException.class, () -> view.putLongs("k", null));
    }

    @Test
    void childrenRejectsWrongElementType() {
        CompoundTag root = new CompoundTag();
        ListTag strings = new ListTag();
        strings.add(net.minecraft.nbt.StringTag.valueOf("x"));
        root.put("bad", strings);
        DataView view = new NbtDataView(root);
        assertThrows(IllegalStateException.class, () -> view.children("bad"));
    }

    @Test
    void underlyingTagIsExposedForPersistence() {
        CompoundTag tag = new CompoundTag();
        NbtDataView view = new NbtDataView(tag);
        view.putInt("n", 1);
        assertEquals(1, tag.getInt("n"), "适配层应当直接写进传入的 tag");
        assertEquals(tag, view.tag());
        assertEquals(Tag.TAG_INT, tag.get("n").getId());
    }
}
