package com.bandybus.topolib.neoforge1206;

import com.bandybus.topolib.core.Diagnostic;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.StackDirection;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge1206.net.TopolibNetwork;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.core.BlockPos;

/** NeoForge 1.20.6 的诊断/测试命令（含 Stack 方向设置）。 */
public final class TopolibCommand {

    /** 命令测试节点用的类型；只由 {@code /topolib test} 创建，不注册玩法内容。 */
    private static final TypeId TEST_TYPE = TypeId.of("bandybus_topolib_test", "ui");

    private TopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .then(Commands.literal("stats").executes(context -> stats(context.getSource())))
                .then(Commands.literal("validate").executes(context -> validate(context.getSource())))
                .then(Commands.literal("test").executes(context -> openTest(context.getSource())))
                .then(Commands.literal("stackmode")
                        .then(Commands.literal("source")
                                .executes(context -> stackMode(context.getSource(), StackDirection.SOURCE)))
                        .then(Commands.literal("sink")
                                .executes(context -> stackMode(context.getSource(), StackDirection.SINK)))
                        .then(Commands.literal("both")
                                .executes(context -> stackMode(context.getSource(), StackDirection.BOTH))))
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

    /**
     * 在玩家脚下登记一个测试节点并打开它的界面。
     *
     * <p>{@code /topolib stackmode} 以玩家所在方块位置查节点，所以测试节点必须落在
     * 玩家脚下，界面上点 Stack 按钮才会改到界面里显示的那个节点。</p>
     */
    private static int openTest(CommandSourceStack source) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception exception) {
            source.sendFailure(Component.literal("需要玩家执行"));
            return 0;
        }
        ensureTestType();
        Topology topology = TopolibServer.topology(source.getServer());
        BlockPos pos = player.blockPosition();
        NodePos node = TopolibServer.posOf(player.serverLevel(), pos);
        if (!topology.isRegistered(node)) {
            topology.register(node, TopolibApi.nodeTypes().require(TEST_TYPE), null);
        }
        TopolibNetwork.openGui(player, pos);
        source.sendSuccess(() -> Component.literal("test node at "
                + pos.getX() + " " + pos.getY() + " " + pos.getZ()), false);
        return 1;
    }

    /** 界面上的 Stack 按钮最终走这里：命令改服务端拓扑，再把新状态推回客户端。 */
    private static int stackMode(CommandSourceStack source, StackDirection direction) {
        ServerPlayer player;
        try {
            player = source.getPlayerOrException();
        } catch (Exception exception) {
            source.sendFailure(Component.literal("stackmode 只能由玩家执行"));
            return 0;
        }
        Topology topology = TopolibServer.topology(source.getServer());
        NodePos node = TopolibServer.posOf(player.serverLevel(), player.blockPosition());
        if (!topology.isRegistered(node)) {
            source.sendFailure(Component.literal("该位置没有已登记节点，先执行 /topolib test"));
            return 0;
        }
        if (!TopolibAccess.canModify(topology, node, player)) {
            source.sendFailure(Component.literal("没有修改该节点的权限"));
            return 0;
        }
        if (!topology.setStackDirection(node, direction)) {
            source.sendFailure(Component.literal("设置 Stack 方向失败"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("stackmode=" + direction), false);
        TopolibNetwork.pushState(player, player.blockPosition());
        return 1;
    }

    private static void ensureTestType() {
        if (TopolibApi.nodeTypes().get(TEST_TYPE) == null) {
            TopolibApi.registerNodeType(NodeType.builder(TEST_TYPE,
                            LocalizedText.literal("Topolib UI test"))
                    .roles(NodeRole.OFFER)
                    .build());
        }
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
