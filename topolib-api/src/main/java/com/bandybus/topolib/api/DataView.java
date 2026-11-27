package com.bandybus.topolib.api;

import java.util.List;

/**
 * 与具体序列化实现无关的数据树。
 *
 * <p>存在的理由：{@code CompoundTag} 是 Minecraft 的类型，把它放进 api 就等于把核心钉死在
 * 某个 MC 版本上。这里只保留持久化真正需要的东西，由适配层在 {@code CompoundTag} 与
 * 本接口之间转换。</p>
 *
 * <p><b>缺失与类型错误是两件事。</b>键不存在时返回调用方给的默认值；
 * 键存在但类型不对时抛出 {@link IllegalStateException}。
 * 后者是刻意的：静默把错误数据读成 0 会让"存档已损坏"表现为"网络莫名其妙空了"，
 * 那比直接报错难查得多。</p>
 *
 * <p><b>顺序</b>：{@link #keys()} 按插入顺序返回，保证同一份数据得到同样的遍历顺序。</p>
 *
 * <p>实现允许可变；{@link #copy()} 必须返回互不影响的新实例。</p>
 */
public interface DataView {

    boolean contains(String key);

    /** 按插入顺序返回全部键。 */
    String[] keys();

    void remove(String key);

    /** 深拷贝。 */
    DataView copy();

    // ------------------------------------------------------------------ 读

    /** 键不存在返回 {@code fallback}；类型不符抛 {@link IllegalStateException}。 */
    byte getByte(String key, byte fallback);

    int getInt(String key, int fallback);

    long getLong(String key, long fallback);

    String getString(String key, String fallback);

    boolean getBoolean(String key, boolean fallback);

    long[] getLongs(String key, long[] fallback);

    // ------------------------------------------------------------------ 写

    void putByte(String key, byte value);

    void putInt(String key, int value);

    void putLong(String key, long value);

    void putString(String key, String value);

    void putBoolean(String key, boolean value);

    /** 写入长整型数组；内部复制。 */
    void putLongs(String key, long[] values);

    // ------------------------------------------------------------------ 子节点

    /** 读取子节点；不存在返回 {@code null}，类型不符抛 {@link IllegalStateException}。 */
    DataView child(String key);

    /** 创建（或覆盖）一个子节点。 */
    DataView createChild(String key);

    /** 读取子节点列表；不存在返回空列表。 */
    List<DataView> children(String key);

    /** 向子节点列表追加一项；列表不存在时创建。 */
    DataView appendChild(String key);

    /** 子节点列表长度；不存在返回 0。 */
    int childCount(String key);

    /**
     * 从另一个视图复制某个键，保留其原始类型。
     *
     * <p>这是"保留未知字段"的基础：引擎不认识的字段必须原样写回，而引擎无法知道
     * 那些字段是什么类型，所以只能由实现按自己的类型系统整键复制。</p>
     *
     * <p>约定只在同一种实现之间复制（{@code MemoryDataView} 对 {@code MemoryDataView}、
     * NBT 适配层对 NBT 适配层）。跨实现复制会抛 {@link IllegalArgumentException}——
     * 静默丢字段比报错更难查。</p>
     *
     * @param source 源视图；为 {@code null} 时什么也不做
     * @param key    要复制的键；源里不存在时什么也不做
     */
    void copyKey(DataView source, String key);
}
