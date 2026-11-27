package com.bandybus.topolib.api;

/**
 * 资源类型标识，例如 {@code infwhat_ars:source}、{@code botania:mana}、{@code gtceu:eu}。
 *
 * <p>同一个网络只承载一种资源；跨资源的连接由引擎直接拒绝，不需要各个实现自己判断。</p>
 */
public final class ResourceKey implements Comparable<ResourceKey> {

    private final TypeId id;

    private ResourceKey(TypeId id) {
        this.id = id;
    }

    public static ResourceKey of(TypeId id) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        return new ResourceKey(id);
    }

    public static ResourceKey of(String namespace, String path) {
        return new ResourceKey(TypeId.of(namespace, path));
    }

    public TypeId id() {
        return id;
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof ResourceKey)) {
            return false;
        }
        return id.equals(((ResourceKey) other).id);
    }

    @Override
    public int hashCode() {
        return 31 * id.hashCode() + 7;
    }

    @Override
    public int compareTo(ResourceKey other) {
        return id.compareTo(other.id);
    }

    @Override
    public String toString() {
        return id.toString();
    }
}
