package com.bandybus.topolib.forge.v1_16_5;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.command.CommandSource;
import net.minecraft.command.Commands;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.StringTextComponent;
import net.minecraft.entity.player.ServerPlayerEntity;

/** 1.16.5 /topolib 诊断命令。 */
public final class TopolibCommand {

    private TopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSource> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .executes(context -> status(context.getSource()))
                .then(Commands.literal("status").executes(context -> status(context.getSource())))
                .then(Commands.literal("test").executes(context -> test(context.getSource()))));
    }

    private static int status(CommandSource source) {
        if (!TopolibServer.isReady(source.getServer())) {
            source.sendFailure(new StringTextComponent("拓扑尚未初始化"));
            return 0;
        }
        com.bandybus.topolib.core.Topology topology = TopolibServer.topology(source.getServer());
        source.sendSuccess(new StringTextComponent("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        return 1;
    }

    private static int test(CommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayerOrException();
        BlockPos pos = TopolibTestNodes.create(player);
        TopolibNetwork.sendOpenGui(player, pos);
        source.sendSuccess(new StringTextComponent("test node at " + pos.getX()
                + " " + pos.getY() + " " + pos.getZ()), false);
        return 1;
    }
}
