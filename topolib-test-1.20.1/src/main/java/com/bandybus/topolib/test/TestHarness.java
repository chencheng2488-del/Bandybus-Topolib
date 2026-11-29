package com.bandybus.topolib.test;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.TopolibServer;
import com.bandybus.topolib.mc.world.StorageResolver;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 虚拟节点登记表：把"某个位置有个容器"这件事交给引擎。
 *
 * <p>它同时是 {@link StorageResolver} 的实现，因此引擎结算时看到的容器就是这些。
 * 内容只在内存里——测试载体验证的是引擎链路，不是存档里的资源数量。</p>
 *
 * <p>非线程安全：只在服务端主线程使用。</p>
 */
public final class TestHarness implements StorageResolver {

    /** 默认容量：够大，方便观察搬运。 */
    public static final long DEFAULT_CAPACITY = 10_000L;

    private static final Map<NodePos, TestNodes.VirtualStorage> STORAGES =
            new LinkedHashMap<NodePos, TestNodes.VirtualStorage>();

    @Override
    public ResourceStorage storageAt(ServerLevel level, BlockPos pos) {
        return STORAGES.get(TopolibServer.posOf(level, pos));
    }

    /** 在指定位置创建一个虚拟节点。已存在则返回 null。 */
    public static TestNodes.VirtualStorage create(ServerLevel level, BlockPos pos,
                                                  TypeId kind, long initial) {
        NodePos nodePos = TopolibServer.posOf(level, pos);
        if (STORAGES.containsKey(nodePos)) {
            return null;
        }
        TestNodes.VirtualStorage storage =
                new TestNodes.VirtualStorage(DEFAULT_CAPACITY, initial);
        STORAGES.put(nodePos, storage);
        boolean registered = TopolibServer.topology(level.getServer())
                .register(nodePos, TestMod.kindType(kind), null);
        if (!registered) {
            STORAGES.remove(nodePos);
            return null;
        }
        return storage;
    }

    /** 删除位置上的虚拟节点。 */
    public static boolean remove(ServerLevel level, BlockPos pos) {
        NodePos nodePos = TopolibServer.posOf(level, pos);
        if (!STORAGES.containsKey(nodePos)) {
            return false;
        }
        STORAGES.remove(nodePos);
        return TopolibServer.topology(level.getServer()).unregister(nodePos);
    }

    public static TestNodes.VirtualStorage storage(ServerLevel level, BlockPos pos) {
        return STORAGES.get(TopolibServer.posOf(level, pos));
    }

    public static Topology topology(ServerLevel level) {
        return TopolibServer.topology(level.getServer());
    }

    /** 服务器关闭时清空，避免跨存档残留。 */
    public static void clear() {
        STORAGES.clear();
    }
}
