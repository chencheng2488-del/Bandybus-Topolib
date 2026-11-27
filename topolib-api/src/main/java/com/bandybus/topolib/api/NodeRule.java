package com.bandybus.topolib.api;

/**
 * 一条节点规则：节点"每 tick 做什么"的声明。
 *
 * <p>规则分两种来源：</p>
 * <ul>
 *   <li><b>预制规则</b>：{@link Preset} 里的一种，由引擎执行。节点类型只声明"我是拉取/推送/"
 *       中继/无线/扫描"，不需要写代码。</li>
 *   <li><b>自定义规则</b>：消费者实现 {@link PullRule} / {@link PushRule}，引擎在对应阶段调用它。
 *       自定义规则存在时会<b>替代</b>该阶段的预制行为，避免"引擎算一遍、规则再算一遍"。</li>
 * </ul>
 *
 * <p>规则是<b>无状态</b>的：参数放在节点设置与网络缓冲里，规则只描述行为。
 * 这样同一条规则可以被任意多个节点类型复用，也不会因为存档/重载出现两份状态。</p>
 *
 * <p>通过 {@link NodeRules} 构造，不要直接 new。</p>
 */
public final class NodeRule {

    /** 预制规则。引擎认识它们，知道在哪个阶段做什么。 */
    public enum Preset {
        /** 从自己的入边邻居拉取资源，放进网络缓冲（= 设计里的 SINK_PULL）。 */
        SINK_PULL,
        /** 把网络缓冲里的资源推给自边的出边邻居（= 设计里的 SOURCE_PUSH）。 */
        SOURCE_PUSH,
        /** 收到即转发：拉取 + 推送两个阶段都参与。 */
        RELAY,
        /** 无线发送端：把入边邻居的资源写进网络缓冲。 */
        WIRELESS_TX,
        /** 无线接收端：把网络缓冲的资源推给出边邻居。 */
        WIRELESS_RX,
        /** 按范围/偏移自动发现并连接目标（设计文档里的 AUTO_SCAN）。 */
        AUTO_SCAN,
        /** 被动存储：可收可发，但不主动（没有拉取/推送行为）。 */
        STORAGE,
        /**
         * 创造/无限源：引擎在收集阶段按节点速率直接产出资源（对网络取之不尽）。
         *
         * <p>"产出多少"受节点速率与网络缓冲容量约束；"总量"没有上限。</p>
         */
        CREATIVE
    }

    private final String id;
    private final Preset preset;
    private final PullRule pullRule;
    private final PushRule pushRule;

    private NodeRule(String id, Preset preset, PullRule pullRule, PushRule pushRule) {
        if (id == null || id.isEmpty()) {
            throw new IllegalArgumentException("规则 id 不能为空");
        }
        if (preset == null && pullRule == null && pushRule == null) {
            throw new IllegalArgumentException("规则至少要有一个预制种类或自定义实现：" + id);
        }
        this.id = id;
        this.preset = preset;
        this.pullRule = pullRule;
        this.pushRule = pushRule;
    }

    static NodeRule preset(Preset preset) {
        if (preset == null) {
            throw new NullPointerException("preset 不能为 null");
        }
        return new NodeRule("preset:" + preset.name().toLowerCase(), preset, null, null);
    }

    static NodeRule custom(String id, PullRule pullRule, PushRule pushRule) {
        return new NodeRule(id, null, pullRule, pushRule);
    }

    /** 规则标识；预制规则形如 {@code preset:sink_pull}，自定义由调用方给。 */
    public String id() {
        return id;
    }

    /** 预制种类；自定义规则返回 {@code null}。 */
    public Preset preset() {
        return preset;
    }

    /** 自定义拉取实现；没有则返回 {@code null}。 */
    public PullRule pullRule() {
        return pullRule;
    }

    /** 自定义推送实现；没有则返回 {@code null}。 */
    public PushRule pushRule() {
        return pushRule;
    }

    /** 该规则是否让节点在拉取阶段有行为。 */
    public boolean pulls() {
        if (pullRule != null) {
            return true;
        }
        return preset == Preset.SINK_PULL || preset == Preset.RELAY || preset == Preset.WIRELESS_TX;
    }

    /** 该规则是否让节点在推送阶段有行为。 */
    public boolean pushes() {
        if (pushRule != null) {
            return true;
        }
        return preset == Preset.SOURCE_PUSH || preset == Preset.RELAY || preset == Preset.WIRELESS_RX;
    }

    /** 该规则是否让节点参与自动扫描。 */
    public boolean scans() {
        return preset == Preset.AUTO_SCAN;
    }

    /** 该规则是否让节点成为"无中生有"的创造源。 */
    public boolean creative() {
        return preset == Preset.CREATIVE;
    }

    /** 该规则是否声明了一个"这是存储类节点"的角色（用于界面与诊断）。 */
    public boolean stores() {
        return preset == Preset.STORAGE;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof NodeRule)) {
            return false;
        }
        NodeRule that = (NodeRule) other;
        return id.equals(that.id)
                && preset == that.preset
                && pullRule == that.pullRule
                && pushRule == that.pushRule;
    }

    @Override
    public int hashCode() {
        int result = id.hashCode();
        result = 31 * result + (preset == null ? 0 : preset.hashCode());
        result = 31 * result + (pullRule == null ? 0 : pullRule.hashCode());
        result = 31 * result + (pushRule == null ? 0 : pushRule.hashCode());
        return result;
    }

    @Override
    public String toString() {
        return preset != null ? "NodeRule{" + preset + '}' : "NodeRule{" + id + '}';
    }
}
