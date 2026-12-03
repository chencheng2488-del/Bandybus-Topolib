package com.bandybus.topolib.fabric;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.text.LiteralText;

/** Fabric 1.16.5 /topolib 诊断命令。 */
public final class FabricTopolibCommand {

    private FabricTopolibCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("topolib")
                .executes(context -> status(context.getSource())));
    }

    private static int status(ServerCommandSource source) {
        if (!TopolibFabricServer.isReady(source.getMinecraftServer())) {
            source.sendError(new LiteralText("拓扑尚未初始化"));
            return 0;
        }
        com.bandybus.topolib.core.Topology topology = TopolibFabricServer.topology(source.getMinecraftServer());
        source.sendFeedback(new LiteralText("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        return 1;
    }
}
