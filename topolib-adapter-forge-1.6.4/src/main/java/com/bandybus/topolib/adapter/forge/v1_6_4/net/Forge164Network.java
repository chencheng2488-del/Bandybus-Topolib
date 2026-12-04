package com.bandybus.topolib.adapter.forge.v1_6_4.net;

import cpw.mods.fml.common.network.IPacketHandler;
import cpw.mods.fml.common.network.NetworkRegistry;
import cpw.mods.fml.common.network.PacketDispatcher;
import cpw.mods.fml.common.network.Player;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.network.INetworkManager;
import net.minecraft.network.packet.Packet250CustomPayload;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;

/** 1.6.4 最小网络：OpenGui(0) / Ping(1)。 */
public final class Forge164Network implements IPacketHandler {

    public static final String CHANNEL = "topolib";

    public static void init() {
        NetworkRegistry.instance().registerChannel(new Forge164Network(), CHANNEL);
    }

    public static void openGui(EntityPlayerMP player, int x, int y, int z) {
        send(player, 0, x, y, z);
    }

    public static void ping(int x, int y, int z) {
        send(null, 1, x, y, z);
    }

    private static void send(EntityPlayerMP player, int op, int x, int y, int z) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(op);
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            Packet250CustomPayload packet = PacketDispatcher.getPacket(CHANNEL, bytes.toByteArray());
            if (player == null) {
                PacketDispatcher.sendPacketToServer(packet);
            } else {
                PacketDispatcher.sendPacketToPlayer(packet, (Player) player);
            }
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] packet_error " + exception);
        }
    }

    @Override
    public void onPacketData(INetworkManager manager, Packet250CustomPayload packet, Player player) {
        try {
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(packet.data));
            int op = in.readByte();
            int x = in.readInt();
            int y = in.readInt();
            int z = in.readInt();
            if (op == 0) {
                net.minecraft.client.Minecraft.getMinecraft().displayGuiScreen(
                        new com.bandybus.topolib.adapter.forge.v1_6_4.client.GuiTopolib164());
                System.out.println("[SELFTEST164] screen_open");
            } else {
                System.out.println("[SELFTEST164] ping " + x + " " + y + " " + z);
            }
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] packet_handle_error " + exception);
        }
    }
}
