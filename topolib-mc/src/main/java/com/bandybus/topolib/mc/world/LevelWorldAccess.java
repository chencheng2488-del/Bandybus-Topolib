package com.bandybus.topolib.mc.world;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.WorldAccess;
import com.bandybus.topolib.mc.convert.Converters;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * {@link WorldAccess} 在 {@link ServerLevel} 上的实现。
 *
 * <p>只处理"同一个维度内"的访问：跨维度位置一律视为未加载。
 * 这与设计一致——跨维度只操作已加载端点，且默认关闭。</p>
 *
 * <p><b>未加载与失效的区别</b>：区块未加载时 {@link #isLoaded} 返回 false，
 * 引擎会跳过该节点而不是注销它；只有区块已加载但取不到有效容器时才算失效。</p>
 */
public final class LevelWorldAccess implements WorldAccess {

    private final ServerLevel level;
    private final TypeId dimension;
    private final StorageResolver resolver;

    public LevelWorldAccess(ServerLevel level, StorageResolver resolver) {
        if (level == null) {
            throw new NullPointerException("level 不能为 null");
        }
        if (resolver == null) {
            throw new NullPointerException("resolver 不能为 null");
        }
        this.level = level;
        this.dimension = Converters.dimensionOf(level);
        this.resolver = resolver;
    }

    public ServerLevel level() {
        return level;
    }

    @Override
    public boolean isLoaded(NodePos pos) {
        if (pos == null || !dimension.equals(pos.dimension())) {
            return false;
        }
        return level.isLoaded(blockPosOf(pos));
    }

    @Override
    public ResourceStorage storageAt(NodePos pos) {
        if (pos == null || !dimension.equals(pos.dimension())) {
            return null;
        }
        BlockPos blockPos = blockPosOf(pos);
        if (!level.isLoaded(blockPos)) {
            return null;
        }
        return resolver.storageAt(level, blockPos);
    }

    private static BlockPos blockPosOf(NodePos pos) {
        return new BlockPos(pos.x(), pos.y(), pos.z());
    }
}
