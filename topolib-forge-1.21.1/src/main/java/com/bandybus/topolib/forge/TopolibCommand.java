package com.bandybus.topolib.forge;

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
                .then(Commands.literal("here")
                        .executes(context -> here(context.getSource())))
                .then(Commands.literal("gui")
                        .executes(context -> gui(context.getSource())))
                .then(Commands.literal("linkertest")
                        .executes(context -> linkertest(context.getSource())))
                .then(Commands.literal("stackmode")
                        .then(Commands.argument("mode",
                                        com.mojang.brigadier.arguments.StringArgumentType.word())
                                .executes(context -> stackmode(context.getSource(),
                                        com.mojang.brigadier.arguments.StringArgumentType
                                                .getString(context, "mode")))))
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
                                                IntegerArgumentType.getInteger(context, "rate")))))));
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
     * 按字段 key 改设置；key 与界面共用 {@link com.bandybus.topolib.forge.net.TopolibNetwork#applyField}。
     */
    private static int setField(CommandSourceStack source, BlockPos pos, String key, int value) {
        source.sendFailure(literal("1.21.1 Forge 未接设置界面"));
        return 0;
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

    private static int here(CommandSourceStack source) {
        if (!(source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) {
            source.sendFailure(literal("here 只能由玩家执行"));
            return 0;
        }
        Topology topology = TopolibServer.topology(((net.minecraft.server.level.ServerLevel) player.level()).getServer());
        com.bandybus.topolib.api.NodePos pos = TopolibServer.posOf(((net.minecraft.server.level.ServerLevel) player.level()), player.blockPosition());
        boolean added = !topology.isRegistered(pos)
                && topology.register(pos, TopolibApi.nodeTypes().require(TopolibMod.TEST_TYPE), null);
        source.sendSuccess(() -> literal("[topolib] here " + pos + " added=" + added), false);
        return 1;
    }

    private static int linkertest(CommandSourceStack source) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        if (!(source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) {
            source.sendFailure(literal("linkertest 只能由玩家执行"));
            return 0;
        }
        net.minecraft.server.level.ServerLevel level =
                (net.minecraft.server.level.ServerLevel) player.level();
        net.minecraft.core.BlockPos a = player.blockPosition().offset(1, -1, 0);
        net.minecraft.core.BlockPos b = player.blockPosition().offset(3, -1, 0);
        level.setBlockAndUpdate(a, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        com.bandybus.topolib.api.NodePos na = TopolibServer.posOf(level, a);
        com.bandybus.topolib.api.NodePos nb = TopolibServer.posOf(level, b);
        com.bandybus.topolib.api.NodeType type =
                TopolibApi.nodeTypes().require(TopolibMod.TEST_TYPE);
        if (!topology.isRegistered(na)) {
            topology.register(na, type, player.getUUID());
        }
        if (!topology.isRegistered(nb)) {
            topology.register(nb, TopolibApi.nodeTypes().require(TopolibMod.TEST_SINK),
                    player.getUUID());
        }
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(
                        com.bandybus.topolib.forge.item.TopolibItems.LINKER.get()));
        source.sendSuccess(() -> literal("[topolib] linkertest a=" + a + " b=" + b), false);
        return 1;
    }

    private static int stackmode(CommandSourceStack source, String mode) {
        Topology topology = requireTopology(source);
        if (topology == null) {
            return 0;
        }
        if (!(source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) {
            source.sendFailure(literal("stackmode 只能由玩家执行"));
            return 0;
        }
        com.bandybus.topolib.api.StackDirection direction;
        try {
            direction = com.bandybus.topolib.api.StackDirection.valueOf(
                    mode.toUpperCase(java.util.Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            source.sendFailure(literal("方向只能是 source / sink / both"));
            return 0;
        }
        net.minecraft.core.BlockPos at = player.blockPosition();
        com.bandybus.topolib.api.NodePos pos = TopolibServer.posOf(
                (net.minecraft.server.level.ServerLevel) player.level(), at);
        if (!topology.isRegistered(pos)) {
            source.sendFailure(literal("该位置没有已登记的节点：" + pos));
            return 0;
        }
        if (!topology.setStackDirection(pos, direction)) {
            source.sendFailure(literal("设置 Stack 方向失败"));
            return 0;
        }
        source.sendSuccess(() -> literal("[topolib] stackmode=" + direction.name()), false);
        com.bandybus.topolib.forge.net.TopolibSimpleNetwork.sendState(player,
                at.getX(), at.getY(), at.getZ());
        return 1;
    }

    private static int gui(CommandSourceStack source) {
        if (source.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
            net.minecraft.core.BlockPos at = player.blockPosition();
            com.bandybus.topolib.forge.net.TopolibSimpleNetwork.openGui(player, at.getX(), at.getY(), at.getZ());
            source.sendSuccess(() -> literal("[topolib] gui requested"), false);
            return 1;
        }
        source.sendFailure(literal("gui 只能由玩家执行"));
        return 0;
    }

    private static Component literal(String text) {
        return Component.literal(text);
    }
}
