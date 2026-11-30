package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.FabricPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** 客户端接收状态并打开界面。 */
public final class FabricClientHooks {

    private static FabricPayloads.State state;

    private FabricClientHooks() {
    }

    public static void accept(FabricPayloads.State next) {
        state = next;
    }

    public static FabricPayloads.State state() {
        return state;
    }

    public static void open(BlockPos pos) {
        Minecraft.getInstance().setScreen(new FabricEndpointScreen(pos));
    }
}
