package com.bandybus.topolib.forge.v1_16_5.client;

import com.bandybus.topolib.forge.v1_16_5.TopolibNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.util.math.BlockPos;

/** 1.16.5 客户端缓存与界面入口。 */
public final class TopolibClient {

    private static TopolibNetwork.State state;

    private TopolibClient() {
    }

    public static void accept(TopolibNetwork.State next) {
        state = next;
    }

    public static TopolibNetwork.State state() {
        return state;
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new TopolibScreen(pos));
    }
}
