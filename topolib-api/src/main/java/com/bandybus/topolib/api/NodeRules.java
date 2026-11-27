package com.bandybus.topolib.api;

/**
 * {@link NodeRule} 的入口：预制规则常量 + 自定义规则工厂。
 *
 * <p>用法（节点类型注册时）：</p>
 * <pre>
 * NodeType.builder(id, name)
 *     .rule(NodeRules.SINK_PULL, NodeRules.WIRELESS_TX)   // 预制
 *     .rule(NodeRules.pull("my-rule", ctx -&gt; { ... }))    // 自定义
 *     .build();
 * </pre>
 *
 * <p>预制规则的名字与设计文档 §5 的预设规则一一对应，避免文档里叫一个名字、
 * 代码里叫另一个名字。</p>
 */
public final class NodeRules {

    /** 从入边邻居拉取资源进网络缓冲。 */
    public static final NodeRule SINK_PULL = preset(NodeRule.Preset.SINK_PULL);

    /** 把网络缓冲推给出边邻居。 */
    public static final NodeRule SOURCE_PUSH = preset(NodeRule.Preset.SOURCE_PUSH);

    /** 收到即转发（拉取 + 推送）。 */
    public static final NodeRule RELAY = preset(NodeRule.Preset.RELAY);

    /** 无线发送端：写入网络缓冲。 */
    public static final NodeRule WIRELESS_TX = preset(NodeRule.Preset.WIRELESS_TX);

    /** 无线接收端：从网络缓冲取出。 */
    public static final NodeRule WIRELESS_RX = preset(NodeRule.Preset.WIRELESS_RX);

    /** 主动范围扫描。 */
    public static final NodeRule AUTO_SCAN = preset(NodeRule.Preset.AUTO_SCAN);

    /** 被动存储：可收可发但不主动。 */
    public static final NodeRule STORAGE = preset(NodeRule.Preset.STORAGE);

    /**
     * 创造/无限源：网络里取之不尽，输出速率由节点速率决定。
     *
     * <p>是否允许由 {@code TopologySettings.allowCreativeStorage()} 决定；
     * 一个网络最多有一个强源，所以两个创造节点不会被允许连进同一张网。</p>
     */
    public static final NodeRule CREATIVE = preset(NodeRule.Preset.CREATIVE);

    private NodeRules() {
    }

    /** 只用自定义拉取规则（替代引擎默认的拉取）。 */
    public static NodeRule pull(String id, PullRule rule) {
        if (rule == null) {
            throw new NullPointerException("rule 不能为 null");
        }
        return NodeRule.custom(id, rule, null);
    }

    /** 只用自定义推送规则（替代引擎默认的推送）。 */
    public static NodeRule push(String id, PushRule rule) {
        if (rule == null) {
            throw new NullPointerException("rule 不能为 null");
        }
        return NodeRule.custom(id, null, rule);
    }

    /** 两个阶段都用自定义实现。 */
    public static NodeRule custom(String id, PullRule pullRule, PushRule pushRule) {
        return NodeRule.custom(id, pullRule, pushRule);
    }

    private static NodeRule preset(NodeRule.Preset preset) {
        return NodeRule.preset(preset);
    }
}
