package com.bandybus.topolib.fabric.testtank;

import net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidStorage;
import net.minecraft.core.Registry;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.Material;

public final class FabricTestTank {
    public static final ResourceLocation ID = new ResourceLocation("bandybus_topolib", "test_tank");
    public static final TestTankBlock BLOCK = Registry.register(Registry.BLOCK, ID,
        new TestTankBlock(Block.Properties.of(Material.METAL).strength(1.0F).sound(SoundType.METAL)));
    public static final BlockEntityType<TestTankBlockEntity> TYPE = Registry.register(
        Registry.BLOCK_ENTITY_TYPE, ID,
        FabricBlockEntityTypeBuilder.create(TestTankBlockEntity::new, BLOCK).build());
    public static void init() {
        Registry.register(Registry.ITEM, ID, new BlockItem(BLOCK, new Item.Properties()));
        FluidStorage.SIDED.registerForBlockEntity((be, direction) -> be.storage, TYPE);
    }
    private FabricTestTank() {}
}