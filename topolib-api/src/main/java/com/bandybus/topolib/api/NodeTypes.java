package com.bandybus.topolib.api;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 节点类型注册表。
 *
 * <p>按插入顺序遍历，保证诊断、序列化、界面列出的顺序可复现。</p>
 *
 * <p>不是线程安全的：注册发生在初始化阶段，读取发生在主线程，设计上不要求并发。</p>
 */
public final class NodeTypes {

    private final Map<TypeId, NodeType> byId = new LinkedHashMap<TypeId, NodeType>();

    /**
     * 注册一个类型。
     *
     * @throws IllegalStateException 同一 {@link TypeId} 已被注册
     */
    public NodeType register(NodeType type) {
        if (type == null) {
            throw new NullPointerException("type 不能为 null");
        }
        NodeType previous = byId.put(type.id(), type);
        if (previous != null) {
            byId.put(type.id(), previous);
            throw new IllegalStateException("节点类型重复注册：" + type.id());
        }
        return type;
    }

    /** 查找；不存在返回 {@code null}。 */
    public NodeType get(TypeId id) {
        return id == null ? null : byId.get(id);
    }

    /**
     * 查找；不存在抛出异常。
     *
     * @throws IllegalStateException 类型未注册
     */
    public NodeType require(TypeId id) {
        if (id == null) {
            throw new NullPointerException("id 不能为 null");
        }
        NodeType type = byId.get(id);
        if (type == null) {
            throw new IllegalStateException("节点类型未注册：" + id);
        }
        return type;
    }

    public boolean contains(TypeId id) {
        return id != null && byId.containsKey(id);
    }

    public int size() {
        return byId.size();
    }

    /** 全部已注册类型，按注册顺序。 */
    public Collection<NodeType> all() {
        return Collections.unmodifiableCollection(byId.values());
    }
}
