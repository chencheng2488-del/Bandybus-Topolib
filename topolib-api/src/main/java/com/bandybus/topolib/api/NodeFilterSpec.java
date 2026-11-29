package com.bandybus.topolib.api;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 可持久化的节点过滤规则。
 *
 * <p>{@link NodeFilter} 是行为接口，可能包含无法序列化的自定义 predicate；
 * 这个类只保留能写进存档、能在 GUI 里编辑的部分。空集合表示“不限制”。</p>
 */
public final class NodeFilterSpec {

    public static final NodeFilterSpec EMPTY = builder().build();

    private final Set<TypeId> allowTypes;
    private final Set<TypeId> denyTypes;
    private final Set<TypeId> allowDimensions;
    private final Set<TypeId> denyDimensions;
    private final Set<UUID> allowOwners;
    private final Set<UUID> denyOwners;
    private final Set<ResourceKey> allowResources;
    private final Set<ResourceKey> denyResources;

    private NodeFilterSpec(Builder builder) {
        this.allowTypes = immutable(builder.allowTypes);
        this.denyTypes = immutable(builder.denyTypes);
        this.allowDimensions = immutable(builder.allowDimensions);
        this.denyDimensions = immutable(builder.denyDimensions);
        this.allowOwners = immutable(builder.allowOwners);
        this.denyOwners = immutable(builder.denyOwners);
        this.allowResources = immutable(builder.allowResources);
        this.denyResources = immutable(builder.denyResources);
    }

    public static Builder builder() {
        return new Builder();
    }

    private static <T> Set<T> immutable(Set<T> values) {
        return Collections.unmodifiableSet(new LinkedHashSet<T>(values));
    }

    public Set<TypeId> allowTypes() {
        return allowTypes;
    }

    public Set<TypeId> denyTypes() {
        return denyTypes;
    }

    public Set<TypeId> allowDimensions() {
        return allowDimensions;
    }

    public Set<TypeId> denyDimensions() {
        return denyDimensions;
    }

    public Set<UUID> allowOwners() {
        return allowOwners;
    }

    public Set<UUID> denyOwners() {
        return denyOwners;
    }

    public Set<ResourceKey> allowResources() {
        return allowResources;
    }

    public Set<ResourceKey> denyResources() {
        return denyResources;
    }

    public boolean isEmpty() {
        return allowTypes.isEmpty() && denyTypes.isEmpty()
                && allowDimensions.isEmpty() && denyDimensions.isEmpty()
                && allowOwners.isEmpty() && denyOwners.isEmpty()
                && allowResources.isEmpty() && denyResources.isEmpty();
    }

    /** 转成引擎使用的过滤器；空 spec 等价于 {@link Filters#ALLOW_ALL}。 */
    public NodeFilter toFilter() {
        if (isEmpty()) {
            return Filters.ALLOW_ALL;
        }
        Filters.Builder builder = Filters.builder();
        builder.allowType(allowTypes.toArray(new TypeId[0]));
        builder.denyType(denyTypes.toArray(new TypeId[0]));
        builder.allowDimension(allowDimensions.toArray(new TypeId[0]));
        builder.denyDimension(denyDimensions.toArray(new TypeId[0]));
        builder.allowOwner(allowOwners.toArray(new UUID[0]));
        builder.denyOwner(denyOwners.toArray(new UUID[0]));
        builder.allowResource(allowResources.toArray(new ResourceKey[0]));
        builder.denyResource(denyResources.toArray(new ResourceKey[0]));
        return builder.build();
    }

    @Override
    public boolean equals(Object other) {
        if (this == other) {
            return true;
        }
        if (!(other instanceof NodeFilterSpec)) {
            return false;
        }
        NodeFilterSpec that = (NodeFilterSpec) other;
        return allowTypes.equals(that.allowTypes) && denyTypes.equals(that.denyTypes)
                && allowDimensions.equals(that.allowDimensions)
                && denyDimensions.equals(that.denyDimensions)
                && allowOwners.equals(that.allowOwners) && denyOwners.equals(that.denyOwners)
                && allowResources.equals(that.allowResources)
                && denyResources.equals(that.denyResources);
    }

    @Override
    public int hashCode() {
        int result = allowTypes.hashCode();
        result = 31 * result + denyTypes.hashCode();
        result = 31 * result + allowDimensions.hashCode();
        result = 31 * result + denyDimensions.hashCode();
        result = 31 * result + allowOwners.hashCode();
        result = 31 * result + denyOwners.hashCode();
        result = 31 * result + allowResources.hashCode();
        result = 31 * result + denyResources.hashCode();
        return result;
    }

    public static final class Builder {
        private final Set<TypeId> allowTypes = new LinkedHashSet<TypeId>();
        private final Set<TypeId> denyTypes = new LinkedHashSet<TypeId>();
        private final Set<TypeId> allowDimensions = new LinkedHashSet<TypeId>();
        private final Set<TypeId> denyDimensions = new LinkedHashSet<TypeId>();
        private final Set<UUID> allowOwners = new LinkedHashSet<UUID>();
        private final Set<UUID> denyOwners = new LinkedHashSet<UUID>();
        private final Set<ResourceKey> allowResources = new LinkedHashSet<ResourceKey>();
        private final Set<ResourceKey> denyResources = new LinkedHashSet<ResourceKey>();

        private Builder() {
        }

        public Builder allowType(TypeId... values) {
            addAll(allowTypes, values);
            return this;
        }

        public Builder denyType(TypeId... values) {
            addAll(denyTypes, values);
            return this;
        }

        public Builder allowDimension(TypeId... values) {
            addAll(allowDimensions, values);
            return this;
        }

        public Builder denyDimension(TypeId... values) {
            addAll(denyDimensions, values);
            return this;
        }

        public Builder allowOwner(UUID... values) {
            addAll(allowOwners, values);
            return this;
        }

        public Builder denyOwner(UUID... values) {
            addAll(denyOwners, values);
            return this;
        }

        public Builder allowResource(ResourceKey... values) {
            addAll(allowResources, values);
            return this;
        }

        public Builder denyResource(ResourceKey... values) {
            addAll(denyResources, values);
            return this;
        }

        private static <T> void addAll(Set<T> target, T[] values) {
            if (values == null) {
                return;
            }
            for (int i = 0; i < values.length; i++) {
                if (values[i] != null) {
                    target.add(values[i]);
                }
            }
        }

        public NodeFilterSpec build() {
            return new NodeFilterSpec(this);
        }
    }
}
