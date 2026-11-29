package com.bandybus.topolib.test;

import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

/**
 * 测试用的固定槽位容器。行为对齐 Forge 的 {@link IItemHandler} 契约：
 * 模拟时不能改动内容，返回值必须是"实际能处理的数量"。
 */
public final class TestItemHandler implements IItemHandler {

    private final ItemStack[] slots;
    private final int slotLimit;

    public TestItemHandler(int size, int slotLimit) {
        this.slots = new ItemStack[size];
        for (int i = 0; i < size; i++) {
            this.slots[i] = ItemStack.EMPTY;
        }
        this.slotLimit = slotLimit;
    }

    @Override
    public int getSlots() {
        return slots.length;
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return slots[slot];
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (stack.isEmpty()) {
            return ItemStack.EMPTY;
        }
        ItemStack current = slots[slot];
        if (!current.isEmpty() && !ItemStack.isSameItemSameTags(current, stack)) {
            return stack;
        }
        int limit = getSlotLimit(slot);
        int have = current.isEmpty() ? 0 : current.getCount();
        int room = limit - have;
        if (room <= 0) {
            return stack;
        }
        int moved = Math.min(room, stack.getCount());
        if (!simulate) {
            if (current.isEmpty()) {
                ItemStack placed = stack.copy();
                placed.setCount(moved);
                slots[slot] = placed;
            } else {
                current.setCount(have + moved);
            }
        }
        if (moved >= stack.getCount()) {
            return ItemStack.EMPTY;
        }
        ItemStack leftover = stack.copy();
        leftover.setCount(stack.getCount() - moved);
        return leftover;
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack current = slots[slot];
        if (current.isEmpty()) {
            return ItemStack.EMPTY;
        }
        int taken = Math.min(amount, current.getCount());
        ItemStack result = current.copy();
        result.setCount(taken);
        if (!simulate) {
            int left = current.getCount() - taken;
            if (left <= 0) {
                slots[slot] = ItemStack.EMPTY;
            } else {
                current.setCount(left);
            }
        }
        return result;
    }

    @Override
    public int getSlotLimit(int slot) {
        return slotLimit;
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return true;
    }
}
