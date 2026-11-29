package com.bandybus.topolib.forge.net;

import com.bandybus.topolib.api.NodePos;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 客户端持有的、由服务端推送的状态缓存。
 *
 * <p><b>客户端不推断任何东西</b>：这里只存服务端告诉它的快照与回执。
 * 界面从这份缓存里读，读不到就显示"未知"——绝不拿本地世界数据凑数。
 *
 * <p>只在客户端使用；服务端即使加载了这个类也不会往里写（写入点是客户端的包处理器）。</p>
 */
public final class ClientStateCache {

    private static final Map<NodePos, TopolibNetwork.StateSnapshot> SNAPSHOTS =
            new LinkedHashMap<NodePos, TopolibNetwork.StateSnapshot>();

    private static TopolibNetwork.ActionResult lastResult;

    private ClientStateCache() {
    }

    static void accept(TopolibNetwork.StateSnapshot snapshot) {
        SNAPSHOTS.put(snapshot.pos(), snapshot);
    }

    static void lastResult(TopolibNetwork.ActionResult result) {
        lastResult = result;
    }

    public static TopolibNetwork.StateSnapshot snapshot(NodePos pos) {
        return SNAPSHOTS.get(pos);
    }

    /** 当前缓存的所有快照；渲染层遍历用。 */
    public static java.util.Collection<TopolibNetwork.StateSnapshot> all() {
        return SNAPSHOTS.values();
    }

    public static TopolibNetwork.ActionResult lastResult() {
        return lastResult;
    }

    public static void clear() {
        SNAPSHOTS.clear();
        lastResult = null;
    }
}
