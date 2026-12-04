package com.bandybus.topolib.adapter.forge.v1_12_2.item;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.items.IItemHandler;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 1.12.2 的多物品 IItemHandler 视图；NBT 变体暂不参与拆分。 */
public final class Forge1122StackStorageView implements StackStorage {

    private final IItemHandler handler;
    private final Map<String, ItemStack> prototypes = new LinkedHashMap<String, ItemStack>();
    private final Map<String, ResourceKey> keys = new LinkedHashMap<String, ResourceKey>();

    public Forge1122StackStorageView(IItemHandler handler) {
        if (handler == null) {
            throw new NullPointerException("handler 不能为 null");
        }
        this.handler = handler;
    }

    @Override
    public List<ResourceStack> contents() {
        Map<String, ResourceStack> merged = new LinkedHashMap<String, ResourceStack>();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceKey key = keyOf(stack);
            String variant = "";
            prototypes.put(variant, stack.copy());
            keys.put(variant, key);
            ResourceStack old = merged.get(key.toString());
            merged.put(key.toString(), old == null
                    ? new ResourceStack(key, variant, stack.getCount())
                    : old.withAmount(old.amount() + stack.getCount()));
        }
        return new ArrayList<ResourceStack>(merged.values());
    }

    @Override
    public long insert(ResourceStack stack, boolean simulate) {
        if (stack == null || stack.amount() <= 0L) {
            return 0L;
        }
        ItemStack prototype = prototypes.get(stack.variant());
        if (prototype == null || !stack.key().equals(keys.get(stack.variant()))) {
            ResourceLocation id = new ResourceLocation(stack.key().toString());
            net.minecraft.item.Item item = ForgeRegistries.ITEMS.getValue(id);
            if (item == null) {
                return 0L;
            }
            prototype = new ItemStack(item);
        }
        long remaining = stack.amount();
        long accepted = 0L;
        for (int slot = 0; slot < handler.getSlots() && remaining > 0L; slot++) {
            int amount = (int) Math.min(remaining, Integer.MAX_VALUE);
            ItemStack moved = prototype.copy();
            moved.setCount(amount);
            ItemStack leftover = handler.insertItem(slot, moved, simulate);
            int taken = amount - leftover.getCount();
            accepted += taken;
            remaining -= taken;
        }
        return accepted;
    }

    @Override
    public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
        long remaining = maxAmount;
        long extracted = 0L;
        for (int slot = 0; slot < handler.getSlots() && remaining > 0L; slot++) {
            ItemStack current = handler.getStackInSlot(slot);
            if (current.isEmpty() || !key.equals(keyOf(current))) {
                continue;
            }
            int amount = (int) Math.min(remaining, Integer.MAX_VALUE);
            ItemStack taken = handler.extractItem(slot, amount, simulate);
            extracted += taken.getCount();
            remaining -= taken.getCount();
        }
        return new ResourceStack(key, variant == null ? "" : variant, extracted);
    }

    @Override
    public boolean valid() {
        return true;
    }

    @Override
    public LocalizedText label() {
        return LocalizedText.literal("item container");
    }

    private static ResourceKey keyOf(ItemStack stack) {
        ResourceLocation id = stack.getItem().getRegistryName();
        return ResourceKey.of(id.getNamespace(), id.getPath());
    }
}
