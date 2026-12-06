package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import net.minecraft.entity.player.ServerPlayerEntity;
import net.minecraft.network.PacketBuffer;
import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.network.NetworkEvent;
import net.minecraftforge.fml.network.NetworkRegistry;
import net.minecraftforge.fml.network.PacketDistributor;
import com.bandybus.topolib.forge.v1_16_5.client.TopolibClient;
import net.minecraftforge.fml.network.simple.SimpleChannel;
import net.minecraftforge.api.distmarker.Dist;

import java.util.function.Supplier;

/** 1.16.5 同步网络。 */
public final class TopolibNetwork {

    private static final String VERSION = "1";
    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(TopolibMod.MOD_ID, "main"),
            () -> VERSION, VERSION::equals, VERSION::equals);

    private TopolibNetwork() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(id++, RequestState.class,
                RequestState::encode, RequestState::decode, RequestState::handle);
        CHANNEL.registerMessage(id++, FilterData.class,
                FilterData::encode, FilterData::decode, FilterData::handle);
        CHANNEL.registerMessage(id++, State.class,
                State::encode, State::decode, State::handle);
        CHANNEL.registerMessage(id++, SetFilter.class,
                SetFilter::encode, SetFilter::decode, SetFilter::handle);
        CHANNEL.registerMessage(id++, OpenGui.class,
                OpenGui::encode, OpenGui::decode, OpenGui::handle);
    }

    public static void sendOpenGui(ServerPlayerEntity player, BlockPos pos) {
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), new OpenGui(pos));
    }

    /** 服务端状态变化后主动推一份最新状态；界面不用等下一次请求。 */
    public static void sendState(ServerPlayerEntity player, BlockPos pos) {
        State state = stateOf(player, pos);
        if (state != null) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
        }
    }

    private static State stateOf(ServerPlayerEntity player, BlockPos pos) {
        Topology topology = TopolibServer.topology(player.server);
        NodePos node = TopolibServer.posOf(player.getLevel(), pos);
        if (!topology.isRegistered(node)) {
            return null;
        }
        NodeType type = topology.typeAt(node);
        Network network = topology.networkAt(node);
        com.bandybus.topolib.api.StackDirection direction = topology.stackDirectionAt(node);
        return new State(pos, type == null ? "unknown" : type.id().toString(),
                network == null ? -1L : network.id().value(),
                topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                topology.linksFrom(node).size(),
                direction == null ? "NONE" : direction.name(),
                FilterData.from(topology.nodeFilterSpec(node)));
    }

    public static final class RequestState {
        final BlockPos pos;

        RequestState(BlockPos pos) {
            this.pos = pos;
        }

        static void encode(RequestState msg, PacketBuffer buf) {
            buf.writeBlockPos(msg.pos);
        }

        static RequestState decode(PacketBuffer buf) {
            return new RequestState(buf.readBlockPos());
        }

        static void handle(RequestState msg, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayerEntity player = context.getSender();
                if (player == null) {
                    return;
                }
                State state = stateOf(player, msg.pos);
                if (state != null) {
                    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
                }
            });
            context.setPacketHandled(true);
        }
    }

    public static final class FilterData {
        final String allowTypes;
        final String denyTypes;

        public FilterData(String allowTypes, String denyTypes) {
            this.allowTypes = allowTypes;
            this.denyTypes = denyTypes;
        }

        static FilterData from(NodeFilterSpec spec) {
            return new FilterData(join(spec.allowTypes()), join(spec.denyTypes()));
        }

        private static String join(java.util.Set<TypeId> values) {
            StringBuilder builder = new StringBuilder();
            for (TypeId value : values) {
                if (builder.length() > 0) {
                    builder.append(',');
                }
                builder.append(value);
            }
            return builder.toString();
        }

        public String allowTypes() { return allowTypes; }
        public String denyTypes() { return denyTypes; }

        static void encode(FilterData msg, PacketBuffer buf) {
            buf.writeUtf(msg.allowTypes);
            buf.writeUtf(msg.denyTypes);
        }

        static FilterData decode(PacketBuffer buf) {
            return new FilterData(buf.readUtf(), buf.readUtf());
        }

        static void handle(FilterData msg, Supplier<NetworkEvent.Context> supplier) {
            supplier.get().setPacketHandled(true);
        }
    }

    public static final class State {
        final BlockPos pos;
        final String typeId;
        final long network;
        final long buffer;
        final long capacity;
        final int links;
        final String stackDirection;
        final FilterData filter;

        public State(BlockPos pos, String typeId, long network, long buffer,
              long capacity, int links, String stackDirection, FilterData filter) {
            this.pos = pos;
            this.typeId = typeId;
            this.network = network;
            this.buffer = buffer;
            this.capacity = capacity;
            this.links = links;
            this.stackDirection = stackDirection;
            this.filter = filter;
        }

        public BlockPos pos() { return pos; }
        public String typeId() { return typeId; }
        public long network() { return network; }
        public long buffer() { return buffer; }
        public long capacity() { return capacity; }
        public int links() { return links; }
        public String stackDirection() { return stackDirection; }
        public FilterData filter() { return filter; }

        static void encode(State msg, PacketBuffer buf) {
            buf.writeBlockPos(msg.pos);
            buf.writeUtf(msg.typeId);
            buf.writeLong(msg.network);
            buf.writeLong(msg.buffer);
            buf.writeLong(msg.capacity);
            buf.writeVarInt(msg.links);
            buf.writeUtf(msg.stackDirection);
            FilterData.encode(msg.filter, buf);
        }

        static State decode(PacketBuffer buf) {
            return new State(buf.readBlockPos(), buf.readUtf(), buf.readLong(),
                    buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readUtf(),
                    FilterData.decode(buf));
        }

        static void handle(State msg, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> TopolibClient.accept(msg)));
            context.setPacketHandled(true);
        }
    }

    public static final class SetFilter {
        final BlockPos pos;
        final FilterData filter;

        public SetFilter(BlockPos pos, FilterData filter) {
            this.pos = pos;
            this.filter = filter;
        }

        static void encode(SetFilter msg, PacketBuffer buf) {
            buf.writeBlockPos(msg.pos);
            FilterData.encode(msg.filter, buf);
        }

        static SetFilter decode(PacketBuffer buf) {
            return new SetFilter(buf.readBlockPos(), FilterData.decode(buf));
        }

        static void handle(SetFilter msg, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> {
                ServerPlayerEntity player = context.getSender();
                if (player == null) {
                    return;
                }
                Topology topology = TopolibServer.topology(player.server);
                NodePos node = TopolibServer.posOf(player.getLevel(), msg.pos);
                if (!topology.isRegistered(node)) {
                    return;
                }
                NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
                parse(msg.filter.allowTypes, builder::allowType);
                parse(msg.filter.denyTypes, builder::denyType);
                topology.setNodeFilter(node, builder.build());
                State state = stateOf(player, msg.pos);
                if (state != null) {
                    CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), state);
                }
            });
            context.setPacketHandled(true);
        }

        private static void parse(String text, java.util.function.Consumer<TypeId[]> consumer) {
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

    public static final class OpenGui {
        final BlockPos pos;

        OpenGui(BlockPos pos) {
            this.pos = pos;
        }

        static void encode(OpenGui msg, PacketBuffer buf) {
            buf.writeBlockPos(msg.pos);
        }

        static OpenGui decode(PacketBuffer buf) {
            return new OpenGui(buf.readBlockPos());
        }

        static void handle(OpenGui msg, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
                    () -> () -> TopolibClient.open(msg.pos)));
            context.setPacketHandled(true);
        }
    }
}
