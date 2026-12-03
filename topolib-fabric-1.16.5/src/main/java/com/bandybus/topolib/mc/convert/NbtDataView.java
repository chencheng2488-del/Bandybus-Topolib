package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.DataView;
import net.minecraft.nbt.NbtByte;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtInt;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtLongArray;
import net.minecraft.nbt.NbtLong;
import net.minecraft.nbt.NbtString;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 1.16.5 的 DataView；契约与 1.20.1 的 NbtDataView 一致。 */
public final class NbtDataView implements DataView {

    private final NbtCompound tag;
    private final List<String> order;
    private final Set<String> known;

    public NbtDataView(NbtCompound tag) {
        this(tag, null);
    }

    private NbtDataView(NbtCompound tag, List<String> inheritedOrder) {
        if (tag == null) {
            throw new NullPointerException("tag 不能为 null");
        }
        this.tag = tag;
        this.order = inheritedOrder != null ? inheritedOrder
                : new ArrayList<String>(tag.getKeys());
        this.known = new LinkedHashSet<String>(this.order);
    }

    @Override public boolean contains(String key) { return key != null && tag.contains(key); }

    @Override
    public String[] keys() {
        List<String> result = new ArrayList<String>(order.size());
        for (String key : order) {
            if (tag.contains(key)) {
                result.add(key);
            }
        }
        return result.toArray(new String[0]);
    }

    @Override
    public void remove(String key) {
        if (key == null) {
            return;
        }
        tag.remove(key);
        order.remove(key);
        known.remove(key);
    }

    @Override
    public DataView copy() {
        return new NbtDataView(tag.copy(), new ArrayList<String>(order));
    }

    @Override
    public byte getByte(String key, byte fallback) {
        NbtElement value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof NbtByte)) {
            throw typeError(key, "byte", value);
        }
        return tag.getByte(key);
    }

    @Override
    public int getInt(String key, int fallback) {
        NbtElement value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof NbtInt)) {
            throw typeError(key, "int", value);
        }
        return tag.getInt(key);
    }

    @Override
    public long getLong(String key, long fallback) {
        NbtElement value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof NbtLong)) {
            throw typeError(key, "long", value);
        }
        return tag.getLong(key);
    }

    @Override
    public String getString(String key, String fallback) {
        NbtElement value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof NbtString)) {
            throw typeError(key, "string", value);
        }
        return tag.getString(key);
    }

    @Override
    public boolean getBoolean(String key, boolean fallback) {
        NbtElement value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof NbtByte)) {
            throw typeError(key, "boolean", value);
        }
        return tag.getBoolean(key);
    }

    @Override
    public long[] getLongs(String key, long[] fallback) {
        NbtElement value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof NbtLongArray)) {
            throw typeError(key, "long[]", value);
        }
        return tag.getLongArray(key).clone();
    }

    @Override
    public void putByte(String key, byte value) {
        record(requireKey(key));
        tag.putByte(key, value);
    }

    @Override
    public void putInt(String key, int value) {
        record(requireKey(key));
        tag.putInt(key, value);
    }

    @Override
    public void putLong(String key, long value) {
        record(requireKey(key));
        tag.putLong(key, value);
    }

    @Override
    public void putString(String key, String value) {
        if (value == null) {
            throw new NullPointerException("value 不能为 null");
        }
        record(requireKey(key));
        tag.putString(key, value);
    }

    @Override
    public void putBoolean(String key, boolean value) {
        record(requireKey(key));
        tag.putBoolean(key, value);
    }

    @Override
    public void putLongs(String key, long[] values) {
        if (values == null) {
            throw new NullPointerException("values 不能为 null");
        }
        record(requireKey(key));
        tag.putLongArray(key, values.clone());
    }

    @Override
    public DataView child(String key) {
        NbtElement value = lookup(key);
        if (value == null) {
            return null;
        }
        if (!(value instanceof NbtCompound)) {
            throw typeError(key, "compound", value);
        }
        return new NbtDataView((NbtCompound) value);
    }

    @Override
    public DataView createChild(String key) {
        record(requireKey(key));
        NbtCompound child = new NbtCompound();
        tag.put(key, child);
        return new NbtDataView(child);
    }

    @Override
    public List<DataView> children(String key) {
        NbtElement value = lookup(key);
        if (value == null) {
            return Collections.emptyList();
        }
        if (!(value instanceof NbtList)) {
            throw typeError(key, "list", value);
        }
        NbtList list = (NbtList) value;
        if (!list.isEmpty() && list.getHeldType() != 10) {
            throw new IllegalStateException("键 " + key + " 的列表元素不是 compound");
        }
        List<DataView> result = new ArrayList<DataView>(list.size());
        for (int i = 0; i < list.size(); i++) {
            result.add(new NbtDataView(list.getCompound(i)));
        }
        return Collections.unmodifiableList(result);
    }

    @Override
    public DataView appendChild(String key) {
        requireKey(key);
        NbtElement existing = lookup(key);
        if (existing != null && !(existing instanceof NbtList)) {
            throw typeError(key, "list", existing);
        }
        record(key);
        NbtList list = tag.getList(key, 10);
        NbtCompound child = new NbtCompound();
        list.add(child);
        tag.put(key, list);
        return new NbtDataView(child);
    }

    @Override
    public int childCount(String key) {
        NbtElement value = lookup(key);
        if (value == null) {
            return 0;
        }
        if (!(value instanceof NbtList)) {
            throw typeError(key, "list", value);
        }
        return ((NbtList) value).size();
    }

    @Override
    public void copyKey(DataView source, String key) {
        if (source == null || key == null) {
            return;
        }
        if (!(source instanceof NbtDataView)) {
            throw new IllegalArgumentException("只能从 NbtDataView 复制，实际是 "
                    + source.getClass().getName());
        }
        NbtElement value = ((NbtDataView) source).lookup(key);
        if (value == null) {
            return;
        }
        record(key);
        tag.put(key, value.copy());
    }

    public NbtCompound tag() {
        return tag;
    }

    private NbtElement lookup(String key) {
        if (key == null) {
            return null;
        }
        return tag.contains(key) ? tag.get(key) : null;
    }

    private void record(String key) {
        if (known.add(key)) {
            order.add(key);
        }
    }

    private static String requireKey(String key) {
        if (key == null) {
            throw new NullPointerException("key 不能为 null");
        }
        return key;
    }

    private static IllegalStateException typeError(String key, String expected, NbtElement actual) {
        return new IllegalStateException("键 " + key + " 期望 " + expected
                + "，实际是 " + actual.getClass().getSimpleName());
    }
}
