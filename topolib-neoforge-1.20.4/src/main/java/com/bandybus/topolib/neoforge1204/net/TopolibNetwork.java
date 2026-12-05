package com.bandybus.topolib.neoforge1204.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge1204.TopolibServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlerEvent;
import net.neoforged.neoforge.network.handling.PlayPayloadContext;
import net.neoforged.neoforge.network.registration.IPayloadRegistrar;

import java.util.Set;

/** NeoForge 1.20.4 payload 注册与两端处理。 */
public final class TopolibNetwork {

    private TopolibNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(TopolibNetwork::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlerEvent event) {
        IPayloadRegistrar registrar = event.registrar("bandybus_topolib");
        registrar.play(TopolibPayloads.REQUEST_STATE, TopolibPayloads.RequestState::read,
                (payload, context) -> context.workHandler().execute(
                        () -> handleRequest(payload, context)));
        registrar.play(TopolibPayloads.SET_FILTER, TopolibPayloads.SetFilter::read,
                (payload, context) -> context.workHandler().execute(
                        () -> handleSetFilter(payload, context)));
        registrar.play(TopolibPayloads.STATE, TopolibPayloads.State::read,
                (payload, context) -> context.workHandler().execute(
                        () -> handleState(payload)));
        registrar.play(TopolibPayloads.OPEN_GUI, TopolibPayloads.OpenGui::read,
                (payload, context) -> context.workHandler().execute(
                        () -> handleOpen(payload)));
    }

    private static void handleRequest(TopolibPayloads.RequestState payload, PlayPayloadContext context) {
        if (!(context.player().orElse(null) instanceof ServerPlayer player)) {
            return;
        }
        TopolibPayloads.State state = stateOf(player, payload.pos());
        if (state != null) {
            context.replyHandler().send(state);
        }
    }

    private static void handleSetFilter(TopolibPayloads.SetFilter payload, PlayPayloadContext context) {
        if (!(context.player().orElse(null) instanceof ServerPlayer player)) {
            return;
        }
        Topology topology = TopolibServer.topology(player.server);
        NodePos node = TopolibServer.posOf(player.serverLevel(), payload.pos());
        if (!topology.isRegistered(node)) {
            return;
        }
        topology.setNodeFilter(node, toSpec(payload.filter()));
        context.replyHandler().send(stateOf(player, payload.pos()));
    }

    private static void handleState(TopolibPayloads.State payload) {
        com.bandybus.topolib.neoforge1204.client.TopolibClientHooks.accept(payload);
    }

    private static void handleOpen(TopolibPayloads.OpenGui payload) {
        com.bandybus.topolib.neoforge1204.client.TopolibClientHooks.open(payload.pos());
    }

    /** 服务端主动打开界面。 */
    public static void openGui(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        PacketDistributor.PLAYER.with(player).send(new TopolibPayloads.OpenGui(pos));
    }

    /** 服务端状态变化后主动推一份最新状态，界面不用等下一次请求。 */
    public static void pushState(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        TopolibPayloads.State state = stateOf(player, pos);
        if (state != null) {
            PacketDistributor.PLAYER.with(player).send(state);
        }
    }

    public static TopolibPayloads.State stateOf(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        Topology topology = TopolibServer.topology(player.server);
        NodePos node = TopolibServer.posOf(player.serverLevel(), pos);
        if (!topology.isRegistered(node)) {
            return null;
        }
        NodeType type = topology.typeAt(node);
        Network network = topology.networkAt(node);
        NodeFilterSpec filter = topology.nodeFilterSpec(node);
        com.bandybus.topolib.api.StackDirection direction = topology.stackDirectionAt(node);
        return new TopolibPayloads.State(pos, type == null ? "unknown" : type.id().toString(),
                network == null ? -1L : network.id().value(),
                topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                topology.linksFrom(node).size(),
                direction == null ? "NONE" : direction.name(),
                fromSpec(filter));
    }

    private static TopolibPayloads.FilterData fromSpec(NodeFilterSpec spec) {
        return new TopolibPayloads.FilterData(
                join(spec.allowTypes()), join(spec.denyTypes()),
                joinResources(spec.allowResources()), joinResources(spec.denyResources()),
                join(spec.allowDimensions()), join(spec.denyDimensions()),
                joinOwners(spec.allowOwners()), joinOwners(spec.denyOwners()));
    }

    private static String join(Set<TypeId> values) {
        StringBuilder builder = new StringBuilder();
        for (TypeId value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static String joinResources(Set<com.bandybus.topolib.api.ResourceKey> values) {
        StringBuilder builder = new StringBuilder();
        for (com.bandybus.topolib.api.ResourceKey value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static String joinOwners(Set<java.util.UUID> values) {
        StringBuilder builder = new StringBuilder();
        for (java.util.UUID value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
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
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        String[] parts = text.split(",");
        TypeId[] values = new TypeId[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = TypeId.parse(parts[i].trim());
        }
        consumer.accept(values);
    }

    private static void parseResources(String text,
                                       java.util.function.Consumer<com.bandybus.topolib.api.ResourceKey[]> consumer) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        String[] parts = text.split(",");
        com.bandybus.topolib.api.ResourceKey[] values =
                new com.bandybus.topolib.api.ResourceKey[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = com.bandybus.topolib.api.ResourceKey.of(TypeId.parse(parts[i].trim()));
        }
        consumer.accept(values);
    }

    private static void parseOwners(String text, java.util.function.Consumer<java.util.UUID[]> consumer) {
        if (text == null || text.trim().isEmpty()) {
            return;
        }
        String[] parts = text.split(",");
        java.util.UUID[] values = new java.util.UUID[parts.length];
        for (int i = 0; i < parts.length; i++) {
            values[i] = java.util.UUID.fromString(parts[i].trim());
        }
        consumer.accept(values);
    }
}
