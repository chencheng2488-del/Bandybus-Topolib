package com.bandybus.topolib.api;

/**
 * 节点宿主：由消费者的方块实体实现。
 *
 * <p>库不要求继承任何基类，也不要求实现特定接口之外的东西。方块实体只需要在
 * 被引擎访问时能提供类型、设置、过滤与资源容器即可。</p>
 */
public interface NodeHost extends NodeView {

    /** 该节点的资源容器。允许随世界状态变化，调用方不应长期缓存。 */
    ResourceStorage storage();
}
