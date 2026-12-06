package com.bandybus.topolib.adapter.forge.v1_7_10;

import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.adapter.forge.v1_7_10.world.Forge1710StorageResolver;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** 1.7.10 消费者门面。 */
public final class Forge1710Api {

    private static final NodeTypes TYPES = new NodeTypes();
    private static final List<Forge1710StorageResolver> RESOLVERS =
            new CopyOnWriteArrayList<Forge1710StorageResolver>();

    private Forge1710Api() {
    }

    public static NodeType registerNodeType(NodeType type) {
        return TYPES.register(type);
    }

    public static NodeTypes nodeTypes() {
        return TYPES;
    }

    public static void addStorageResolver(Forge1710StorageResolver resolver) {
        if (resolver == null) throw new NullPointerException("resolver 不能为 null");
        RESOLVERS.add(resolver);
    }

    static List<Forge1710StorageResolver> resolvers() {
        return RESOLVERS;
    }

    public static TopologySettings settings() {
        return TopologySettings.DEFAULT;
    }
}
