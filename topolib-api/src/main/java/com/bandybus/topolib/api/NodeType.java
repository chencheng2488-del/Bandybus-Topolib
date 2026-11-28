package com.bandybus.topolib.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.bandybus.topolib.api.screen.NodeScreenSpec;

/**
 * 节点类型：由消费者注册，库内不出现任何具体节点的名字。
 *
 * <p>刻意做成不可变值类型而不是接口：节点的行为差异由<b>规则组合</b>
 * （{@link NodeRule}，预制或自定义）与连接声明（{@link LinkRule}）表达，
 * 不需要靠继承实现。值类型还能在构造时把"既没有角色也没有规则"这种错误
 * 立刻暴露出来。</p>
 *
 * <p>{@link #alias()} 是给玩家看的短名（可空）。它和 {@link #displayName()} 的区别：
 * displayName 是完整的（可翻译）名称，alias 是"列表里一行放得下"的短名；
 * 界面上优先用 alias，没有才回退到 displayName。</p>
 *
 * <p>通过 {@link #builder(TypeId, LocalizedText)} 构造。</p>
 */
public final class NodeType {

    private final TypeId id;
    private final LocalizedText displayName;
    private final String alias;
    private final Set<NodeRole> roles;
    private final Set<NodeRule> rules;
    private final Set<LinkRule> linkRules;
    private final ResourceKey resource;
    private final int coreScoreDelta;
    private final boolean notCore;
    private final NodeSettings defaultSettings;
    private final NodeFilter defaultFilter;
    private final NodeScreenSpec screenSpec;

    private NodeType(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName;
        this.alias = builder.alias;
        this.roles = Collections.unmodifiableSet(new LinkedHashSet<NodeRole>(builder.roles));
        this.rules = Collections.unmodifiableSet(new LinkedHashSet<NodeRule>(builder.rules));
        this.linkRules = Collections.unmodifiableSet(new LinkedHashSet<LinkRule>(builder.linkRules));
        this.resource = builder.resource;
        this.coreScoreDelta = builder.coreScoreDelta;
        this.notCore = builder.notCore;
        this.defaultSettings = builder.defaultSettings;
        this.defaultFilter = builder.defaultFilter;
        this.screenSpec = builder.screenSpec;
    }

    public static Builder builder(TypeId id, LocalizedText displayName) {
        return new Builder(id, displayName);
    }

    public TypeId id() {
        return id;
    }

    public LocalizedText displayName() {
        return displayName;
    }

    /**
     * 该类型承载的资源；可为 {@code null}（例如纯代理节点）。
     *
     * <p>为什么放在类型上：创造源这种节点可能<b>没有容器</b>，资源身份就无处声明；
     * 而"注册任意 mod 的资源"正是靠这里的 {@link ResourceKey}——它只是一个
     * {@code namespace:path}，库不解释语义。</p>
     */
    public ResourceKey resource() {
        return resource;
    }

    /** 给玩家看的短名；没有设置时返回 {@code null}。 */
    public String alias() {
        return alias;
    }

    /** 界面/命令里优先展示的名字：有 alias 用 alias，否则用 displayName。 */
    public String shortName() {
        return alias != null ? alias : displayName.toString();
    }

    public Set<NodeRole> roles() {
        return roles;
    }

    public boolean hasRole(NodeRole role) {
        return roles.contains(role);
    }

    /** 该类型声明的全部规则（预制 + 自定义）。 */
    public Set<NodeRule> rules() {
        return rules;
    }

    /** 只看自定义拉取规则；没有则返回空表。 */
    public List<PullRule> customPullRules() {
        List<PullRule> result = new ArrayList<PullRule>();
        for (NodeRule rule : rules) {
            if (rule.pullRule() != null) {
                result.add(rule.pullRule());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 只看自定义推送规则；没有则返回空表。 */
    public List<PushRule> customPushRules() {
        List<PushRule> result = new ArrayList<PushRule>();
        for (NodeRule rule : rules) {
            if (rule.pushRule() != null) {
                result.add(rule.pushRule());
            }
        }
        return Collections.unmodifiableList(result);
    }

    /** 是否有某条预制规则。 */
    public boolean hasPreset(NodeRule.Preset preset) {
        for (NodeRule rule : rules) {
            if (rule.preset() == preset) {
                return true;
            }
        }
        return false;
    }

    public Set<LinkRule> linkRules() {
        return linkRules;
    }

    /** 消费者给"本体分数"的额外加减值。 */
    public int coreScoreDelta() {
        return coreScoreDelta;
    }

    /** 是否被显式排除出"网络本体"候选。 */
    public boolean notCore() {
        return notCore;
    }

    /** 本体总分；规则见 {@link CorePriority}。 */
    public int coreScore() {
        return CorePriority.scoreOf(this);
    }

    public NodeSettings defaultSettings() {
        return defaultSettings;
    }

    public NodeFilter defaultFilter() {
        return defaultFilter;
    }

    /** 界面表单规格；没有声明时是 {@link NodeScreenSpec#EMPTY}（只有运行状态页）。 */
    public NodeScreenSpec screenSpec() {
        return screenSpec;
    }

    /** 该类型是否声明了对 {@code other} 的连接规则。 */
    public boolean declaresRuleFor(TypeId other) {
        for (LinkRule rule : linkRules) {
            if (rule.otherType().equals(other)) {
                return true;
            }
        }
        return false;
    }

    /** 取出针对 {@code other} 的声明集合。 */
    public Set<LinkRule> rulesFor(TypeId other) {
        Set<LinkRule> result = new LinkedHashSet<LinkRule>();
        for (LinkRule rule : linkRules) {
            if (rule.otherType().equals(other)) {
                result.add(rule);
            }
        }
        return Collections.unmodifiableSet(result);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof NodeType)) {
            return false;
        }
        NodeType that = (NodeType) other;
        return id.equals(that.id)
                && displayName.equals(that.displayName)
                && (alias == null ? that.alias == null : alias.equals(that.alias))
                && (resource == null ? that.resource == null : resource.equals(that.resource))
                && coreScoreDelta == that.coreScoreDelta
                && notCore == that.notCore
                && roles.equals(that.roles)
                && rules.equals(that.rules)
                && linkRules.equals(that.linkRules)
                && defaultSettings.equals(that.defaultSettings)
                && defaultFilter == that.defaultFilter
                && screenSpec.equals(that.screenSpec);
    }

    @Override
    public int hashCode() {
        int result = id.hashCode();
        result = 31 * result + displayName.hashCode();
        result = 31 * result + (alias == null ? 0 : alias.hashCode());
        result = 31 * result + (resource == null ? 0 : resource.hashCode());
        result = 31 * result + coreScoreDelta;
        result = 31 * result + (notCore ? 1 : 0);
        result = 31 * result + roles.hashCode();
        result = 31 * result + rules.hashCode();
        result = 31 * result + linkRules.hashCode();
        result = 31 * result + defaultSettings.hashCode();
        result = 31 * result + screenSpec.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "NodeType{" + id + ", alias=" + alias + ", roles=" + roles
                + ", rules=" + rules + ", rulesForLink=" + linkRules + '}';
    }

    /** {@link NodeType} 的构造器；所有默认值都可以省略。 */
    public static final class Builder {

        private final TypeId id;
        private final LocalizedText displayName;
        private String alias;
        private final Set<NodeRole> roles = new LinkedHashSet<NodeRole>();
        private final Set<NodeRule> rules = new LinkedHashSet<NodeRule>();
        private final Set<LinkRule> linkRules = new LinkedHashSet<LinkRule>();
        private NodeSettings defaultSettings = NodeSettings.DEFAULT;
        private NodeFilter defaultFilter = Filters.ALLOW_ALL;
        private NodeScreenSpec screenSpec = NodeScreenSpec.EMPTY;
        private ResourceKey resource;
        private int coreScoreDelta;
        private boolean notCore;

        private Builder(TypeId id, LocalizedText displayName) {
            if (id == null) {
                throw new NullPointerException("id 不能为 null");
            }
            if (displayName == null) {
                throw new NullPointerException("displayName 不能为 null");
            }
            this.id = id;
            this.displayName = displayName;
        }

        /** 玩家可见的短名（别名）；不设置则界面回退到 displayName。 */
        public Builder alias(String value) {
            if (value != null) {
                String trimmed = value.trim();
                if (trimmed.isEmpty()) {
                    throw new IllegalArgumentException("alias 不能为空字符串");
                }
                this.alias = trimmed;
            }
            return this;
        }

        public Builder roles(NodeRole... values) {
            if (values == null) {
                throw new NullPointerException("roles 不能为 null");
            }
            for (int i = 0; i < values.length; i++) {
                if (values[i] == null) {
                    throw new NullPointerException("roles[" + i + "] 为 null");
                }
                roles.add(values[i]);
            }
            return this;
        }

        /** 追加行为规则（预制或自定义），可一次给多条。 */
        public Builder rule(NodeRule... values) {
            if (values == null) {
                throw new NullPointerException("rule 不能为 null");
            }
            for (int i = 0; i < values.length; i++) {
                if (values[i] == null) {
                    throw new NullPointerException("rule[" + i + "] 为 null");
                }
                rules.add(values[i]);
            }
            return this;
        }

        /** 追加多条行为规则（{@link #rule} 的另一种写法）。 */
        public Builder rules(NodeRule... values) {
            return rule(values);
        }

        /**
         * 追加一条连接声明。
         *
         * <p>允许指向自己的类型：同类之间连边是常见需求（例如两个信标互连），
         * 这里声明的"对方类型"就是自己。禁止的是<b>节点与自身</b>相连，那由引擎在
         * 连接时判定，与类型声明无关。</p>
         */
        public Builder linkRule(LinkRule rule) {
            if (rule == null) {
                throw new NullPointerException("rule 不能为 null");
            }
            linkRules.add(rule);
            return this;
        }

        public Builder defaultSettings(NodeSettings settings) {
            if (settings == null) {
                throw new NullPointerException("settings 不能为 null");
            }
            this.defaultSettings = settings;
            return this;
        }

        /** 在默认分上加减（自定义规则默认 0 分，靠它声明价值）。 */
        public Builder coreScore(int delta) {
            this.coreScoreDelta = delta;
            return this;
        }

        /** 显式排除出"网络本体"候选，无视分数。 */
        public Builder notCore() {
            this.notCore = true;
            return this;
        }

        /** 声明这个节点承载的资源（任意 {@code namespace:path}，库不解释语义）。 */
        public Builder resource(ResourceKey value) {
            this.resource = value;
            return this;
        }

        /** 声明界面表单；不声明时只有运行状态页。 */
        public Builder screenSpec(NodeScreenSpec spec) {
            if (spec == null) {
                throw new NullPointerException("spec 不能为 null");
            }
            this.screenSpec = spec;
            return this;
        }

        public Builder defaultFilter(NodeFilter filter) {
            if (filter == null) {
                throw new NullPointerException("filter 不能为 null");
            }
            this.defaultFilter = filter;
            return this;
        }

        public NodeType build() {
            // 只声明了规则、没写角色的情况：角色由预制规则推出来。
            // 这样节点类型注册只需要说"我是什么规则"，不必同时维护一张角色表。
            if (roles.isEmpty()) {
                deriveRoles(roles, rules);
            }
            if (roles.isEmpty()) {
                throw new IllegalStateException("节点类型 " + id + " 至少要有一个角色或一条规则");
            }
            return new NodeType(this);
        }

        private static void deriveRoles(Set<NodeRole> target, Set<NodeRule> source) {
            for (NodeRule rule : source) {
                NodeRule.Preset preset = rule.preset();
                if (preset == null) {
                    continue;
                }
                switch (preset) {
                    case SINK_PULL:
                        target.add(NodeRole.ACCEPT);
                        break;
                    case SOURCE_PUSH:
                        target.add(NodeRole.OFFER);
                        break;
                    case RELAY:
                        target.add(NodeRole.RELAY);
                        break;
                    case WIRELESS_TX:
                        target.add(NodeRole.WIRELESS_TX);
                        break;
                    case WIRELESS_RX:
                        target.add(NodeRole.WIRELESS_RX);
                        break;
                    case AUTO_SCAN:
                        target.add(NodeRole.SCANNER);
                        break;
                    case STORAGE:
                        target.add(NodeRole.STORE);
                        break;
                    case CREATIVE:
                        target.add(NodeRole.CREATIVE);
                        break;
                    default:
                        break;
                }
            }
        }
    }
}
