package com.bandybus.topolib.neoforge.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge.TopolibServer;
import net.minecraft.server.level.ServerPlayer;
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
            Topology topology = TopolibServer.topology(player.server);
            NodePos node = TopolibServer.posOf(player.serverLevel(), payload.pos());
            if (!topology.isRegistered(node)) {
                return;
            }
            topology.setNodeFilter(node, toSpec(payload.filter()));
            context.reply(stateOf(player, payload.pos()));
        });
    }

    private static void handleState(TopolibPayloads.State payload,
                                    net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> com.bandybus.topolib.neoforge.client.TopolibClientHooks.accept(payload));
    }

    private static void handleOpen(TopolibPayloads.OpenGui payload,
                                   net.neoforged.neoforge.network.handling.IPayloadContext context) {
        context.enqueueWork(() -> com.bandybus.topolib.neoforge.client.TopolibClientHooks.open(payload.pos()));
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
        return new TopolibPayloads.State(pos, type == null ? "unknown" : type.id().toString(),
                network == null ? -1L : network.id().value(),
                topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                topology.linksFrom(node).size(), fromSpec(filter));
    }

    private static TopolibPayloads.FilterData fromSpec(NodeFilterSpec spec) {
        return new TopolibPayloads.FilterData(
                join(spec.allowTypes()), join(spec.denyTypes()),
                "", "", "", "", "", "");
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

    private static NodeFilterSpec toSpec(TopolibPayloads.FilterData data) {
        NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
        parseTypes(data.allowTypes(), builder::allowType);
        parseTypes(data.denyTypes(), builder::denyType);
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
}
