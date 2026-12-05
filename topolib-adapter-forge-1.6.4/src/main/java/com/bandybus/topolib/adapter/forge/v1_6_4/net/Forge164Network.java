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

    /** 把 linkertest 的两个坐标发给客户端（客户端不读取自身位置字段）。 */
    public static void sendLinkPos(EntityPlayerMP player, int x1, int y1, int z1,
                                   int x2, int y2, int z2) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(2);
            out.writeInt(x1);
            out.writeInt(y1);
            out.writeInt(z1);
            out.writeInt(x2);
            out.writeInt(y2);
            out.writeInt(z2);
            Packet250CustomPayload packet = PacketDispatcher.getPacket(CHANNEL, bytes.toByteArray());
            PacketDispatcher.sendPacketToPlayer(packet, (Player) player);
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] packet_error " + exception);
        }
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
            if (op == 2) {
                int x1 = in.readInt();
                int y1 = in.readInt();
                int z1 = in.readInt();
                int x2 = in.readInt();
                int y2 = in.readInt();
                int z2 = in.readInt();
                try {
                    Class.forName("com.bandybus.topolib.adapter.forge.v1_6_4.client.Forge164ClientAuto")
                            .getMethod("setLinkPositions", int.class, int.class, int.class,
                                    int.class, int.class, int.class)
                            .invoke(null, x1, y1, z1, x2, y2, z2);
                    System.out.println("[SELFTEST164] link_positions " + x1 + " " + y1 + " " + z1
                            + " / " + x2 + " " + y2 + " " + z2);
                } catch (Exception reflectionError) {
                    System.out.println("[SELFTEST164] link_positions_reflect_error " + reflectionError);
                }
                return;
            }
            int x = in.readInt();
            int y = in.readInt();
            int z = in.readInt();
            if (op == 0) {
                try {
                    Class.forName("com.bandybus.topolib.adapter.forge.v1_6_4.client.ClientGuiOpen").getMethod("open").invoke(null);
                    System.out.println("[SELFTEST164] screen_open");
                } catch (Exception reflectionError) {
                    System.out.println("[SELFTEST164] client_gui_reflect_error " + reflectionError);
                }
            } else {
                System.out.println("[SELFTEST164] ping " + x + " " + y + " " + z);
            }
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] packet_handle_error " + exception);
        }
    }
}
