package com.bandybus.topolib.forge.v1_18_2;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerPlayer;

/** 1.16.5 /topolib 诊断命令。 */
public final class TopolibCommand {

    private TopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .executes(context -> status(context.getSource()))
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(Commands.literal("test").executes(context -> test(context.getSource())))
                .then(Commands.literal("stackmode")
                        .then(Commands.literal("source").executes(context -> stackmode(context.getSource(),
                                com.bandybus.topolib.api.StackDirection.SOURCE)))
                        .then(Commands.literal("sink").executes(context -> stackmode(context.getSource(),
                                com.bandybus.topolib.api.StackDirection.SINK)))
                        .then(Commands.literal("both").executes(context -> stackmode(context.getSource(),
                                com.bandybus.topolib.api.StackDirection.BOTH)))));
    }

    private static int status(CommandSourceStack source) {
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(new TextComponent("拓扑尚未初始化"));
            return 0;
        }
        com.bandybus.topolib.core.Topology topology = TopolibServer.topology(source.getServer());
        source.sendSuccess(new TextComponent("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        return 1;
    }

    private static int test(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPos pos = TopolibTestNodes.create(player);
        com.bandybus.topolib.forge.v1_18_2.net.TopolibNetwork118.sendOpen(player, pos);
        source.sendSuccess(new TextComponent("test node at " + pos.getX()
                + " " + pos.getY() + " " + pos.getZ()), false);
        return 1;
    }

    /** 界面上的 Stack 按钮最终走这里：命令改服务端拓扑，再把新状态推回客户端。 */
    private static int stackmode(CommandSourceStack source,
                                 com.bandybus.topolib.api.StackDirection direction)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(new TextComponent("拓扑尚未初始化"));
            return 0;
        }
        com.bandybus.topolib.core.Topology topology = TopolibServer.topology(source.getServer());
        com.bandybus.topolib.api.NodePos node =
                TopolibServer.posOf(player.getLevel(), player.blockPosition());
        if (!topology.isRegistered(node)) {
            source.sendFailure(new TextComponent("该位置没有已登记节点"));
            return 0;
        }
        topology.setStackDirection(node, direction);
        source.sendSuccess(new TextComponent("stackmode=" + direction), false);
        com.bandybus.topolib.forge.v1_18_2.net.TopolibNetwork118.sendState(
                player, player.blockPosition());
        return 1;
    }
}
