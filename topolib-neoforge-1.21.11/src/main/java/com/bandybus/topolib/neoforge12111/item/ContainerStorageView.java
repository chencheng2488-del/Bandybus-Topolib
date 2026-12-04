package com.bandybus.topolib.neoforge12111.item;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;

/**
 * 把一个 {@link Container} 包装成「只认某一种物品」的 {@link ResourceStorage}。
 * 与 1.20.1 的 ItemStorageView 同语义：一个网络承载一种物品，槽位规则由容器自己表达。
 */
public final class ContainerStorageView implements ResourceStorage {

    private final Container container;
    private final ItemStack template;
    private final ResourceKey key;

    public ContainerStorageView(Container container, ItemStack template, ResourceKey key) {
        if (container == null) {
            throw new NullPointerException("container 不能为 null");
        }
        if (template == null || template.isEmpty()) {
            throw new IllegalArgumentException("template 不能为空物品");
        }
        if (key == null) {
            throw new NullPointerException("key 不能为 null");
        }
        this.container = container;
        this.template = template.copy();
        this.template.setCount(1);
        this.key = key;
    }

    @Override
    public ResourceKey key() {
        return key;
    }

    @Override
    public long amount() {
        long total = 0L;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (matches(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public long capacity() {
        long total = 0L;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty() || matches(stack)) {
                total += slotLimit(slot, stack);
            }
        }
        return total;
    }

    @Override
    public long space() {
        long total = 0L;
        for (int slot = 0; slot < container.getContainerSize(); slot++) {
            ItemStack stack = container.getItem(slot);
            if (stack.isEmpty()) {
                total += slotLimit(slot, template);
            } else if (matches(stack)) {
                total += Math.max(0, slotLimit(slot, stack) - stack.getCount());
            }
        }
        return total;
    }

    @Override
    public long insert(long requested, boolean simulate) {
        if (requested <= 0L) {
            return 0L;
        }
        long remaining = requested;
        long inserted = 0L;
        for (int slot = 0; slot < container.getContainerSize() && remaining > 0L; slot++) {
            ItemStack current = container.getItem(slot);
            if (!current.isEmpty() && !matches(current)) {
                continue;
            }
            if (!container.canPlaceItem(slot, template)) {
                continue;
            }
            int limit = slotLimit(slot, current.isEmpty() ? template : current);
            int room = limit - (current.isEmpty() ? 0 : current.getCount());
            if (room <= 0) {
                continue;
            }
            int amount = (int) Math.min((long) room, remaining);
            if (!simulate) {
                if (current.isEmpty()) {
                    ItemStack stack = template.copy();
                    stack.setCount(amount);
                    container.setItem(slot, stack);
                } else {
                    current.grow(amount);
                    container.setItem(slot, current);
                }
                container.setChanged();
            }
            inserted += amount;
            remaining -= amount;
        }
        return inserted;
    }

    @Override
    public long extract(long requested, boolean simulate) {
        if (requested <= 0L) {
            return 0L;
        }
        long remaining = requested;
        long extracted = 0L;
        for (int slot = 0; slot < container.getContainerSize() && remaining > 0L; slot++) {
            ItemStack current = container.getItem(slot);
            if (!matches(current)) {
                continue;
            }
            int amount = (int) Math.min((long) current.getCount(), remaining);
            if (!simulate) {
                current.shrink(amount);
                container.setItem(slot, current.isEmpty() ? ItemStack.EMPTY : current);
                container.setChanged();
            }
            extracted += amount;
            remaining -= amount;
        }
        return extracted;
    }

    @Override
    public boolean valid() {
        return true;
    }

    @Override
    public boolean creative() {
        return false;
    }

    @Override
    public LocalizedText label() {
        return LocalizedText.literal(template.getHoverName().getString());
    }

    private boolean matches(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameComponents(stack, template);
    }

    private int slotLimit(int slot, ItemStack stack) {
        return Math.min(container.getMaxStackSize(), stack.isEmpty()
                ? template.getMaxStackSize() : stack.getMaxStackSize());
    }
}
