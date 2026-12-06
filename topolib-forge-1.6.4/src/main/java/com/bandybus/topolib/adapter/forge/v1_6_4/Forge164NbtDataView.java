package com.bandybus.topolib.adapter.forge.v1_6_4;

import com.bandybus.topolib.api.DataView;
import net.minecraft.nbt.NBTBase;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 1.6.4 的 DataView / NBT 实现（与 core 的 DataStore 契约一致）。 */
public final class Forge164NbtDataView implements DataView {

    private final NBTTagCompound tag;
    private final List<String> order;
    private final Set<String> known;

    public Forge164NbtDataView(NBTTagCompound tag) {
        this(tag, null);
    }

    private Forge164NbtDataView(NBTTagCompound tag, List<String> inheritedOrder) {
        if (tag == null) {
            throw new NullPointerException("tag 不能为 null");
        }
        this.tag = tag;
        if (inheritedOrder != null) {
            this.order = inheritedOrder;
        } else {
            this.order = new ArrayList<String>(keySet(tag));
        }
        this.known = new LinkedHashSet<String>(this.order);
    }

    /** 1.6.4 的 NBTTagCompound 没有公开 keySet；反射取内部 tagMap 的 key。 */
    @SuppressWarnings("unchecked")
    public static java.util.Set<String> keySet(NBTTagCompound tag) {
        try {
            for (java.lang.reflect.Method method : NBTTagCompound.class.getDeclaredMethods()) {
                Class<?>[] params = method.getParameterTypes();
                if (params.length == 1 && params[0] == NBTTagCompound.class
                        && java.util.Map.class.isAssignableFrom(method.getReturnType())) {
                    method.setAccessible(true);
                    java.util.Map map = (java.util.Map) method.invoke(null, tag);
                    java.util.Set<String> keys = new LinkedHashSet<String>();
                    for (Object key : map.keySet()) {
                        keys.add(String.valueOf(key));
                    }
                    return keys;
                }
            }
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] nbt_keys_error " + exception);
        }
        return Collections.emptySet();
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
        if (key == null) return;
        tag.removeTag(key);
        order.remove(key);
        known.remove(key);
    }

    @Override
    public DataView copy() {
        return new Forge164NbtDataView((NBTTagCompound) tag.copy(), new ArrayList<String>(order));
    }

    @Override
    public byte getByte(String key, byte fallback) {
        NBTBase value = lookup(key);
        if (value == null) return fallback;
        if (value.getId() != 1) throw typeError(key, "byte", value);
        return tag.getByte(key);
    }

    @Override
    public int getInt(String key, int fallback) {
        NBTBase value = lookup(key);
        if (value == null) return fallback;
        if (value.getId() != 3) throw typeError(key, "int", value);
        return tag.getInteger(key);
    }

    @Override
    public long getLong(String key, long fallback) {
        NBTBase value = lookup(key);
        if (value == null) return fallback;
        if (value.getId() != 4) throw typeError(key, "long", value);
        return tag.getLong(key);
    }

    @Override
    public String getString(String key, String fallback) {
        NBTBase value = lookup(key);
        if (value == null) return fallback;
        if (value.getId() != 8) throw typeError(key, "string", value);
        return tag.getString(key);
    }

    @Override
    public boolean getBoolean(String key, boolean fallback) {
        NBTBase value = lookup(key);
        if (value == null) return fallback;
        if (value.getId() != 1) throw typeError(key, "boolean", value);
        return tag.getBoolean(key);
    }

    @Override
    public long[] getLongs(String key, long[] fallback) {
        NBTBase value = lookup(key);
        if (value == null) return fallback;
        if (value.getId() != 10) throw typeError(key, "long[]", value);
        NBTTagCompound packed = (NBTTagCompound) value;
        int size = packed.getInteger("n");
        long[] result = new long[size];
        for (int i = 0; i < result.length; i++) {
            result[i] = packed.getLong("v" + i);
        }
        return result;
    }

    @Override
    public void putByte(String key, byte value) { record(requireKey(key)); tag.setByte(key, value); }

    @Override
    public void putInt(String key, int value) { record(requireKey(key)); tag.setInteger(key, value); }

    @Override
    public void putLong(String key, long value) { record(requireKey(key)); tag.setLong(key, value); }

    @Override
    public void putString(String key, String value) {
        if (value == null) throw new NullPointerException("value 不能为 null");
        record(requireKey(key));
        tag.setString(key, value);
    }

    @Override
    public void putBoolean(String key, boolean value) { record(requireKey(key)); tag.setBoolean(key, value); }

    @Override
    public void putLongs(String key, long[] values) {
        if (values == null) throw new NullPointerException("values 不能为 null");
        record(requireKey(key));
        NBTTagCompound packed = new NBTTagCompound();
        packed.setInteger("n", values.length);
        for (int i = 0; i < values.length; i++) {
            packed.setLong("v" + i, values[i]);
        }
        tag.setTag(key, packed);
    }

    @Override
    public DataView child(String key) {
        NBTBase value = lookup(key);
        if (value == null) return null;
        if (value.getId() != 10) throw typeError(key, "compound", value);
        return new Forge164NbtDataView((NBTTagCompound) value);
    }

    @Override
    public DataView createChild(String key) {
        record(requireKey(key));
        NBTTagCompound child = new NBTTagCompound();
        tag.setTag(key, child);
        return new Forge164NbtDataView(child);
    }

    @Override
    public List<DataView> children(String key) {
        NBTBase value = lookup(key);
        if (value == null) return Collections.emptyList();
        if (value.getId() != 9) throw typeError(key, "list", value);
        NBTTagList list = (NBTTagList) value;
        List<DataView> result = new ArrayList<DataView>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            result.add(new Forge164NbtDataView((NBTTagCompound) list.tagAt(i)));
        }
        return Collections.unmodifiableList(result);
    }

    @Override
    public DataView appendChild(String key) {
        requireKey(key);
        NBTBase existing = lookup(key);
        if (existing != null && existing.getId() != 9) {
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
        return new Forge164NbtDataView(child);
    }

    @Override
    public int childCount(String key) {
        NBTBase value = lookup(key);
        if (value == null) return 0;
        if (value.getId() != 9) throw typeError(key, "list", value);
        return ((NBTTagList) value).tagCount();
    }

    @Override
    public void copyKey(DataView source, String key) {
        if (source == null || key == null) return;
        if (!(source instanceof Forge164NbtDataView)) {
            throw new IllegalArgumentException("只能从 Forge164NbtDataView 复制，实际是 "
                    + source.getClass().getName());
        }
        NBTBase value = ((Forge164NbtDataView) source).lookup(key);
        if (value == null) return;
        record(key);
        tag.setTag(key, value.copy());
    }

    public NBTTagCompound tag() {
        return tag;
    }

    private NBTBase lookup(String key) {
        if (key == null) return null;
        return tag.hasKey(key) ? tag.getTag(key) : null;
    }

    private void record(String key) {
        if (known.add(key)) order.add(key);
    }

    private static String requireKey(String key) {
        if (key == null || key.isEmpty()) throw new IllegalArgumentException("key 不能为空");
        return key;
    }

    private static IllegalStateException typeError(String key, String expected, NBTBase actual) {
        return new IllegalStateException("键 " + key + " 期望 " + expected
                + "，实际 tagId=" + actual.getId());
    }
}
