package com.bandybus.topolib.api;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * {@link NodeFilter} 的组合器。
 *
 * <p>规则统一为：<b>先查禁止，再查允许</b>。同时命中时以禁止为准。
 * 空的允许集合表示"不限制"。</p>
 *
 * <p>关于 owner：目标节点没有 owner 时，若设置了"允许 owner 列表"则视为不通过
 * （无主节点不可能匹配任何具体 UUID）。</p>
 */
public final class Filters {

    /** 什么都不限制。 */
    public static final NodeFilter ALLOW_ALL = new NodeFilter() {
        @Override
        public boolean canConnect(NodeView self, NodeView other) {
            return true;
        }

        @Override
        public boolean accepts(ResourceKey key) {
            return true;
        }
    };

    private Filters() {
    }

    public static Builder builder() {
        return new Builder();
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
        private final List<Predicate<NodeView>> custom = new ArrayList<Predicate<NodeView>>();

        public Builder allowType(TypeId... types) {
            addAll(allowTypes, types, "types");
            return this;
        }

        public Builder denyType(TypeId... types) {
            addAll(denyTypes, types, "types");
            return this;
        }

        public Builder allowDimension(TypeId... dimensions) {
            addAll(allowDimensions, dimensions, "dimensions");
            return this;
        }

        public Builder denyDimension(TypeId... dimensions) {
            addAll(denyDimensions, dimensions, "dimensions");
            return this;
        }

        public Builder allowOwner(UUID... owners) {
            addAll(allowOwners, owners, "owners");
            return this;
        }

        public Builder denyOwner(UUID... owners) {
            addAll(denyOwners, owners, "owners");
            return this;
        }

        public Builder allowResource(ResourceKey... keys) {
            addAll(allowResources, keys, "keys");
            return this;
        }

        public Builder denyResource(ResourceKey... keys) {
            addAll(denyResources, keys, "keys");
            return this;
        }

        /** 追加自定义判定；所有自定义判定都必须通过。 */
        public Builder custom(Predicate<NodeView> predicate) {
            if (predicate == null) {
                throw new NullPointerException("predicate 不能为 null");
            }
            custom.add(predicate);
            return this;
        }

        public NodeFilter build() {
            if (allowTypes.isEmpty() && denyTypes.isEmpty()
                    && allowDimensions.isEmpty() && denyDimensions.isEmpty()
                    && allowOwners.isEmpty() && denyOwners.isEmpty()
                    && allowResources.isEmpty() && denyResources.isEmpty()
                    && custom.isEmpty()) {
                return ALLOW_ALL;
            }
            final Set<TypeId> allowsType = immutable(allowTypes);
            final Set<TypeId> deniesType = immutable(denyTypes);
            final Set<TypeId> allowsDimension = immutable(allowDimensions);
            final Set<TypeId> deniesDimension = immutable(denyDimensions);
            final Set<UUID> allowsOwner = immutable(allowOwners);
            final Set<UUID> deniesOwner = immutable(denyOwners);
            final Set<ResourceKey> allowsResource = immutable(allowResources);
            final Set<ResourceKey> deniesResource = immutable(denyResources);
            final List<Predicate<NodeView>> customs = new ArrayList<Predicate<NodeView>>(custom);

            return new NodeFilter() {
                @Override
                public boolean canConnect(NodeView self, NodeView other) {
                    if (other == null) {
                        return false;
                    }
                    if (deniesType.contains(other.type().id())) {
                        return false;
                    }
                    if (deniesDimension.contains(other.pos().dimension())) {
                        return false;
                    }
                    UUID owner = other.owner();
                    if (owner != null && deniesOwner.contains(owner)) {
                        return false;
                    }
                    if (!allowsType.isEmpty() && !allowsType.contains(other.type().id())) {
                        return false;
                    }
                    if (!allowsDimension.isEmpty() && !allowsDimension.contains(other.pos().dimension())) {
                        return false;
                    }
                    if (!allowsOwner.isEmpty() && (owner == null || !allowsOwner.contains(owner))) {
                        return false;
                    }
                    for (int i = 0; i < customs.size(); i++) {
                        if (!customs.get(i).test(other)) {
                            return false;
                        }
                    }
                    return true;
                }

                @Override
                public boolean accepts(ResourceKey key) {
                    if (key == null) {
                        return false;
                    }
                    if (deniesResource.contains(key)) {
                        return false;
                    }
                    return allowsResource.isEmpty() || allowsResource.contains(key);
                }
            };
        }

        private static <T> Set<T> immutable(Set<T> source) {
            return java.util.Collections.unmodifiableSet(new LinkedHashSet<T>(source));
        }

        private static <T> void addAll(Set<T> target, T[] values, String name) {
            if (values == null) {
                throw new NullPointerException(name + " 不能为 null");
            }
            for (int i = 0; i < values.length; i++) {
                if (values[i] == null) {
                    throw new NullPointerException(name + "[" + i + "] 为 null");
                }
                target.add(values[i]);
            }
        }
    }
}
