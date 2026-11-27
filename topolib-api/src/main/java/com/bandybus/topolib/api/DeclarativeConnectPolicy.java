package com.bandybus.topolib.api;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 默认连接策略：由节点类型自己声明，取并集推导方向。
 *
 * <p><b>推导规则</b>：设要判断 {@code from → to} 是否允许，</p>
 * <ol>
 *   <li>{@code from} 声明了对 {@code to} 的 {@code OUTBOUND} 或 {@code BOTH}；或</li>
 *   <li>{@code to} 声明了对 {@code from} 的 {@code INBOUND} 或 {@code BOTH}。</li>
 * </ol>
 * <p>两条任一成立即产生 {@code from → to}。反向同理。都成立则产生双向。</p>
 *
 * <p>这套规则与现有实现里那张 3×3 方向表 9 种组合完全等价（见测试
 * {@code DeclarativeConnectPolicyTest}），但不受节点类型数量限制。</p>
 */
public final class DeclarativeConnectPolicy implements ConnectPolicy {

    public static final DeclarativeConnectPolicy INSTANCE = new DeclarativeConnectPolicy();

    private DeclarativeConnectPolicy() {
    }

    @Override
    public List<ConnectDirection> plan(NodeType a, NodeType b) {
        if (a == null) {
            throw new NullPointerException("a 不能为 null");
        }
        if (b == null) {
            throw new NullPointerException("b 不能为 null");
        }
        List<ConnectDirection> result = new ArrayList<ConnectDirection>(2);
        if (allowsOutbound(a, b)) {
            result.add(ConnectDirection.A_TO_B);
        }
        if (allowsOutbound(b, a)) {
            result.add(ConnectDirection.B_TO_A);
        }
        return Collections.unmodifiableList(result);
    }

    /** {@code from → to} 是否被允许：任一方声明即可（声明是权限，不是双方必须都写）。 */
    private static boolean allowsOutbound(NodeType from, NodeType to) {
        for (LinkRule rule : from.linkRules()) {
            if (rule.otherType().equals(to.id()) && rule.allowsOutbound()) {
                return true;
            }
        }
        for (LinkRule rule : to.linkRules()) {
            if (rule.otherType().equals(from.id()) && rule.allowsInbound()) {
                return true;
            }
        }
        return false;
    }
}
