package com.bandybus.topolib.fabric.fluid;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.fabricmc.fabric.api.transfer.v1.fluid.FluidVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.Registry;
import net.minecraft.world.level.material.Fluid;

import java.util.ArrayList;
import java.util.List;

/** Fabric Transfer API 的流体容器视图；变体暂为空。 */
public final class FluidStackStorageView implements StackStorage {

    private final Storage<FluidVariant> storage;

    public FluidStackStorageView(Storage<FluidVariant> storage) {
        if (storage == null) {
            throw new NullPointerException("storage");
        }
        this.storage = storage;
    }

    @Override
    public List<ResourceStack> contents() {
        List<ResourceStack> result = new ArrayList<ResourceStack>();
        try (Transaction transaction = Transaction.openOuter()) {
            java.util.Iterator<? extends StorageView<FluidVariant>> iterator = storage.iterator(transaction);
            while (iterator.hasNext()) {
                StorageView<FluidVariant> view = iterator.next();
                if (view.isResourceBlank() || view.getAmount() <= 0L) {
                    continue;
                }
                result.add(new ResourceStack(keyOf(view.getResource().getFluid()), "", view.getAmount()));
            }
        }
        return result;
    }

    @Override
    public long insert(ResourceStack stack, boolean simulate) {
        Fluid fluid = Registry.FLUID.get(
                net.minecraft.resources.ResourceLocation.tryParse(stack.key().toString()));
        if (fluid == null) {
            return 0L;
        }
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.insert(FluidVariant.of(fluid), stack.amount(), transaction);
            if (!simulate) {
                transaction.commit();
            }
            return moved;
        }
    }

    @Override
    public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
        Fluid fluid = Registry.FLUID.get(
                net.minecraft.resources.ResourceLocation.tryParse(key.toString()));
        if (fluid == null) {
            return new ResourceStack(key, variant == null ? "" : variant, 0L);
        }
        try (Transaction transaction = Transaction.openOuter()) {
            long moved = storage.extract(FluidVariant.of(fluid), maxAmount, transaction);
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
        var id = Registry.FLUID.getKey(fluid);
        return ResourceKey.of(id.getNamespace(), id.getPath());
    }
}
