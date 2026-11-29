package com.bandybus.topolib.adapter.forge.v1_12_2.api;

import com.bandybus.topolib.api.Filters;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeFilter;
import com.bandybus.topolib.api.NodeRule;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.api.screen.NodeScreenSpec;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.block.Block;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** 1.12.2 的链式节点注册门面。 */
public final class Forge1122NodeRegistration {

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

    private Forge1122NodeRegistration(TypeId id) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        this.id = id;
    }

    public static Forge1122NodeRegistration of(TypeId id) {
        return new Forge1122NodeRegistration(id);
    }

    public Forge1122NodeRegistration alias(String value) {
        this.alias = value;
        return this;
    }

    public Forge1122NodeRegistration displayName(LocalizedText value) {
        if (value == null) {
            throw new NullPointerException("displayName 不能为 null");
        }
        this.displayName = value;
        return this;
    }

    public Forge1122NodeRegistration rule(NodeRule... values) {
        for (NodeRule value : values) {
            if (value == null) {
                throw new NullPointerException("rule 不能为 null");
            }
            rules.add(value);
        }
        return this;
    }

    public Forge1122NodeRegistration linkRule(LinkRule... values) {
        for (LinkRule value : values) {
            if (value == null) {
                throw new NullPointerException("linkRule 不能为 null");
            }
            linkRules.add(value);
        }
        return this;
    }

    public Forge1122NodeRegistration settings(NodeSettings value) {
        if (value == null) {
            throw new NullPointerException("settings 不能为 null");
        }
        this.settings = value;
        return this;
    }

    public Forge1122NodeRegistration filter(NodeFilter value) {
        if (value == null) {
            throw new NullPointerException("filter 不能为 null");
        }
        this.filter = value;
        return this;
    }

    public Forge1122NodeRegistration coreScore(int delta) {
        this.coreScoreDelta = delta;
        return this;
    }

    public Forge1122NodeRegistration notCore() {
        this.notCore = true;
        return this;
    }

    public Forge1122NodeRegistration resource(ResourceKey value) {
        if (value == null) {
            throw new NullPointerException("resource 不能为 null");
        }
        this.resource = value;
        return this;
    }

    public Forge1122NodeRegistration screen(NodeScreenSpec value) {
        if (value == null) {
            throw new NullPointerException("screen 不能为 null");
        }
        this.screen = value;
        return this;
    }

    public Forge1122NodeRegistration bindBlock(final Block block) {
        if (block == null) {
            throw new NullPointerException("block 不能为 null");
        }
        bindings.add(() -> Forge1122NodeBindings.bindBlock(block, id));
        return this;
    }

    public Forge1122NodeRegistration bindBlockEntity(final Class<? extends TileEntity> clazz) {
        if (clazz == null) {
            throw new NullPointerException("clazz 不能为 null");
        }
        bindings.add(() -> Forge1122NodeBindings.bindBlockEntity(clazz, id));
        return this;
    }

    public Forge1122NodeRegistration bindResolver(final Forge1122NodeBindings.Resolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        bindings.add(() -> Forge1122NodeBindings.bindResolver(resolver));
        return this;
    }

    public NodeType register() {
        NodeType existing = Forge1122Api.nodeTypes().get(id);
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
        Forge1122Api.registerNodeType(type);
        for (Runnable binding : bindings) {
            binding.run();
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
