package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NetworkId;

import java.util.UUID;

/**
 * 一个网络（图的连通分量）的元信息。
 *
 * <p><b>身份与显示名分开</b>：{@link #id()} 一旦分配就不再变化，改名不影响任何行为。
 * 现有实现把两者混成一个字符串，导致改名要迁移缓冲区、合并要靠投票、平票用随机数打破。</p>
 *
 * <p>不可变；缓冲、名字、owner 的修改都返回新实例。</p>
 */
public final class Network {

    private final NetworkId id;
    private final String displayName;
    private final UUID owner;
    private final long buffer;
    private final long capacity;
    private final int priority;

    private Network(NetworkId id, String displayName, UUID owner,
                    long buffer, long capacity, int priority) {
        this.id = id;
        this.displayName = displayName;
        this.owner = owner;
        this.buffer = buffer;
        this.capacity = capacity;
        this.priority = priority;
    }

    public static Network create(NetworkId id, long capacity) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        if (capacity < 0L) {
            throw new IllegalArgumentException("capacity 不能为负：" + capacity);
        }
        return new Network(id, null, null, 0L, capacity, 0);
    }

    /** 从持久化状态恢复。 */
    public static Network restore(NetworkId id, String displayName, UUID owner,
                                  long buffer, long capacity, int priority) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        if (buffer < 0L || buffer > capacity) {
            throw new IllegalArgumentException("缓冲 " + buffer + " 与容量 " + capacity + " 不一致");
        }
        return new Network(id, displayName, owner, buffer, capacity, priority);
    }

    public NetworkId id() {
        return id;
    }

    /** 显示名；允许为 null 表示还没命名。 */
    public String displayName() {
        return displayName;
    }

    public UUID owner() {
        return owner;
    }

    public long buffer() {
        return buffer;
    }

    public long capacity() {
        return capacity;
    }

    public long space() {
        return capacity - buffer;
    }

    public int priority() {
        return priority;
    }

    public Network withDisplayName(String name) {
        return new Network(id, name, owner, buffer, capacity, priority);
    }

    public Network withOwner(UUID newOwner) {
        return new Network(id, displayName, newOwner, buffer, capacity, priority);
    }

    public Network withBuffer(long value) {
        if (value < 0L || value > capacity) {
            throw new IllegalArgumentException("缓冲必须在 0.." + capacity + " 之间：" + value);
        }
        return new Network(id, displayName, owner, value, capacity, priority);
    }

    public Network withCapacity(long value) {
        if (value < 0L) {
            throw new IllegalArgumentException("容量不能为负：" + value);
        }
        return new Network(id, displayName, owner, Math.min(buffer, value), value, priority);
    }

    public Network withPriority(int value) {
        return new Network(id, displayName, owner, buffer, capacity, value);
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof Network)) {
            return false;
        }
        Network that = (Network) other;
        return buffer == that.buffer
                && capacity == that.capacity
                && priority == that.priority
                && id.equals(that.id)
                && (displayName == null ? that.displayName == null : displayName.equals(that.displayName))
                && (owner == null ? that.owner == null : owner.equals(that.owner));
    }

    @Override
    public int hashCode() {
        int result = id.hashCode();
        result = 31 * result + (displayName == null ? 0 : displayName.hashCode());
        result = 31 * result + (owner == null ? 0 : owner.hashCode());
        result = 31 * result + (int) (buffer ^ (buffer >>> 32));
        result = 31 * result + (int) (capacity ^ (capacity >>> 32));
        result = 31 * result + priority;
        return result;
    }

    @Override
    public String toString() {
        return "Network{" + id + ", name=" + displayName + ", buffer=" + buffer + '/' + capacity + '}';
    }
}
