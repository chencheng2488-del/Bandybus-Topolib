package com.bandybus.topolib.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link DataView} 的内存实现。
 *
 * <p>它是 api 的一部分，因为它是纯 Java 的；生产环境的实现由适配层包一层
 * Minecraft 的 {@code CompoundTag} 提供。</p>
 *
 * <p>用 {@link LinkedHashMap} 保存键，保证 {@link #keys()} 的顺序稳定可复现。</p>
 */
public final class MemoryDataView implements DataView {

    private final Map<String, Object> values = new LinkedHashMap<String, Object>();

    public MemoryDataView() {
    }

    private MemoryDataView(Map<String, Object> source) {
        values.putAll(source);
    }

    @Override
    public boolean contains(String key) {
        return values.containsKey(key);
    }

    @Override
    public String[] keys() {
        return values.keySet().toArray(new String[0]);
    }

    @Override
    public void remove(String key) {
        values.remove(key);
    }

    @Override
    public DataView copy() {
        MemoryDataView copy = new MemoryDataView();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            copy.values.put(entry.getKey(), deepCopy(entry.getValue()));
        }
        return copy;
    }

    private static Object deepCopy(Object value) {
        if (value instanceof MemoryDataView) {
            return ((MemoryDataView) value).copy();
        }
        if (value instanceof List) {
            List<?> source = (List<?>) value;
            List<Object> target = new ArrayList<Object>(source.size());
            for (int i = 0; i < source.size(); i++) {
                target.add(deepCopy(source.get(i)));
            }
            return target;
        }
        if (value instanceof long[]) {
            long[] source = (long[]) value;
            long[] target = new long[source.length];
            System.arraycopy(source, 0, target, 0, source.length);
            return target;
        }
        return value;
    }

    // ------------------------------------------------------------------ 读

    @Override
    public byte getByte(String key, byte fallback) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Byte)) {
            throw typeError(key, Byte.class, value);
        }
        return ((Byte) value).byteValue();
    }

    @Override
    public int getInt(String key, int fallback) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Integer)) {
            throw typeError(key, Integer.class, value);
        }
        return ((Integer) value).intValue();
    }

    @Override
    public long getLong(String key, long fallback) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Long)) {
            throw typeError(key, Long.class, value);
        }
        return ((Long) value).longValue();
    }

    @Override
    public String getString(String key, String fallback) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof String)) {
            throw typeError(key, String.class, value);
        }
        return (String) value;
    }

    @Override
    public boolean getBoolean(String key, boolean fallback) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof Boolean)) {
            throw typeError(key, Boolean.class, value);
        }
        return ((Boolean) value).booleanValue();
    }

    @Override
    public long[] getLongs(String key, long[] fallback) {
        Object value = values.get(key);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof long[])) {
            throw typeError(key, long[].class, value);
        }
        long[] source = (long[]) value;
        long[] copy = new long[source.length];
        System.arraycopy(source, 0, copy, 0, source.length);
        return copy;
    }

    // ------------------------------------------------------------------ 写

    @Override
    public void putByte(String key, byte value) {
        values.put(requireKey(key), Byte.valueOf(value));
    }

    @Override
    public void putInt(String key, int value) {
        values.put(requireKey(key), Integer.valueOf(value));
    }

    @Override
    public void putLong(String key, long value) {
        values.put(requireKey(key), Long.valueOf(value));
    }

    @Override
    public void putString(String key, String value) {
        if (value == null) {
            throw new NullPointerException("value 不能为 null");
        }
        values.put(requireKey(key), value);
    }

    @Override
    public void putBoolean(String key, boolean value) {
        values.put(requireKey(key), Boolean.valueOf(value));
    }

    @Override
    public void putLongs(String key, long[] values) {
        if (values == null) {
            throw new NullPointerException("values 不能为 null");
        }
        long[] copy = new long[values.length];
        System.arraycopy(values, 0, copy, 0, values.length);
        this.values.put(requireKey(key), copy);
    }

    // ------------------------------------------------------------------ 子节点

    @Override
    public DataView child(String key) {
        Object value = values.get(key);
        if (value == null) {
            return null;
        }
        if (!(value instanceof MemoryDataView)) {
            throw typeError(key, MemoryDataView.class, value);
        }
        return (MemoryDataView) value;
    }

    @Override
    public DataView createChild(String key) {
        MemoryDataView child = new MemoryDataView();
        values.put(requireKey(key), child);
        return child;
    }

    @Override
    public List<DataView> children(String key) {
        List<MemoryDataView> list = listOf(key);
        if (list == null) {
            return Collections.emptyList();
        }
        return Collections.unmodifiableList(new ArrayList<DataView>(list));
    }

    @Override
    public DataView appendChild(String key) {
        List<MemoryDataView> list = listOf(key);
        if (list == null) {
            list = new ArrayList<MemoryDataView>();
            values.put(requireKey(key), list);
        }
        MemoryDataView child = new MemoryDataView();
        list.add(child);
        return child;
    }

    @Override
    public int childCount(String key) {
        List<MemoryDataView> list = listOf(key);
        return list == null ? 0 : list.size();
    }

    @Override
    public void copyKey(DataView source, String key) {
        if (source == null || key == null) {
            return;
        }
        if (!(source instanceof MemoryDataView)) {
            throw new IllegalArgumentException("只能从 MemoryDataView 复制，实际是 "
                    + source.getClass().getName());
        }
        MemoryDataView memory = (MemoryDataView) source;
        if (!memory.values.containsKey(key)) {
            return;
        }
        values.put(key, deepCopy(memory.values.get(key)));
    }

    // ------------------------------------------------------------------ 内部

    @SuppressWarnings("unchecked")
    private List<MemoryDataView> listOf(String key) {
        Object value = values.get(key);
        if (value == null) {
            return null;
        }
        if (!(value instanceof List)) {
            throw typeError(key, List.class, value);
        }
        List<?> raw = (List<?>) value;
        for (int i = 0; i < raw.size(); i++) {
            if (!(raw.get(i) instanceof MemoryDataView)) {
                throw new IllegalStateException("键 " + key + " 的列表里含有非子节点元素");
            }
        }
        return (List<MemoryDataView>) value;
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

    private static IllegalStateException typeError(String key, Class<?> expected, Object actual) {
        return new IllegalStateException("键 " + key + " 期望 " + expected.getSimpleName()
                + "，实际是 " + actual.getClass().getName());
    }

    @Override
    public String toString() {
        return "MemoryDataView" + values;
    }
}
