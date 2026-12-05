package com.bandybus.topolib.neoforge262.selftest;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.transfer.fluid.FluidStacksResourceHandler;

import java.util.IdentityHashMap;
import java.util.Map;

/** 1.21.11 自测：给原版箱子挂新 transfer 流体 capability。 */
public final class TestFluidCapability {

    public static final Map<BlockEntity, FluidStacksResourceHandler> TANKS =
            new IdentityHashMap<BlockEntity, FluidStacksResourceHandler>();

    private TestFluidCapability() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(TestFluidCapability::registerCaps);
    }

    private static void registerCaps(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.Fluid.BLOCK, net.minecraft.world.level.block.entity.BlockEntityTypes.CHEST,
                (blockEntity, side) -> TANKS.computeIfAbsent(blockEntity,
                        ignored -> new FluidStacksResourceHandler(1, 1000)));
    }
}
