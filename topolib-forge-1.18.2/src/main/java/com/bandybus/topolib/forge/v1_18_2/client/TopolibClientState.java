package com.bandybus.topolib.forge.v1_18_2.client;

import com.bandybus.topolib.forge.v1_18_2.net.TopolibNetwork118;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** 客户端状态缓存与界面打开。 */
public final class TopolibClientState {

    private static TopolibNetwork118.State state;

    private TopolibClientState() {
    }

    public static void accept(TopolibNetwork118.State next) {
        state = next;
    }

    public static TopolibNetwork118.State state() {
        return state;
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new TopolibEndpointScreen118(pos));
    }
}
