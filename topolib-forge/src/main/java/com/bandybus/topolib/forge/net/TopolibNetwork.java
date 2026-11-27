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
    private static final int ID_SETTINGS_UPDATE = 4;

    /** 单次快照最多携带多少条连接；防止大网络把包撑爆。 */
    static final int MAX_CONNECTIONS = 32;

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
        channel.registerMessage(ID_SETTINGS_UPDATE, SettingsUpdate.class,
                SettingsUpdate::encode, SettingsUpdate::decode, SettingsUpdate::handle);
    }

    /**
     * 按字段 key 把值写回节点设置。
     *
     * @return 写回后的设置；key 不认识时返回 {@code null}
     */
    static com.bandybus.topolib.api.NodeSettings applyField(
            com.bandybus.topolib.api.NodeSettings settings, String key, int value) {
        if ("enabled".equals(key)) {
            return settings.withEnabled(value != 0);
        }
        if ("rate".equals(key)) {
            return settings.withRate(Math.max(0, value));
        }
        if ("rangeX".equals(key)) {
            return settings.withRange(Math.max(0, value), settings.rangeY(), settings.rangeZ());
        }
        if ("rangeY".equals(key)) {
            return settings.withRange(settings.rangeX(), Math.max(0, value), settings.rangeZ());
        }
        if ("rangeZ".equals(key)) {
            return settings.withRange(settings.rangeX(), settings.rangeY(), Math.max(0, value));
        }
        if ("offsetX".equals(key)) {
            return settings.withOffset(value, settings.offsetY(), settings.offsetZ());
        }
        if ("offsetY".equals(key)) {
            return settings.withOffset(settings.offsetX(), value, settings.offsetZ());
        }
        if ("offsetZ".equals(key)) {
            return settings.withOffset(settings.offsetX(), settings.offsetY(), value);
        }
        if ("showRange".equals(key)) {
            return settings.withShowRange(value != 0);
        }
        return null;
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
    /** 一条连接：对端位置、方向、对端类型。方向取值见 {@link #DIR_OUT} 等。 */
    public record Link(NodePos other, int direction, String typeId) {
    }

    public static final int DIR_OUT = 0;
    public static final int DIR_IN = 1;
    public static final int DIR_BOTH = 2;

    public record StateSnapshot(NodePos pos, String typeId, long networkId,
                                long buffer, long capacity, int links,
                                boolean enabled, int rate,
                                java.util.List<Link> connections,
                                java.util.Map<String, Integer> fields) {

        static void encode(StateSnapshot message, FriendlyByteBuf buffer) {
            writePos(buffer, message.pos);
            buffer.writeUtf(message.typeId);
            buffer.writeLong(message.networkId);
            buffer.writeVarLong(message.buffer);
            buffer.writeVarLong(message.capacity);
            buffer.writeVarInt(message.links);
            buffer.writeBoolean(message.enabled);
            buffer.writeVarInt(message.rate);
            java.util.List<Link> connections = message.connections;
            buffer.writeVarInt(connections.size());
            for (int i = 0; i < connections.size(); i++) {
                Link link = connections.get(i);
                writePos(buffer, link.other());
                buffer.writeByte(link.direction());
                buffer.writeUtf(link.typeId());
            }
            buffer.writeVarInt(message.fields.size());
            for (java.util.Map.Entry<String, Integer> entry : message.fields.entrySet()) {
                buffer.writeUtf(entry.getKey());
                buffer.writeVarInt(entry.getValue());
            }
        }

        static StateSnapshot decode(FriendlyByteBuf buffer) {
            NodePos pos = readPos(buffer);
            String typeId = buffer.readUtf();
            long networkId = buffer.readLong();
            long stored = buffer.readVarLong();
            long capacity = buffer.readVarLong();
            int links = buffer.readVarInt();
            boolean enabled = buffer.readBoolean();
            int rate = buffer.readVarInt();
            int count = Math.min(buffer.readVarInt(), MAX_CONNECTIONS);
            java.util.List<Link> connections = new java.util.ArrayList<Link>(count);
            for (int i = 0; i < count; i++) {
                NodePos other = readPos(buffer);
                int direction = buffer.readByte();
                String otherType = buffer.readUtf();
                connections.add(new Link(other, direction, otherType));
            }
            int fieldCount = Math.min(buffer.readVarInt(), 32);
            java.util.Map<String, Integer> fields = new java.util.LinkedHashMap<String, Integer>();
            for (int i = 0; i < fieldCount; i++) {
                fields.put(buffer.readUtf(), buffer.readVarInt());
            }
            return new StateSnapshot(pos, typeId, networkId, stored, capacity, links,
                    enabled, rate, connections, fields);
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

    /** 客户端提交一个设置项。 */
    public record SettingsUpdate(NodePos pos, String key, int value) {

        static void encode(SettingsUpdate message, FriendlyByteBuf buffer) {
            writePos(buffer, message.pos);
            buffer.writeUtf(message.key);
            buffer.writeVarInt(message.value);
        }

        static SettingsUpdate decode(FriendlyByteBuf buffer) {
            return new SettingsUpdate(readPos(buffer), buffer.readUtf(), buffer.readVarInt());
        }

        static void handle(SettingsUpdate message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player == null) {
                context.setPacketHandled(true);
                return;
            }
            context.enqueueWork(() -> {
                if (!withinReach(player, message.pos)) {
                    reply(player, -1, message.pos);
                    return;
                }
                if (!TopolibServer.isReady(player.server)) {
                    reply(player, -2, message.pos);
                    return;
                }
                Topology topology = TopolibServer.topology(player.server);
                com.bandybus.topolib.api.NodeSettings current = topology.settingsAt(message.pos);
                if (current == null) {
                    reply(player, -3, message.pos);
                    return;
                }
                com.bandybus.topolib.api.NodeSettings updated =
                        applyField(current, message.key, message.value);
                if (updated == null) {
                    // 认不出的 key 直接拒绝：界面与引擎的字段名必须严格对应，
                    // 静默忽略会让玩家以为设置生效了。
                    reply(player, 201, message.pos);
                    return;
                }
                if (!topology.updateSettings(message.pos, updated)) {
                    reply(player, 202, message.pos);
                    return;
                }
                reply(player, 200, message.pos);
                StateSnapshot snapshot = snapshotOf(player, message.pos);
                if (snapshot != null) {
                    channel.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(
                            () -> player), snapshot);
                }
            });
            context.setPacketHandled(true);
        }

        private static void reply(ServerPlayer player, int code, NodePos pos) {
            channel.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                    new ActionResult(code, pos, pos));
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
        com.bandybus.topolib.api.NodeSettings settings = topology.settingsAt(pos);
        java.util.List<NodePos> successors = topology.successorsOf(pos);
        java.util.List<NodePos> predecessors = topology.predecessorsOf(pos);
        java.util.TreeSet<NodePos> all = new java.util.TreeSet<NodePos>();
        all.addAll(successors);
        all.addAll(predecessors);
        java.util.List<Link> connections = new java.util.ArrayList<Link>();
        for (NodePos other : all) {
            if (connections.size() >= MAX_CONNECTIONS) {
                break;
            }
            boolean out = successors.contains(other);
            boolean in = predecessors.contains(other);
            int direction = out && in ? DIR_BOTH : out ? DIR_OUT : DIR_IN;
            com.bandybus.topolib.api.NodeType otherType = topology.typeAt(other);
            connections.add(new Link(other, direction,
                    otherType == null ? "" : otherType.id().toString()));
        }
        java.util.Map<String, Integer> values = new java.util.LinkedHashMap<String, Integer>();
        if (settings != null) {
            values.put("rate", settings.rate());
            values.put("rangeX", settings.rangeX());
            values.put("rangeY", settings.rangeY());
            values.put("rangeZ", settings.rangeZ());
            values.put("offsetX", settings.offsetX());
            values.put("offsetY", settings.offsetY());
            values.put("offsetZ", settings.offsetZ());
            values.put("showRange", settings.showRange() ? 1 : 0);
            values.put("enabled", settings.enabled() ? 1 : 0);
        }
        return new StateSnapshot(pos, type.toString(),
                network == null ? -1L : network.id().value(),
                network == null ? 0L : network.buffer(),
                network == null ? 0L : network.capacity(),
                topology.linksFrom(pos).size(),
                settings != null && settings.enabled(),
                settings == null ? 0 : settings.rate(),
                connections, values);
    }
}
