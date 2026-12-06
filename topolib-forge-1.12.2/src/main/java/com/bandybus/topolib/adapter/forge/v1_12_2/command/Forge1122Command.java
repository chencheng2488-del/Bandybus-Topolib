package com.bandybus.topolib.adapter.forge.v1_12_2.command;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import com.bandybus.topolib.adapter.forge.v1_12_2.selftest.Forge1122TestNodes;
import com.bandybus.topolib.core.Topology;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;

/** 1.12.2 诊断/调试命令。 */
public final class Forge1122Command extends CommandBase {

    private final Forge1122Mod mod;

    public Forge1122Command(Forge1122Mod mod) {
        this.mod = mod;
    }

    @Override
    public String getName() {
        return "topolib";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/topolib status|test|stackmode source|sink|both";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args)
            throws CommandException {
        Topology topology = mod.topology();
        if (topology == null) {
            sender.sendMessage(new TextComponentString("[topolib] topology not ready"));
            return;
        }
        if (args.length > 1 && "stackmode".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof EntityPlayerMP)) {
                sender.sendMessage(new TextComponentString("[topolib] stackmode 只能由玩家执行"));
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) sender;
            com.bandybus.topolib.api.StackDirection direction;
            try {
                direction = com.bandybus.topolib.api.StackDirection.valueOf(
                        args[1].toUpperCase(java.util.Locale.ROOT));
            } catch (IllegalArgumentException exception) {
                sender.sendMessage(new TextComponentString(
                        "[topolib] mode 必须是 source/sink/both"));
                return;
            }
            com.bandybus.topolib.api.NodePos node =
                    com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings
                            .nodePos(player.getServerWorld(), player.getPosition());
            if (!topology.isRegistered(node)) {
                sender.sendMessage(new TextComponentString("[topolib] 该位置没有已登记节点"));
                return;
            }
            topology.setStackDirection(node, direction);
            Forge1122TestNodes.message(player, "[topolib] stackmode=" + direction);
            Forge1122Network.sendState(player, player.getPosition());
            return;
        }
        if (args.length > 0 && "test".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof EntityPlayerMP)) {
                sender.sendMessage(new TextComponentString("[topolib] test 只能由玩家执行"));
                return;
            }
            EntityPlayerMP player = (EntityPlayerMP) sender;
            BlockPos source = Forge1122TestNodes.create(player);
            Forge1122TestNodes.message(player,
                    "[topolib] 已创建自测节点 " + source.getX() + " " + source.getY() + " "
                            + source.getZ() + "；正在打开界面");
            Forge1122TestNodes.open(player, source);
            return;
        }
        sender.sendMessage(new TextComponentString("[topolib] nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()
                + " version=" + topology.version()));
    }
}
