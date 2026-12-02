package com.bandybus.topolib.fabric.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.fabric.TopolibFabricServer;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import com.bandybus.topolib.fabric.FabricTestNodes;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.UUID;

/** Fabric 1.19.2 的 legacy channel 网络。 */
public final class FabricNetwork {

    public static final ResourceLocation CHANNEL =
            new ResourceLocation("bandybus_topolib", "main");

    private FabricNetwork() {
    }

    public static void registerServer() {
        if (Boolean.getBoolean("topolib.autotest1182")) {
            ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> server.execute(() -> {
                BlockPos pos = FabricTestNodes.create(handler.player);
                sendOpenGui(handler.player, pos);
                System.out.println("[Topolib] linker_test=" + FabricTestNodes.verifyLinker(handler.player, pos));
            }));
        }
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL,
                (server, player, handler, buf, responseSender) -> {
                    String kind = buf.readUtf();
                    if ("request".equals(kind)) {
                        BlockPos pos = buf.readBlockPos();
                        server.execute(() -> sendState(player, pos));
                    } else if ("filter".equals(kind)) {
                        BlockPos pos = buf.readBlockPos();
                        FilterData filter = FilterData.read(buf);
                        server.execute(() -> applyFilter(player, pos, filter));
                    }
                });
    }

    public static void sendOpenGui(ServerPlayer player, BlockPos pos) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf("open");
        buf.writeBlockPos(pos);
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    private static void sendState(ServerPlayer player, BlockPos pos) {
        State state = stateOf(player, pos);
        if (state == null) {
            return;
        }
        FriendlyByteBuf buf = PacketByteBufs.create();
        buf.writeUtf("state");
        state.write(buf);
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    private static void applyFilter(ServerPlayer player, BlockPos pos, FilterData data) {
        Topology topology = TopolibFabricServer.topology(player.getServer());
        NodePos node = TopolibFabricServer.posOf(player.getLevel(), pos);
        if (!topology.isRegistered(node)) {
            return;
        }
        topology.setNodeFilter(node, data.toSpec());
        sendState(player, pos);
    }

    private static State stateOf(ServerPlayer player, BlockPos pos) {
        Topology topology = TopolibFabricServer.topology(player.getServer());
        NodePos node = TopolibFabricServer.posOf(player.getLevel(), pos);
        if (!topology.isRegistered(node)) {
            return null;
        }
        NodeType type = topology.typeAt(node);
        Network network = topology.networkAt(node);
        return new State(pos,
                type == null ? "unknown" : type.id().toString(),
                network == null ? -1L : network.id().value(),
                topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                topology.linksFrom(node).size(),
                FilterData.from(topology.nodeFilterSpec(node)));
    }

    public record FilterData(String allowTypes, String denyTypes,
                             String allowResources, String denyResources,
                             String allowDimensions, String denyDimensions,
                             String allowOwners, String denyOwners) {

        public static FilterData from(NodeFilterSpec spec) {
            return new FilterData(join(spec.allowTypes()), join(spec.denyTypes()),
                    joinResources(spec.allowResources()), joinResources(spec.denyResources()),
                    join(spec.allowDimensions()), join(spec.denyDimensions()),
                    joinOwners(spec.allowOwners()), joinOwners(spec.denyOwners()));
        }

        public static FilterData empty() {
            return new FilterData("", "", "", "", "", "", "", "");
        }

        public static FilterData read(FriendlyByteBuf buf) {
            return new FilterData(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf());
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeUtf(allowTypes);
            buf.writeUtf(denyTypes);
            buf.writeUtf(allowResources);
            buf.writeUtf(denyResources);
            buf.writeUtf(allowDimensions);
            buf.writeUtf(denyDimensions);
            buf.writeUtf(allowOwners);
            buf.writeUtf(denyOwners);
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

    public record State(BlockPos pos, String typeId, long network, long buffer,
                        long capacity, int links, FilterData filter) {
        public static State read(FriendlyByteBuf buf) {
            return new State(buf.readBlockPos(), buf.readUtf(), buf.readLong(),
                    buf.readLong(), buf.readLong(), buf.readVarInt(), FilterData.read(buf));
        }

        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUtf(typeId);
            buf.writeLong(network);
            buf.writeLong(buffer);
            buf.writeLong(capacity);
            buf.writeVarInt(links);
            filter.write(buf);
        }
    }

    private static String join(Set<TypeId> values) {
        StringBuilder builder = new StringBuilder();
        for (TypeId value : values) {
            if (builder.length() > 0) builder.append(',');
            builder.append(value);
        }
        return builder.toString();
    }

    private static String joinResources(Set<ResourceKey> values) {
        StringBuilder builder = new StringBuilder();
        for (ResourceKey value : values) {
            if (builder.length() > 0) builder.append(',');
            builder.append(value);
        }
        return builder.toString();
    }

    private static String joinOwners(Set<UUID> values) {
        StringBuilder builder = new StringBuilder();
        for (UUID value : values) {
            if (builder.length() > 0) builder.append(',');
            builder.append(value);
        }
        return builder.toString();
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
}
