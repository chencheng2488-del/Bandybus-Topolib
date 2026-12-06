package com.bandybus.topolib.mc.world;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.WorldAccess;
import com.bandybus.topolib.mc.convert.Converters118;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.HashMap;
import java.util.Map;

/**
 * {@link WorldAccess} 在服务端的实现，<b>跨维度</b>。
 *
 * <p>为什么不是"一个 {@link ServerLevel} 一个实现"：引擎的网络是全局的，同一份
 * {@link com.bandybus.topolib.core.Topology} 里可能同时存在多个维度的节点。
 * 如果访问器只认一个维度，另一维度的节点在结算时会取不到容器、被当成失效而注销——
 * 那是数据丢失，不是清理。</p>
 *
 * <p>维度键与 {@link ServerLevel} 会被缓存；维度被卸载后调用 {@link #invalidate()} 清理。</p>
 *
 * <p>非线程安全：只在服务端主线程使用。</p>
 */
public final class ServerWorldAccess118 implements WorldAccess {

    private final MinecraftServer server;
    private final StorageResolver resolver;
    private final Map<TypeId, ResourceKey<Level>> dimensionKeys = new HashMap<TypeId, ResourceKey<Level>>();
    private final Map<TypeId, ServerLevel> levels = new HashMap<TypeId, ServerLevel>();

    public ServerWorldAccess118(MinecraftServer server, StorageResolver resolver) {
        if (server == null) {
            throw new NullPointerException("server 不能为 null");
        }
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        this.server = server;
        this.resolver = resolver;
    }

    @Override
    public boolean isLoaded(NodePos pos) {
        if (pos == null) {
            return false;
        }
        ServerLevel level = levelOf(pos.dimension());
        if (level == null) {
            // 维度不存在（例如存档被降级）：当作未加载，宁可跳过也不注销
            return false;
        }
        return level.isLoaded(Converters118.blockPosOf(pos));
    }

    @Override
    public ResourceStorage storageAt(NodePos pos) {
        if (pos == null) {
            return null;
        }
        ServerLevel level = levelOf(pos.dimension());
        if (level == null) {
            return null;
        }
        BlockPos blockPos = Converters118.blockPosOf(pos);
        if (!level.isLoaded(blockPos)) {
            return null;
        }
        return resolver.storageAt(level, blockPos);
    }

    /** 清理缓存的维度引用；维度卸载后应当调用。 */
    public void invalidate() {
        dimensionsCleared();
    }

    private void dimensionsCleared() {
        levels.clear();
    }

    private ServerLevel levelOf(TypeId dimension) {
        ServerLevel cached = levels.get(dimension);
        if (cached != null) {
            return cached;
        }
        ResourceKey<Level> key = dimensionKeys.get(dimension);
        if (key == null) {
            key = ResourceKey.create(Registry.DIMENSION_REGISTRY, Converters118.to(dimension));
            dimensionKeys.put(dimension, key);
        }
        ServerLevel level = server.getLevel(key);
        if (level != null) {
            levels.put(dimension, level);
        }
        return level;
    }
}
