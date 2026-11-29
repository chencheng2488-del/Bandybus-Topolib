package com.bandybus.topolib.adapter.forge.v1_12_2.client;

import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;

/** 客户端最近一次服务端快照。 */
public final class Forge1122ClientState {

    private static Forge1122Network.StateMessage current;

    private Forge1122ClientState() {
    }

    public static void accept(Forge1122Network.StateMessage message) {
        current = message;
    }

    public static Forge1122Network.StateMessage current() {
        return current;
    }

    public static void clear() {
        current = null;
    }
}
