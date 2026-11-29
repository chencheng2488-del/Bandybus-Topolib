package com.bandybus.topolib.mc.world;

import com.bandybus.topolib.api.ResourceStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * 由消费者提供的"这个位置有没有资源容器"的判定。
 *
 * <p>库不能知道玩家的方块实体长什么样，所以这一步必须由消费者实现：
 * 在 Ars 里是"魔源罐/信标/锚点"，在 Botania 里是"魔力池"。库只要求它返回一个
 * {@link ResourceStorage} 或者在不是节点时返回 {@code null}。</p>
 *
 * <p>实现应当缓存结果：引擎每 tick 都可能问同一批位置。</p>
 */
public interface StorageResolver {

    /**
     * @return 该位置的资源容器；不是节点时返回 {@code null}
     */
    ResourceStorage storageAt(ServerLevel level, BlockPos pos);
}
