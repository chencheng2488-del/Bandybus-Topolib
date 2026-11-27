package com.bandybus.topolib.api;

/**
 * 对具体资源容器的适配器。
 *
 * <p><b>模拟契约（很重要）</b>：{@code simulate=true} 返回 N，意味着在<b>同一 tick 内没有任何
 * 其他修改插入</b>的前提下，紧接着调用 {@code insert(N, false)} 一定成功并返回 N。
 * 引擎依赖这条契约先模拟再提交，从而保证守恒。实现如果做不到，必须返回保守值。</p>
 *
 * <p>所有方法都在服务端主线程调用，实现不需要考虑并发。</p>
 */
public interface ResourceStorage {

    /** 该容器承载的资源类型。同一网络内的所有容器必须是同一种。 */
    ResourceKey key();

    /** 当前存量。 */
    long amount();

    /** 容量上限。 */
    long capacity();

    /** 剩余可接收量，应当等于 {@code capacity() - amount()} 且不小于 0。 */
    long space();

    /**
     * 尝试接收。
     *
     * @param amount   要接收的数量，非负
     * @param simulate 为 true 时只判断能接收多少，不改变状态
     * @return 实际接收量；不可能超过 {@code amount} 或剩余空间
     */
    long insert(long amount, boolean simulate);

    /**
     * 尝试抽取。
     *
     * @param amount   要抽取的数量，非负
     * @param simulate 为 true 时只判断能抽多少，不改变状态
     * @return 实际抽取量；不可能超过 {@code amount} 或当前存量
     */
    long extract(long amount, boolean simulate);

    /**
     * 容器是否仍然有效（方块还在、没被替换、所在区块没被卸载）。
     *
     * <p>返回 false 时引擎会把该节点注销。为了不让区块卸载导致网络抖动，
     * 实现应当在"无法确定"时返回 true。</p>
     */
    boolean valid();

    /** 是否为无限源。无限源默认不参与自动扫描与抽取。 */
    /**
     * 是否为无限源／无限汇。
     *
     * <p><b>语义</b>：{@code true} 表示这个容器内容无限，{@link #extract} 总能给出请求量、
     * 且不会因此减少。它是"造物"而不是"搬运"，所以结算的守恒性对这类容器不适用。</p>
     *
     * <p><b>约束</b>：一个网络里至多允许一个无限源，连边时会被拒绝
     * （{@link ConnectResult#STRONG_SOURCE_LIMIT}）。普通容器（弱源）不受限制。</p>
     */
    boolean creative();

    /** 给界面显示的名字。 */
    LocalizedText label();
}
