package com.bandybus.topolib.adapter.forge.v1_6_4.client;

import net.minecraft.client.Minecraft;

/** 1.6.4 客户端 GUI 入口 / 状态接收（避免服务端类加载客户端类）。 */
public final class ClientGuiOpen {

    private ClientGuiOpen() {
    }

    public static void open(int x, int y, int z) {
        Minecraft.getMinecraft().displayGuiScreen(new GuiTopolib164(x, y, z));
    }

    public static void acceptState(int x, int y, int z, String typeId,
                                   long networkId, long buffer, long capacity,
                                   int links, String direction, String[] fields) {
        ClientState164.accept(x, y, z, typeId, networkId, buffer, capacity, links,
                direction, fields);
    }
}
