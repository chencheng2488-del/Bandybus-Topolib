package com.bandybus.topolib.api;

import java.util.List;

/**
 * 连接策略：决定两个节点类型之间能不能连、朝哪个方向连。
 *
 * <p>这是把"写死的方向表"换成"可替换的策略"的地方。默认实现
 * {@link DeclarativeConnectPolicy} 从 {@link NodeType#linkRules()} 推导；
 * 消费者也可以实现自己的策略（例如按等级、按 owner、按网络状态决定）。</p>
 */
public interface ConnectPolicy {

    /**
     * 计算连接方向。
     *
     * @return 允许的方向列表；空列表表示这两个类型之间不允许直连
     */
    List<ConnectDirection> plan(NodeType a, NodeType b);
}
