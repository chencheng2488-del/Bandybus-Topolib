package com.bandybus.topolib.test;

import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.forge.fluid.FluidStackStorageView;
import com.bandybus.topolib.forge.item.ItemStackStorageView;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.templates.FluidTank;
import net.minecraftforge.items.ItemStackHandler;

/** 1.20.1 真实 Forge 容器适配器自测：ItemStackHandler + FluidTank。 */
final class StackAdapterSelfTest {

    private StackAdapterSelfTest() {
    }

    static void run() {
        boolean itemOk = false;
        boolean fluidOk = false;
        try {
            ItemStackHandler items = new ItemStackHandler(2);
            items.setStackInSlot(0, new ItemStack(Items.DIAMOND, 3));
            items.setStackInSlot(1, new ItemStack(Items.EMERALD, 2));
            ItemStackStorageView view = new ItemStackStorageView(items);
            itemOk = view.contents().size() == 2
                    && view.extract(com.bandybus.topolib.api.ResourceKey.of("minecraft", "diamond"),
                    "", 2L, false).amount() == 2L
                    && view.extract(com.bandybus.topolib.api.ResourceKey.of("minecraft", "emerald"),
                    "", 2L, false).amount() == 2L;
            for (ResourceStack stack : view.contents()) {
                if (stack.amount() <= 0L) {
                    itemOk = false;
                }
            }
        } catch (Throwable throwable) {
            System.out.println("[STACKTEST] item_error " + throwable);
        }
        try {
            FluidTank tank = new FluidTank(1000);
            tank.fill(new FluidStack(Fluids.WATER, 500), net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.EXECUTE);
            FluidStackStorageView view = new FluidStackStorageView(tank);
            fluidOk = view.contents().size() == 1
                    && view.extract(com.bandybus.topolib.api.ResourceKey.of("minecraft", "water"),
                    "", 200L, false).amount() == 200L
                    && tank.getFluidAmount() == 300;
        } catch (Throwable throwable) {
            System.out.println("[STACKTEST] fluid_error " + throwable);
        }
        System.out.println("[STACKTEST] item_ok=" + itemOk + " fluid_ok=" + fluidOk);
    }
}
