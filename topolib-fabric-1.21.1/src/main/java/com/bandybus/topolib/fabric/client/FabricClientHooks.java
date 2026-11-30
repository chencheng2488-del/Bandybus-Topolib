package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.TopolibPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** 只在物理客户端加载的桥。 */
public final class FabricClientHooks {

    private static TopolibPayloads.State state;

    private FabricClientHooks() {
    }

    public static void accept(TopolibPayloads.State next) {
        state = next;
    }

    public static TopolibPayloads.State state() {
        return state;
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new FabricEndpointScreen(pos));
    }
}
