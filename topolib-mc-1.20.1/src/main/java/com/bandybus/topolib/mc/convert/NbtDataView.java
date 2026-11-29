package com.bandybus.topolib.mc.convert;

import com.bandybus.topolib.api.DataView;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * {@link DataView} 在 Minecraft {@link CompoundTag} 上的实现。
 *
 * <p>把 {@code CompoundTag} 包在接口后面，核心三层就不用认识 NBT，也就不会被钉死在某个
 * MC 版本上。这里是"核心 ↔ 存档格式"的唯一接缝。</p>
 *
 * <p><b>契约与内存实现一致</b>：键不存在返回默认值；键存在但类型不对抛
 * {@link IllegalStateException}；{@link #keys()} 保留插入顺序（NBT 的 {@code CompoundTag}
 * 用 {@code HashMap} 存，顺序并不稳定，所以本实现额外维护一个键顺序表）。</p>
 *
 * <p><b>写入即写回</b>：本类直接修改传入的 {@code CompoundTag}，不持有副本。
 * 调用方应当把它当作"这批数据的所有者"。</p>
 *
 * <p>非线程安全。</p>
 */
public final class NbtDataView implements DataView {

    private final CompoundTag tag;

    /** 键的插入顺序；NBT 自己不保证顺序，靠这里维持确定性。 */
    private final List<String> order;

    /** 已经存在的键的插入顺序（子节点列表用同样的方式维护）。 */
    private final Set<String> known;

    public NbtDataView(CompoundTag tag) {
        this(tag, null);
    }

    private NbtDataView(CompoundTag tag, List<String> inheritedOrder) {
        if (tag == null) {
            throw new NullPointerException("tag 不能为 null");
        }
        this.tag = tag;
        if (inheritedOrder != null) {
            this.order = inheritedOrder;
        } else {
            this.order = new ArrayList<String>(tag.getAllKeys());
        }
        this.known = new java.util.LinkedHashSet<String>(this.order);
    }

    @Override
    public boolean contains(String key) {
        return key != null && tag.contains(key);
    }

    @Override
    public String[] keys() {
        // 以 tag 当前内容为准，保证读到的都是真实存在的键
        List<String> result = new ArrayList<String>(order.size());
        for (int i = 0; i < order.size(); i++) {
            String key = order.get(i);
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

    // ------------------------------------------------------------------ 读

    @Override
    public byte getByte(String key, byte fallback) {
        Tag value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Tag.TAG_BYTE) {
            throw typeError(key, "byte", value);
        }
        return ((ByteTag) value).getAsByte();
    }

    @Override
    public int getInt(String key, int fallback) {
        Tag value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Tag.TAG_INT) {
            throw typeError(key, "int", value);
        }
        return ((net.minecraft.nbt.IntTag) value).getAsInt();
    }

    @Override
    public long getLong(String key, long fallback) {
        Tag value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Tag.TAG_LONG) {
            throw typeError(key, "long", value);
        }
        return ((net.minecraft.nbt.LongTag) value).getAsLong();
    }

    @Override
    public String getString(String key, String fallback) {
        Tag value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Tag.TAG_STRING) {
            throw typeError(key, "string", value);
        }
        return ((StringTag) value).getAsString();
    }

    @Override
    public boolean getBoolean(String key, boolean fallback) {
        Tag value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Tag.TAG_BYTE) {
            throw typeError(key, "boolean", value);
        }
        return ((ByteTag) value).getAsByte() != 0;
    }

    @Override
    public long[] getLongs(String key, long[] fallback) {
        Tag value = lookup(key);
        if (value == null) {
            return fallback;
        }
        if (value.getId() != Tag.TAG_LONG_ARRAY) {
            throw typeError(key, "long[]", value);
        }
        // LongArrayTag 暴露的是内部数组，直接返回会让调用方改到存档里的数据
        return ((LongArrayTag) value).getAsLongArray().clone();
    }

    // ------------------------------------------------------------------ 写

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
        // LongArrayTag 不会复制传入数组，必须自己复制，
        // 否则调用方之后改数组会静默改到存档内容
        tag.putLongArray(key, values.clone());
    }

    // ------------------------------------------------------------------ 子节点

    @Override
    public DataView child(String key) {
        Tag value = lookup(key);
        if (value == null) {
            return null;
        }
        if (value.getId() != Tag.TAG_COMPOUND) {
            throw typeError(key, "compound", value);
        }
        return new NbtDataView((CompoundTag) value);
    }

    @Override
    public DataView createChild(String key) {
        record(requireKey(key));
        CompoundTag child = new CompoundTag();
        tag.put(key, child);
        return new NbtDataView(child);
    }

    @Override
    public List<DataView> children(String key) {
        Tag value = lookup(key);
        if (value == null) {
            return Collections.emptyList();
        }
        if (value.getId() != Tag.TAG_LIST) {
            throw typeError(key, "list", value);
        }
        net.minecraft.nbt.ListTag list = (net.minecraft.nbt.ListTag) value;
        if (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND) {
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
        Tag existing = lookup(key);
        if (existing != null && existing.getId() != Tag.TAG_LIST) {
            // getList 在类型不匹配时会返回一个空列表，随后 put 会把原来的键悄悄覆盖掉。
            // 那等于吞掉已有数据，所以这里显式拒绝。
            throw typeError(key, "list", existing);
        }
        record(key);
        net.minecraft.nbt.ListTag list = tag.getList(key, Tag.TAG_COMPOUND);
        CompoundTag child = new CompoundTag();
        list.add(child);
        tag.put(key, list);
        return new NbtDataView(child);
    }

    @Override
    public int childCount(String key) {
        Tag value = lookup(key);
        if (value == null) {
            return 0;
        }
        if (value.getId() != Tag.TAG_LIST) {
            throw typeError(key, "list", value);
        }
        return ((net.minecraft.nbt.ListTag) value).size();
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
        NbtDataView other = (NbtDataView) source;
        Tag value = other.lookup(key);
        if (value == null) {
            return;
        }
        record(key);
        tag.put(key, value.copy());
    }

    /** 底层 tag；供适配层把它交给 SavedData 保存。 */
    public CompoundTag tag() {
        return tag;
    }

    // ------------------------------------------------------------------ 内部

    private Tag lookup(String key) {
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
        if (key.isEmpty()) {
            throw new IllegalArgumentException("key 不能为空");
        }
        return key;
    }

    private static IllegalStateException typeError(String key, String expected, Tag actual) {
        return new IllegalStateException("键 " + key + " 期望 " + expected
                + "，实际是 NBT 类型 " + actual.getId());
    }

    @Override
    public String toString() {
        return "NbtDataView" + tag;
    }
}
