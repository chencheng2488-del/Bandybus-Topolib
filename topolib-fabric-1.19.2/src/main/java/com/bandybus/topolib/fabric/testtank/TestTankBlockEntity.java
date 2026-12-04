package com.bandybus.topolib.fabric.testtank;

import net.fabricmc.fabric.api.transfer.v1.fluid.base.SingleFluidStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

public final class TestTankBlockEntity extends BlockEntity {
    public final SingleFluidStorage storage = SingleFluidStorage.withFixedCapacity(1000L, this::setChanged);
    public TestTankBlockEntity(BlockPos pos, BlockState state) { super(FabricTestTank.TYPE, pos, state); }
}