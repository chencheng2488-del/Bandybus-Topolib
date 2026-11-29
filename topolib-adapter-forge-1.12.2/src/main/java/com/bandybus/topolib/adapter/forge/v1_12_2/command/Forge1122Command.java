package com.bandybus.topolib.adapter.forge.v1_12_2.command;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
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
        return "topolib1122";
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "/topolib1122 status|test";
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
