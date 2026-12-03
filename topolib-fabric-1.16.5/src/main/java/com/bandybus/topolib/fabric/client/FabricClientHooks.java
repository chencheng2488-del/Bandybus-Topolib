package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.FabricNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.client.MinecraftClient;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.math.BlockPos;

/** 1.16.5 客户端网络与界面桥。 */
public final class FabricClientHooks {

    private static FabricNetwork.State state;

    private FabricClientHooks() {
    }

    public static void register() {
        ClientPlayNetworking.registerGlobalReceiver(FabricNetwork.CHANNEL,
                (client, handler, buf, sender) -> {
                    String kind = buf.readString();
                    if ("state".equals(kind)) {
                        FabricNetwork.State value = FabricNetwork.State.read(buf);
                        client.execute(() -> state = value);
                    } else if ("open".equals(kind)) {
                        BlockPos pos = buf.readBlockPos();
                        client.execute(() -> MinecraftClient.getInstance()
                                .openScreen(new FabricEndpointScreen(pos)));
                    }
                });
    }

    public static void request(BlockPos pos) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString("request");
        buf.writeBlockPos(pos);
        ClientPlayNetworking.send(FabricNetwork.CHANNEL, buf);
    }

    public static void sendFilter(BlockPos pos, FabricNetwork.FilterData filter) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString("filter");
        buf.writeBlockPos(pos);
        filter.write(buf);
        ClientPlayNetworking.send(FabricNetwork.CHANNEL, buf);
    }

    public static FabricNetwork.State state() {
        return state;
    }
}
