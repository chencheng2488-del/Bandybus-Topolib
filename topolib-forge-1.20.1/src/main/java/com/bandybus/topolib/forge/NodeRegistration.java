package com.bandybus.topolib.forge;

import com.bandybus.topolib.api.Filters;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeFilter;
import com.bandybus.topolib.api.NodeRule;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.api.screen.NodeScreenSpec;
import com.bandybus.topolib.forge.discovery.NodeBindings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 一次性的节点注册入口：<b>注册节点类型 + 规则 + 别名 + 方块绑定</b>，跟注册一个注册表变量一样。
 *
 * <p>为什么要有这个门面：节点类型本身在 api 层（零 Minecraft 依赖），而"它对应哪个方块"
 * 只能在加载器层说。把两者合到一次调用里，消费者就不需要在三个地方各写一遍
 * （{@code NodeType.builder} 一处、{@code NodeBindings} 一处、别忘了还有顺序要求），
 * 也不会出现"类型注册了、绑定忘了"这种只报一半的错。</p>
 *
 * <p>用法：</p>
 * <pre>
 * NodeRegistration.of(SourceNetworkTopolib.BEACON)
 *     .alias("魔源信标")
 *     .rule(NodeRules.SINK_PULL, NodeRules.WIRELESS_TX)
 *     .settings(NodeSettings.DEFAULT.withRate(1000))
 *     .linkRule(LinkRule.inbound(STORAGE), LinkRule.outbound(ANCHOR))
 *     .bindBlockEntity(SourceBeaconTile.class)
 *     .register();
 * </pre>
 *
 * <p><b>在模组初始化阶段调用</b>，每种类型一次。重复调用是幂等的：类型已注册时直接返回，
 * 不会重复绑定，也不会因为重复注册抛异常。</p>
 */
public final class NodeRegistration {

    private final TypeId id;
    private LocalizedText displayName;
    private String alias;
    private final Set<NodeRule> rules = new LinkedHashSet<NodeRule>();
    private final List<LinkRule> linkRules = new ArrayList<LinkRule>();
    private NodeSettings settings = NodeSettings.DEFAULT;
    private NodeFilter filter = Filters.ALLOW_ALL;
    private NodeScreenSpec screen = NodeScreenSpec.EMPTY;
    private ResourceKey resource;
    private int coreScoreDelta;
    private boolean notCore;
    private final List<Runnable> bindings = new ArrayList<Runnable>();

    private NodeRegistration(TypeId id) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        this.id = id;
    }

    /** 开始注册一个节点：参数是它的类型 id（例如 {@code infwhat_ars:beacon}）。 */
    public static NodeRegistration of(TypeId id) {
        return new NodeRegistration(id);
    }

    /** 界面上的短名。不设时用 displayName，再退回类型 id。 */
    public NodeRegistration alias(String value) {
        this.alias = value;
        return this;
    }

    /** 完整显示名（可翻译）；不设时用 alias 或类型 id。 */
    public NodeRegistration displayName(LocalizedText value) {
        if (value == null) {
            throw new NullPointerException("displayName 不能为 null");
        }
        this.displayName = value;
        return this;
    }

    /** 行为规则：预制（{@code NodeRules.SINK_PULL} 等）或自定义（{@code NodeRules.pull(...)}）。 */
    public NodeRegistration rule(NodeRule... values) {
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

    /** 连接声明：允许连哪种类型、朝哪个方向。 */
    public NodeRegistration linkRule(LinkRule... values) {
        if (values == null) {
            throw new NullPointerException("linkRule 不能为 null");
        }
        for (int i = 0; i < values.length; i++) {
            if (values[i] == null) {
                throw new NullPointerException("linkRule[" + i + "] 为 null");
            }
            linkRules.add(values[i]);
        }
        return this;
    }

    /** 默认节点设置（速率、范围、偏移、开关）。 */
    public NodeRegistration settings(NodeSettings value) {
        if (value == null) {
            throw new NullPointerException("settings 不能为 null");
        }
        this.settings = value;
        return this;
    }

    /** 默认过滤器。 */
    public NodeRegistration filter(NodeFilter value) {
        if (value == null) {
            throw new NullPointerException("filter 不能为 null");
        }
        this.filter = value;
        return this;
    }

    /** 在默认本体分上加减；自定义规则默认 0 分，靠它声明价值。 */
    public NodeRegistration coreScore(int delta) {
        this.coreScoreDelta = delta;
        return this;
    }

    /** 显式排除出"网络本体"候选。 */
    public NodeRegistration notCore() {
        this.notCore = true;
        return this;
    }

    /**
     * 声明这个节点承载的资源。任意 {@code namespace:path} 都行，库不解释语义。
     *
     * <p>没有容器的节点（例如创造源）靠它声明"我产的是哪种资源"。</p>
     */
    public NodeRegistration resource(ResourceKey value) {
        if (value == null) {
            throw new NullPointerException("resource 不能为 null");
        }
        this.resource = value;
        return this;
    }

    /** 声明式界面规格；不声明时只有运行状态页。 */
    public NodeRegistration screen(NodeScreenSpec value) {
        if (value == null) {
            throw new NullPointerException("screen 不能为 null");
        }
        this.screen = value;
        return this;
    }

    /** 绑定到方块（适用于没有方块实体的节点）。 */
    public NodeRegistration bindBlock(Block block) {
        if (block == null) {
            throw new NullPointerException("block 不能为 null");
        }
        final Block target = block;
        final TypeId type = id;
        bindings.add(() -> NodeBindings.bindBlock(target, type));
        return this;
    }

    /** 绑定到方块实体类型（最常用）。 */
    public NodeRegistration bindBlockEntity(Class<? extends BlockEntity> clazz) {
        if (clazz == null) {
            throw new NullPointerException("clazz 不能为 null");
        }
        final Class<? extends BlockEntity> target = clazz;
        final TypeId type = id;
        bindings.add(() -> NodeBindings.bindBlockEntity(target, type));
        return this;
    }

    /** 绑定到自定义判定（例如"凡是实现某个接口的方块实体"）。 */
    public NodeRegistration bindResolver(NodeBindings.Resolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        final NodeBindings.Resolver target = resolver;
        bindings.add(() -> NodeBindings.bindResolver(target));
        return this;
    }

    /**
     * 完成注册：类型进 {@link TopolibApi#nodeTypes()}，绑定进 {@link NodeBindings}。
     *
     * @return 注册后的节点类型（重复调用返回已有实例）
     */
    public NodeType register() {
        NodeType existing = TopolibApi.nodeTypes().get(id);
        if (existing != null) {
            return existing;
        }
        NodeType.Builder builder = NodeType.builder(id, displayNameOrAlias());
        if (alias != null) {
            builder.alias(alias);
        }
        if (resource != null) {
            builder.resource(resource);
        }
        builder.coreScore(coreScoreDelta);
        if (notCore) {
            builder.notCore();
        }
        for (NodeRule rule : rules) {
            builder.rule(rule);
        }
        for (LinkRule linkRule : linkRules) {
            builder.linkRule(linkRule);
        }
        NodeType type = builder
                .defaultSettings(settings)
                .defaultFilter(filter)
                .screenSpec(screen)
                .build();
        TopolibApi.registerNodeType(type);
        for (int i = 0; i < bindings.size(); i++) {
            bindings.get(i).run();
        }
        return type;
    }

    private LocalizedText displayNameOrAlias() {
        if (displayName != null) {
            return displayName;
        }
        if (alias != null && !alias.isEmpty()) {
            return LocalizedText.literal(alias);
        }
        return LocalizedText.literal(id.toString());
    }
}
