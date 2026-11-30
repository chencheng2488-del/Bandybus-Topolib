package com.bandybus.topolib.fabric.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.fabric.TopolibFabricServer;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.Set;
import java.util.UUID;

/** Fabric 1.21.1 的 payload 注册与服务端处理。 */
public final class FabricNetwork {

    private FabricNetwork() {
    }

    public static void registerServer() {
        PayloadTypeRegistry.playC2S().register(TopolibPayloads.RequestState.TYPE,
                TopolibPayloads.RequestState.CODEC);
        PayloadTypeRegistry.playC2S().register(TopolibPayloads.SetFilter.TYPE,
                TopolibPayloads.SetFilter.CODEC);
        PayloadTypeRegistry.playS2C().register(TopolibPayloads.State.TYPE,
                TopolibPayloads.State.CODEC);
        PayloadTypeRegistry.playS2C().register(TopolibPayloads.OpenGui.TYPE,
                TopolibPayloads.OpenGui.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(TopolibPayloads.RequestState.TYPE,
                (payload, context) -> context.server().execute(() -> {
                    TopolibPayloads.State state = stateOf(context.player(), payload.pos());
                    if (state != null) {
                        ServerPlayNetworking.send(context.player(), state);
                    }
                }));
        ServerPlayNetworking.registerGlobalReceiver(TopolibPayloads.SetFilter.TYPE,
                (payload, context) -> context.server().execute(() -> {
                    ServerPlayer player = context.player();
                    Topology topology = TopolibFabricServer.topology(player.server);
                    NodePos node = TopolibFabricServer.posOf(player.serverLevel(), payload.pos());
                    if (!topology.isRegistered(node)) {
                        return;
                    }
                    topology.setNodeFilter(node, toSpec(payload.filter()));
                    TopolibPayloads.State state = stateOf(player, payload.pos());
                    if (state != null) {
                        ServerPlayNetworking.send(player, state);
                    }
                }));
    }

    public static void sendOpenGui(ServerPlayer player, BlockPos pos) {
        ServerPlayNetworking.send(player, new TopolibPayloads.OpenGui(pos));
    }

    public static TopolibPayloads.State stateOf(ServerPlayer player, BlockPos pos) {
        Topology topology = TopolibFabricServer.topology(player.server);
        NodePos node = TopolibFabricServer.posOf(player.serverLevel(), pos);
        if (!topology.isRegistered(node)) {
            return null;
        }
        NodeType type = topology.typeAt(node);
        Network network = topology.networkAt(node);
        return new TopolibPayloads.State(pos,
                type == null ? "unknown" : type.id().toString(),
                network == null ? -1L : network.id().value(),
                topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                topology.linksFrom(node).size(), fromSpec(topology.nodeFilterSpec(node)));
    }

    private static TopolibPayloads.FilterData fromSpec(NodeFilterSpec spec) {
        return new TopolibPayloads.FilterData(join(spec.allowTypes()), join(spec.denyTypes()),
                joinResources(spec.allowResources()), joinResources(spec.denyResources()),
                join(spec.allowDimensions()), join(spec.denyDimensions()),
                joinOwners(spec.allowOwners()), joinOwners(spec.denyOwners()));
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

    private static NodeFilterSpec toSpec(TopolibPayloads.FilterData data) {
        NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
        parseTypes(data.allowTypes(), builder::allowType);
        parseTypes(data.denyTypes(), builder::denyType);
        parseTypes(data.allowDimensions(), builder::allowDimension);
        parseTypes(data.denyDimensions(), builder::denyDimension);
        parseResources(data.allowResources(), builder::allowResource);
        parseResources(data.denyResources(), builder::denyResource);
        parseOwners(data.allowOwners(), builder::allowOwner);
        parseOwners(data.denyOwners(), builder::denyOwner);
        return builder.build();
    }

    private static void parseTypes(String text, java.util.function.Consumer<TypeId[]> consumer) {
        if (text == null || text.trim().isEmpty()) return;
        String[] parts = text.split(",");
        TypeId[] values = new TypeId[parts.length];
        for (int i = 0; i < parts.length; i++) values[i] = TypeId.parse(parts[i].trim());
        consumer.accept(values);
    }

    private static void parseResources(String text,
                                       java.util.function.Consumer<ResourceKey[]> consumer) {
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
