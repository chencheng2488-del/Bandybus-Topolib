package com.bandybus.topolib.api;

import java.util.UUID;

/**
 * 节点的只读视图。
 *
 * <p>过滤器、诊断、事件都只应该看到这个接口，而不是可变的节点实现，
 * 这样"判断逻辑"不可能顺手改状态。</p>
 */
public interface NodeView {

    NodePos pos();

    NodeType type();

    NodeSettings settings();

    /** 放置者；允许为 null 表示无主。 */
    UUID owner();
}
