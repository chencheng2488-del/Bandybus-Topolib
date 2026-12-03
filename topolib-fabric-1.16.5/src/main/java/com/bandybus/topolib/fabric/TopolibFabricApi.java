package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.mc.world.StorageResolver;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Fabric 1.16.5 消费者门面。 */
public final class TopolibFabricApi {

    private static final NodeTypes TYPES = new NodeTypes();
    private static final List<StorageResolver> RESOLVERS =
            new CopyOnWriteArrayList<StorageResolver>();

    private TopolibFabricApi() {
    }

    public static NodeType registerNodeType(NodeType type) {
        return TYPES.register(type);
    }

    public static NodeTypes nodeTypes() {
        return TYPES;
    }

    public static void addStorageResolver(StorageResolver resolver) {
        if (resolver == null) throw new NullPointerException("resolver 不能为 null");
        RESOLVERS.add(resolver);
    }

    static List<StorageResolver> resolvers() {
        return RESOLVERS;
    }

    public static TopologySettings settings() {
        return TopologySettings.DEFAULT;
    }
}
