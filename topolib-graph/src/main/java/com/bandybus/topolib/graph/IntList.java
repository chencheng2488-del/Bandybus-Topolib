package com.bandybus.topolib.graph;

import java.util.Arrays;

/**
 * 可增长的 int 列表。
 *
 * <p>存在的唯一理由是避免 {@code ArrayList<Integer>} 的装箱与每次读写的拆箱开销：
 * 邻接表在每 tick 都会被反复遍历，装箱在这里是纯浪费。</p>
 *
 * <p>本类是包内实现细节，不对外暴露。</p>
 */
final class IntList {

    private static final int[] EMPTY = new int[0];

    private int[] data;
    private int size;

    IntList() {
        this.data = EMPTY;
    }

    IntList(int capacity) {
        if (capacity < 0) {
            throw new IllegalArgumentException("capacity 不能为负：" + capacity);
        }
        this.data = capacity == 0 ? EMPTY : new int[capacity];
    }

    int size() {
        return size;
    }

    boolean isEmpty() {
        return size == 0;
    }

    int get(int index) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index=" + index + ", size=" + size);
        }
        return data[index];
    }

    void add(int value) {
        ensureCapacity(size + 1);
        data[size++] = value;
    }

    /** 追加整个列表；允许 {@code this}，会先复制再追加。 */
    void addAll(IntList other) {
        if (other == null || other.size == 0) {
            return;
        }
        if (other == this) {
            IntList copy = new IntList(other.size);
            copy.addAll(other);
            addAll(copy);
            return;
        }
        ensureCapacity(size + other.size);
        System.arraycopy(other.data, 0, data, size, other.size);
        size += other.size;
    }

    /**
     * 删除第一次出现的值，保持其余元素的相对顺序。
     *
     * <p>刻意不用"与末尾互换"的做法：邻接表的顺序需要可复现，
     * 顺序保持让"同样的操作序列产生同样的遍历顺序"成为可以直接断言的属性。</p>
     *
     * @return 找到并删除时返回 {@code true}
     */
    boolean removeValue(int value) {
        for (int i = 0; i < size; i++) {
            if (data[i] == value) {
                System.arraycopy(data, i + 1, data, i, size - i - 1);
                size--;
                return true;
            }
        }
        return false;
    }

    boolean contains(int value) {
        for (int i = 0; i < size; i++) {
            if (data[i] == value) {
                return true;
            }
        }
        return false;
    }

    void set(int index, int value) {
        if (index < 0 || index >= size) {
            throw new IndexOutOfBoundsException("index=" + index + ", size=" + size);
        }
        data[index] = value;
    }

    /** 删除并返回末尾元素；空列表时抛出 {@link java.util.NoSuchElementException}。 */
    int removeLast() {
        if (size == 0) {
            throw new java.util.NoSuchElementException("列表为空");
        }
        return data[--size];
    }

    void clear() {
        size = 0;
    }

    /** 拷出定长数组；调用方得到的是独立副本。 */
    int[] toArray() {
        return Arrays.copyOf(data, size);
    }

    private void ensureCapacity(int needed) {
        if (needed <= data.length) {
            return;
        }
        int grown = data.length == 0 ? 4 : data.length + (data.length >> 1);
        if (grown < needed) {
            grown = needed;
        }
        data = Arrays.copyOf(data, grown);
    }
}
