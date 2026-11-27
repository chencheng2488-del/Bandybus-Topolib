package com.bandybus.topolib.forge.net;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.TopolibServer;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.function.Supplier;

/**
 * 客户端 ↔ 服务端的网络通道。
 *
 * <p><b>服务端权威</b>：客户端只能"请求"，判定与副作用全部在服务端。
 * 界面显示的状态也由服务端推送，客户端不自行推断——这条来自两个附属的真实实现
 * （`init` 与 `containerTick` 都在发请求）。</p>
 *
 * <p>协议版本写死在 {@link #PROTOCOL}，不匹配的连接会被 Forge 直接拒绝，
 * 避免两端包结构不一致时出现难查的错位读取。</p>
 */
public final class TopolibNetwork {

    public static final String PROTOCOL = "1";

    private static final int ID_REQUEST_STATE = 0;
    private static final int ID_LINK_ACTION = 1;
    private static final int ID_STATE_SNAPSHOT = 2;
    private static final int ID_ACTION_RESULT = 3;

    /** 操作距离上限（格）。超过就拒绝，防止远程改别人的网络。 */
    private static final double MAX_REACH = 8.0D;

    private static SimpleChannel channel;

    private TopolibNetwork() {
    }

    public static SimpleChannel channel() {
        return channel;
    }

    @SuppressWarnings("deprecation")
    public static void register() {
        channel = NetworkRegistry.newSimpleChannel(
                ResourceLocation.tryParse("bandybus_topolib:main"),
                () -> PROTOCOL, PROTOCOL::equals, PROTOCOL::equals);

        channel.registerMessage(ID_REQUEST_STATE, RequestState.class,
                RequestState::encode, RequestState::decode, RequestState::handle);
        channel.registerMessage(ID_LINK_ACTION, LinkAction.class,
                LinkAction::encode, LinkAction::decode, LinkAction::handle);
        channel.registerMessage(ID_STATE_SNAPSHOT, StateSnapshot.class,
                StateSnapshot::encode, StateSnapshot::decode, StateSnapshot::handle);
        channel.registerMessage(ID_ACTION_RESULT, ActionResult.class,
                ActionResult::encode, ActionResult::decode, ActionResult::handle);
    }

    // ------------------------------------------------------------------ 编码辅助

    static void writePos(FriendlyByteBuf buffer, NodePos pos) {
        buffer.writeUtf(pos.dimension().toString());
        buffer.writeVarInt(pos.x());
        buffer.writeVarInt(pos.y());
        buffer.writeVarInt(pos.z());
    }

    static NodePos readPos(FriendlyByteBuf buffer) {
        TypeId dimension = TypeId.parse(buffer.readUtf());
        return new NodePos(dimension, buffer.readVarInt(), buffer.readVarInt(), buffer.readVarInt());
    }

    // ------------------------------------------------------------------ 包

    /** 客户端请求某个位置的当前状态。 */
    public record RequestState(NodePos pos) {

        static void encode(RequestState message, FriendlyByteBuf buffer) {
            writePos(buffer, message.pos);
        }

        static RequestState decode(FriendlyByteBuf buffer) {
            return new RequestState(readPos(buffer));
        }

        static void handle(RequestState message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player == null) {
                context.setPacketHandled(true);
                return;
            }
            context.enqueueWork(() -> {
                if (!withinReach(player, message.pos)) {
                    return;
                }
                StateSnapshot snapshot = snapshotOf(player, message.pos);
                if (snapshot != null) {
                    channel.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                            snapshot);
                }
            });
            context.setPacketHandled(true);
        }
    }

    /** 客户端请求建立或断开连接。 */
    public record LinkAction(NodePos from, NodePos to, boolean connect) {

        static void encode(LinkAction message, FriendlyByteBuf buffer) {
            writePos(buffer, message.from);
            writePos(buffer, message.to);
            buffer.writeBoolean(message.connect);
        }

        static LinkAction decode(FriendlyByteBuf buffer) {
            return new LinkAction(readPos(buffer), readPos(buffer), buffer.readBoolean());
        }

        static void handle(LinkAction message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player == null) {
                context.setPacketHandled(true);
                return;
            }
            context.enqueueWork(() -> {
                ActionResult result;
                if (!withinReach(player, message.from) || !withinReach(player, message.to)) {
                    result = new ActionResult(-1, message.from, message.to);
                } else if (!TopolibServer.isReady(player.server)) {
                    result = new ActionResult(-2, message.from, message.to);
                } else {
                    Topology topology = TopolibServer.topology(player.server);
                    if (message.connect) {
                        ConnectResult outcome = topology.connect(message.from, message.to);
                        result = new ActionResult(outcome.ordinal(), message.from, message.to);
                    } else {
                        boolean removed = topology.disconnect(message.from, message.to);
                        result = new ActionResult(removed ? 100 : 101, message.from, message.to);
                    }
                }
                channel.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                        result);
            });
            context.setPacketHandled(true);
        }
    }

    /** 服务端推送的某个位置的状态快照。 */
    public record StateSnapshot(NodePos pos, String typeId, long networkId,
                                long buffer, long capacity, int links) {

        static void encode(StateSnapshot message, FriendlyByteBuf buffer) {
            writePos(buffer, message.pos);
            buffer.writeUtf(message.typeId);
            buffer.writeLong(message.networkId);
            buffer.writeVarLong(message.buffer);
            buffer.writeVarLong(message.capacity);
            buffer.writeVarInt(message.links);
        }

        static StateSnapshot decode(FriendlyByteBuf buffer) {
            return new StateSnapshot(readPos(buffer), buffer.readUtf(), buffer.readLong(),
                    buffer.readVarLong(), buffer.readVarLong(), buffer.readVarInt());
        }

        static void handle(StateSnapshot message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            context.enqueueWork(() -> ClientStateCache.accept(message));
            context.setPacketHandled(true);
        }
    }

    /** 操作结果回执。code 见 {@link #describe(int)}。 */
    public record ActionResult(int code, NodePos from, NodePos to) {

        static void encode(ActionResult message, FriendlyByteBuf buffer) {
            buffer.writeVarInt(message.code);
            writePos(buffer, message.from);
            writePos(buffer, message.to);
        }

        static ActionResult decode(FriendlyByteBuf buffer) {
            return new ActionResult(buffer.readVarInt(), readPos(buffer), readPos(buffer));
        }

        static void handle(ActionResult message, Supplier<NetworkEvent.Context> context) {
            context.get().enqueueWork(() -> ClientStateCache.lastResult(message));
            context.get().setPacketHandled(true);
        }
    }

    /** 回执码 → 给玩家看的说明。 */
    public static String describe(int code) {
        if (code == 100) {
            return "topolib.result.disconnected";
        }
        if (code == 101) {
            return "topolib.result.not_linked";
        }
        if (code == -1) {
            return "topolib.result.too_far";
        }
        if (code == -2) {
            return "topolib.result.not_ready";
        }
        if (code >= 0 && code < ConnectResult.values().length) {
            return "topolib.result." + ConnectResult.values()[code].name().toLowerCase();
        }
        return "topolib.result.unknown";
    }

    // ------------------------------------------------------------------ 内部

    private static boolean withinReach(ServerPlayer player, NodePos pos) {
        String dimension = player.serverLevel().dimension().location().toString();
        if (!pos.dimension().toString().equals(dimension)) {
            return false;
        }
        double dx = player.getX() - pos.x();
        double dy = player.getY() - pos.y();
        double dz = player.getZ() - pos.z();
        return dx * dx + dy * dy + dz * dz <= MAX_REACH * MAX_REACH;
    }

    private static StateSnapshot snapshotOf(ServerPlayer player, NodePos pos) {
        Topology topology = TopolibServer.topology(player.server);
        TypeId type = topology.typeAt(pos) == null ? null : topology.typeAt(pos).id();
        if (type == null) {
            return null;
        }
        Network network = topology.networkAt(pos);
        return new StateSnapshot(pos, type.toString(),
                network == null ? -1L : network.id().value(),
                network == null ? 0L : network.buffer(),
                network == null ? 0L : network.capacity(),
                topology.linksFrom(pos).size());
    }
}
