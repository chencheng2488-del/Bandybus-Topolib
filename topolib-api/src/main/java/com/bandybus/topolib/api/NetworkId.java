package com.bandybus.topolib.api;

/**
 * 网络的稳定身份。
 *
 * <p>与显示名彻底分开：显示名可以随便改，改了不影响任何行为；身份一旦分配就不再变化。
 * 现有实现把两者混成一个字符串（缓冲区都按名字索引），改名就要迁移缓冲、合并要靠投票，
 * 而且平票时用随机数打破——那会让同样的操作序列产生不同状态。</p>
 *
 * <p>值本身是不透明的：调用方可以比较相等、可以持久化，但不应该对它做算术。</p>
 */
public final class NetworkId implements Comparable<NetworkId> {

    private final long value;

    private NetworkId(long value) {
        this.value = value;
    }

    public static NetworkId of(long value) {
        if (value < 0L) {
            throw new IllegalArgumentException("网络标识不能为负：" + value);
        }
        return new NetworkId(value);
    }

    public long value() {
        return value;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof NetworkId)) {
            return false;
        }
        return value == ((NetworkId) other).value;
    }

    @Override
    public int hashCode() {
        return Long.hashCode(value);
    }

    @Override
    public int compareTo(NetworkId other) {
        return Long.compare(value, other.value);
    }

    @Override
    public String toString() {
        return "Network#" + value;
    }
}
