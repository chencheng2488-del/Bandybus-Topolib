package com.bandybus.topolib.api;

/**
 * 节点级过滤器。
 *
 * <p><b>参数语义</b>：{@code canConnect(self, other)} 中的 {@code self} 是<b>持有本过滤器的节点</b>，
 * {@code other} 是被检查的目标。所以"允许/禁止某类型"指的是目标节点的类型。
 * 引擎在连边时会同时检查两边：{@code a.filter.canConnect(a, b) && b.filter.canConnect(b, a)}。</p>
 *
 * <p><b>黑名单优先</b>：同时命中允许与禁止时以禁止为准。这条规则写在
 * {@link Filters} 的实现里，自定义实现也应当遵守，否则不同节点的行为会不一致。</p>
 */
public interface NodeFilter {

    /**
     * 本节点是否允许连接到 {@code other}。
     *
     * @param self  持有本过滤器的节点
     * @param other 被检查的目标节点
     */
    boolean canConnect(NodeView self, NodeView other);

    /** 本节点是否接受某种资源。 */
    boolean accepts(ResourceKey key);
}
