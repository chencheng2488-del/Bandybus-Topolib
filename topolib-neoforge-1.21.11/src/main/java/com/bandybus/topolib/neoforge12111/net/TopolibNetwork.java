package com.bandybus.topolib.neoforge12111.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge12111.TopolibServer;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Set;

/** 1.21.1 payload 注册与两端处理。 */
public final class TopolibNetwork {

    private TopolibNetwork() {
    }

    public static void register(IEventBus modBus) {
        modBus.addListener(TopolibNetwork::registerPayloads);
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("1");
        registrar.playToServer(TopolibPayloads.RequestState.TYPE,
                TopolibPayloads.RequestState.CODEC, TopolibNetwork::handleRequest);
        registrar.playToServer(TopolibPayloads.SetFilter.TYPE,
                TopolibPayloads.SetFilter.CODEC, TopolibNetwork::handleSetFilter);
        registrar.playToClient(TopolibPayloads.State.TYPE,
                TopolibPayloads.State.CODEC, TopolibNetwork::handleState);
        registrar.playToClient(TopolibPayloads.OpenGui.TYPE,
                TopolibPayloads.OpenGui.CODEC, TopolibNetwork::handleOpen);
    }

    /** 服务端主动打开界面。 */
    public static void openGui(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        PacketDistributor.sendToPlayer(player, new TopolibPayloads.OpenGui(pos));
    }

    /** 服务端状态变化后主动推一份最新状态，界面不用等下一次请求。 */
    public static void pushState(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        TopolibPayloads.State state = stateOf(player, pos);
        if (state != null) {
            PacketDistributor.sendToPlayer(player, state);
        }
    }

    private static void handleRequest(TopolibPayloads.RequestState payload,
                                      net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            TopolibPayloads.State state = stateOf(player, payload.pos());
            if (state != null) {
                context.reply(state);
            }
        });
    }

    private static void handleSetFilter(TopolibPayloads.SetFilter payload,
                                        net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            Topology topology = TopolibServer.topology(player.level().getServer());
            NodePos node = TopolibServer.posOf(player.level(), payload.pos());
            if (!topology.isRegistered(node)) {
                return;
            }
            topology.setNodeFilter(node, toSpec(payload.filter()));
            context.reply(stateOf(player, payload.pos()));
        });
    }

    private static void handleState(TopolibPayloads.State payload,
                                    net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> com.bandybus.topolib.neoforge12111.client.TopolibClientHooks.accept(payload));
    }

    private static void handleOpen(TopolibPayloads.OpenGui payload,
                                   net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> com.bandybus.topolib.neoforge12111.client.TopolibClientHooks.open(payload.pos()));
    }

    public static TopolibPayloads.State stateOf(ServerPlayer player, net.minecraft.core.BlockPos pos) {
        Topology topology = TopolibServer.topology(player.level().getServer());
        NodePos node = TopolibServer.posOf(player.level(), pos);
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

    private static String joinOwners(Set<java.util.UUID> values) {        StringBuilder builder = new StringBuilder();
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
