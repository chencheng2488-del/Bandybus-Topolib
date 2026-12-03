package com.bandybus.topolib.mc.world;

import com.bandybus.topolib.api.ResourceStorage;
import net.minecraft.util.math.BlockPos;
import net.minecraft.server.world.ServerWorld;

/** 1.16.5 的容器解析扩展点。 */
public interface StorageResolver {

    ResourceStorage storageAt(ServerWorld world, BlockPos pos);
}
