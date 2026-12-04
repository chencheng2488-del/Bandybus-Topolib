package com.bandybus.topolib.neoforge;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.core.Diagnostic;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.graph.EdgeAttrs;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Set;

/**
 * {@code /topolib} 命令：查看、校验、统计、改边属性、清排除表。
 *
 * <p>命令是这套库"可观测性"的最小体现：出问题时管理员需要的是
 * "哪一段堵了、哪个端点断了"，而不是"能不能传"。凡是在界面上能点的操作，
 * 这里都留一个等价入口——没有界面也能排障。</p>
 *
 * <p><b>未验证</b>：编译通过，运行时行为需要实机验证。</p>
 */
public final class TopolibCommand {

    private TopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .then(Commands.literal("inspect")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> inspect(
                                        context.getSource(),
                                        BlockPosArgument.getLoadedBlockPos(context, "pos")))))
                .then(Commands.literal("validate")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> validate(context.getSource())))
                .then(Commands.literal("stats")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> stats(context.getSource())))
                .then(Commands.literal("network")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("list")
                                .executes(context -> networkList(context.getSource())))
                        .then(Commands.literal("rename")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .then(Commands.argument("name",
                                                        com.mojang.brigadier.arguments.StringArgumentType
                                                                .string())
                                                .executes(context -> renameNetwork(
                                                        context.getSource(),
                                                        BlockPosArgument.getLoadedBlockPos(
                                                                context, "pos"),
                                                        com.mojang.brigadier.arguments.StringArgumentType
                                                                .getString(context, "name")))))))
                .then(Commands.literal("exclude")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("list")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(context -> excludeList(
                                                context.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos")))))
                        .then(Commands.literal("clear")
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(context -> resetAuto(
                                                context.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos"))))))
                .then(Commands.literal("edge")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .then(Commands.argument("capacity",
                                                        IntegerArgumentType.integer(0))
                                                .then(Commands.argument("loss",
                                                                IntegerArgumentType.integer(0, 10000))
                                                        .executes(context -> setEdge(
                                                                context.getSource(),
                                                                BlockPosArgument.getLoadedBlockPos(
                                                                        context, "from"),
                                                                BlockPosArgument.getLoadedBlockPos(
                                                                        context, "to"),
                                                                IntegerArgumentType.getInteger(
                                                                        context, "capacity"),
                                                                IntegerArgumentType.getInteger(
                                                                        context, "loss"))))))))
                .then(Commands.literal("set")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("key",
                                                com.mojang.brigadier.arguments.StringArgumentType
                                                        .word())
                                        .then(Commands.argument("value",
                                                        IntegerArgumentType.integer())
                                                .executes(context -> setField(
                                                        context.getSource(),
                                                        BlockPosArgument.getLoadedBlockPos(
                                                                context, "pos"),
                                                        com.mojang.brigadier.arguments.StringArgumentType
                                                                .getString(context, "key"),
                                                        IntegerArgumentType.getInteger(
                                                                context, "value")))))))
                .then(Commands.literal("setrate")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .then(Commands.argument("rate", IntegerArgumentType.integer(0))
                                        .executes(context -> setRate(
                                                context.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos"),
                                                IntegerArgumentType.getInteger(context, "rate"))))))
                .then(Commands.literal("stackmode")
                        .then(Commands.literal("source").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.SOURCE)))
                        .then(Commands.literal("sink").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.SINK)))
                        .then(Commands.literal("both").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.BOTH))))
                .then(Commands.literal("test")
                        .executes(context -> test(context.getSource())))
                .then(Commands.literal("linkertest")
                        .executes(context -> linkerTest(context.getSource()))));
    }

    private static int stackmode(CommandSourceStack source, com.bandybus.topolib.api.StackDirection direction)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer player = source.getPlayerOrException();
        var topology = com.bandybus.topolib.neoforge.TopolibServer.topology(source.getServer());
        var node = com.bandybus.topolib.neoforge.TopolibServer.posOf(player.serverLevel(), player.blockPosition());
        if (!topology.isRegistered(node)) {
            source.sendFailure(net.minecraft.network.chat.Component.literal("当前方块不是 Topolib 节点"));
            return 0;
        }
        topology.setStackDirection(node, direction);
        source.sendSuccess(() -> net.minecraft.network.chat.Component.literal("stackmode=" + direction), true);
        return 1;
    }

    private static int test(CommandSourceStack source) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer player = source.getPlayerOrException();
        BlockPos sourcePos = com.bandybus.topolib.neoforge.selftest.TopolibTestNodes.create(player);
        com.bandybus.topolib.neoforge.selftest.TopolibTestNodes.message(player,
                "[topolib] test node at " + sourcePos.getX() + " " + sourcePos.getY() + " "
                        + sourcePos.getZ());
        com.bandybus.topolib.neoforge.selftest.TopolibTestNodes.open(player, sourcePos);
        return 1;
    }

    /** 用真实 LinkerItem.useOn 走一遍选择→连接，不依赖客户端鼠标。 */
    private static int linkerTest(CommandSourceStack source)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.level.ServerPlayer player = source.getPlayerOrException();
        BlockPos a = com.bandybus.topolib.neoforge.selftest.TopolibTestNodes.create(player);
        BlockPos b = a.offset(2, 0, 0);
        Topology topology = TopolibServer.topology(player.server);
        var first = TopolibServer.posOf(player.serverLevel(), a);
        var second = TopolibServer.posOf(player.serverLevel(), b);
        topology.disconnect(first, second);
        net.minecraft.world.item.ItemStack stack = new net.minecraft.world.item.ItemStack(
                com.bandybus.topolib.neoforge.item.TopolibItems.LINKER.get());
        net.minecraft.world.item.context.UseOnContext firstContext =
                new net.minecraft.world.item.context.UseOnContext(player.serverLevel(), player,
                        net.minecraft.world.InteractionHand.MAIN_HAND, stack,
                        new net.minecraft.world.phys.BlockHitResult(
                                net.minecraft.world.phys.Vec3.atCenterOf(a),
                                net.minecraft.core.Direction.UP, a, false));
        net.minecraft.world.item.context.UseOnContext secondContext =
                new net.minecraft.world.item.context.UseOnContext(player.serverLevel(), player,
                        net.minecraft.world.InteractionHand.MAIN_HAND, stack,
                        new net.minecraft.world.phys.BlockHitResult(
                                net.minecraft.world.phys.Vec3.atCenterOf(b),
                                net.minecraft.core.Direction.UP, b, false));
        stack.getItem().useOn(firstContext);
        stack.getItem().useOn(secondContext);
        boolean linked = topology.isDirectlyLinked(first, second);
        org.apache.logging.log4j.LogManager.getLogger("TopolibLinkerTest").warn(
                "linkertest linked={}", linked);
        source.sendSuccess(() -> literal("linkertest linked=" + linked), true);
        return linked ? 1 : 0;
    }

    private static int inspect(CommandSourceStack source, BlockPos pos) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        NodePos nodePos = TopolibServer.posOf(source.getLevel(), pos);
        if (!topology.isRegistered(nodePos)) {
            source.sendFailure(literal("该位置没有已登记的节点：" + nodePos));
            return 0;
        }
        NodeType type = topology.typeAt(nodePos);
        Network network = topology.networkAt(nodePos);
        NodeSettings settings = topology.settingsAt(nodePos);
        source.sendSuccess(() -> literal("节点 " + nodePos), false);
        source.sendSuccess(() -> literal("  类型：" + type.id() + "  角色：" + type.roles()), false);
        source.sendSuccess(() -> literal("  设置：" + settings), false);
        source.sendSuccess(() -> literal("  节点缓冲：" + topology.nodeBuffer(nodePos)
                + '/' + topology.nodeBufferCapacity(nodePos)), false);
        source.sendSuccess(() -> literal("  排除表：" + topology.excludedOf(nodePos).size() + " 条"), false);
        if (network == null) {
            source.sendSuccess(() -> literal("  网络：无"), false);
        } else {
            source.sendSuccess(() -> literal("  网络：" + network.id()
                    + "  缓冲 " + network.buffer() + '/' + network.capacity()
                    + "  连接 " + topology.linksFrom(nodePos).size()), false);
        }
        return 1;
    }

    private static int validate(CommandSourceStack source) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        List<Diagnostic> diagnostics = topology.diagnose();
        if (diagnostics.isEmpty()) {
            source.sendSuccess(() -> literal("校验通过：没有发现问题"), false);
            return 1;
        }
        source.sendSuccess(() -> literal("发现 " + diagnostics.size() + " 个问题："), false);
        for (int i = 0; i < diagnostics.size() && i < 20; i++) {
            Diagnostic diagnostic = diagnostics.get(i);
            source.sendSuccess(() -> literal("  " + diagnostic), false);
        }
        if (diagnostics.size() > 20) {
            source.sendSuccess(() -> literal("  ……还有 " + (diagnostics.size() - 20) + " 条"), false);
        }
        return diagnostics.size();
    }

    private static int stats(CommandSourceStack source) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        source.sendSuccess(() -> literal("节点 " + topology.nodeCount()
                + "  网络 " + topology.networks().size()
                + "  版本 " + topology.version()), false);
        for (Network network : topology.networks()) {
            source.sendSuccess(() -> literal("  " + network.id()
                    + "  缓冲 " + network.buffer() + '/' + network.capacity()
                    + "  节点 " + countMembers(topology, network)), false);
        }
        return topology.networks().size();
    }

    private static int networkList(CommandSourceStack source) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        if (topology.networks().isEmpty()) {
            source.sendSuccess(() -> literal("还没有任何网络"), false);
            return 0;
        }
        for (Network network : topology.networks()) {
            source.sendSuccess(() -> literal(network.id()
                    + (network.displayName() == null ? "" : "  名称 " + network.displayName())
                    + "  节点 " + countMembers(topology, network)
                    + "  缓冲 " + network.buffer() + '/' + network.capacity()
                    + "  优先级 " + network.priority()), false);
        }
        return topology.networks().size();
    }

    private static int renameNetwork(CommandSourceStack source, BlockPos pos, String name) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        NodePos nodePos = TopolibServer.posOf(source.getLevel(), pos);
        Network network = topology.networkAt(nodePos);
        if (network == null) {
            source.sendFailure(literal("该位置没有网络"));
            return 0;
        }
        String cleaned = name == null || name.trim().isEmpty() ? null : name.trim();
        if (!topology.renameNetwork(network.id(), cleaned)) {
            source.sendFailure(literal("改名失败"));
            return 0;
        }
        source.sendSuccess(() -> literal("网络 " + network.id()
                + (cleaned == null ? " 已清空名称" : " 已改名为 " + cleaned)), true);
        return 1;
    }

    private static int excludeList(CommandSourceStack source, BlockPos pos) {        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        NodePos nodePos = TopolibServer.posOf(source.getLevel(), pos);
        if (!topology.isRegistered(nodePos)) {
            source.sendFailure(literal("该位置没有已登记的节点"));
            return 0;
        }
        Set<NodePos> excluded = topology.excludedOf(nodePos);
        if (excluded.isEmpty()) {
            source.sendSuccess(() -> literal("排除表为空"), false);
            return 1;
        }
        source.sendSuccess(() -> literal("排除表 " + excluded.size() + " 条："), false);
        for (NodePos target : excluded) {
            source.sendSuccess(() -> literal("  " + target), false);
        }
        return excluded.size();
    }

    /** 等价于界面上的「重置自动」：删自动边 + 清排除表。 */
    private static int resetAuto(CommandSourceStack source, BlockPos pos) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        NodePos nodePos = TopolibServer.posOf(source.getLevel(), pos);
        if (!topology.isRegistered(nodePos)) {
            source.sendFailure(literal("该位置没有已登记的节点"));
            return 0;
        }
        int removed = topology.clearAutoLinks(nodePos);
        int cleared = topology.clearExcluded(nodePos);
        source.sendSuccess(() -> literal("已删除 " + removed + " 条自动边，清空 " + cleared + " 条排除记录"), true);
        return removed + cleared;
    }

    private static int setEdge(CommandSourceStack source, BlockPos from, BlockPos to,
                               int capacity, int loss) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        NodePos fromPos = TopolibServer.posOf(source.getLevel(), from);
        NodePos toPos = TopolibServer.posOf(source.getLevel(), to);
        EdgeAttrs existing = topology.edgeAttrsBetween(fromPos, toPos);
        if (existing == null) {
            source.sendFailure(literal("两点之间没有直接连接"));
            return 0;
        }
        EdgeAttrs updated = new EdgeAttrs(capacity, existing.rateLimit, existing.latencyTicks,
                loss, existing.priority, existing.tier, existing.auto, existing.enabled);
        if (!topology.setEdgeAttrs(fromPos, toPos, updated)) {
            source.sendFailure(literal("修改边属性失败"));
            return 0;
        }
        source.sendSuccess(() -> literal("已设置边 " + fromPos + " → " + toPos
                + "：每 tick 上限 " + capacity + "，损耗 " + loss + "/10000"), true);
        return 1;
    }

    /**
     * 按字段 key 改设置；key 与界面共用 {@link com.bandybus.topolib.neoforge.net.TopolibNetwork#applyField}。
     */
    private static int setField(CommandSourceStack source, BlockPos pos, String key, int value) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        NodePos nodePos = TopolibServer.posOf(source.getLevel(), pos);
        NodeSettings settings = topology.settingsAt(nodePos);
        if (settings == null) {
            source.sendFailure(literal("该位置没有已登记的节点"));
            return 0;
        }
        NodeSettings updated = applyField(settings, key, value);
        if (updated == null) {
            source.sendFailure(literal("不认识的设置字段：" + key));
            return 0;
        }
        if (!topology.updateSettings(nodePos, updated)) {
            source.sendFailure(literal("写回设置失败"));
            return 0;
        }
        source.sendSuccess(() -> literal("已设置 " + nodePos + " 的 " + key + " = " + value), true);
        return 1;
    }

    private static NodeSettings applyField(NodeSettings settings, String key, int value) {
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

    private static int setRate(CommandSourceStack source, BlockPos pos, int rate) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        NodePos nodePos = TopolibServer.posOf(source.getLevel(), pos);
        NodeSettings settings = topology.settingsAt(nodePos);
        if (settings == null) {
            source.sendFailure(literal("该位置没有已登记的节点"));
            return 0;
        }
        topology.updateSettings(nodePos, settings.withRate(rate));
        source.sendSuccess(() -> literal("已把 " + nodePos + " 的速率设置为 " + rate), true);
        return 1;
    }

    private static Topology requireTopology(CommandSourceStack source) {
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(literal("拓扑尚未初始化"));
            return null;
        }
        return TopolibServer.topology(source.getServer());
    }

    private static int countMembers(Topology topology, Network network) {
        int count = 0;
        for (NodePos pos : topology.nodes()) {
            Network own = topology.networkAt(pos);
            if (own != null && own.id().equals(network.id())) {
                count++;
            }
        }
        return count;
    }

    private static Component literal(String text) {
        return Component.literal(text);
    }
}
