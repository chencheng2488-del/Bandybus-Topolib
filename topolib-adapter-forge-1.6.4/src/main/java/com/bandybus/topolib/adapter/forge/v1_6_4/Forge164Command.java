package com.bandybus.topolib.adapter.forge.v1_6_4;

import net.minecraft.command.ICommand;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatMessageComponent;

import java.util.Collections;
import java.util.List;

/** 1.6.4 原生命令：用 MCP 8.11 名称编译，发布前再 reobf。 */
public final class Forge164Command implements ICommand {

    @Override
    public String getCommandName() {
        return "topolib";
    }

    @Override
    public String getCommandUsage(ICommandSender sender) {
        return "/topolib";
    }

    @Override
    public List getCommandAliases() {
        return Collections.emptyList();
    }

    @Override
    public void processCommand(ICommandSender sender, String[] args) {
        if (args.length > 0 && "here".equalsIgnoreCase(args[0])) {
            Forge164Runtime.bind(sender.getEntityWorld());
            net.minecraft.util.ChunkCoordinates at = sender.getPlayerCoordinates();
            com.bandybus.topolib.api.NodePos pos = new com.bandybus.topolib.api.NodePos(
                    com.bandybus.topolib.api.TypeId.of("minecraft", "dim_" + sender.getEntityWorld().provider.dimensionId),
                    at.posX, at.posY, at.posZ);
            boolean ok = Forge164Runtime.topology().register(pos, Forge164Core.sourceType(), null);
            String message = "[topolib] here=" + pos + " registered=" + ok;
            Forge164Runtime.persist();
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
            System.out.println("[SELFTEST164] here " + message);
            return;
        }
        if (args.length > 0 && "scan".equalsIgnoreCase(args[0])) {
            Forge164Runtime.bind(sender.getEntityWorld());
            net.minecraft.util.ChunkCoordinates at = sender.getPlayerCoordinates();
            int added = Forge164Runtime.scan(sender.getEntityWorld(), at.posX, at.posY, at.posZ, 8);
            String message = "[topolib] scanned +" + added + " nodes=" + Forge164Runtime.topology().nodeCount();
            Forge164Runtime.persist();
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
            System.out.println("[SELFTEST164] scan " + message);
            return;
        }
        if (args.length > 0 && "stats".equalsIgnoreCase(args[0])) {
            Forge164Runtime.bind(sender.getEntityWorld());
            String message = "[topolib] nodes=" + Forge164Runtime.topology().nodeCount()
                    + " networks=" + Forge164Runtime.topology().networks().size();
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
            System.out.println("[SELFTEST164] stats " + message);
            return;
        }
        int failures = Forge164Core.selftest();
        sender.sendChatToPlayer(ChatMessageComponent.createFromText(
                "[topolib] 1.6.4 core_failures=" + failures));
        System.out.println("[SELFTEST164] command_invoked core_failures=" + failures);
    }

    @Override
    public boolean canCommandSenderUseCommand(ICommandSender sender) {
        return true;
    }

    @Override
    public List addTabCompletionOptions(ICommandSender sender, String[] args) {
        return Collections.emptyList();
    }

    @Override
    public boolean isUsernameIndex(String[] args, int index) {
        return false;
    }

    @Override
    public int compareTo(Object other) {
        return getCommandName().compareTo(((ICommand) other).getCommandName());
    }
}
