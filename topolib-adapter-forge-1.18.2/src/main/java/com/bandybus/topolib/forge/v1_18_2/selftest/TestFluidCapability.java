package com.bandybus.topolib.forge.v1_18_2.selftest;

import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ICapabilityProvider;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraftforge.fluids.capability.CapabilityFluidHandler;
import net.minecraftforge.fluids.capability.templates.FluidTank;

public final class TestFluidCapability {
    private TestFluidCapability() {}
    public static void attach(AttachCapabilitiesEvent<BlockEntity> event) {
        if (event.getObject() instanceof net.minecraft.world.level.block.entity.ChestBlockEntity) {
            FluidTank tank = new FluidTank(1000);
            event.addCapability(new ResourceLocation("bandybus_topolib", "test_fluid"), new ICapabilityProvider() {
                private final LazyOptional<FluidTank> optional = LazyOptional.of(() -> tank);
                @Override public <T> LazyOptional<T> getCapability(Capability<T> capability, Direction side) {
                    return capability == CapabilityFluidHandler.FLUID_HANDLER_CAPABILITY ? optional.cast() : LazyOptional.empty();
                }
            });
        }
    }
}