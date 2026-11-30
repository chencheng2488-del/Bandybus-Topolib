package com.bandybus.topolib.fabric.net;

import net.fabricmc.fabric.api.networking.v1.FabricPacket;
import net.fabricmc.fabric.api.networking.v1.PacketType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;

/** Fabric 1.20.1 的四种 payload。 */
public final class FabricPayloads {

    public static final PacketType<RequestState> REQUEST_STATE = type("request_state",
            buf -> new RequestState(buf.readBlockPos()));
    public static final PacketType<State> STATE = type("state", State::new);
    public static final PacketType<SetFilter> SET_FILTER = type("set_filter", SetFilter::new);
    public static final PacketType<OpenGui> OPEN_GUI = type("open_gui",
            buf -> new OpenGui(buf.readBlockPos()));

    private FabricPayloads() {
    }

    private static <T extends FabricPacket> PacketType<T> type(String path,
                                                              java.util.function.Function<FriendlyByteBuf, T> reader) {
        return PacketType.create(new ResourceLocation("bandybus_topolib", path), reader);
    }

    public record RequestState(BlockPos pos) implements FabricPacket {
        @Override public void write(FriendlyByteBuf buf) { buf.writeBlockPos(pos); }
        @Override public PacketType<?> getType() { return REQUEST_STATE; }
    }

    public record FilterData(String allowTypes, String denyTypes,
                             String allowResources, String denyResources,
                             String allowDimensions, String denyDimensions,
                             String allowOwners, String denyOwners) {
        public FilterData(FriendlyByteBuf buf) {
            this(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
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

        public static FilterData empty() {
            return new FilterData("", "", "", "", "", "", "", "");
        }
    }

    public record State(BlockPos pos, String typeId, long network, long buffer,
                        long capacity, int links, FilterData filter) implements FabricPacket {
        public State(FriendlyByteBuf buf) {
            this(buf.readBlockPos(), buf.readUtf(), buf.readLong(), buf.readLong(),
                    buf.readLong(), buf.readVarInt(), new FilterData(buf));
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUtf(typeId);
            buf.writeLong(network);
            buf.writeLong(buffer);
            buf.writeLong(capacity);
            buf.writeVarInt(links);
            filter.write(buf);
        }

        @Override public PacketType<?> getType() { return STATE; }
    }

    public record SetFilter(BlockPos pos, FilterData filter) implements FabricPacket {
        public SetFilter(FriendlyByteBuf buf) {
            this(buf.readBlockPos(), new FilterData(buf));
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            filter.write(buf);
        }

        @Override public PacketType<?> getType() { return SET_FILTER; }
    }

    public record OpenGui(BlockPos pos) implements FabricPacket {
        @Override public void write(FriendlyByteBuf buf) { buf.writeBlockPos(pos); }
        @Override public PacketType<?> getType() { return OPEN_GUI; }
    }
}
