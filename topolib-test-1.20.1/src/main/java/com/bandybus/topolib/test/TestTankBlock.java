package com.bandybus.topolib.test;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.fluids.capability.IFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/** 仅用于自测的真实流体容器方块。 */
public final class TestTankBlock extends Block implements EntityBlock {

    public TestTankBlock() {
        super(Properties.of().strength(1.0F));
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(@NotNull BlockPos pos, @NotNull BlockState state) {
        return new TestTankBlockEntity(pos, state);
    }

    public static final class TestTankBlockEntity extends BlockEntity {
        private final FluidTank tank = new FluidTank(1000);

        public TestTankBlockEntity(BlockPos pos, BlockState state) {
            super(TestMod.TANK_BLOCK_ENTITY.get(), pos, state);
        }

        @Override
        public <T> LazyOptional<T> getCapability(@NotNull Capability<T> capability,
                                                 @Nullable Direction side) {
            if (capability == ForgeCapabilities.FLUID_HANDLER) {
                return LazyOptional.of(() -> (IFluidHandler) tank).cast();
            }
            return super.getCapability(capability, side);
        }
    }
}
