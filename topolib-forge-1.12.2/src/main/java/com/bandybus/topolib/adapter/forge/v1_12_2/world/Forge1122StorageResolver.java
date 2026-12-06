package com.bandybus.topolib.adapter.forge.v1_12_2.world;

import com.bandybus.topolib.api.ResourceStorage;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldServer;

/** 1.12.2 的“这个位置有没有资源容器”解析器。 */
public interface Forge1122StorageResolver {

    ResourceStorage storageAt(WorldServer world, BlockPos pos);
}
