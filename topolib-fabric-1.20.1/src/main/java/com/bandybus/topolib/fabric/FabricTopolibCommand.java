package com.bandybus.topolib.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Fabric /topolib 诊断命令。 */
public final class FabricTopolibCommand {

    private FabricTopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .executes(context -> status(context.getSource()))
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(Commands.literal("test").executes(context -> test(context.getSource())))
                .then(Commands.literal("stackmode")
                        .then(Commands.literal("source").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.SOURCE)))
                        .then(Commands.literal("sink").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.SINK)))
                        .then(Commands.literal("both").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.BOTH)))));
    }

    private static int status(CommandSourceStack source) {
        if (!TopolibFabricServer.isReady(source.getServer())) {
            source.sendFailure(Component.literal("拓扑尚未初始化"));
            return 0;
        }
        var topology = TopolibFabricServer.topology(source.getServer());
        source.sendSuccess(() -> Component.literal("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        return 1;
    }

    private static int stackmode(CommandSourceStack source, com.bandybus.topolib.api.StackDirection direction)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var topology = TopolibFabricServer.topology(source.getServer());
        var node = TopolibFabricServer.posOf(player.serverLevel(), player.blockPosition());
        if (!topology.isRegistered(node)) {
            source.sendFailure(Component.literal("当前方块不是 Topolib 节点"));
            return 0;
        }
        topology.setStackDirection(node, direction);
        source.sendSuccess(() -> Component.literal("stackmode=" + direction), false);
        return 1;
    }

    private static int test(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPos pos = FabricTestNodes.create(player);
        com.bandybus.topolib.fabric.net.FabricNetwork.sendOpenGui(player, pos);
        source.sendSuccess(() -> Component.literal("test node at " + pos.getX()
                + " " + pos.getY() + " " + pos.getZ()), false);
        return 1;
    }
}
