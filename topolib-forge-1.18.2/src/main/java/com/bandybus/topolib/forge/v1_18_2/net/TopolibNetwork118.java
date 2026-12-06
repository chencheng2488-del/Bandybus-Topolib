package com.bandybus.topolib.forge.v1_18_2.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.v1_18_2.TopolibServer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/** Forge 1.19.2 最小网络协议。 */
public final class TopolibNetwork118 {

    public static final String PROTOCOL = "1";
    public static final ResourceLocation CHANNEL_ID =
            new ResourceLocation("bandybus_topolib", "main");

    private static SimpleChannel channel;

    private TopolibNetwork118() {
    }

    public static SimpleChannel channel() {
        return channel;
    }

    public static void register() {
        channel = NetworkRegistry.newSimpleChannel(CHANNEL_ID,
                () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);
        channel.registerMessage(0, Request.class, Request::encode, Request::decode, Request::handle);
        channel.registerMessage(1, Filter.class, Filter::encode, Filter::decode, Filter::handle);
        channel.registerMessage(2, State.class, State::encode, State::decode, State::handle);
        channel.registerMessage(3, Open.class, Open::encode, Open::decode, Open::handle);
    }

    public static void sendOpen(ServerPlayer player, BlockPos pos) {
        channel.send(PacketDistributor.PLAYER.with(() -> player), new Open(pos));
    }

    public record Request(BlockPos pos) {
        static void encode(Request value, FriendlyByteBuf buf) { buf.writeBlockPos(value.pos); }
        static Request decode(FriendlyByteBuf buf) { return new Request(buf.readBlockPos()); }
        static void handle(Request value, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player == null) { context.setPacketHandled(true); return; }
            context.enqueueWork(() -> sendState(player, value.pos));
            context.setPacketHandled(true);
        }
    }

    public record Filter(BlockPos pos, FilterData filter) {
        static void encode(Filter value, FriendlyByteBuf buf) {
            buf.writeBlockPos(value.pos); value.filter.write(buf);
        }
        static Filter decode(FriendlyByteBuf buf) {
            return new Filter(buf.readBlockPos(), FilterData.read(buf));
        }
        static void handle(Filter value, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player == null) { context.setPacketHandled(true); return; }
            context.enqueueWork(() -> {
                Topology topology = TopolibServer.topology(player.getServer());
                NodePos node = TopolibServer.posOf(player.getLevel(), value.pos);
                if (topology.isRegistered(node)) {
                    topology.setNodeFilter(node, value.filter.toSpec());
                    sendState(player, value.pos);
                }
            });
            context.setPacketHandled(true);
        }
    }

    public record State(BlockPos pos, String typeId, long network, long buffer,
                        long capacity, int links, String stackDirection, FilterData filter) {
        static void encode(State value, FriendlyByteBuf buf) {
            buf.writeBlockPos(value.pos); buf.writeUtf(value.typeId);
            buf.writeLong(value.network); buf.writeLong(value.buffer); buf.writeLong(value.capacity);
            buf.writeVarInt(value.links); buf.writeUtf(value.stackDirection); value.filter.write(buf);
        }
        static State decode(FriendlyByteBuf buf) {
            return new State(buf.readBlockPos(), buf.readUtf(), buf.readLong(), buf.readLong(),
                    buf.readLong(), buf.readVarInt(), buf.readUtf(), FilterData.read(buf));
        }
        static void handle(State value, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.bandybus.topolib.forge.v1_18_2.client.TopolibClientState.accept(value)));
            context.setPacketHandled(true);
        }
    }

    public record Open(BlockPos pos) {
        static void encode(Open value, FriendlyByteBuf buf) { buf.writeBlockPos(value.pos); }
        static Open decode(FriendlyByteBuf buf) { return new Open(buf.readBlockPos()); }
        static void handle(Open value, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> com.bandybus.topolib.forge.v1_18_2.client.TopolibClientState.open(value.pos)));
            context.setPacketHandled(true);
        }
    }

    public record FilterData(String allowTypes, String denyTypes,
                             String allowResources, String denyResources,
                             String allowDimensions, String denyDimensions,
                             String allowOwners, String denyOwners) {
        public static FilterData empty() { return new FilterData("", "", "", "", "", "", "", ""); }

        public static FilterData read(FriendlyByteBuf buf) {
            return new FilterData(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf());
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(allowTypes); buf.writeUtf(denyTypes);
            buf.writeUtf(allowResources); buf.writeUtf(denyResources);
            buf.writeUtf(allowDimensions); buf.writeUtf(denyDimensions);
            buf.writeUtf(allowOwners); buf.writeUtf(denyOwners);
        }

        public NodeFilterSpec toSpec() {
            NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
            parseTypes(allowTypes, builder::allowType);
            parseTypes(denyTypes, builder::denyType);
            parseTypes(allowDimensions, builder::allowDimension);
            parseTypes(denyDimensions, builder::denyDimension);
            parseResources(allowResources, builder::allowResource);
            parseResources(denyResources, builder::denyResource);
            parseOwners(allowOwners, builder::allowOwner);
            parseOwners(denyOwners, builder::denyOwner);
            return builder.build();
        }
    }

    /** 服务端状态变化后主动推一份最新状态；界面不用等下一次请求。 */
    public static void sendState(ServerPlayer player, BlockPos pos) {
        Topology topology = TopolibServer.topology(player.getServer());
        NodePos node = TopolibServer.posOf(player.getLevel(), pos);
        if (!topology.isRegistered(node)) return;
        NodeType type = topology.typeAt(node);
        Network network = topology.networkAt(node);
        FilterData filter = FilterDataHelper.of(topology.nodeFilterSpec(node));
        com.bandybus.topolib.api.StackDirection direction = topology.stackDirectionAt(node);
        channel.send(PacketDistributor.PLAYER.with(() -> player),
                new State(pos, type == null ? "unknown" : type.id().toString(),
                        network == null ? -1L : network.id().value(),
                        topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                        topology.linksFrom(node).size(),
                        direction == null ? "NONE" : direction.name(), filter));
    }

    private static void parseTypes(String text, java.util.function.Consumer<TypeId[]> consumer) {
        if (text == null || text.trim().isEmpty()) return;
        String[] parts = text.split(",");
        TypeId[] values = new TypeId[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = TypeId.parse(parts[i].trim());
        consumer.accept(values);
    }

    private static void parseResources(String text, java.util.function.Consumer<ResourceKey[]> consumer) {
        if (text == null || text.trim().isEmpty()) return;
        String[] parts = text.split(",");
        ResourceKey[] values = new ResourceKey[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = ResourceKey.of(TypeId.parse(parts[i].trim()));
        consumer.accept(values);
    }

    private static void parseOwners(String text, java.util.function.Consumer<UUID[]> consumer) {
        if (text == null || text.trim().isEmpty()) return;
        String[] parts = text.split(",");
        UUID[] values = new UUID[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = UUID.fromString(parts[i].trim());
        consumer.accept(values);
    }

    private static final class FilterDataHelper {
        static FilterData of(NodeFilterSpec spec) {
            return new FilterData(join(spec.allowTypes()), join(spec.denyTypes()),
                    joinResources(spec.allowResources()), joinResources(spec.denyResources()),
                    join(spec.allowDimensions()), join(spec.denyDimensions()),
                    joinOwners(spec.allowOwners()), joinOwners(spec.denyOwners()));
        }
    }

    private static String join(Set<TypeId> values) {
        StringBuilder b = new StringBuilder();
        for (TypeId v : values) { if (b.length() > 0) b.append(','); b.append(v); }
        return b.toString();
    }
    private static String joinResources(Set<ResourceKey> values) {
        StringBuilder b = new StringBuilder();
        for (ResourceKey v : values) { if (b.length() > 0) b.append(','); b.append(v); }
        return b.toString();
    }
    private static String joinOwners(Set<UUID> values) {
        StringBuilder b = new StringBuilder();
        for (UUID v : values) { if (b.length() > 0) b.append(','); b.append(v); }
        return b.toString();
    }
}
