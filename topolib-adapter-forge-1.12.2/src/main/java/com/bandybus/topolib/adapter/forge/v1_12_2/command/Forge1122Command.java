package com.bandybus.topolib.adapter.forge.v1_12_2.command;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.core.Topology;
import net.minecraft.command.CommandBase;
import net.minecraft.command.CommandException;
import net.minecraft.command.ICommandSender;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.text.TextComponentString;

/** 1.12.2 最小诊断命令，用来在真实服务端验证适配器是否装好。 */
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
        return "/topolib1122 status";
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
        sender.sendMessage(new TextComponentString("[topolib] nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()
                + " version=" + topology.version()));
    }
}
