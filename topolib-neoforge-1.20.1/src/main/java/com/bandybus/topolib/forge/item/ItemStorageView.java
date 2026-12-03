package com.bandybus.topolib.forge.item;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.items.IItemHandler;

/**
 * 把一个 {@link IItemHandler} 包装成「只认某一种物品」的 {@link ResourceStorage}。
 *
 * <p><b>为什么是"某一种"</b>：引擎的资源模型是「一种资源 × 一个数量」，而箱子同时装着
 * 多种物品。做法是给每种要运输的物品各开一个视图，各自暴露数量与剩余空间。
 * 也就是说：<b>一个网络承载一种物品</b>。混合物流需要核心层的多资源缓冲，那是后续版本的事。</p>
 *
 * <p><b>载荷区分</b>：同一个物品 id 带上不同 NBT（附魔书、损坏的工具）是不同的东西。
 * 这里由调用方给出的 {@link ResourceKey} 承担区分职责，本类不做推断——推断需要读注册表，
 * 会把单元测试逼进 Minecraft 的 bootstrap。</p>
 *
 * <p><b>槽位规则</b>：由 {@link IItemHandler#isItemValid} 与 {@link IItemHandler#getSlotLimit}
 * 自己表达。引擎只问"能收多少"，不理解槽位——理解了就绑死具体模组。</p>
 *
 * <p>非线程安全，只在服务端主线程使用。</p>
 */
public final class ItemStorageView implements ResourceStorage {

    private final IItemHandler handler;
    private final ResourceKey key;
    private final ItemStack template;

    /**
     * @param handler  目标容器
     * @param template 要运输的那种物品（数量会被忽略）；NBT 参与匹配
     * @param key      对外声明的资源标识，由调用方按自己的命名规则给出
     */
    public ItemStorageView(IItemHandler handler, ItemStack template, ResourceKey key) {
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

        // 先补同类未满的槽，再占空槽：和玩家手动塞东西的顺序一致
        for (int pass = 0; pass < 2 && remaining > 0L; pass++) {
            for (int slot = 0; slot < handler.getSlots() && remaining > 0L; slot++) {
                ItemStack current = handler.getStackInSlot(slot);
                boolean empty = current.isEmpty();
                // 第 0 趟只补空槽，第 1 趟只补同类未满的槽；其余跳过
                if (pass == 0 ? !empty : (empty || !matches(current))) {
                    continue;
                }
                if (!handler.isItemValid(slot, template)) {
                    continue;
                }
                int limit = slotLimit(slot, empty ? template : current);
                int have = empty ? 0 : current.getCount();
                int room = limit - have;
                if (room <= 0 || remaining < 1L) {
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
        return LocalizedText.literal(template.getHoverName().getString());
    }

    private boolean matches(ItemStack stack) {
        return !stack.isEmpty() && ItemStack.isSameItemSameTags(stack, template);
    }

    private int slotLimit(int slot, ItemStack stack) {
        int byHandler = handler.getSlotLimit(slot);
        int byItem = stack.isEmpty() ? template.getMaxStackSize() : stack.getMaxStackSize();
        return Math.min(byHandler, byItem);
    }
}
