package com.bandybus.topolib.adapter.forge.v1_12_2.data;

import com.bandybus.topolib.api.DataView;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.nbt.NBTTagLong;
import net.minecraft.nbt.NBTTagString;
import net.minecraftforge.common.util.Constants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 1.12.2 的 {@link DataView} 实现。
 *
 * <p>1.20.1 的适配器用 {@code CompoundTag}；这里是
 * {@link NBTTagCompound}。契约完全一致：缺键返回默认值，类型不符抛异常，
 * 子列表保持插入顺序。</p>
 *
 * <p>long[] 在 1.12.2 用 {@link NBTTagList} + {@link NBTTagLong} 表示，
 * 避免依赖不同 MCP 快照里不一定存在的 long-array tag。</p>
 */
public final class Forge1122NbtDataView implements DataView {

    private static final String LIST_VALUE = "v";

    private final NBTTagCompound tag;
    private final List<String> order;
    private final Set<String> known;

    public Forge1122NbtDataView(NBTTagCompound tag) {
        this(tag, null);
    }

    private Forge1122NbtDataView(NBTTagCompound tag, List<String> inheritedOrder) {
        if (tag == null) {
            throw new NullPointerException("tag 不能为 null");
        }
        this.tag = tag;
        if (inheritedOrder != null) {
            this.order = inheritedOrder;
        } else {
            this.order = new ArrayList<String>(tag.getKeySet());
        }
        this.known = new LinkedHashSet<String>(this.order);
    }

    @Override
    public boolean contains(String key) {
        return key != null && tag.hasKey(key);
    }

    @Override
    public String[] keys() {
        List<String> result = new ArrayList<String>(order.size());
        for (String key : order) {
            if (tag.hasKey(key)) {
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
        tag.removeTag(key);
        order.remove(key);
        known.remove(key);
    }

    @Override
    public DataView copy() {
        return new Forge1122NbtDataView(tag.copy(), new ArrayList<String>(order));
    }

    @Override
    public byte getByte(String key, byte fallback) {
        NBTBase value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Constants.NBT.TAG_BYTE) {
            throw typeError(key, "byte", value);
        }
        return tag.getByte(key);
    }

    @Override
    public int getInt(String key, int fallback) {
        NBTBase value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Constants.NBT.TAG_INT) {
            throw typeError(key, "int", value);
        }
        return tag.getInteger(key);
    }

    @Override
    public long getLong(String key, long fallback) {
        NBTBase value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Constants.NBT.TAG_LONG) {
            throw typeError(key, "long", value);
        }
        return tag.getLong(key);
    }

    @Override
    public String getString(String key, String fallback) {
        NBTBase value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Constants.NBT.TAG_STRING) {
            throw typeError(key, "string", value);
        }
        return tag.getString(key);
    }

    @Override
    public boolean getBoolean(String key, boolean fallback) {
        NBTBase value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Constants.NBT.TAG_BYTE) {
            throw typeError(key, "boolean", value);
        }
        return tag.getBoolean(key);
    }

    @Override
    public long[] getLongs(String key, long[] fallback) {
        NBTBase value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Constants.NBT.TAG_LIST) {
            throw typeError(key, "long[]", value);
        }
        NBTTagList list = (NBTTagList) value;
        long[] result = new long[list.tagCount()];
        for (int i = 0; i < result.length; i++) {
            if (list.getTagType() != Constants.NBT.TAG_LONG) {
                throw typeError(key, "long[]", value);
            }
            result[i] = ((NBTTagLong) list.get(i)).getLong();
        }
        return result;
    }

    @Override
    public void putByte(String key, byte value) {
        record(requireKey(key));
        tag.setByte(key, value);
    }

    @Override
    public void putInt(String key, int value) {
        record(requireKey(key));
        tag.setInteger(key, value);
    }

    @Override
    public void putLong(String key, long value) {
        record(requireKey(key));
        tag.setLong(key, value);
    }

    @Override
    public void putString(String key, String value) {
        if (value == null) {
            throw new NullPointerException("value 不能为 null");
        }
        record(requireKey(key));
        tag.setString(key, value);
    }

    @Override
    public void putBoolean(String key, boolean value) {
        record(requireKey(key));
        tag.setBoolean(key, value);
    }

    @Override
    public void putLongs(String key, long[] values) {
        if (values == null) {
            throw new NullPointerException("values 不能为 null");
        }
        record(requireKey(key));
        NBTTagList list = new NBTTagList();
        for (long value : values) {
            list.appendTag(new NBTTagLong(value));
        }
        tag.setTag(key, list);
    }

    @Override
    public DataView child(String key) {
        NBTBase value = lookup(key);
        if (value == null) {
            return null;
        }
        if (value.getId() != Constants.NBT.TAG_COMPOUND) {
            throw typeError(key, "compound", value);
        }
        return new Forge1122NbtDataView((NBTTagCompound) value);
    }

    @Override
    public DataView createChild(String key) {
        record(requireKey(key));
        NBTTagCompound child = new NBTTagCompound();
        tag.setTag(key, child);
        return new Forge1122NbtDataView(child);
    }

    @Override
    public List<DataView> children(String key) {
        NBTBase value = lookup(key);
        if (value == null) {
            return Collections.emptyList();
        }
        if (value.getId() != Constants.NBT.TAG_LIST) {
            throw typeError(key, "list", value);
        }
        NBTTagList list = (NBTTagList) value;
        if (list.tagCount() > 0 && list.getTagType() != Constants.NBT.TAG_COMPOUND) {
            throw new IllegalStateException("键 " + key + " 的列表元素不是 compound");
        }
        List<DataView> result = new ArrayList<DataView>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            result.add(new Forge1122NbtDataView(list.getCompoundTagAt(i)));
        }
        return Collections.unmodifiableList(result);
    }

    @Override
    public DataView appendChild(String key) {
        requireKey(key);
        NBTBase existing = lookup(key);
        if (existing != null && existing.getId() != Constants.NBT.TAG_LIST) {
            throw typeError(key, "list", existing);
        }
        record(key);
        NBTTagList list;
        if (existing == null) {
            list = new NBTTagList();
            tag.setTag(key, list);
        } else {
            list = (NBTTagList) existing;
        }
        NBTTagCompound child = new NBTTagCompound();
        list.appendTag(child);
        return new Forge1122NbtDataView(child);
    }

    @Override
    public int childCount(String key) {
        NBTBase value = lookup(key);
        if (value == null) {
            return 0;
        }
        if (value.getId() != Constants.NBT.TAG_LIST) {
            throw typeError(key, "list", value);
        }
        return ((NBTTagList) value).tagCount();
    }

    @Override
    public void copyKey(DataView source, String key) {
        if (source == null || key == null) {
            return;
        }
        if (!(source instanceof Forge1122NbtDataView)) {
            throw new IllegalArgumentException("只能从 Forge1122NbtDataView 复制，实际是 "
                    + source.getClass().getName());
        }
        NBTBase value = ((Forge1122NbtDataView) source).lookup(key);
        if (value == null) {
            return;
        }
        record(key);
        tag.setTag(key, value.copy());
    }

    public NBTTagCompound tag() {
        return tag;
    }

    private NBTBase lookup(String key) {
        if (key == null) {
            return null;
        }
        return tag.hasKey(key) ? tag.getTag(key) : null;
    }

    private void record(String key) {
        if (known.add(key)) {
            order.add(key);
        }
    }

    private static String requireKey(String key) {
        if (key == null || key.isEmpty()) {
            throw new IllegalArgumentException("key 不能为空");
        }
        return key;
    }

    private static IllegalStateException typeError(String key, String expected, NBTBase actual) {
        return new IllegalStateException("键 " + key + " 期望 " + expected
                + "，实际 tagId=" + actual.getId());
    }
}
