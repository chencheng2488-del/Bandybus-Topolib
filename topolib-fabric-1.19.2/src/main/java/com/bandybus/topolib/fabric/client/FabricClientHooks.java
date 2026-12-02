package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.FabricNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/** 1.19.2 客户端网络与界面桥。 */
public final class FabricClientHooks {

    private static FabricNetwork.State state;

    private FabricClientHooks() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(FabricNetwork.CHANNEL,
                (client, handler, buf, responseSender) -> {
                    String kind = buf.readUtf();
                    if ("state".equals(kind)) {
                        FabricNetwork.State value = FabricNetwork.State.read(buf);
                        client.execute(() -> state = value);
                    } else if ("open".equals(kind)) {
                        BlockPos pos = buf.readBlockPos();
                        client.execute(() -> Minecraft.getInstance()
                                .setScreen(new FabricEndpointScreen(pos)));
                    }
                });
    }

    public static void request(BlockPos pos) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf("request");
        buf.writeBlockPos(pos);
        ClientPlayNetworking.send(FabricNetwork.CHANNEL, buf);
    }

    public static void sendFilter(BlockPos pos, FabricNetwork.FilterData filter) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf("filter");
        buf.writeBlockPos(pos);
        filter.write(buf);
        ClientPlayNetworking.send(FabricNetwork.CHANNEL, buf);
    }

    public static FabricNetwork.State state() {
        return state;
    }
}
