package com.bandybus.topolib.neoforge12111.fluid;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.transfer.ResourceHandler;
import net.neoforged.neoforge.transfer.fluid.FluidResource;
import net.neoforged.neoforge.transfer.transaction.Transaction;

import java.util.ArrayList;
import java.util.List;

/** 26.3 新 transfer API 的流体容器视图。 */
public final class FluidStackStorageView implements StackStorage {

    private final ResourceHandler<FluidResource> handler;

    public FluidStackStorageView(ResourceHandler<FluidResource> handler) {
        if (handler == null) {
            throw new NullPointerException("handler");
        }
        this.handler = handler;
    }

    @Override
    public List<ResourceStack> contents() {
        List<ResourceStack> result = new ArrayList<ResourceStack>();
        for (int slot = 0; slot < handler.size(); slot++) {
            FluidResource resource = handler.getResource(slot);
            long amount = handler.getAmountAsLong(slot);
            if (resource == null || resource.isEmpty() || amount <= 0L) {
                continue;
            }
            result.add(new ResourceStack(keyOf(resource.getFluid()), "", amount));
        }
        return result;
    }

    @Override
    public long insert(ResourceStack stack, boolean simulate) {
        Fluid fluid = BuiltInRegistries.FLUID.get(
                net.minecraft.resources.Identifier.parse(stack.key().toString()))
                .map(ref -> ref.value()).orElse(null);
        if (fluid == null) {
            return 0L;
        }
        FluidResource resource = FluidResource.of(fluid);
        int amount = (int) Math.min(stack.amount(), Integer.MAX_VALUE);
        try (Transaction transaction = Transaction.openRoot()) {
            int moved = handler.insert(resource, amount, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return moved;
        }
    }

    @Override
    public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
        Fluid fluid = BuiltInRegistries.FLUID.get(
                net.minecraft.resources.Identifier.parse(key.toString()))
                .map(ref -> ref.value()).orElse(null);
        if (fluid == null) {
            return new ResourceStack(key, variant == null ? "" : variant, 0L);
        }
        FluidResource resource = FluidResource.of(fluid);
        int amount = (int) Math.min(maxAmount, Integer.MAX_VALUE);
        try (Transaction transaction = Transaction.openRoot()) {
            int moved = handler.extract(resource, amount, transaction);
            if (!simulate) {
                transaction.commit();
            }
            return new ResourceStack(key, variant == null ? "" : variant, moved);
        }
    }

    @Override
    public boolean valid() {
        return true;
    }

    @Override
    public LocalizedText label() {
        return LocalizedText.literal("fluid container");
    }

    private static ResourceKey keyOf(Fluid fluid) {
        var id = BuiltInRegistries.FLUID.getKey(fluid);
        return ResourceKey.of(id.getNamespace(), id.getPath());
    }
}
