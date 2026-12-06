package com.bandybus.topolib.fabric;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.command.ServerCommandSource;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.math.BlockPos;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.TypeId;
import net.minecraft.text.LiteralText;

/** Fabric 1.16.5 /topolib 诊断命令。 */
public final class FabricTopolibCommand {

    private FabricTopolibCommand() {
    }

    public static void register(CommandDispatcher<ServerCommandSource> dispatcher) {
        dispatcher.register(CommandManager.literal("topolib")
                .executes(context -> status(context.getSource()))
                .then(CommandManager.literal("test")
                        .executes(context -> test(context.getSource())))
                .then(CommandManager.literal("linkertest")
                        .executes(context -> linkertest(context.getSource())))
                .then(CommandManager.literal("stackmode")
                        .then(CommandManager.literal("source").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.SOURCE)))
                        .then(CommandManager.literal("sink").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.SINK)))
                        .then(CommandManager.literal("both").executes(context -> stackmode(context.getSource(), com.bandybus.topolib.api.StackDirection.BOTH)))));
    }

    private static int linkertest(ServerCommandSource source) {
        try {
            return linkertest0(source);
        } catch (Throwable throwable) {
            TopolibFabricMod.LOGGER.error("linkertest command failed", throwable);
            source.sendError(new LiteralText("linkertest failed: " + throwable));
            return 0;
        }
    }

    private static int linkertest0(ServerCommandSource source) throws CommandSyntaxException {
        ServerPlayerEntity player = source.getPlayer();
        TypeId sourceId = TypeId.of("bandybus_topolib_test", "source");
        TypeId sinkId = TypeId.of("bandybus_topolib_test", "sink");
        if (TopolibFabricApi.nodeTypes().get(sourceId) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(sourceId, LocalizedText.literal("linker source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(com.bandybus.topolib.api.LinkRule.outbound(sinkId))
                    .build());
        }
        if (TopolibFabricApi.nodeTypes().get(sinkId) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(sinkId, LocalizedText.literal("linker sink"))
                    .roles(NodeRole.ACCEPT)
                    .linkRule(com.bandybus.topolib.api.LinkRule.inbound(sourceId))
                    .build());
        }
        BlockPos a = player.getBlockPos().add(1, -1, 0);
        BlockPos b = player.getBlockPos().add(3, -1, 0);
        player.getServerWorld().setBlockState(a, net.minecraft.block.Blocks.STONE.getDefaultState());
        player.getServerWorld().setBlockState(b, net.minecraft.block.Blocks.STONE.getDefaultState());
        com.bandybus.topolib.api.NodePos pa = TopolibFabricServer.posOf(player.getServerWorld(), a);
        com.bandybus.topolib.api.NodePos pb = TopolibFabricServer.posOf(player.getServerWorld(), b);
        com.bandybus.topolib.core.Topology topology = TopolibFabricServer.topology(player.getServer());
        if (!topology.isRegistered(pa)) {
            topology.register(pa, TopolibFabricApi.nodeTypes().require(sourceId), null);
        }
        if (!topology.isRegistered(pb)) {
            topology.register(pb, TopolibFabricApi.nodeTypes().require(sinkId), null);
        }
        player.setStackInHand(net.minecraft.util.Hand.MAIN_HAND,
                new net.minecraft.item.ItemStack(FabricItems.LINKER));
        source.sendFeedback(new LiteralText("linkertest a=" + pa + " b=" + pb), false);
        System.out.println("[SELFTESTFABRIC] linkertest a=" + pa + " b=" + pb);
        return 1;
    }

    private static int test(ServerCommandSource source) {
        try {
            return test0(source);
        } catch (Throwable throwable) {
            TopolibFabricMod.LOGGER.error("test command failed", throwable);
            source.sendError(new LiteralText("test failed: " + throwable));
            return 0;
        }
    }

    private static int test0(ServerCommandSource source) {
        ServerPlayerEntity player;
        try {
            player = source.getPlayer();
        } catch (CommandSyntaxException exception) {
            source.sendError(new LiteralText("需要玩家执行"));
            return 0;
        }
        TypeId id = TypeId.of("bandybus_topolib_test", "ui");
        if (TopolibFabricApi.nodeTypes().get(id) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(id, LocalizedText.literal("Topolib UI test"))
                    .roles(NodeRole.OFFER)
                    .build());
        }
        BlockPos pos = player.getBlockPos();
        com.bandybus.topolib.api.NodePos node = TopolibFabricServer.posOf(player.getServerWorld(), pos);
        TopolibFabricServer.topology(player.getServer()).register(node,
                TopolibFabricApi.nodeTypes().require(id), player.getUuid());
        FabricNetwork.sendOpen(player, pos);
        source.sendFeedback(new LiteralText("test node: " + pos), false);
        return 1;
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
    private static int stackmode(ServerCommandSource source, com.bandybus.topolib.api.StackDirection direction) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        net.minecraft.server.network.ServerPlayerEntity player = source.getPlayer();
        if (player == null) return 0;
        com.bandybus.topolib.core.Topology topology = TopolibFabricServer.topology(source.getMinecraftServer());
        com.bandybus.topolib.api.NodePos node = TopolibFabricServer.posOf(player.getServerWorld(), player.getBlockPos());
        topology.setStackDirection(node, direction);
        source.sendFeedback(new net.minecraft.text.LiteralText("stackmode=" + direction), false);
        return 1;
    }
}