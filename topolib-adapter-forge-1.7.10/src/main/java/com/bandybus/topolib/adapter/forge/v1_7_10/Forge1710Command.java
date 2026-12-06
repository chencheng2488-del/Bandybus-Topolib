package com.bandybus.topolib.adapter.forge.v1_7_10;

import com.bandybus.topolib.core.Topology;
import net.minecraft.command.CommandBase;
import net.minecraft.command.ICommandSender;
import net.minecraft.util.ChatComponentText;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.item.ItemStack;
import net.minecraft.world.WorldServer;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.adapter.forge.v1_7_10.world.Forge1710WorldAccess;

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
        if (args.length > 0 && "linkertest".equals(args[0])) {
            if (!(sender instanceof EntityPlayerMP)) return;
            EntityPlayerMP player = (EntityPlayerMP) sender;
            net.minecraft.world.WorldServer world = (net.minecraft.world.WorldServer) player.worldObj;
            Forge1710TestNodes.ensureTypes();
            int px = net.minecraft.util.MathHelper.floor_double(player.posX);
            int py = net.minecraft.util.MathHelper.floor_double(player.posY);
            int pz = net.minecraft.util.MathHelper.floor_double(player.posZ);
            int ax = px + 1;
            int ay = py - 1;
            int az = pz;
            int bx = px + 3;
            int by = py - 1;
            int bz = pz;
            world.setBlock(ax, ay, az, net.minecraft.init.Blocks.stone);
            world.setBlock(bx, by, bz, net.minecraft.init.Blocks.stone);
            NodePos a = Forge1710Server.posOf(world, ax, ay, az);
            NodePos b = Forge1710Server.posOf(world, bx, by, bz);
            if (!topology.isRegistered(a)) {
                topology.register(a, Forge1710Api.nodeTypes().require(Forge1710TestNodes.SOURCE), null);
            }
            if (!topology.isRegistered(b)) {
                topology.register(b, Forge1710Api.nodeTypes().require(Forge1710TestNodes.SINK), null);
            }
            player.inventory.setInventorySlotContents(player.inventory.currentItem,
                    new ItemStack(com.bandybus.topolib.adapter.forge.v1_7_10.item.Forge1710Items.LINKER));
            com.bandybus.topolib.adapter.forge.v1_7_10.net.Forge1710Network.sendLinkTest(
                    player, ax, ay, az, bx, by, bz);
            sender.addChatMessage(new ChatComponentText("[topolib] linkertest a=" + a + " b=" + b));
            System.out.println("[SELFTEST1710] linkertest a=" + a + " b=" + b);
            return;
        }
        if (args.length > 0 && "test".equals(args[0])) {
            if (!(sender instanceof EntityPlayerMP)) return;
            EntityPlayerMP player = (EntityPlayerMP) sender;
            String dimension = Forge1710WorldAccess.dimensionOf((WorldServer) player.worldObj).toString();
            for (NodePos node : topology.nodes()) {
                if (node.dimension().toString().equals(dimension)) {
                    com.bandybus.topolib.adapter.forge.v1_7_10.net.Forge1710Network.INSTANCE.sendTo(
                            new com.bandybus.topolib.adapter.forge.v1_7_10.net.Forge1710Network.OpenGuiMessage(
                                    node.x(), node.y(), node.z()), player);
                    sender.addChatMessage(new ChatComponentText("[topolib] 已打开 " + node.x() + " " + node.y() + " " + node.z()));
                    return;
                }
            }
            sender.addChatMessage(new ChatComponentText("[topolib] 当前维度没有节点"));
            return;
        }
        sender.addChatMessage(new ChatComponentText("[topolib] nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()));
    }
}
