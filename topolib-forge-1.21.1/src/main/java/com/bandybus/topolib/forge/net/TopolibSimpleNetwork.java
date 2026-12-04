package com.bandybus.topolib.forge.net;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;
import org.apache.logging.log4j.LogManager;

/** 1.21.1 最小网络：服务端打开 GUI，客户端回 Ping。 */
public final class TopolibSimpleNetwork {

    private static final SimpleChannel CHANNEL = ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath("bandybus_topolib", "gui"))
            .networkProtocolVersion(1)
            .simpleChannel();

    private TopolibSimpleNetwork() {
    }

    public static void init() {
        CHANNEL.messageBuilder(OpenGui.class)
                .encoder((msg, buf) -> { buf.writeInt(msg.x); buf.writeInt(msg.y); buf.writeInt(msg.z); })
                .decoder(buf -> new OpenGui(buf.readInt(), buf.readInt(), buf.readInt()))
                .consumerMainThread((msg, ctx) -> {
                    if (ctx.isClientSide()) {
                        com.bandybus.topolib.forge.client.TopolibClientHooks1211.open(msg.x, msg.y, msg.z);
                    }
                })
                .add();
        CHANNEL.messageBuilder(Ping.class)
                .encoder((msg, buf) -> { buf.writeInt(msg.x); buf.writeInt(msg.y); buf.writeInt(msg.z); })
                .decoder(buf -> new Ping(buf.readInt(), buf.readInt(), buf.readInt()))
                .consumerMainThread((msg, ctx) -> LogManager.getLogger("Topolib1211")
                        .warn("[SELFTEST1211] gui_ping {} {} {}", msg.x, msg.y, msg.z))
                .add();
    }

    public static void openGui(ServerPlayer player, int x, int y, int z) {
        CHANNEL.send(new OpenGui(x, y, z), PacketDistributor.PLAYER.with(player));
    }

    public static void ping(int x, int y, int z) {
        CHANNEL.send(new Ping(x, y, z), PacketDistributor.SERVER.noArg());
    }

    public record OpenGui(int x, int y, int z) {
    }

    public record Ping(int x, int y, int z) {
    }
}
