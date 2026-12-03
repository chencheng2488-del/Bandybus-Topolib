package com.bandybus.topolib.neoforge12111;

import com.bandybus.topolib.api.EventBus;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * 给消费者的静态门面：注册节点类型、登记节点、查询网络、提供引擎参数。
 *
 * <p><b>使用顺序</b>：</p>
 * <ol>
 *   <li>模组初始化阶段用 {@code NodeRegistration} 注册自己的节点（类型 + 规则 + 方块绑定）；</li>
 *   <li>模组初始化阶段调用 {@link #addStorageResolver(StorageResolver)} 告诉库
 *       "怎么从方块实体里拿到资源容器"；</li>
 *   <li>需要覆盖引擎参数（网络容量、默认速率、默认边损耗…）时调用 {@link #engineSettings(Supplier)}；</li>
 *   <li>方块实体在引擎就绪后登记自己（通常由节点发现完成）。</li>
 * </ol>
 *
 * <p><b>注意</b>：所有调用都必须在服务端主线程。</p>
 */
public final class TopolibApi {

    private static final NodeTypes TYPES = new NodeTypes();
    private static final List<StorageResolver> RESOLVERS = new CopyOnWriteArrayList<StorageResolver>();

    /** 消费者提供的引擎参数；为 null 时用库自己的配置。 */
    private static volatile Supplier<TopologySettings> ENGINE_SETTINGS;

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

    /**
     * 该服务端实例的事件总线。
     *
     * <p>事件只在服务端主线程同步派发；监听器异常会被记录并隔离。监听器里不要直接改拓扑，
     * 需要改就调度到下一 tick。</p>
     */
    public static EventBus events(ServerLevel level) {
        if (level == null) {
            throw new NullPointerException("level 不能为 null");
        }
        return TopolibServer.topology(level.getServer()).events();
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

    /**
     * 由消费者提供引擎参数：网络容量、默认速率、上限、是否允许创造源、新建边的默认属性。
     *
     * <p><b>为什么需要</b>：网络容量与默认损耗是"这个 mod 的玩法参数"，
     * 但引擎参数原来只由库自己的配置文件决定，附属只能干看着（附属自己的容量/损耗配置灌不进来）。
     * 有了这个入口，附属可以把 {@code channelCapacity / wirelessRate / lossPercent / maxEndpoints}
     * 原样交给引擎，而不是让引擎和方块各用一套数。</p>
     *
     * <p><b>求值时机</b>：服务端启动、创建 {@code Topology} 时调用一次；那时 Forge 配置已经加载。
     * 传供应商而不是值，就是为了避开"模组构造器里读配置"的时序问题。</p>
     */
    public static void engineSettings(Supplier<TopologySettings> supplier) {
        if (supplier == null) {
            throw new NullPointerException("supplier 不能为 null");
        }
        ENGINE_SETTINGS = supplier;
    }

    /** 引擎启动时取参数：消费者给了就用它的，否则用库自己的配置。 */
    static TopologySettings engineSettingsOrDefault() {
        Supplier<TopologySettings> supplier = ENGINE_SETTINGS;
        if (supplier == null) {
            return TopolibConfig.settings();
        }
        TopologySettings provided = supplier.get();
        return provided == null ? TopolibConfig.settings() : provided;
    }

    static List<StorageResolver> resolvers() {
        return RESOLVERS;
    }
}
