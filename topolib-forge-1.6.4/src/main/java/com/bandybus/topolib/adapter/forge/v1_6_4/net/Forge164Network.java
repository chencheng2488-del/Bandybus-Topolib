package com.bandybus.topolib.adapter.forge.v1_6_4.net;

import com.bandybus.topolib.adapter.forge.v1_6_4.Forge164Runtime;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.StackDirection;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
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
import java.util.UUID;

/**
 * 1.6.4 网络协议：
 * 0 OpenGui(x,y,z)、1 Ping、2 link_positions、
 * 3 RequestState(x,y,z)、4 StateSnapshot、5 SetFilter(x,y,z,8×String)。
 */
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

    public static void requestState(int x, int y, int z) {
        send(null, 3, x, y, z);
    }

    public static void setStackDirection(int x, int y, int z, String mode) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(6);
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            out.writeUTF(mode);
            PacketDispatcher.sendPacketToServer(
                    PacketDispatcher.getPacket(CHANNEL, bytes.toByteArray()));
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] packet_error " + exception);
        }
    }

    public static void setFilter(int x, int y, int z, String[] values) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(5);
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            for (int i = 0; i < 8; i++) {
                out.writeUTF(values != null && i < values.length && values[i] != null
                        ? values[i] : "");
            }
            PacketDispatcher.sendPacketToServer(
                    PacketDispatcher.getPacket(CHANNEL, bytes.toByteArray()));
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] packet_error " + exception);
        }
    }

    /** 把 linkertest 的两个坐标发给客户端。 */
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
            PacketDispatcher.sendPacketToPlayer(
                    PacketDispatcher.getPacket(CHANNEL, bytes.toByteArray()), (Player) player);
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

    public static void sendState(EntityPlayerMP player, int x, int y, int z) {
        try {
            Topology topology = Forge164Runtime.topology();
            NodePos pos = posOf(x, y, z);
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(4);
            out.writeInt(x);
            out.writeInt(y);
            out.writeInt(z);
            if (!topology.isRegistered(pos)) {
                out.writeUTF("");
                out.writeLong(-1L);
                out.writeLong(0L);
                out.writeLong(0L);
                out.writeInt(0);
                out.writeUTF(StackDirection.BOTH.name());
                for (int i = 0; i < 8; i++) {
                    out.writeUTF("");
                }
            } else {
                com.bandybus.topolib.api.NodeType type = topology.typeAt(pos);
                Network network = topology.networkAt(pos);
                NodeFilterSpec filter = topology.nodeFilterSpec(pos);
                out.writeUTF(type == null ? "" : type.id().toString());
                out.writeLong(network == null ? -1L : network.id().value());
                out.writeLong(network == null ? topology.nodeBuffer(pos) : network.buffer());
                out.writeLong(network == null ? topology.nodeBufferCapacity(pos) : network.capacity());
                out.writeInt(topology.linksFrom(pos).size());
                StackDirection direction = topology.stackDirectionAt(pos);
                out.writeUTF(direction == null ? StackDirection.BOTH.name() : direction.name());
                out.writeUTF(joinTypes(filter.allowTypes()));
                out.writeUTF(joinTypes(filter.denyTypes()));
                out.writeUTF(joinResources(filter.allowResources()));
                out.writeUTF(joinResources(filter.denyResources()));
                out.writeUTF(joinTypes(filter.allowDimensions()));
                out.writeUTF(joinTypes(filter.denyDimensions()));
                out.writeUTF(joinOwners(filter.allowOwners()));
                out.writeUTF(joinOwners(filter.denyOwners()));
            }
            PacketDispatcher.sendPacketToPlayer(
                    PacketDispatcher.getPacket(CHANNEL, bytes.toByteArray()), (Player) player);
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] packet_error " + exception);
        }
    }

    private static void applyFilter(EntityPlayerMP player, int x, int y, int z, String[] values) {
        try {
            Forge164Runtime.bindFor(player);
            Topology topology = Forge164Runtime.topology();
            NodePos pos = posOf(x, y, z);
            if (!topology.isRegistered(pos)) {
                System.out.println("[SELFTEST164] filter_ignored unregistered " + pos);
                return;
            }
            NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
            addTypes(builder, values[0], true);
            addTypes(builder, values[1], false);
            addResources(builder, values[2], true);
            addResources(builder, values[3], false);
            addTypes(builder, values[4], true);
            addTypes(builder, values[5], false);
            addOwners(builder, values[6], true);
            addOwners(builder, values[7], false);
            NodeFilterSpec spec = builder.build();
            topology.setNodeFilter(pos, spec);
            Forge164Runtime.persist();
            System.out.println("[SELFTEST164] filter_set " + pos
                    + " allowTypes=" + spec.allowTypes() + " denyTypes=" + spec.denyTypes());
            sendState(player, x, y, z);
        } catch (Exception exception) {
            System.out.println("[SELFTEST164] filter_error " + exception);
        }
    }

    private static NodePos posOf(int x, int y, int z) {
        return new NodePos(TypeId.of("minecraft", "dim_0"), x, y, z);
    }

    private static String joinTypes(java.util.Set<TypeId> values) {
        StringBuilder builder = new StringBuilder();
        for (TypeId value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static String joinResources(java.util.Set<ResourceKey> values) {
        StringBuilder builder = new StringBuilder();
        for (ResourceKey value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static String joinOwners(java.util.Set<UUID> values) {
        StringBuilder builder = new StringBuilder();
        for (UUID value : values) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(value);
        }
        return builder.toString();
    }

    private static void addTypes(NodeFilterSpec.Builder builder, String text, boolean allow) {
        for (String part : split(text)) {
            TypeId id = TypeId.parse(part);
            if (allow) {
                builder.allowType(id);
            } else {
                builder.denyType(id);
            }
        }
    }

    private static void addResources(NodeFilterSpec.Builder builder, String text, boolean allow) {
        for (String part : split(text)) {
            int colon = part.indexOf(':');
            if (colon <= 0 || colon == part.length() - 1) {
                throw new IllegalArgumentException("bad resource: " + part);
            }
            ResourceKey key = ResourceKey.of(part.substring(0, colon), part.substring(colon + 1));
            if (allow) {
                builder.allowResource(key);
            } else {
                builder.denyResource(key);
            }
        }
    }

    private static void addOwners(NodeFilterSpec.Builder builder, String text, boolean allow) {
        for (String part : split(text)) {
            UUID owner = UUID.fromString(part);
            if (allow) {
                builder.allowOwner(owner);
            } else {
                builder.denyOwner(owner);
            }
        }
    }

    private static java.util.List<String> split(String text) {
        java.util.List<String> result = new java.util.ArrayList<String>();
        if (text == null || text.trim().isEmpty()) {
            return result;
        }
        for (String part : text.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                result.add(trimmed);
            }
        }
        return result;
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
            if (op == 3) {
                int x = in.readInt();
                int y = in.readInt();
                int z = in.readInt();
                if (player instanceof EntityPlayerMP) {
                    sendState((EntityPlayerMP) player, x, y, z);
                }
                return;
            }
            if (op == 4) {
                int x = in.readInt();
                int y = in.readInt();
                int z = in.readInt();
                String typeId = in.readUTF();
                long networkId = in.readLong();
                long buffer = in.readLong();
                long capacity = in.readLong();
                int links = in.readInt();
                String direction = in.readUTF();
                String[] fields = new String[8];
                for (int i = 0; i < fields.length; i++) {
                    fields[i] = in.readUTF();
                }
                try {
                    Class.forName("com.bandybus.topolib.adapter.forge.v1_6_4.client.ClientGuiOpen")
                            .getMethod("acceptState", int.class, int.class, int.class,
                                    String.class, long.class, long.class, long.class,
                                    int.class, String.class, String[].class)
                            .invoke(null, x, y, z, typeId, networkId, buffer, capacity,
                                    links, direction, fields);
                } catch (Exception reflectionError) {
                    System.out.println("[SELFTEST164] state_reflect_error " + reflectionError);
                }
                return;
            }
            if (op == 6) {
                int x = in.readInt();
                int y = in.readInt();
                int z = in.readInt();
                String mode = in.readUTF();
                if (player instanceof EntityPlayerMP) {
                    Forge164Runtime.bindFor((EntityPlayerMP) player);
                    Topology topology = Forge164Runtime.topology();
                    NodePos pos = posOf(x, y, z);
                    if (topology.isRegistered(pos)) {
                        topology.setStackDirection(pos, StackDirection.valueOf(mode.toUpperCase()));
                        Forge164Runtime.persist();
                        System.out.println("[SELFTEST164] stackmode=" + mode + " " + pos);
                    }
                    sendState((EntityPlayerMP) player, x, y, z);
                }
                return;
            }
            if (op == 5) {
                int x = in.readInt();
                int y = in.readInt();
                int z = in.readInt();
                String[] fields = new String[8];
                for (int i = 0; i < fields.length; i++) {
                    fields[i] = in.readUTF();
                }
                if (player instanceof EntityPlayerMP) {
                    applyFilter((EntityPlayerMP) player, x, y, z, fields);
                }
                return;
            }
            int x = in.readInt();
            int y = in.readInt();
            int z = in.readInt();
            if (op == 0) {
                try {
                    Class.forName("com.bandybus.topolib.adapter.forge.v1_6_4.client.ClientGuiOpen")
                            .getMethod("open", int.class, int.class, int.class)
                            .invoke(null, x, y, z);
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
