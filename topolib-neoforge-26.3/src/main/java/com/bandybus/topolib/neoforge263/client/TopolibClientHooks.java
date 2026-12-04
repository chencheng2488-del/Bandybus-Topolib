package com.bandybus.topolib.neoforge263.client;

import com.bandybus.topolib.neoforge263.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** 只在物理客户端加载的桥。 */
public final class TopolibClientHooks {

    private static TopolibPayloads.State state;

    private TopolibClientHooks() {
    }

    public static void accept(TopolibPayloads.State next) {
        state = next;
    }

    public static TopolibPayloads.State state() {
        return state;
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreenAndShow(new TopolibEndpointScreen(pos));
    }
}
