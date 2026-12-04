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
