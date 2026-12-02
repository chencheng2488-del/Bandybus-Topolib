package com.bandybus.topolib.adapter.forge.v1_7_10;

import com.bandybus.topolib.core.Topology;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;

/** 1.7.10 /topolib 诊断命令。 */
public final class Forge1710Command extends CommandBase {

    @Override
    public String getCommandName() {
        return "topolib";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/topolib";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        net.minecraft.server.MinecraftServer server = net.minecraft.server.MinecraftServer.getServer();
        if (server == null || !Forge1710Server.isReady(server)) {
            sender.addChatMessage(new ChatComponentText("[topolib] topology not ready"));
            return;
        }
        Topology topology = Forge1710Server.topology(server);
        sender.addChatMessage(new ChatComponentText("[topolib] nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()));
    }
}
