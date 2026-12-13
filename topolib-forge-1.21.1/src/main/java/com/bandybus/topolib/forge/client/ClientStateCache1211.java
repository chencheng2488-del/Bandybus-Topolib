package com.bandybus.topolib.forge.client;

import com.bandybus.topolib.forge.net.TopolibSimpleNetwork;

/** 客户端最近一次服务端快照；界面只显示服务端推来的状态。 */
public final class ClientStateCache1211 {

    private static TopolibSimpleNetwork.StateSnapshot current;

    private ClientStateCache1211() {
    }

    public static void accept(TopolibSimpleNetwork.StateSnapshot snapshot) {
        current = snapshot;
    }

    public static TopolibSimpleNetwork.StateSnapshot current() {
        return current;
    }

    public static TopolibSimpleNetwork.StateSnapshot forPos(int x, int y, int z) {
        TopolibSimpleNetwork.StateSnapshot snapshot = current;
        if (snapshot != null && snapshot.x() == x && snapshot.y() == y && snapshot.z() == z) {
            return snapshot;
        }
        return null;
    }

    public static void clear() {
        current = null;
    }
}
