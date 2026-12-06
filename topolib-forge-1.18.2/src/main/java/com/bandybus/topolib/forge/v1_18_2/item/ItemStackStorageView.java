package com.bandybus.topolib.forge.v1_18_2.item;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStack;
import com.bandybus.topolib.api.StackStorage;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * 1.20.1 的多物品容器视图：一个 IItemHandler 里所有物品都能参与传输。
 *
 * <p>{@link ResourceKey} 默认取物品注册名；变体取 NBT 的规范化字符串。调用方可以
 * 覆盖 key 规则，但 variant 必须保持稳定，否则同一物品会被拆成多个资源。</p>
 */
public final class ItemStackStorageView implements StackStorage {

    private final IItemHandler handler;
    private final Function<ItemStack, ResourceKey> keyResolver;
    private final Map<String, ItemStack> prototypes = new LinkedHashMap<String, ItemStack>();
    private final Map<String, ResourceKey> prototypeKeys = new LinkedHashMap<String, ResourceKey>();
    private final LocalizedText label;

    public ItemStackStorageView(IItemHandler handler) {
        this(handler, stack -> {
            var id = ForgeRegistries.ITEMS.getKey(stack.getItem());
            return ResourceKey.of(id.getNamespace(), id.getPath());
        }, LocalizedText.literal("item container"));
    }

    public ItemStackStorageView(IItemHandler handler,
                                Function<ItemStack, ResourceKey> keyResolver,
                                LocalizedText label) {
        if (handler == null) {
            throw new NullPointerException("handler 不能为 null");
        }
        if (keyResolver == null) {
            throw new NullPointerException("keyResolver 不能为 null");
        }
        this.handler = handler;
        this.keyResolver = keyResolver;
        this.label = label == null ? LocalizedText.literal("item container") : label;
    }

    @Override
    public List<ResourceStack> contents() {
        Map<String, ResourceStack> merged = new LinkedHashMap<String, ResourceStack>();
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty()) {
                continue;
            }
            ResourceKey key = keyResolver.apply(stack);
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
        if (key == null || maxAmount <= 0L) {
            return new ResourceStack(key == null ? ResourceKey.of("topolib", "empty") : key,
                    variant == null ? "" : variant, 0L);
        }
        long remaining = maxAmount;
        long extracted = 0L;
        for (int slot = 0; slot < handler.getSlots() && remaining > 0L; slot++) {
            ItemStack current = handler.getStackInSlot(slot);
            if (current.isEmpty() || !key.equals(keyResolver.apply(current))
                    || !variantOf(current).equals(variant == null ? "" : variant)) {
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
        return label;
    }

    private static ItemStack materialize(ResourceStack stack) {
        net.minecraft.resources.ResourceLocation id =
                net.minecraft.resources.ResourceLocation.tryParse(stack.key().toString());
        if (id == null) {
            return null;
        }
        net.minecraft.world.item.Item item = ForgeRegistries.ITEMS.getValue(id);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            return null;
        }
        ItemStack result = new ItemStack(item);
        if (!stack.variant().isEmpty()) {
            try {
                result.setTag(net.minecraft.nbt.TagParser.parseTag(stack.variant()));
            } catch (Exception exception) {
                return null;
            }
        }
        return result;
    }

    private static String variantOf(ItemStack stack) {
        CompoundTag tag = stack.getTag();
        return tag == null ? "" : tag.toString();
    }
}
