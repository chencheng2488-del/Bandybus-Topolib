package com.bandybus.topolib.neoforge1218.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** 1.21.1 NeoForge 的同步载荷。 */
public final class TopolibPayloads {

    private TopolibPayloads() {
    }

    public record RequestState(BlockPos pos) implements CustomPacketPayload {
        public static final Type<RequestState> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("bandybus_topolib", "request_state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, RequestState> CODEC =
                StreamCodec.of((buf, value) -> buf.writeBlockPos(value.pos()),
                        buf -> new RequestState(buf.readBlockPos()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record FilterData(String allowTypes, String denyTypes,
                             String allowResources, String denyResources,
                             String allowDimensions, String denyDimensions,
                             String allowOwners, String denyOwners) {
        public static final StreamCodec<RegistryFriendlyByteBuf, FilterData> CODEC =
                StreamCodec.of((buf, value) -> {
                    buf.writeUtf(value.allowTypes);
                    buf.writeUtf(value.denyTypes);
                    buf.writeUtf(value.allowResources);
                    buf.writeUtf(value.denyResources);
                    buf.writeUtf(value.allowDimensions);
                    buf.writeUtf(value.denyDimensions);
                    buf.writeUtf(value.allowOwners);
                    buf.writeUtf(value.denyOwners);
                }, buf -> new FilterData(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                        buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf()));

        public static FilterData empty() {
            return new FilterData("", "", "", "", "", "", "", "");
        }
    }

    public record State(BlockPos pos, String typeId, long network, long buffer, long capacity,
                        int links, String stackDirection, FilterData filter)
            implements CustomPacketPayload {
        public static final Type<State> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("bandybus_topolib", "state"));
        public static final StreamCodec<RegistryFriendlyByteBuf, State> CODEC =
                StreamCodec.of((buf, value) -> {
                    buf.writeBlockPos(value.pos);
                    buf.writeUtf(value.typeId);
                    buf.writeLong(value.network);
                    buf.writeLong(value.buffer);
                    buf.writeLong(value.capacity);
                    buf.writeVarInt(value.links);
                    buf.writeUtf(value.stackDirection);
                    FilterData.CODEC.encode(buf, value.filter);
                }, buf -> new State(buf.readBlockPos(), buf.readUtf(), buf.readLong(),
                        buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readUtf(),
                        FilterData.CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record SetFilter(BlockPos pos, FilterData filter) implements CustomPacketPayload {
        public static final Type<SetFilter> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("bandybus_topolib", "set_filter"));
        public static final StreamCodec<RegistryFriendlyByteBuf, SetFilter> CODEC =
                StreamCodec.of((buf, value) -> {
                    buf.writeBlockPos(value.pos);
                    FilterData.CODEC.encode(buf, value.filter);
                }, buf -> new SetFilter(buf.readBlockPos(), FilterData.CODEC.decode(buf)));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public record OpenGui(BlockPos pos) implements CustomPacketPayload {
        public static final Type<OpenGui> TYPE =
                new Type<>(ResourceLocation.fromNamespaceAndPath("bandybus_topolib", "open_gui"));
        public static final StreamCodec<RegistryFriendlyByteBuf, OpenGui> CODEC =
                StreamCodec.of((buf, value) -> buf.writeBlockPos(value.pos()),
                        buf -> new OpenGui(buf.readBlockPos()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }
}
