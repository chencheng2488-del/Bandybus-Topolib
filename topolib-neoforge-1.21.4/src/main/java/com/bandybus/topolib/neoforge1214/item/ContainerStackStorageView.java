package com.bandybus.topolib.neoforge1214.item;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Container;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 1.21.1 NeoForge：一个 Container 的全部槽位作为多物品 StackStorage。 */
public final class ContainerStackStorageView implements StackStorage {

    private final Container container;
    private final Map<String, ItemStack> prototypes = new LinkedHashMap<String, ItemStack>();
    private final Map<String, ResourceKey> prototypeKeys = new LinkedHashMap<String, ResourceKey>();

    public ContainerStackStorageView(Container container) {
        if (container == null) {
            throw new NullPointerException("container 不能为 null");
        }
        this.container = container;
    }

    @Override
    public List<ResourceStack> contents() {
        Map<String, ResourceStack> merged = new LinkedHashMap<String, ResourceStack>();
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceKey key = keyOf(stack);
            String variant = variantOf(stack);
            prototypes.put(variant, stack.copy());
            prototypeKeys.put(variant, key);
            String id = key + "\u0000" + variant;
            ResourceStack previous = merged.get(id);
            merged.put(id, previous == null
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
        for (int slot = 0; slot < container.getContainerSize() && remaining > 0L; slot++) {
            ItemStack current = container.getItem(slot);
            if (!current.isEmpty() && !ItemStack.isSameItemSameComponents(current, prototype)) {
                continue;
            }
            int limit = Math.min(container.getMaxStackSize(), prototype.getMaxStackSize());
            int space = current.isEmpty() ? limit : limit - current.getCount();
            int amount = (int) Math.min(Math.min(remaining, space), Integer.MAX_VALUE);
            if (amount <= 0) {
                continue;
            }
            if (!simulate) {
                if (current.isEmpty()) {
                    ItemStack placed = prototype.copy();
                    placed.setCount(amount);
                    container.setItem(slot, placed);
                } else {
                    current.grow(amount);
                    container.setItem(slot, current);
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
        for (int slot = 0; slot < container.getContainerSize() && remaining > 0L; slot++) {
            ItemStack current = container.getItem(slot);
            if (current.isEmpty() || !key.equals(keyOf(current))
                    || !variantOf(current).equals(variant == null ? "" : variant)) {
                continue;
            }
            int amount = (int) Math.min(remaining, Integer.MAX_VALUE);
            int taken = Math.min(amount, current.getCount());
            if (!simulate) {
                current.shrink(taken);
                container.setItem(slot, current.isEmpty() ? ItemStack.EMPTY : current);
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

    private static ResourceKey keyOf(ItemStack stack) {
        ResourceLocation id = BuiltInRegistries.ITEM.getKey(stack.getItem());
        return ResourceKey.of(id.getNamespace(), id.getPath());
    }

    private static String variantOf(ItemStack stack) {
        net.minecraft.core.component.DataComponentPatch patch = stack.getComponentsPatch();
        if (patch.isEmpty()) {
            return "";
        }
        return net.minecraft.core.component.DataComponentPatch.CODEC
                .encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, patch)
                .result().map(Object::toString).orElse("");
    }

    private static ItemStack materialize(ResourceStack stack) {
        ResourceLocation id = ResourceLocation.tryParse(stack.key().toString());
        if (id == null) {
            return null;
        }
        Item item = BuiltInRegistries.ITEM.get(id).map(ref -> ref.value()).orElse(null);
        if (item == null || item == Items.AIR) {
            return null;
        }
        return new ItemStack(item);
    }
}
