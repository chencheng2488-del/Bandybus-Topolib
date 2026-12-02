package com.bandybus.topolib.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextComponent;
import net.minecraft.server.level.ServerPlayer;

/** Fabric /topolib 诊断命令。 */
public final class FabricTopolibCommand {

    private FabricTopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .executes(context -> status(context.getSource()))
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(Commands.literal("test").executes(context -> test(context.getSource()))));
    }

    private static int status(CommandSourceStack source) {
        if (!TopolibFabricServer.isReady(source.getServer())) {
            source.sendFailure(new TextComponent("拓扑尚未初始化"));
            return 0;
        }
        var topology = TopolibFabricServer.topology(source.getServer());
        source.sendSuccess(new TextComponent("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        return 1;
    }

    private static int test(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPos pos = FabricTestNodes.create(player);
        com.bandybus.topolib.fabric.net.FabricNetwork.sendOpenGui(player, pos);
        source.sendSuccess(new TextComponent("test node at " + pos.getX()
                + " " + pos.getY() + " " + pos.getZ()), false);
        return 1;
    }
}
