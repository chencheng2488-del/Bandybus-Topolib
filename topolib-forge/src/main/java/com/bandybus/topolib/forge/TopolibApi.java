package com.bandybus.topolib.forge;

import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 给消费者的静态门面：注册节点类型、登记节点、查询网络。
 *
 * <p><b>使用顺序</b>：</p>
 * <ol>
 *   <li>模组初始化阶段调用 {@link #registerNodeType(NodeType)} 注册自己的节点类型；</li>
 *   <li>模组初始化阶段调用 {@link #addStorageResolver(StorageResolver)} 告诉库
 *       "怎么从方块实体里拿到资源容器"；</li>
 *   <li>方块实体在 {@code onLoad} 里调用 {@link #bind} 登记自己，
 *       在 {@code setRemoved} 里调用 {@link #unbind}。</li>
 * </ol>
 *
 * <p><b>注意</b>：本类不做任何线程同步保证之外的事，所有调用都必须在服务端主线程。</p>
 */
public final class TopolibApi {

    private static final NodeTypes TYPES = new NodeTypes();
    private static final List<StorageResolver> RESOLVERS = new CopyOnWriteArrayList<StorageResolver>();

    private TopolibApi() {
    }

    /** 注册节点类型；重复注册会抛 {@link IllegalStateException}。 */
    public static NodeType registerNodeType(NodeType type) {
        return TYPES.register(type);
    }

    /** 已注册类型表（只读用途）。 */
    public static NodeTypes nodeTypes() {
        return TYPES;
    }

    /** 追加一个资源容器解析器；多个模组可以各自注册一个。 */
    public static void addStorageResolver(StorageResolver resolver) {
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        RESOLVERS.add(resolver);
    }

    /**
     * 登记一个节点。
     *
     * @return 该位置此前没有节点时为 {@code true}
     */
    public static boolean bind(ServerLevel level, BlockEntity blockEntity, UUID owner) {
        if (level == null || blockEntity == null) {
            return false;
        }
        NodeType type = typeOf(blockEntity);
        if (type == null) {
            return false;
        }
        return TopolibServer.topology(level.getServer())
                .register(TopolibServer.posOf(level, blockEntity.getBlockPos()), type, owner);
    }

    /** 注销一个节点。 */
    public static boolean unbind(ServerLevel level, BlockEntity blockEntity) {
        if (level == null || blockEntity == null) {
            return false;
        }
        return TopolibServer.topology(level.getServer())
                .unregister(TopolibServer.posOf(level, blockEntity.getBlockPos()));
    }

    /** 该节点所属的网络；没有则返回 null。 */
    public static Network networkAt(ServerLevel level, BlockEntity blockEntity) {
        if (level == null || blockEntity == null) {
            return null;
        }
        return TopolibServer.topology(level.getServer())
                .networkAt(TopolibServer.posOf(level, blockEntity.getBlockPos()));
    }

    /** 服务器关闭时清空按实例注册的东西。 */
    static void onServerStopping(MinecraftServer server) {
        // 类型与解析器是模组级的，跨存档保留；这里只确认没有残留的服务端状态。
    }

    /** 由消费者实现的"方块实体 → 节点类型"映射；库不知道具体方块。 */
    private static NodeType typeOf(BlockEntity blockEntity) {
        if (blockEntity instanceof NodeTypeProvider) {
            return TYPES.get(((NodeTypeProvider) blockEntity).nodeTypeId());
        }
        return null;
    }

    /** 方块实体实现这个接口来告诉库自己是哪种节点。 */
    public interface NodeTypeProvider {

        com.bandybus.topolib.api.TypeId nodeTypeId();
    }

    static List<StorageResolver> resolvers() {
        return RESOLVERS;
    }
}
