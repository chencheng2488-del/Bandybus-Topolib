package com.bandybus.topolib.forge.net;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceKey;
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

    /** 协议版本；包结构一变就要跟着加。3：快照带过滤器，新增 FilterUpdate。 */
    public static final String PROTOCOL = "3";

    private static final int ID_REQUEST_STATE = 0;
    private static final int ID_LINK_ACTION = 1;
    private static final int ID_STATE_SNAPSHOT = 2;
    private static final int ID_ACTION_RESULT = 3;
    private static final int ID_SETTINGS_UPDATE = 4;
    private static final int ID_NODE_ACTION = 5;
    private static final int ID_FILTER_UPDATE = 6;

    /** 节点操作：清空自动连接与排除表（界面上的「重置自动」）。 */
    public static final int ACTION_RESET_AUTO = 0;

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
        channel.registerMessage(ID_NODE_ACTION, NodeAction.class,
                NodeAction::encode, NodeAction::decode, NodeAction::handle);
        channel.registerMessage(ID_FILTER_UPDATE, FilterUpdate.class,
                FilterUpdate::encode, FilterUpdate::decode, FilterUpdate::handle);
    }

    /**
     * 按字段 key 把值写回节点设置。
     *
     * <p>公开给命令层复用：界面走包、命令走本地调用，但"哪个 key 对应哪个字段"
     * 只能有一份实现，否则两边迟早对不上（对不上的表现是"命令改了、界面不改"）。</p>
     *
     * @return 写回后的设置；key 不认识时返回 {@code null}
     */
    public static com.bandybus.topolib.api.NodeSettings applyField(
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
                    result = new ActionResult(CODE_TOO_FAR, message.from, message.to);
                } else if (!TopolibServer.isReady(player.server)) {
                    result = new ActionResult(CODE_NOT_READY, message.from, message.to);
                } else {
                    Topology topology = TopolibServer.topology(player.server);
                    if (!com.bandybus.topolib.forge.TopolibAccess.canModifyBoth(
                            topology, message.from, message.to, player)) {
                        // 服务端权威：客户端的请求只是请求，权限不够就不该有副作用
                        result = new ActionResult(CODE_DENIED, message.from, message.to);
                    } else if (message.connect) {
                        ConnectResult outcome = topology.connect(message.from, message.to);
                        result = new ActionResult(outcome.ordinal(), message.from, message.to);
                    } else {
                        // 先按"自动边"断开：那样会同时写进排除表，扫描不会立刻连回来。
                        // 手动边不写排除表（玩家的决定，不是扫描的发现）。
                        boolean removed = topology.disconnectAuto(message.from, message.to);
                        removed = topology.disconnect(message.from, message.to) || removed;
                        result = new ActionResult(removed ? CODE_DISCONNECTED : CODE_NOT_LINKED,
                                message.from, message.to);
                    }
                }
                channel.send(net.minecraftforge.network.PacketDistributor.PLAYER.with(() -> player),
                        result);
            });
            context.setPacketHandled(true);
        }
    }

    /** 回执码：断开/未连/被拒/太远/引擎未就绪。0 起的码是 {@link ConnectResult} 的序数。 */
    public static final int CODE_DISCONNECTED = 100;
    public static final int CODE_NOT_LINKED = 101;
    public static final int CODE_DENIED = 102;
    public static final int CODE_TOO_FAR = -1;
    public static final int CODE_NOT_READY = -2;
    public static final int CODE_NO_NODE = -3;
    public static final int CODE_FILTER_INVALID = 203;

    /** 一条连接：对端位置、方向、对端类型、是否自动边。方向取值见 {@link #DIR_OUT} 等。 */
    public record Link(NodePos other, int direction, String typeId, boolean auto) {
    }

    public static final int DIR_OUT = 0;
    public static final int DIR_IN = 1;
    public static final int DIR_BOTH = 2;

    /** 客户端显示的过滤规则文本；每项为逗号分隔的 id 列表。 */
    public record FilterData(String allowTypes, String denyTypes,
                             String allowResources, String denyResources,
                             String allowDimensions, String denyDimensions,
                             String allowOwners, String denyOwners) {
        static void encode(FilterData filter, FriendlyByteBuf buffer) {
            buffer.writeUtf(filter.allowTypes, 2048);
            buffer.writeUtf(filter.denyTypes, 2048);
            buffer.writeUtf(filter.allowResources, 2048);
            buffer.writeUtf(filter.denyResources, 2048);
            buffer.writeUtf(filter.allowDimensions, 2048);
            buffer.writeUtf(filter.denyDimensions, 2048);
            buffer.writeUtf(filter.allowOwners, 2048);
            buffer.writeUtf(filter.denyOwners, 2048);
        }

        static FilterData decode(FriendlyByteBuf buffer) {
            return new FilterData(buffer.readUtf(2048), buffer.readUtf(2048),
                    buffer.readUtf(2048), buffer.readUtf(2048),
                    buffer.readUtf(2048), buffer.readUtf(2048),
                    buffer.readUtf(2048), buffer.readUtf(2048));
        }
    }

    public record StateSnapshot(NodePos pos, String typeId, long networkId,
                                long buffer, long capacity, int links,
                                boolean enabled, int rate,
                                java.util.List<Link> connections,
                                java.util.Map<String, Integer> fields,
                                int excludedCount,
                                FilterData filter) {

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
                buffer.writeBoolean(link.auto());
            }
            buffer.writeVarInt(message.fields.size());
            for (java.util.Map.Entry<String, Integer> entry : message.fields.entrySet()) {
                buffer.writeUtf(entry.getKey());
                buffer.writeVarInt(entry.getValue());
            }
            buffer.writeVarInt(message.excludedCount);
            FilterData.encode(message.filter, buffer);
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
                boolean auto = buffer.readBoolean();
                connections.add(new Link(other, direction, otherType, auto));
            }
            int fieldCount = Math.min(buffer.readVarInt(), 32);
            java.util.Map<String, Integer> fields = new java.util.LinkedHashMap<String, Integer>();
            for (int i = 0; i < fieldCount; i++) {
                fields.put(buffer.readUtf(), buffer.readVarInt());
            }
            int excludedCount = buffer.readVarInt();
            FilterData filter = FilterData.decode(buffer);
            return new StateSnapshot(pos, typeId, networkId, stored, capacity, links,
                    enabled, rate, connections, fields, excludedCount, filter);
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
                    reply(player, CODE_TOO_FAR, message.pos);
                    return;
                }
                if (!TopolibServer.isReady(player.server)) {
                    reply(player, CODE_NOT_READY, message.pos);
                    return;
                }
                Topology topology = TopolibServer.topology(player.server);
                if (!com.bandybus.topolib.forge.TopolibAccess.canModify(
                        topology, message.pos, player)) {
                    reply(player, CODE_DENIED, message.pos);
                    return;
                }
                com.bandybus.topolib.api.NodeSettings current = topology.settingsAt(message.pos);
                if (current == null) {
                    reply(player, CODE_NO_NODE, message.pos);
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

    /**
     * 客户端请求一个"节点级动作"。
     *
     * <p>目前只有「重置自动」：清掉这个节点的自动边与排除表，让扫描重新接管。
     * 不做成设置项是因为它不是数值，硬塞进 {@link SettingsUpdate} 会让"key 必须是字段名"
     * 这条约定出现例外。</p>
     */
    public record NodeAction(NodePos pos, int action) {

        static void encode(NodeAction message, FriendlyByteBuf buffer) {
            writePos(buffer, message.pos);
            buffer.writeVarInt(message.action);
        }

        static NodeAction decode(FriendlyByteBuf buffer) {
            return new NodeAction(readPos(buffer), buffer.readVarInt());
        }

        static void handle(NodeAction message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player == null) {
                context.setPacketHandled(true);
                return;
            }
            context.enqueueWork(() -> {
                if (!withinReach(player, message.pos)) {
                    reply(player, CODE_TOO_FAR, message.pos);
                    return;
                }
                if (!TopolibServer.isReady(player.server)) {
                    reply(player, CODE_NOT_READY, message.pos);
                    return;
                }
                Topology topology = TopolibServer.topology(player.server);
                if (!com.bandybus.topolib.forge.TopolibAccess.canModify(topology, message.pos, player)) {
                    reply(player, CODE_DENIED, message.pos);
                    return;
                }
                if (message.action == ACTION_RESET_AUTO) {
                    topology.clearAutoLinks(message.pos);
                    topology.clearExcluded(message.pos);
                    reply(player, 200, message.pos);
                } else {
                    reply(player, 201, message.pos);
                    return;
                }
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

    /** 客户端提交整个过滤规则文本。 */
    public record FilterUpdate(NodePos pos, FilterData filter) {

        static void encode(FilterUpdate message, FriendlyByteBuf buffer) {
            writePos(buffer, message.pos);
            FilterData.encode(message.filter, buffer);
        }

        static FilterUpdate decode(FriendlyByteBuf buffer) {
            return new FilterUpdate(readPos(buffer), FilterData.decode(buffer));
        }

        static void handle(FilterUpdate message, Supplier<NetworkEvent.Context> supplier) {
            NetworkEvent.Context context = supplier.get();
            ServerPlayer player = context.getSender();
            if (player == null) {
                context.setPacketHandled(true);
                return;
            }
            context.enqueueWork(() -> {
                if (!withinReach(player, message.pos)) {
                    reply(player, CODE_TOO_FAR, message.pos);
                    return;
                }
                if (!TopolibServer.isReady(player.server)) {
                    reply(player, CODE_NOT_READY, message.pos);
                    return;
                }
                Topology topology = TopolibServer.topology(player.server);
                if (!com.bandybus.topolib.forge.TopolibAccess.canModify(
                        topology, message.pos, player)) {
                    reply(player, CODE_DENIED, message.pos);
                    return;
                }
                NodeFilterSpec spec = parseFilter(message.filter);
                if (spec == null || !topology.setNodeFilter(message.pos, spec)) {
                    reply(player, CODE_FILTER_INVALID, message.pos);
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
        if (code == CODE_DISCONNECTED) {
            return "topolib.result.disconnected";
        }
        if (code == CODE_NOT_LINKED) {
            return "topolib.result.not_linked";
        }
        if (code == CODE_DENIED) {
            return "topolib.result.denied";
        }
        if (code == CODE_TOO_FAR) {
            return "topolib.result.too_far";
        }
        if (code == CODE_NOT_READY) {
            return "topolib.result.not_ready";
        }
        if (code == CODE_NO_NODE) {
            return "topolib.result.not_a_node";
        }
        if (code == CODE_FILTER_INVALID) {
            return "topolib.result.filter_invalid";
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
        NodeFilterSpec filterSpec = topology.nodeFilterSpec(pos);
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
                    otherType == null ? "" : otherType.id().toString(),
                    topology.isAutoLink(pos, other)));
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
        FilterData filter = new FilterData(
                joinSpec(filterSpec.allowTypes()), joinSpec(filterSpec.denyTypes()),
                joinSpec(filterSpec.allowResources()), joinSpec(filterSpec.denyResources()),
                joinSpec(filterSpec.allowDimensions()), joinSpec(filterSpec.denyDimensions()),
                joinSpec(filterSpec.allowOwners()), joinSpec(filterSpec.denyOwners()));
        return new StateSnapshot(pos, type.toString(),
                network == null ? -1L : network.id().value(),
                network == null ? 0L : network.buffer(),
                network == null ? 0L : network.capacity(),
                topology.linksFrom(pos).size(),
                settings != null && settings.enabled(),
                settings == null ? 0 : settings.rate(),
                connections, values, topology.excludedOf(pos).size(), filter);
    }

    private static String joinSpec(java.util.Collection<?> values) {
        StringBuilder builder = new StringBuilder();
        for (Object value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static NodeFilterSpec parseFilter(FilterData data) {
        try {
            NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
            for (String value : split(data.allowTypes())) {
                builder.allowType(TypeId.parse(value));
            }
            for (String value : split(data.denyTypes())) {
                builder.denyType(TypeId.parse(value));
            }
            for (String value : split(data.allowResources())) {
                builder.allowResource(ResourceKey.of(TypeId.parse(value)));
            }
            for (String value : split(data.denyResources())) {
                builder.denyResource(ResourceKey.of(TypeId.parse(value)));
            }
            for (String value : split(data.allowDimensions())) {
                builder.allowDimension(TypeId.parse(value));
            }
            for (String value : split(data.denyDimensions())) {
                builder.denyDimension(TypeId.parse(value));
            }
            for (String value : split(data.allowOwners())) {
                builder.allowOwner(java.util.UUID.fromString(value));
            }
            for (String value : split(data.denyOwners())) {
                builder.denyOwner(java.util.UUID.fromString(value));
            }
            return builder.build();
        } catch (RuntimeException exception) {
            return null;
        }
    }

    private static java.util.List<String> split(String text) {
        java.util.List<String> result = new java.util.ArrayList<String>();
        if (text == null) {
            return result;
        }
        String[] parts = text.split(",");
        for (String part : parts) {
            String value = part.trim();
            if (!value.isEmpty()) {
                result.add(value);
            }
        }
        return result;
    }
}
