package com.bandybus.topolib.adapter.forge.v1_12_2.api;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.adapter.forge.v1_12_2.world.Forge1122StorageResolver;
import com.bandybus.topolib.api.EventBus;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.TopologySettings;
import net.minecraft.tileentity.TileEntity;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * 1.12.2 的消费者门面，对应 1.20.1 的 {@code TopolibApi}。
 *
 * <p>消费者在 preInit 注册节点类型/解析器，在节点方块实体上实现
 * {@link NodeTypeProvider} 或调用 {@link #bind}。</p>
 */
public final class Forge1122Api {

    private static final NodeTypes TYPES = new NodeTypes();
    private static final List<Forge1122StorageResolver> RESOLVERS =
            new CopyOnWriteArrayList<Forge1122StorageResolver>();
    private static volatile Supplier<TopologySettings> settings;

    private Forge1122Api() {
    }

    public static NodeType registerNodeType(NodeType type) {
        return TYPES.register(type);
    }

    public static NodeTypes nodeTypes() {
        return TYPES;
    }

    public static void addStorageResolver(Forge1122StorageResolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        RESOLVERS.add(resolver);
    }

    /** 按注册顺序询问所有解析器，返回第一个非 null 容器。 */
    public static com.bandybus.topolib.api.ResourceStorage storageAt(
            WorldServer world, BlockPos pos) {
        for (int i = 0; i < RESOLVERS.size(); i++) {
            com.bandybus.topolib.api.ResourceStorage storage =
                    RESOLVERS.get(i).storageAt(world, pos);
            if (storage != null) {
                return storage;
            }
        }
        return null;
    }

    public static boolean bind(WorldServer world, TileEntity tile, UUID owner) {
        if (world == null || tile == null) {
            return false;
        }
        NodeType type = typeOf(tile);
        if (type == null) {
            return false;
        }
        return Forge1122Mod.instance().topology()
                .register(Forge1122NodeBindings.nodePos(world, tile.getPos()), type, owner);
    }

    public static boolean unbind(WorldServer world, BlockPos pos) {
        if (world == null || pos == null) {
            return false;
        }
        return Forge1122Mod.instance().topology()
                .unregister(Forge1122NodeBindings.nodePos(world, pos));
    }

    public static Network networkAt(WorldServer world, BlockPos pos) {
        if (world == null || pos == null) {
            return null;
        }
        return Forge1122Mod.instance().topology()
                .networkAt(Forge1122NodeBindings.nodePos(world, pos));
    }

    public static com.bandybus.topolib.api.NodePos nodePosOf(WorldServer world, BlockPos pos) {
        return Forge1122NodeBindings.nodePos(world, pos);
    }

    public static EventBus events(WorldServer world) {
        if (world == null) {
            throw new NullPointerException("world 不能为 null");
        }
        return Forge1122Mod.instance().topology().events();
    }

    public static void engineSettings(Supplier<TopologySettings> supplier) {
        if (supplier == null) {
            throw new NullPointerException("supplier 不能为 null");
        }
        settings = supplier;
    }

    public static TopologySettings engineSettingsOrDefault() {
        Supplier<TopologySettings> supplier = settings;
        return supplier == null ? TopologySettings.DEFAULT : supplier.get();
    }

    private static NodeType typeOf(TileEntity tile) {
        if (tile instanceof NodeTypeProvider) {
            TypeId id = ((NodeTypeProvider) tile).nodeTypeId();
            return id == null ? null : TYPES.get(id);
        }
        return null;
    }

    public interface NodeTypeProvider {
        TypeId nodeTypeId();
    }
}
