package com.bandybus.topolib.api;

import java.util.Objects;

/**
 * 一种“栈级”资源：资源 key、可选变体（NBT / DataComponents / 流体 tag）和数量。
 *
 * <p>这是多资源传输的加法 API，不替代 {@link ResourceStorage}：后者继续表示
 * “一种 key × 一个总量”，本类用于一个容器里同时存在多种物品/流体的情况。</p>
 *
 * <p>{@code variant} 是加载器无关的规范化字符串；同一个 key 下 variant 不同即视为
 * 不同资源。适配器负责在自身的 {@code ItemStack}/{@code FluidStack} 与 variant 之间转换，
 * 核心不读取 Minecraft 类型。</p>
 */
public final class ResourceStack {

    private final ResourceKey key;
    private final String variant;
    private final long amount;

    public ResourceStack(ResourceKey key, String variant, long amount) {
        if (key == null) {
            throw new NullPointerException("key 不能为 null");
        }
        if (amount < 0L) {
            throw new IllegalArgumentException("amount 不能为负：" + amount);
        }
        this.key = key;
        this.variant = variant == null ? "" : variant;
        this.amount = amount;
    }

    public static ResourceStack of(ResourceKey key, long amount) {
        return new ResourceStack(key, "", amount);
    }

    public ResourceKey key() {
        return key;
    }

    /** 规范化变体；空字符串表示无额外数据。 */
    public String variant() {
        return variant;
    }

    public long amount() {
        return amount;
    }

    public ResourceStack withAmount(long value) {
        return new ResourceStack(key, variant, value);
    }

    public boolean sameResource(ResourceStack other) {
        return other != null && key.equals(other.key) && variant.equals(other.variant);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ResourceStack)) {
            return false;
        }
        ResourceStack that = (ResourceStack) other;
        return amount == that.amount && key.equals(that.key) && variant.equals(that.variant);
    }

    @Override
    public int hashCode() {
        return Objects.hash(key, variant, Long.valueOf(amount));
    }

    @Override
    public String toString() {
        return key + (variant.isEmpty() ? "" : "[" + variant + "]") + " x" + amount;
    }
}
