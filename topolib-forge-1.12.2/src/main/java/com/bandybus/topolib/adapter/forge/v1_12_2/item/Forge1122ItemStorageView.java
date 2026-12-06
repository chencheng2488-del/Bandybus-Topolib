package com.bandybus.topolib.adapter.forge.v1_12_2.item;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import net.minecraft.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

/** 1.12.2 的 {@link IItemHandler} → 单资源视图，对应 1.20.1 的 ItemStorageView。 */
public final class Forge1122ItemStorageView implements ResourceStorage {

    private final IItemHandler handler;
    private final ResourceKey key;
    private final ItemStack template;

    public Forge1122ItemStorageView(IItemHandler handler, ItemStack template, ResourceKey key) {
        if (handler == null) {
            throw new NullPointerException("handler 不能为 null");
        }
        if (template == null || template.isEmpty()) {
            throw new IllegalArgumentException("template 不能为空物品");
        }
        if (key == null) {
            throw new NullPointerException("key 不能为 null");
        }
        this.handler = handler;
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
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (matches(stack)) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public long capacity() {
        long total = 0L;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
            if (stack.isEmpty() || matches(stack)) {
                total += slotLimit(slot, stack);
            }
        }
        return total;
    }

    @Override
    public long space() {
        long total = 0L;
        for (int slot = 0; slot < handler.getSlots(); slot++) {
            ItemStack stack = handler.getStackInSlot(slot);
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
        for (int pass = 0; pass < 2 && remaining > 0L; pass++) {
            for (int slot = 0; slot < handler.getSlots() && remaining > 0L; slot++) {
                ItemStack current = handler.getStackInSlot(slot);
                boolean empty = current.isEmpty();
                if (pass == 0 ? !empty : (empty || !matches(current))) {
                    continue;
                }
                if (!handler.isItemValid(slot, template)) {
                    continue;
                }
                int limit = slotLimit(slot, empty ? template : current);
                int have = empty ? 0 : current.getCount();
                int room = limit - have;
                if (room <= 0) {
                    continue;
                }
                int amount = (int) Math.min((long) room, remaining);
                ItemStack moved = template.copy();
                moved.setCount(amount);
                ItemStack leftover = handler.insertItem(slot, moved, simulate);
                int accepted = amount - leftover.getCount();
                if (accepted < 0 || accepted > amount) {
                    throw new IllegalStateException("容器 insertItem 返回越界值：" + accepted);
                }
                inserted += accepted;
                remaining -= accepted;
            }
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
        for (int slot = 0; slot < handler.getSlots() && remaining > 0L; slot++) {
            ItemStack current = handler.getStackInSlot(slot);
            if (!matches(current)) {
                continue;
            }
            int amount = (int) Math.min((long) current.getCount(), remaining);
            ItemStack taken = handler.extractItem(slot, amount, simulate);
            int got = taken.getCount();
            if (got < 0 || got > amount) {
                throw new IllegalStateException("容器 extractItem 返回越界值：" + got);
            }
            extracted += got;
            remaining -= got;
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
        return LocalizedText.literal(template.getDisplayName());
    }

    private boolean matches(ItemStack stack) {
        return !stack.isEmpty() && stack.isItemEqual(template)
                && ItemStack.areItemStackTagsEqual(stack, template);
    }

    private int slotLimit(int slot, ItemStack stack) {
        int byHandler = handler.getSlotLimit(slot);
        int byItem = stack.isEmpty() ? template.getMaxStackSize() : stack.getMaxStackSize();
        return Math.min(byHandler, byItem);
    }
}
