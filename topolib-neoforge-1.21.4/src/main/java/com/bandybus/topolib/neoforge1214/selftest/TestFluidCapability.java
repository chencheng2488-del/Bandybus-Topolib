package com.bandybus.topolib.neoforge1214.selftest;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.fluids.capability.templates.FluidTank;

import java.util.IdentityHashMap;
import java.util.Map;

/** 自测专用：给原版箱子挂流体 capability，验证流体方块发现。 */
public final class TestFluidCapability {

    public static final Map<BlockEntity, FluidTank> TANKS = new IdentityHashMap<BlockEntity, FluidTank>();

    private TestFluidCapability() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(TestFluidCapability::registerCaps);
    }

    private static void registerCaps(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(Capabilities.FluidHandler.BLOCK, BlockEntityType.CHEST,
                (blockEntity, side) -> TANKS.computeIfAbsent(blockEntity,
                        ignored -> new FluidTank(1000)));
    }
}
