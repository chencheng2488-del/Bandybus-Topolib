package com.bandybus.topolib.forge;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.core.Diagnostic;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;

import java.util.List;

/**
 * {@code /topolib} 命令：查看、校验、统计。
 *
 * <p>命令是这套库"可观测性"的最小体现：出问题时管理员需要的是
 * "哪一段堵了、哪个端点断了"，而不是"能不能传"。</p>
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
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(literal("拓扑尚未初始化"));
            return 0;
        }
        Topology topology = TopolibServer.topology(source.getServer());
        ServerLevel level = source.getLevel();
        NodePos nodePos = TopolibServer.posOf(level, pos);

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
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(literal("拓扑尚未初始化"));
            return 0;
        }
        List<Diagnostic> diagnostics = TopolibServer.topology(source.getServer()).diagnose();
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
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(literal("拓扑尚未初始化"));
            return 0;
        }
        Topology topology = TopolibServer.topology(source.getServer());
        source.sendSuccess(() -> literal("节点 " + topology.nodeCount()
                + "  网络 " + topology.networks().size()
                + "  版本 " + topology.version()), false);
        for (Network network : topology.networks()) {
            source.sendSuccess(() -> literal("  " + network.id()
                    + "  缓冲 " + network.buffer() + '/' + network.capacity()), false);
        }
        return topology.networks().size();
    }

    private static int setRate(CommandSourceStack source, BlockPos pos, int rate) {
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(literal("拓扑尚未初始化"));
            return 0;
        }
        Topology topology = TopolibServer.topology(source.getServer());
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

    private static Component literal(String text) {
        return Component.literal(text);
    }
}
