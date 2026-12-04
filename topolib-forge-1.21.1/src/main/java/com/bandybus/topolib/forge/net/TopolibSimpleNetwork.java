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
        CHANNEL.messageBuilder(SetFilter.class)
                .encoder((msg, buf) -> { buf.writeUtf(msg.type); buf.writeBoolean(msg.deny); })
                .decoder(buf -> new SetFilter(buf.readUtf(), buf.readBoolean()))
                .consumerMainThread((msg, ctx) -> {
                    net.minecraft.server.level.ServerPlayer player = ctx.getSender();
                    if (player == null) {
                        return;
                    }
                    com.bandybus.topolib.core.Topology topology =
                            com.bandybus.topolib.forge.TopolibServer.topology(((net.minecraft.server.level.ServerLevel) player.level()).getServer());
                    com.bandybus.topolib.api.NodePos pos =
                            com.bandybus.topolib.forge.TopolibServer.posOf(((net.minecraft.server.level.ServerLevel) player.level()), player.blockPosition());
                    if (!topology.isRegistered(pos)) {
                        return;
                    }
                    com.bandybus.topolib.api.NodeFilterSpec.Builder builder =
                            com.bandybus.topolib.api.NodeFilterSpec.builder();
                    if (msg.deny) {
                        builder.denyType(com.bandybus.topolib.api.TypeId.of("bandybus_topolib_test", msg.type));
                    } else {
                        builder.allowType(com.bandybus.topolib.api.TypeId.of("bandybus_topolib_test", msg.type));
                    }
                    topology.setNodeFilter(pos, builder.build());
                    LogManager.getLogger("Topolib1211").warn("[SELFTEST1211] filter_set {}", pos);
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

    public record SetFilter(String type, boolean deny) {
    }

    public static void setFilter(String type, boolean deny) {
        CHANNEL.send(new SetFilter(type, deny), PacketDistributor.SERVER.noArg());
    }
}
