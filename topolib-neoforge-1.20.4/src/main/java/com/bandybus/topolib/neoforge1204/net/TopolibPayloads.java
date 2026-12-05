package com.bandybus.topolib.neoforge1204.net;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/** NeoForge 1.20.4 的同步载荷。 */
public final class TopolibPayloads {

    private TopolibPayloads() {
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation("bandybus_topolib", path);
    }

    public static final ResourceLocation REQUEST_STATE = id("request_state");
    public static final ResourceLocation STATE = id("state");
    public static final ResourceLocation SET_FILTER = id("set_filter");
    public static final ResourceLocation OPEN_GUI = id("open_gui");

    public record RequestState(BlockPos pos) implements CustomPacketPayload {
        public static RequestState read(FriendlyByteBuf buf) {
            return new RequestState(buf.readBlockPos());
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }

        @Override
        public ResourceLocation id() {
            return REQUEST_STATE;
        }
    }

    public record FilterData(String allowTypes, String denyTypes,
                             String allowResources, String denyResources,
                             String allowDimensions, String denyDimensions,
                             String allowOwners, String denyOwners) {
        public static void write(FriendlyByteBuf buf, FilterData value) {
            buf.writeUtf(value.allowTypes);
            buf.writeUtf(value.denyTypes);
            buf.writeUtf(value.allowResources);
            buf.writeUtf(value.denyResources);
            buf.writeUtf(value.allowDimensions);
            buf.writeUtf(value.denyDimensions);
            buf.writeUtf(value.allowOwners);
            buf.writeUtf(value.denyOwners);
        }

        public static FilterData read(FriendlyByteBuf buf) {
            return new FilterData(buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf(),
                    buf.readUtf(), buf.readUtf(), buf.readUtf(), buf.readUtf());
        }

        public static FilterData empty() {
            return new FilterData("", "", "", "", "", "", "", "");
        }
    }

    public record State(BlockPos pos, String typeId, long network, long buffer, long capacity,
                        int links, String stackDirection, FilterData filter)
            implements CustomPacketPayload {
        public static State read(FriendlyByteBuf buf) {
            return new State(buf.readBlockPos(), buf.readUtf(), buf.readLong(),
                    buf.readLong(), buf.readLong(), buf.readVarInt(), buf.readUtf(),
                    FilterData.read(buf));
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            buf.writeUtf(typeId);
            buf.writeLong(network);
            buf.writeLong(buffer);
            buf.writeLong(capacity);
            buf.writeVarInt(links);
            buf.writeUtf(stackDirection);
            FilterData.write(buf, filter);
        }

        @Override
        public ResourceLocation id() {
            return STATE;
        }
    }

    public record SetFilter(BlockPos pos, FilterData filter) implements CustomPacketPayload {
        public static SetFilter read(FriendlyByteBuf buf) {
            return new SetFilter(buf.readBlockPos(), FilterData.read(buf));
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
            FilterData.write(buf, filter);
        }

        @Override
        public ResourceLocation id() {
            return SET_FILTER;
        }
    }

    public record OpenGui(BlockPos pos) implements CustomPacketPayload {
        public static OpenGui read(FriendlyByteBuf buf) {
            return new OpenGui(buf.readBlockPos());
        }

        @Override
        public void write(FriendlyByteBuf buf) {
            buf.writeBlockPos(pos);
        }

        @Override
        public ResourceLocation id() {
            return OPEN_GUI;
        }
    }
}
