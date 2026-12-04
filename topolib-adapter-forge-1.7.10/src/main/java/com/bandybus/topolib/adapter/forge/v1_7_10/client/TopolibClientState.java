package com.bandybus.topolib.adapter.forge.v1_7_10.client;

import com.bandybus.topolib.adapter.forge.v1_7_10.net.Forge1710Network;

/** 客户端最近一次状态回包。 */
public final class TopolibClientState {

    private static Forge1710Network.StateMessage state;

    private TopolibClientState() {
    }

    public static void accept(Forge1710Network.StateMessage next) {
        state = next;
    }

    public static Forge1710Network.StateMessage state() {
        return state;
    }
}
