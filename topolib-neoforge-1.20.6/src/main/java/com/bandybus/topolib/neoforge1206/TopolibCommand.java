package com.bandybus.topolib.neoforge1206;

import com.bandybus.topolib.core.Diagnostic;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;

/** NeoForge 1.20.4 的只读诊断命令。 */
public final class TopolibCommand {

    private TopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .then(Commands.literal("stats").executes(context -> stats(context.getSource())))
                .then(Commands.literal("validate").executes(context -> validate(context.getSource())))
                .then(Commands.literal("test").executes(context -> openTest(context.getSource())))
                .then(Commands.literal("linkertest").executes(context -> giveLinker(context.getSource()))));
    }

    private static int stats(CommandSourceStack source) {
        Topology topology = TopolibServer.topology(source.getServer());
        source.sendSuccess(() -> Component.literal("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        for (Network network : topology.networks()) {
            source.sendSuccess(() -> Component.literal("network " + network.id()
                    + " buffer=" + network.buffer() + "/" + network.capacity()), false);
        }
        return 1;
    }

    private static int openTest(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception exception) {
            source.sendFailure(Component.literal("需要玩家执行"));
            return 0;
        }
        Topology topology = TopolibServer.topology(source.getServer());
        String dimension = player.serverLevel().dimension().location().toString();
        BlockPos target = null;
        for (NodePos node : topology.nodes()) {
            if (node.dimension().toString().equals(dimension)) {
                target = new BlockPos(node.x(), node.y(), node.z());
                break;
            }
        }
        if (target == null) {
            source.sendFailure(Component.literal("当前维度没有已登记节点"));
            return 0;
        }
        final BlockPos opened = target;
        com.bandybus.topolib.neoforge1206.net.TopolibNetwork.openGui(player, opened);
        source.sendSuccess(() -> Component.literal("已打开 " + opened), false);
        return 1;
    }

    private static int giveLinker(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception exception) {
            return 0;
        }
        player.getInventory().add(new ItemStack(com.bandybus.topolib.neoforge1206.item.TopolibItems.LINKER.get()));
        source.sendSuccess(() -> Component.literal("已给予链接器"), false);
        return 1;
    }

    private static int validate(CommandSourceStack source) {
        Topology topology = TopolibServer.topology(source.getServer());
        java.util.List<Diagnostic> diagnostics = topology.diagnose();
        if (diagnostics.isEmpty()) {
            source.sendSuccess(() -> Component.literal("validate: no problems"), false);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("validate: " + diagnostics.size() + " problem(s)"), false);
        for (int i = 0; i < diagnostics.size() && i < 20; i++) {
            Diagnostic diagnostic = diagnostics.get(i);
            source.sendSuccess(() -> Component.literal("  " + diagnostic), false);
        }
        return diagnostics.size();
    }
}
