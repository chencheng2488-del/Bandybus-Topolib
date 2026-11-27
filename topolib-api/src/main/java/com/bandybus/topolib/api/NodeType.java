package com.bandybus.topolib.api;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

import com.bandybus.topolib.api.screen.NodeScreenSpec;

/**
 * 节点类型：由消费者注册，库内不出现任何具体节点的名字。
 *
 * <p>刻意做成不可变值类型而不是接口：节点的行为差异由角色组合、连接声明与传输规则表达，
 * 不需要靠继承实现。值类型还能在构造时把"角色为空""连接声明指向自己"这类错误立刻暴露。</p>
 *
 * <p>通过 {@link #builder(TypeId, LocalizedText)} 构造。</p>
 */
public final class NodeType {

    private final TypeId id;
    private final LocalizedText displayName;
    private final Set<NodeRole> roles;
    private final Set<LinkRule> linkRules;
    private final NodeSettings defaultSettings;
    private final NodeFilter defaultFilter;
    private final NodeScreenSpec screenSpec;

    private NodeType(Builder builder) {
        this.id = builder.id;
        this.displayName = builder.displayName;
        this.roles = Collections.unmodifiableSet(new LinkedHashSet<NodeRole>(builder.roles));
        this.linkRules = Collections.unmodifiableSet(new LinkedHashSet<LinkRule>(builder.linkRules));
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

    public Set<NodeRole> roles() {
        return roles;
    }

    public boolean hasRole(NodeRole role) {
        return roles.contains(role);
    }

    public Set<LinkRule> linkRules() {
        return linkRules;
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

    /** 该类型是否声明了与 {@code other} 的连接规则。 */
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
                && roles.equals(that.roles)
                && linkRules.equals(that.linkRules)
                && defaultSettings.equals(that.defaultSettings)
                && defaultFilter == that.defaultFilter
                && screenSpec.equals(that.screenSpec);
    }

    @Override
    public int hashCode() {
        int result = id.hashCode();
        result = 31 * result + displayName.hashCode();
        result = 31 * result + roles.hashCode();
        result = 31 * result + linkRules.hashCode();
        result = 31 * result + defaultSettings.hashCode();
        result = 31 * result + screenSpec.hashCode();
        return result;
    }

    @Override
    public String toString() {
        return "NodeType{" + id + ", roles=" + roles + ", rules=" + linkRules + '}';
    }

    /** {@link NodeType} 的构造器；所有默认值都可以省略。 */
    public static final class Builder {

        private final TypeId id;
        private final LocalizedText displayName;
        private final Set<NodeRole> roles = new LinkedHashSet<NodeRole>();
        private final Set<LinkRule> linkRules = new LinkedHashSet<LinkRule>();
        private NodeSettings defaultSettings = NodeSettings.DEFAULT;
        private NodeFilter defaultFilter = Filters.ALLOW_ALL;
        private NodeScreenSpec screenSpec = NodeScreenSpec.EMPTY;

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

        /**
         * 追加一条连接声明。
         *
         * <p>允许指向自己的类型：同类型之间连边是常见需求（例如两个信标互连），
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
            if (roles.isEmpty()) {
                throw new IllegalStateException("节点类型 " + id + " 至少要有一个角色");
            }
            return new NodeType(this);
        }
    }
}
