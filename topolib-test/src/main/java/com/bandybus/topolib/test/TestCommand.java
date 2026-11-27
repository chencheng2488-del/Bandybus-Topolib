package com.bandybus.topolib.test;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.forge.TopolibApi;
import com.bandybus.topolib.forge.TopolibServer;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

/**
 * {@code /topolibtest} —— 测试载体的命令面。
 *
 * <p><b>未实机验证</b>：编译通过，运行时行为需要进游戏确认。</p>
 */
public final class TestCommand {

    private TestCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolibtest")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("create")
                        .then(Commands.argument("kind", StringArgumentType.word())
                                .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                        .executes(context -> create(context.getSource(),
                                                StringArgumentType.getString(context, "kind"),
                                                BlockPosArgument.getLoadedBlockPos(context, "pos"), 0L))
                                        .then(Commands.argument("initial", IntegerArgumentType.integer(0))
                                                .executes(context -> create(context.getSource(),
                                                        StringArgumentType.getString(context, "kind"),
                                                        BlockPosArgument.getLoadedBlockPos(context, "pos"),
                                                        IntegerArgumentType.getInteger(context, "initial")))))))
                .then(Commands.literal("remove")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> remove(context.getSource(),
                                        BlockPosArgument.getLoadedBlockPos(context, "pos")))))
                .then(Commands.literal("link")
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .executes(context -> link(context.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(context, "from"),
                                                BlockPosArgument.getLoadedBlockPos(context, "to"))))))
                .then(Commands.literal("unlink")
                        .then(Commands.argument("from", BlockPosArgument.blockPos())
                                .then(Commands.argument("to", BlockPosArgument.blockPos())
                                        .executes(context -> unlink(context.getSource(),
                                                BlockPosArgument.getLoadedBlockPos(context, "from"),
                                                BlockPosArgument.getLoadedBlockPos(context, "to"))))))
                .then(Commands.literal("scan")
                        .executes(context -> scan(context.getSource(), 1))
                        .then(Commands.argument("times", IntegerArgumentType.integer(1, 100))
                                .executes(context -> scan(context.getSource(),
                                        IntegerArgumentType.getInteger(context, "times")))))
                .then(Commands.literal("settle")
                        .executes(context -> settle(context.getSource(), 1))
                        .then(Commands.argument("times", IntegerArgumentType.integer(1, 1000))
                                .executes(context -> settle(context.getSource(),
                                        IntegerArgumentType.getInteger(context, "times")))))
                .then(Commands.literal("clear")
                        .executes(context -> clear(context.getSource())))
                .then(Commands.literal("info")
                        .then(Commands.argument("pos", BlockPosArgument.blockPos())
                                .executes(context -> info(context.getSource(),
                                        BlockPosArgument.getLoadedBlockPos(context, "pos"))))));
    }

    private static int create(CommandSourceStack source, String kindName, BlockPos pos, long initial) {
        if (!ready(source)) {
            return 0;
        }
        TypeId kind = TestNodes.parseKind(kindName);
        if (kind == null) {
            source.sendFailure(literal("未知类型：" + kindName + "（可用 source/sink/store/relay/scanner）"));
            return 0;
        }
        TestNodes.VirtualStorage storage =
                TestHarness.create(source.getLevel(), pos, kind, initial);
        if (storage == null) {
            source.sendFailure(literal("该位置已有节点或登记失败：" + pos.toShortString()));
            return 0;
        }
        source.sendSuccess(() -> literal("已创建 " + kindName + " 于 " + pos.toShortString()
                + "，初始 " + storage.amount() + '/' + storage.capacity()), false);
        return 1;
    }

    private static int remove(CommandSourceStack source, BlockPos pos) {
        if (!ready(source)) {
            return 0;
        }
        if (!TestHarness.remove(source.getLevel(), pos)) {
            source.sendFailure(literal("该位置没有测试节点"));
            return 0;
        }
        source.sendSuccess(() -> literal("已删除 " + pos.toShortString()), false);
        return 1;
    }

    private static int link(CommandSourceStack source, BlockPos from, BlockPos to) {
        if (!ready(source)) {
            return 0;
        }
        Topology topology = TestHarness.topology(source.getLevel());
        ConnectResult result = topology.connect(
                TopolibServer.posOf(source.getLevel(), from),
                TopolibServer.posOf(source.getLevel(), to));
        if (result == ConnectResult.OK || result == ConnectResult.ALREADY) {
            source.sendSuccess(() -> literal("连接结果：" + result), false);
            return 1;
        }
        source.sendFailure(literal("连接被拒绝：" + result));
        return 0;
    }

    private static int unlink(CommandSourceStack source, BlockPos from, BlockPos to) {
        if (!ready(source)) {
            return 0;
        }
        boolean removed = TestHarness.topology(source.getLevel()).disconnect(
                TopolibServer.posOf(source.getLevel(), from),
                TopolibServer.posOf(source.getLevel(), to));
        source.sendSuccess(() -> literal(removed ? "已断开" : "原本就没有连接"), false);
        return removed ? 1 : 0;
    }

    private static int scan(CommandSourceStack source, int times) {
        if (!ready(source)) {
            return 0;
        }
        Topology topology = TestHarness.topology(source.getLevel());
        int changed = 0;
        for (int i = 0; i < times; i++) {
            changed += topology.scan();
        }
        int total = changed;
        source.sendSuccess(() -> literal("扫描 " + times + " 次，共变动 " + total + " 条连接"), false);
        return total;
    }

    private static int settle(CommandSourceStack source, int times) {
        if (!ready(source)) {
            return 0;
        }
        Topology topology = TestHarness.topology(source.getLevel());
        long moved = 0L;
        for (int i = 0; i < times; i++) {
            moved += topology.settle().moved();
        }
        long total = moved;
        source.sendSuccess(() -> literal("结算 " + times + " 次，共搬运 " + total), false);
        return (int) Math.min(Integer.MAX_VALUE, total);
    }

    /** 清空全部虚拟节点：让截图/手测每次从同样的状态开始。 */
    private static int clear(CommandSourceStack source) {
        if (!ready(source)) {
            return 0;
        }
        Topology topology = TestHarness.topology(source.getLevel());
        int cleared = 0;
        for (NodePos pos : topology.nodes()) {
            if (topology.unregister(pos)) {
                cleared++;
            }
        }
        TestHarness.clear();
        int total = cleared;
        source.sendSuccess(() -> literal("已清空 " + total + " 个测试节点"), true);
        return cleared;
    }

    private static int info(CommandSourceStack source, BlockPos pos) {
        if (!ready(source)) {
            return 0;
        }
        ServerLevel level = source.getLevel();
        NodePos nodePos = TopolibServer.posOf(level, pos);
        Topology topology = TestHarness.topology(level);
        if (!topology.isRegistered(nodePos)) {
            source.sendFailure(literal("该位置没有已登记的节点"));
            return 0;
        }
        NodeType type = topology.typeAt(nodePos);
        TestNodes.VirtualStorage storage = TestHarness.storage(level, pos);
        Network network = topology.networkAt(nodePos);
        source.sendSuccess(() -> literal("节点 " + nodePos + " 类型 " + type.id()), false);
        if (storage != null) {
            source.sendSuccess(() -> literal("  容器 " + storage.amount() + '/' + storage.capacity()), false);
        }
        if (network == null) {
            source.sendSuccess(() -> literal("  网络：无"), false);
        } else {
            source.sendSuccess(() -> literal("  网络 " + network.id() + " 缓冲 "
                    + network.buffer() + '/' + network.capacity()
                    + " 出边 " + topology.linksFrom(nodePos).size()), false);
        }
        List<com.bandybus.topolib.core.Diagnostic> diagnostics = topology.diagnose();
        source.sendSuccess(() -> literal("  全局诊断 " + diagnostics.size() + " 条"), false);
        return 1;
    }

    private static boolean ready(CommandSourceStack source) {
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(literal("拓扑尚未初始化"));
            return false;
        }
        return true;
    }

    private static Component literal(String text) {
        return Component.literal(text);
    }
}
