package com.bandybus.topolib.adapter.forge.v1_7_10.world;

import com.bandybus.topolib.api.ResourceStorage;
import net.minecraft.world.WorldServer;

/** 1.7.10 容器解析器。 */
public interface Forge1710StorageResolver {

    ResourceStorage storageAt(WorldServer world, int x, int y, int z);
}
