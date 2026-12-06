package com.bandybus.topolib.adapter.forge.v1_12_2.fluid;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraftforge.fluids.Fluid;
import net.minecraftforge.fluids.FluidRegistry;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;

import java.util.ArrayList;
import java.util.List;

public final class Forge1122FluidStackStorageView implements StackStorage {
    private final IFluidHandler handler;
    public Forge1122FluidStackStorageView(IFluidHandler handler) {
        if (handler == null) throw new NullPointerException("handler");
        this.handler = handler;
    }
    @Override public List<ResourceStack> contents() {
        List<ResourceStack> result = new ArrayList<ResourceStack>();
        for (net.minecraftforge.fluids.capability.IFluidTankProperties p : handler.getTankProperties()) {
            FluidStack f = p.getContents();
            if (f == null || f.amount <= 0) continue;
            result.add(new ResourceStack(keyOf(f.getFluid()), "", f.amount));
        }
        return result;
    }
    @Override public long insert(ResourceStack stack, boolean simulate) {
        Fluid fluid = FluidRegistry.getFluid(stack.key().id().path());
        if (fluid == null) return 0L;
        int amount = (int) Math.min(stack.amount(), Integer.MAX_VALUE);
        return handler.fill(new FluidStack(fluid, amount), !simulate);
    }
    @Override public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
        Fluid fluid = FluidRegistry.getFluid(key.id().path());
        if (fluid == null) return new ResourceStack(key, variant == null ? "" : variant, 0L);
        int amount = (int) Math.min(maxAmount, Integer.MAX_VALUE);
        FluidStack drained = handler.drain(new FluidStack(fluid, amount), !simulate);
        return new ResourceStack(key, variant == null ? "" : variant, drained == null ? 0L : drained.amount);
    }
    @Override public boolean valid() { return true; }
    @Override public LocalizedText label() { return LocalizedText.literal("fluid tank"); }
    private static ResourceKey keyOf(Fluid fluid) {
        String name = fluid.getName();
        return ResourceKey.of("forge", name);
    }
}