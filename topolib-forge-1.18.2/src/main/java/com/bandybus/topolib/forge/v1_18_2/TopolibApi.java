package com.bandybus.topolib.forge.v1_18_2;

import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/** 1.16.5 消费者门面。 */
public final class TopolibApi {

    private static final NodeTypes TYPES = new NodeTypes();
    private static final List<StorageResolver> RESOLVERS = new CopyOnWriteArrayList<StorageResolver>();

    private TopolibApi() {
    }

    public static NodeType registerNodeType(NodeType type) {
        return TYPES.register(type);
    }

    public static NodeTypes nodeTypes() {
        return TYPES;
    }

    public static void addStorageResolver(StorageResolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        RESOLVERS.add(resolver);
    }

    static List<StorageResolver> resolvers() {
        return RESOLVERS;
    }

    public static TopologySettings settings() {
        return TopologySettings.DEFAULT;
    }

    public static boolean bind(ServerLevel level, BlockEntity tile, UUID owner) {
        if (level == null || tile == null) {
            return false;
        }
        TypeId typeId = typeOf(tile);
        if (typeId == null) {
            return false;
        }
        NodeType type = TYPES.get(typeId);
        if (type == null) {
            return false;
        }
        return TopolibServer.topology(level.getServer())
                .register(TopolibServer.posOf(level, tile.getBlockPos()), type, owner);
    }

    public static Network networkAt(ServerLevel level, BlockEntity tile) {
        if (level == null || tile == null) {
            return null;
        }
        return TopolibServer.topology(level.getServer())
                .networkAt(TopolibServer.posOf(level, tile.getBlockPos()));
    }

    private static TypeId typeOf(BlockEntity tile) {
        if (tile instanceof NodeTypeProvider) {
            return ((NodeTypeProvider) tile).nodeTypeId();
        }
        return null;
    }

    public interface NodeTypeProvider {
        TypeId nodeTypeId();
    }
}
