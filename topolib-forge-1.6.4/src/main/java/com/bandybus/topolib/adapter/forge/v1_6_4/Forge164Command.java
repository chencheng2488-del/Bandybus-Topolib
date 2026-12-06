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
        if (args.length > 0 && "gui".equalsIgnoreCase(args[0])) {
            if (sender instanceof net.minecraft.entity.player.EntityPlayerMP) {
                Forge164Runtime.bindFor((net.minecraft.entity.player.EntityPlayerMP) sender);
                net.minecraft.util.ChunkCoordinates at = sender.getPlayerCoordinates();
                com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network.openGui(
                        (net.minecraft.entity.player.EntityPlayerMP) sender, at.posX, at.posY, at.posZ);
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("[topolib] gui requested"));
            } else {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("gui 只能由玩家执行"));
            }
            return;
        }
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
        if (args.length > 0 && "linkertest".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof net.minecraft.entity.player.EntityPlayerMP)) {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("linkertest 只能由玩家执行"));
                return;
            }
            net.minecraft.entity.player.EntityPlayerMP player =
                    (net.minecraft.entity.player.EntityPlayerMP) sender;
            net.minecraft.util.ChunkCoordinates at = player.getPlayerCoordinates();
            int ax = at.posX + 1;
            int ay = at.posY - 1;
            int az = at.posZ;
            int bx = at.posX + 3;
            int by = at.posY - 1;
            int bz = at.posZ;
            com.bandybus.topolib.api.NodePos a = new com.bandybus.topolib.api.NodePos(
                    com.bandybus.topolib.api.TypeId.of("minecraft", "dim_0"), ax, ay, az);
            com.bandybus.topolib.api.NodePos b = new com.bandybus.topolib.api.NodePos(
                    com.bandybus.topolib.api.TypeId.of("minecraft", "dim_0"), bx, by, bz);
            if (!Forge164Runtime.topology().isRegistered(a)) {
                Forge164Runtime.topology().register(a, Forge164Core.sourceType(), null);
            }
            if (!Forge164Runtime.topology().isRegistered(b)) {
                Forge164Runtime.topology().register(b, Forge164Core.sinkType(), null);
            }
            net.minecraft.entity.player.EntityPlayer base = player;
            base.inventory.setInventorySlotContents(base.inventory.currentItem,
                    new net.minecraft.item.ItemStack(Forge164Mod.LINKER));
            com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network.sendLinkPos(
                    player, ax, ay, az, bx, by, bz);
            String message = "[topolib] linkertest a=" + a + " b=" + b;
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
            System.out.println("[SELFTEST164] " + message);
            return;
        }
        if (args.length >= 2 && "stackmode".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof net.minecraft.entity.player.EntityPlayerMP)) {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("stackmode 只能由玩家执行"));
                return;
            }
            net.minecraft.entity.player.EntityPlayerMP player =
                    (net.minecraft.entity.player.EntityPlayerMP) sender;
            Forge164Runtime.bindFor(player);
            net.minecraft.util.ChunkCoordinates at = player.getPlayerCoordinates();
            com.bandybus.topolib.api.NodePos pos = new com.bandybus.topolib.api.NodePos(
                    com.bandybus.topolib.api.TypeId.of("minecraft", "dim_0"),
                    at.posX, at.posY, at.posZ);
            if (!Forge164Runtime.topology().isRegistered(pos)) {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("该位置没有已登记节点"));
                return;
            }
            com.bandybus.topolib.api.StackDirection direction =
                    com.bandybus.topolib.api.StackDirection.valueOf(args[1].toUpperCase());
            Forge164Runtime.topology().setStackDirection(pos, direction);
            Forge164Runtime.persist();
            com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network.sendState(
                    player, at.posX, at.posY, at.posZ);
            String message = "[topolib] stackmode=" + direction;
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
            System.out.println("[SELFTEST164] " + message + " " + pos);
            return;
        }
        if (args.length > 0 && "statetest".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof net.minecraft.entity.player.EntityPlayerMP)) {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("statetest 只能由玩家执行"));
                return;
            }
            net.minecraft.entity.player.EntityPlayerMP player =
                    (net.minecraft.entity.player.EntityPlayerMP) sender;
            Forge164Runtime.bindFor(player);
            net.minecraft.util.ChunkCoordinates at = player.getPlayerCoordinates();
            com.bandybus.topolib.api.NodePos pos = new com.bandybus.topolib.api.NodePos(
                    com.bandybus.topolib.api.TypeId.of("minecraft", "dim_0"),
                    at.posX, at.posY, at.posZ);
            if (!Forge164Runtime.topology().isRegistered(pos)) {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("该位置没有已登记节点"));
                return;
            }
            String message = "[topolib] state direction="
                    + Forge164Runtime.topology().stackDirectionAt(pos)
                    + " allowTypes=" + Forge164Runtime.topology().nodeFilterSpec(pos).allowTypes()
                    + " denyTypes=" + Forge164Runtime.topology().nodeFilterSpec(pos).denyTypes();
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
            System.out.println("[SELFTEST164] statetest " + pos + " " + message);
            return;
        }
        if (args.length > 0 && "filtertest".equalsIgnoreCase(args[0])) {
            if (!(sender instanceof net.minecraft.entity.player.EntityPlayerMP)) {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("filtertest 只能由玩家执行"));
                return;
            }
            net.minecraft.entity.player.EntityPlayerMP player =
                    (net.minecraft.entity.player.EntityPlayerMP) sender;
            Forge164Runtime.bindFor(player);
            net.minecraft.util.ChunkCoordinates at = player.getPlayerCoordinates();
            com.bandybus.topolib.api.NodePos pos = new com.bandybus.topolib.api.NodePos(
                    com.bandybus.topolib.api.TypeId.of("minecraft", "dim_0"),
                    at.posX, at.posY, at.posZ);
            if (!Forge164Runtime.topology().isRegistered(pos)) {
                Forge164Runtime.topology().register(pos, Forge164Core.sourceType(), null);
            }
            if (Forge164Runtime.topology().stackDirectionAt(pos) == null) {
                Forge164Runtime.topology().setStackDirection(pos,
                        com.bandybus.topolib.api.StackDirection.BOTH);
            }
            com.bandybus.topolib.adapter.forge.v1_6_4.net.Forge164Network.openGui(
                    player, at.posX, at.posY, at.posZ);
            String message = "[topolib] filtertest pos=" + pos;
            sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
            System.out.println("[SELFTEST164] " + message);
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
        if (args.length >= 7 && "link".equalsIgnoreCase(args[0])) {
            Forge164Runtime.bind(sender.getEntityWorld());
            try {
                int x1 = Integer.parseInt(args[1]);
                int y1 = Integer.parseInt(args[2]);
                int z1 = Integer.parseInt(args[3]);
                int x2 = Integer.parseInt(args[4]);
                int y2 = Integer.parseInt(args[5]);
                int z2 = Integer.parseInt(args[6]);
                net.minecraft.world.World world = sender.getEntityWorld();
                com.bandybus.topolib.api.NodePos a = Forge164Runtime.nodePos(world, x1, y1, z1);
                com.bandybus.topolib.api.NodePos b = Forge164Runtime.nodePos(world, x2, y2, z2);
                if (!Forge164Runtime.topology().isRegistered(a)) {
                    Forge164Runtime.topology().register(a, Forge164Core.sourceType(), null);
                }
                if (!Forge164Runtime.topology().isRegistered(b)) {
                    Forge164Runtime.topology().register(b, Forge164Core.sinkType(), null);
                }
                com.bandybus.topolib.api.ConnectResult result = Forge164Runtime.topology().connect(a, b);
                Forge164Runtime.persist();
                String message = "[topolib] link " + a + " -> " + b + " = " + result;
                sender.sendChatToPlayer(ChatMessageComponent.createFromText(message));
                System.out.println("[SELFTEST164] " + message);
            } catch (NumberFormatException exception) {
                sender.sendChatToPlayer(ChatMessageComponent.createFromText("用法: /topolib link x1 y1 z1 x2 y2 z2"));
            }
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
