package com.bandybus.topolib.fabric.item;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraft.inventory.Inventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.Identifier;
import net.minecraft.util.registry.Registry;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 1.16.5 Yarn 的多物品 Container 视图；NBT 变体暂为空。 */
public final class ContainerStackStorageView implements StackStorage {

    private final Inventory container;
    private final Map<String, ItemStack> prototypes = new LinkedHashMap<String, ItemStack>();
    private final Map<String, ResourceKey> prototypeKeys = new LinkedHashMap<String, ResourceKey>();

    public ContainerStackStorageView(Inventory container) {
        if (container == null) {
            throw new NullPointerException("container 不能为 null");
        }
        this.container = container;
    }

    @Override
    public List<ResourceStack> contents() {
        Map<String, ResourceStack> merged = new LinkedHashMap<String, ResourceStack>();
        for (int slot = 0; slot < container.size(); slot++) {
            ItemStack stack = container.getStack(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceKey key = keyOf(stack);
            String variant = "";
            prototypes.put(variant, stack.copy());
            prototypeKeys.put(variant, key);
            ResourceStack previous = merged.get(key.toString());
            merged.put(key.toString(), previous == null
                    ? new ResourceStack(key, variant, stack.getCount())
                    : previous.withAmount(previous.amount() + stack.getCount()));
        }
        return new ArrayList<ResourceStack>(merged.values());
    }

    @Override
    public long insert(ResourceStack stack, boolean simulate) {
        if (stack == null || stack.amount() <= 0L) {
            return 0L;
        }
        ItemStack prototype = prototypes.get(stack.variant());
        if (prototype == null || !stack.key().equals(prototypeKeys.get(stack.variant()))) {
            prototype = materialize(stack);
            if (prototype == null) {
                return 0L;
            }
        }
        long remaining = stack.amount();
        long accepted = 0L;
        for (int slot = 0; slot < container.size() && remaining > 0L; slot++) {
            ItemStack current = container.getStack(slot);
            if (!current.isEmpty() && !sameItem(current, prototype)) {
                continue;
            }
            int limit = Math.min(container.getMaxCountPerStack(), prototype.getMaxCount());
            int space = current.isEmpty() ? limit : limit - current.getCount();
            int amount = (int) Math.min(Math.min(remaining, space), Integer.MAX_VALUE);
            if (amount <= 0) {
                continue;
            }
            if (!simulate) {
                if (current.isEmpty()) {
                    ItemStack placed = prototype.copy();
                    placed.setCount(amount);
                    container.setStack(slot, placed);
                } else {
                    current.increment(amount);
                    container.setStack(slot, current);
                }
            }
            accepted += amount;
            remaining -= amount;
        }
        return accepted;
    }

    @Override
    public ResourceStack extract(ResourceKey key, String variant, long maxAmount, boolean simulate) {
        long remaining = maxAmount;
        long extracted = 0L;
        for (int slot = 0; slot < container.size() && remaining > 0L; slot++) {
            ItemStack current = container.getStack(slot);
            if (current.isEmpty() || !key.equals(keyOf(current))) {
                continue;
            }
            int amount = (int) Math.min(remaining, Integer.MAX_VALUE);
            int taken = Math.min(amount, current.getCount());
            if (!simulate) {
                current.decrement(taken);
                container.setStack(slot, current.isEmpty() ? ItemStack.EMPTY : current);
            }
            extracted += taken;
            remaining -= taken;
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

    private static boolean sameItem(ItemStack left, ItemStack right) {
        return ItemStack.areItemsEqual(left, right) && ItemStack.areTagsEqual(left, right);
    }

    private static ResourceKey keyOf(ItemStack stack) {
        Identifier id = Registry.ITEM.getId(stack.getItem());
        return ResourceKey.of(id.getNamespace(), id.getPath());
    }

    private static ItemStack materialize(ResourceStack stack) {
        Identifier id = Identifier.tryParse(stack.key().toString());
        if (id == null) {
            return null;
        }
        Item item = Registry.ITEM.get(id);
        if (item == null || item == Items.AIR) {
            return null;
        }
        return new ItemStack(item);
    }
}
