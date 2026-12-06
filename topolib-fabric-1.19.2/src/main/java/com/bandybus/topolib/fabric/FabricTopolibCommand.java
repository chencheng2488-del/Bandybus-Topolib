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
                .then(Commands.literal("linkertest").executes(context -> linkertest(context.getSource())))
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
        source.sendSuccess(Component.literal("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        return 1;
    }

    private static int stackmode(CommandSourceStack source, com.bandybus.topolib.api.StackDirection direction)
            throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        var topology = TopolibFabricServer.topology(source.getServer());
        var node = TopolibFabricServer.posOf(player.getLevel(), player.blockPosition());
        if (!topology.isRegistered(node)) {
            source.sendFailure(Component.literal("当前方块不是 Topolib 节点"));
            return 0;
        }
        topology.setStackDirection(node, direction);
        source.sendSuccess(Component.literal("stackmode=" + direction), false);
        return 1;
    }

    private static int linkertest(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!TopolibFabricServer.isReady(source.getServer())) {
            source.sendFailure(Component.literal("拓扑尚未初始化"));
            return 0;
        }
        FabricTestNodes.ensureTypes();
        BlockPos a = player.blockPosition().offset(1, -1, 0);
        BlockPos b = player.blockPosition().offset(3, -1, 0);
        player.getLevel().setBlockAndUpdate(a, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        player.getLevel().setBlockAndUpdate(b, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        var topology = TopolibFabricServer.topology(player.server);
        var pa = TopolibFabricServer.posOf(player.getLevel(), a);
        var pb = TopolibFabricServer.posOf(player.getLevel(), b);
        if (!topology.isRegistered(pa)) {
            topology.register(pa, TopolibFabricApi.nodeTypes().require(FabricTestNodes.SOURCE), null);
        }
        if (!topology.isRegistered(pb)) {
            topology.register(pb, TopolibFabricApi.nodeTypes().require(FabricTestNodes.SINK), null);
        }
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(FabricItems.LINKER));
        source.sendSuccess(Component.literal("linkertest a=" + pa + " b=" + pb), false);
        System.out.println("[SELFTESTFABRIC] linkertest a=" + pa + " b=" + pb);
        return 1;
    }

    private static int test(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        BlockPos pos = FabricTestNodes.create(player);
        com.bandybus.topolib.fabric.net.FabricNetwork.sendOpenGui(player, pos);
        source.sendSuccess(Component.literal("test node at " + pos.getX()
                + " " + pos.getY() + " " + pos.getZ()), false);
        return 1;
    }
}
