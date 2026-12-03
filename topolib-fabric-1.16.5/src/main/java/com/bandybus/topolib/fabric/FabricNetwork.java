package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

import java.util.Set;
import java.util.UUID;

/** Fabric 1.16.5 的 legacy channel 网络。 */
public final class FabricNetwork {

    public static final Identifier CHANNEL = new Identifier("bandybus_topolib", "main");

    private FabricNetwork() {
    }

    public static void registerServer() {
        ServerPlayNetworking.registerGlobalReceiver(CHANNEL,
                (server, player, handler, buf, sender) -> {
                    String kind = buf.readString(256);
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

    public static void sendOpen(ServerPlayerEntity player, BlockPos pos) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString("open", 256);
        buf.writeBlockPos(pos);
        ServerPlayNetworking.send(player, CHANNEL, buf);
        sendState(player, pos);
    }

    private static void sendState(ServerPlayerEntity player, BlockPos pos) {
        State state = stateOf(player, pos);
        if (state == null) return;
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString("state", 256);
        state.write(buf);
        ServerPlayNetworking.send(player, CHANNEL, buf);
    }

    private static void applyFilter(ServerPlayerEntity player, BlockPos pos, FilterData data) {
        Topology topology = TopolibFabricServer.topology(player.getServer());
        NodePos node = TopolibFabricServer.posOf(player.getServerWorld(), pos);
        if (!topology.isRegistered(node)) return;
        topology.setNodeFilter(node, data.toSpec());
        sendState(player, pos);
    }

    private static State stateOf(ServerPlayerEntity player, BlockPos pos) {
        Topology topology = TopolibFabricServer.topology(player.getServer());
        NodePos node = TopolibFabricServer.posOf(player.getServerWorld(), pos);
        if (!topology.isRegistered(node)) return null;
        NodeType type = topology.typeAt(node);
        Network network = topology.networkAt(node);
        return new State(pos,
                type == null ? "unknown" : type.id().toString(),
                network == null ? -1L : network.id().value(),
                topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                topology.linksFrom(node).size(), FilterData.from(topology.nodeFilterSpec(node)));
    }

    public static final class FilterData {
        public final String allowTypes, denyTypes, allowResources, denyResources;
        public final String allowDimensions, denyDimensions, allowOwners, denyOwners;

        public FilterData(String allowTypes, String denyTypes, String allowResources, String denyResources,
                   String allowDimensions, String denyDimensions, String allowOwners, String denyOwners) {
            this.allowTypes = allowTypes;
            this.denyTypes = denyTypes;
            this.allowResources = allowResources;
            this.denyResources = denyResources;
            this.allowDimensions = allowDimensions;
            this.denyDimensions = denyDimensions;
            this.allowOwners = allowOwners;
            this.denyOwners = denyOwners;
        }

        public static FilterData read(PacketByteBuf buf) {
            return new FilterData(buf.readString(256), buf.readString(256), buf.readString(256), buf.readString(256),
                    buf.readString(256), buf.readString(256), buf.readString(256), buf.readString(256));
        }

        public void write(PacketByteBuf buf) {
            buf.writeString(allowTypes, 256); buf.writeString(denyTypes, 256);
            buf.writeString(allowResources, 256); buf.writeString(denyResources, 256);
            buf.writeString(allowDimensions, 256); buf.writeString(denyDimensions, 256);
            buf.writeString(allowOwners, 256); buf.writeString(denyOwners, 256);
        }

        static FilterData from(NodeFilterSpec spec) {
            return new FilterData(join(spec.allowTypes()), join(spec.denyTypes()),
                    joinResources(spec.allowResources()), joinResources(spec.denyResources()),
                    join(spec.allowDimensions()), join(spec.denyDimensions()),
                    joinOwners(spec.allowOwners()), joinOwners(spec.denyOwners()));
        }

        NodeFilterSpec toSpec() {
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

    public static final class State {
        public final BlockPos pos;
        public final String typeId;
        public final long network, buffer, capacity;
        public final int links;
        public final FilterData filter;

        State(BlockPos pos, String typeId, long network, long buffer, long capacity,
              int links, FilterData filter) {
            this.pos = pos; this.typeId = typeId; this.network = network;
            this.buffer = buffer; this.capacity = capacity; this.links = links; this.filter = filter;
        }

        public static State read(PacketByteBuf buf) {
            return new State(buf.readBlockPos(), buf.readString(256), buf.readLong(), buf.readLong(),
                    buf.readLong(), buf.readVarInt(), FilterData.read(buf));
        }

        public void write(PacketByteBuf buf) {
            buf.writeBlockPos(pos); buf.writeString(typeId, 256);
            buf.writeLong(network); buf.writeLong(buffer); buf.writeLong(capacity);
            buf.writeVarInt(links); filter.write(buf);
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
    private static void parseTypes(String text, java.util.function.Consumer<TypeId[]> c) {
        if (text == null || text.trim().isEmpty()) return;
        String[] p = text.split(","); TypeId[] v = new TypeId[p.length];
        for (int i = 0; i < p.length; i++) v[i] = TypeId.parse(p[i].trim());
        c.accept(v);
    }
    private static void parseResources(String text, java.util.function.Consumer<ResourceKey[]> c) {
        if (text == null || text.trim().isEmpty()) return;
        String[] p = text.split(","); ResourceKey[] v = new ResourceKey[p.length];
        for (int i = 0; i < p.length; i++) v[i] = ResourceKey.of(TypeId.parse(p[i].trim()));
        c.accept(v);
    }
    private static void parseOwners(String text, java.util.function.Consumer<UUID[]> c) {
        if (text == null || text.trim().isEmpty()) return;
        String[] p = text.split(","); UUID[] v = new UUID[p.length];
        for (int i = 0; i < p.length; i++) v[i] = UUID.fromString(p[i].trim());
        c.accept(v);
    }
}
