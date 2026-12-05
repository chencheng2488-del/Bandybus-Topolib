package com.bandybus.topolib.forge.net;

import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.StackDirection;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.TopolibServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.network.CustomPayloadEvent;
import net.minecraftforge.network.ChannelBuilder;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.SimpleChannel;

import java.util.UUID;

/**
 * 1.21.1 网络：OpenGui / RequestState / StateSnapshot / SetFilter / Ping。
 *
 * <p>服务端权威：客户端的过滤与 Stack 方向操作都只是请求，状态由服务端推回。</p>
 */
public final class TopolibSimpleNetwork {

    private static final SimpleChannel CHANNEL = ChannelBuilder
            .named(ResourceLocation.fromNamespaceAndPath("bandybus_topolib", "gui"))
            .networkProtocolVersion(1)
            .simpleChannel();

    private TopolibSimpleNetwork() {
    }

    public static void init() {
        CHANNEL.messageBuilder(OpenGui.class)
                .encoder((msg, buf) -> {
                    buf.writeInt(msg.x);
                    buf.writeInt(msg.y);
                    buf.writeInt(msg.z);
                })
                .decoder(buf -> new OpenGui(buf.readInt(), buf.readInt(), buf.readInt()))
                .consumerMainThread((msg, ctx) -> {
                    if (ctx.isClientSide()) {
                        com.bandybus.topolib.forge.client.TopolibClientHooks1211.open(msg.x, msg.y, msg.z);
                    }
                })
                .add();
        CHANNEL.messageBuilder(RequestState.class)
                .encoder((msg, buf) -> {
                    buf.writeInt(msg.x);
                    buf.writeInt(msg.y);
                    buf.writeInt(msg.z);
                })
                .decoder(buf -> new RequestState(buf.readInt(), buf.readInt(), buf.readInt()))
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.getSender();
                    if (player == null) {
                        return;
                    }
                    StateSnapshot snapshot = snapshot(player, msg.x, msg.y, msg.z);
                    if (snapshot != null) {
                        CHANNEL.send(snapshot, PacketDistributor.PLAYER.with(player));
                    }
                })
                .add();
        CHANNEL.messageBuilder(StateSnapshot.class)
                .encoder(StateSnapshot::encode)
                .decoder(StateSnapshot::decode)
                .consumerMainThread((msg, ctx) -> {
                    if (ctx.isClientSide()) {
                        com.bandybus.topolib.forge.client.ClientStateCache1211.accept(msg);
                    }
                })
                .add();
        CHANNEL.messageBuilder(SetFilter.class)
                .encoder(SetFilter::encode)
                .decoder(SetFilter::decode)
                .consumerMainThread((msg, ctx) -> {
                    ServerPlayer player = ctx.getSender();
                    if (player == null) {
                        return;
                    }
                    applyFilter(player, msg);
                })
                .add();
        CHANNEL.messageBuilder(Ping.class)
                .encoder((msg, buf) -> {
                    buf.writeInt(msg.x);
                    buf.writeInt(msg.y);
                    buf.writeInt(msg.z);
                })
                .decoder(buf -> new Ping(buf.readInt(), buf.readInt(), buf.readInt()))
                .consumerMainThread((msg, ctx) -> org.apache.logging.log4j.LogManager
                        .getLogger("Topolib1211")
                        .warn("[SELFTEST1211] gui_ping {} {} {}", msg.x, msg.y, msg.z))
                .add();
    }

    public static void openGui(ServerPlayer player, int x, int y, int z) {
        CHANNEL.send(new OpenGui(x, y, z), PacketDistributor.PLAYER.with(player));
    }

    public static void sendState(ServerPlayer player, int x, int y, int z) {
        StateSnapshot snapshot = snapshot(player, x, y, z);
        if (snapshot != null) {
            CHANNEL.send(snapshot, PacketDistributor.PLAYER.with(player));
        }
    }

    public static void requestState(int x, int y, int z) {
        CHANNEL.send(new RequestState(x, y, z), PacketDistributor.SERVER.noArg());
    }

    public static void ping(int x, int y, int z) {
        CHANNEL.send(new Ping(x, y, z), PacketDistributor.SERVER.noArg());
    }

    public static void setFilter(int x, int y, int z, String[] values) {
        CHANNEL.send(new SetFilter(x, y, z, values), PacketDistributor.SERVER.noArg());
    }

    private static StateSnapshot snapshot(ServerPlayer player, int x, int y, int z) {
        if (!(player.level() instanceof ServerLevel level)) {
            return null;
        }
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos pos = TopolibServer.posOf(level, new BlockPos(x, y, z));
        if (!topology.isRegistered(pos)) {
            return null;
        }
        var type = topology.typeAt(pos);
        if (type == null) {
            return null;
        }
        Network network = topology.networkAt(pos);
        NodeFilterSpec filter = topology.nodeFilterSpec(pos);
        StackDirection direction = topology.stackDirectionAt(pos);
        return new StateSnapshot(x, y, z, type.id().toString(),
                network == null ? -1L : network.id().value(),
                network == null ? topology.nodeBuffer(pos) : network.buffer(),
                network == null ? topology.nodeBufferCapacity(pos) : network.capacity(),
                topology.linksFrom(pos).size(),
                direction == null ? "NONE" : direction.name(),
                joinTypes(filter.allowTypes()), joinTypes(filter.denyTypes()),
                joinResources(filter.allowResources()), joinResources(filter.denyResources()),
                joinTypes(filter.allowDimensions()), joinTypes(filter.denyDimensions()),
                joinOwners(filter.allowOwners()), joinOwners(filter.denyOwners()));
    }

    private static void applyFilter(ServerPlayer player, SetFilter message) {
        if (!(player.level() instanceof ServerLevel level)) {
            return;
        }
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos pos = TopolibServer.posOf(level, new BlockPos(message.x, message.y, message.z));
        if (!topology.isRegistered(pos)) {
            return;
        }
        NodeFilterSpec spec = parseFilter(message.values);
        if (spec != null) {
            topology.setNodeFilter(pos, spec);
            org.apache.logging.log4j.LogManager.getLogger("Topolib1211").warn(
                    "[SELFTEST1211] filter_set {} allowTypes={} denyTypes={}", pos,
                    spec.allowTypes(), spec.denyTypes());
            sendState(player, message.x, message.y, message.z);
        }
    }

    static String joinTypes(java.util.Set<TypeId> values) {
        StringBuilder builder = new StringBuilder();
        for (TypeId value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    static String joinResources(java.util.Set<ResourceKey> values) {
        StringBuilder builder = new StringBuilder();
        for (ResourceKey value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    static String joinOwners(java.util.Set<UUID> values) {
        StringBuilder builder = new StringBuilder();
        for (UUID value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static NodeFilterSpec parseFilter(String[] values) {
        try {
            NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
            addTypes(builder, values[0], true);
            addTypes(builder, values[1], false);
            addResources(builder, values[2], true);
            addResources(builder, values[3], false);
            addTypes(builder, values[4], true);
            addTypes(builder, values[5], false);
            // 维度用 TypeId 表示；owner 用 UUID
            addOwners(builder, values[6], true);
            addOwners(builder, values[7], false);
            return builder.build();
        } catch (RuntimeException exception) {
            org.apache.logging.log4j.LogManager.getLogger("Topolib1211")
                    .warn("[SELFTEST1211] filter_invalid", exception);
            return null;
        }
    }

    private static void addTypes(NodeFilterSpec.Builder builder, String text, boolean allow) {
        for (String part : split(text)) {
            TypeId id = TypeId.parse(part);
            if (allow) {
                builder.allowType(id);
            } else {
                builder.denyType(id);
            }
        }
    }

    private static void addResources(NodeFilterSpec.Builder builder, String text, boolean allow) {
        for (String part : split(text)) {
            int colon = part.indexOf(':');
            if (colon <= 0 || colon == part.length() - 1) {
                throw new IllegalArgumentException("bad resource: " + part);
            }
            ResourceKey key = ResourceKey.of(part.substring(0, colon), part.substring(colon + 1));
            if (allow) {
                builder.allowResource(key);
            } else {
                builder.denyResource(key);
            }
        }
    }

    private static void addOwners(NodeFilterSpec.Builder builder, String text, boolean allow) {
        for (String part : split(text)) {
            UUID owner = UUID.fromString(part);
            if (allow) {
                builder.allowOwner(owner);
            } else {
                builder.denyOwner(owner);
            }
        }
    }

    private static java.util.List<String> split(String text) {
        java.util.List<String> result = new java.util.ArrayList<String>();
        if (text == null || text.trim().isEmpty()) {
            return result;
        }
        for (String part : text.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
    }

    public record OpenGui(int x, int y, int z) {
    }

    public record RequestState(int x, int y, int z) {
    }

    public record Ping(int x, int y, int z) {
    }

    public record SetFilter(int x, int y, int z, String[] values) {
        static void encode(SetFilter message, FriendlyByteBuf buffer) {
            buffer.writeInt(message.x);
            buffer.writeInt(message.y);
            buffer.writeInt(message.z);
            for (String value : message.values) {
                buffer.writeUtf(value == null ? "" : value, 2048);
            }
        }

        static SetFilter decode(FriendlyByteBuf buffer) {
            int x = buffer.readInt();
            int y = buffer.readInt();
            int z = buffer.readInt();
            String[] values = new String[8];
            for (int i = 0; i < values.length; i++) {
                values[i] = buffer.readUtf(2048);
            }
            return new SetFilter(x, y, z, values);
        }
    }

    public record StateSnapshot(int x, int y, int z, String typeId,
                                long networkId, long buffer, long capacity, int links,
                                String stackDirection,
                                String allowTypes, String denyTypes,
                                String allowResources, String denyResources,
                                String allowDimensions, String denyDimensions,
                                String allowOwners, String denyOwners) {

        static void encode(StateSnapshot message, FriendlyByteBuf buffer) {
            buffer.writeInt(message.x);
            buffer.writeInt(message.y);
            buffer.writeInt(message.z);
            buffer.writeUtf(message.typeId, 256);
            buffer.writeLong(message.networkId);
            buffer.writeVarLong(message.buffer);
            buffer.writeVarLong(message.capacity);
            buffer.writeVarInt(message.links);
            buffer.writeUtf(message.stackDirection, 32);
            buffer.writeUtf(message.allowTypes, 2048);
            buffer.writeUtf(message.denyTypes, 2048);
            buffer.writeUtf(message.allowResources, 2048);
            buffer.writeUtf(message.denyResources, 2048);
            buffer.writeUtf(message.allowDimensions, 2048);
            buffer.writeUtf(message.denyDimensions, 2048);
            buffer.writeUtf(message.allowOwners, 2048);
            buffer.writeUtf(message.denyOwners, 2048);
        }

        static StateSnapshot decode(FriendlyByteBuf buffer) {
            return new StateSnapshot(buffer.readInt(), buffer.readInt(), buffer.readInt(),
                    buffer.readUtf(256), buffer.readLong(),
                    buffer.readVarLong(), buffer.readVarLong(), buffer.readVarInt(),
                    buffer.readUtf(32),
                    buffer.readUtf(2048), buffer.readUtf(2048),
                    buffer.readUtf(2048), buffer.readUtf(2048),
                    buffer.readUtf(2048), buffer.readUtf(2048),
                    buffer.readUtf(2048), buffer.readUtf(2048));
        }
    }
}
