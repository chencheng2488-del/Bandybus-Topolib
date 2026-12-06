package com.bandybus.topolib.adapter.forge.v1_7_10.net;

import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.adapter.forge.v1_7_10.Forge1710Server;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import cpw.mods.fml.common.FMLCommonHandler;
import cpw.mods.fml.common.network.simpleimpl.IMessage;
import cpw.mods.fml.common.network.simpleimpl.IMessageHandler;
import cpw.mods.fml.common.network.simpleimpl.MessageContext;
import cpw.mods.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import cpw.mods.fml.relauncher.Side;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.world.WorldServer;

import java.util.Set;

/** 1.7.10 SimpleNetworkWrapper：状态查询、过滤写回、打开界面、状态回包。 */
public final class Forge1710Network {

    public static final SimpleNetworkWrapper INSTANCE =
            new SimpleNetworkWrapper("bandybus_topolib");

    private static boolean initialized;

    private Forge1710Network() {
    }

    public static void init() {
        if (initialized) return;
        initialized = true;
        INSTANCE.registerMessage(RequestStateHandler.class, RequestStateMessage.class, 0, Side.SERVER);
        INSTANCE.registerMessage(SetFilterHandler.class, SetFilterMessage.class, 1, Side.SERVER);
        INSTANCE.registerMessage(OpenGuiHandler.class, OpenGuiMessage.class, 2, Side.CLIENT);
        INSTANCE.registerMessage(StateHandler.class, StateMessage.class, 3, Side.CLIENT);
        INSTANCE.registerMessage(LinkTestHandler.class, LinkTestMessage.class, 4, Side.CLIENT);
    }

    public static void sendLinkTest(EntityPlayerMP player, int ax, int ay, int az,
                                    int bx, int by, int bz) {
        INSTANCE.sendTo(new LinkTestMessage(ax, ay, az, bx, by, bz), player);
    }

    public static void sendState(EntityPlayerMP player, int x, int y, int z) {
        StateMessage state = stateOf(player, x, y, z);
        if (state != null) INSTANCE.sendTo(state, player);
    }

    public static StateMessage stateOf(EntityPlayerMP player, int x, int y, int z) {
        Topology topology = Forge1710Server.topology(player.mcServer);
        NodePos node = Forge1710Server.posOf((WorldServer) player.worldObj, x, y, z);
        if (!topology.isRegistered(node)) return null;
        NodeType type = topology.typeAt(node);
        Network network = topology.networkAt(node);
        NodeFilterSpec filter = topology.nodeFilterSpec(node);
        return new StateMessage(x, y, z, type == null ? "unknown" : type.id().toString(),
                network == null ? -1L : network.id().value(),
                topology.nodeBuffer(node), topology.nodeBufferCapacity(node),
                topology.linksFrom(node).size(), filter);
    }

    public static final class RequestStateMessage implements IMessage {
        int x, y, z;
        public RequestStateMessage() {}
        public RequestStateMessage(int x, int y, int z) { this.x=x; this.y=y; this.z=z; }
        @Override public void fromBytes(ByteBuf buf) { x=buf.readInt(); y=buf.readInt(); z=buf.readInt(); }
        @Override public void toBytes(ByteBuf buf) { buf.writeInt(x); buf.writeInt(y); buf.writeInt(z); }
    }

    public static final class RequestStateHandler implements IMessageHandler<RequestStateMessage, IMessage> {
        @Override public IMessage onMessage(RequestStateMessage msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player != null) sendState(player, msg.x, msg.y, msg.z);
            return null;
        }
    }

    public static final class SetFilterMessage implements IMessage {
        int x, y, z;
        FilterData filter;
        public SetFilterMessage() { filter = new FilterData(); }
        public SetFilterMessage(int x, int y, int z, FilterData filter) {
            this.x=x; this.y=y; this.z=z; this.filter=filter;
        }
        @Override public void fromBytes(ByteBuf buf) {
            x=buf.readInt(); y=buf.readInt(); z=buf.readInt();
            filter = new FilterData();
            filter.allowTypes = readUtf(buf); filter.denyTypes = readUtf(buf);
            filter.allowResources = readUtf(buf); filter.denyResources = readUtf(buf);
            filter.allowDimensions = readUtf(buf); filter.denyDimensions = readUtf(buf);
            filter.allowOwners = readUtf(buf); filter.denyOwners = readUtf(buf);
        }
        @Override public void toBytes(ByteBuf buf) {
            buf.writeInt(x); buf.writeInt(y); buf.writeInt(z);
            writeUtf(buf, filter.allowTypes); writeUtf(buf, filter.denyTypes);
            writeUtf(buf, filter.allowResources); writeUtf(buf, filter.denyResources);
            writeUtf(buf, filter.allowDimensions); writeUtf(buf, filter.denyDimensions);
            writeUtf(buf, filter.allowOwners); writeUtf(buf, filter.denyOwners);
        }
    }

    public static final class SetFilterHandler implements IMessageHandler<SetFilterMessage, IMessage> {
        @Override public IMessage onMessage(SetFilterMessage msg, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().playerEntity;
            if (player == null) return null;
            Topology topology = Forge1710Server.topology(player.mcServer);
            NodePos node = Forge1710Server.posOf((WorldServer) player.worldObj, msg.x, msg.y, msg.z);
            if (!topology.isRegistered(node)) return null;
            topology.setNodeFilter(node, toSpec(msg.filter));
            sendState(player, msg.x, msg.y, msg.z);
            return null;
        }
    }

    public static final class LinkTestMessage implements IMessage {
        public int ax, ay, az, bx, by, bz;
        public LinkTestMessage() {}
        public LinkTestMessage(int ax, int ay, int az, int bx, int by, int bz) {
            this.ax = ax; this.ay = ay; this.az = az;
            this.bx = bx; this.by = by; this.bz = bz;
        }
        @Override public void fromBytes(ByteBuf buf) {
            ax = buf.readInt(); ay = buf.readInt(); az = buf.readInt();
            bx = buf.readInt(); by = buf.readInt(); bz = buf.readInt();
        }
        @Override public void toBytes(ByteBuf buf) {
            buf.writeInt(ax); buf.writeInt(ay); buf.writeInt(az);
            buf.writeInt(bx); buf.writeInt(by); buf.writeInt(bz);
        }
    }

    public static final class LinkTestHandler implements IMessageHandler<LinkTestMessage, IMessage> {
        @Override public IMessage onMessage(LinkTestMessage msg, MessageContext ctx) {
            try {
                Class.forName("com.bandybus.topolib.adapter.forge.v1_7_10.client.Forge1710ClientTest")
                        .getMethod("setLinkPositions", int.class, int.class, int.class,
                                int.class, int.class, int.class)
                        .invoke(null, msg.ax, msg.ay, msg.az, msg.bx, msg.by, msg.bz);
            } catch (Exception exception) {
                System.out.println("[SELFTEST1710] link_positions_reflect_error " + exception);
            }
            return null;
        }
    }

    public static final class StateMessage implements IMessage {
        public int x, y, z;
        public String typeId;
        public long network, buffer, capacity;
        public int links;
        public FilterData filter;
        public StateMessage() { filter = new FilterData(); }
        public StateMessage(int x, int y, int z, String typeId, long network, long buffer,
                            long capacity, int links, NodeFilterSpec spec) {
            this.x=x; this.y=y; this.z=z; this.typeId=typeId; this.network=network;
            this.buffer=buffer; this.capacity=capacity; this.links=links;
            this.filter = FilterData.fromSpec(spec);
        }
        @Override public void fromBytes(ByteBuf buf) {
            x=buf.readInt(); y=buf.readInt(); z=buf.readInt();
            typeId=readUtf(buf); network=buf.readLong(); buffer=buf.readLong();
            capacity=buf.readLong(); links=buf.readInt();
            filter = new FilterData();
            filter.allowTypes=readUtf(buf); filter.denyTypes=readUtf(buf);
            filter.allowResources=readUtf(buf); filter.denyResources=readUtf(buf);
            filter.allowDimensions=readUtf(buf); filter.denyDimensions=readUtf(buf);
            filter.allowOwners=readUtf(buf); filter.denyOwners=readUtf(buf);
        }
        @Override public void toBytes(ByteBuf buf) {
            buf.writeInt(x); buf.writeInt(y); buf.writeInt(z);
            writeUtf(buf, typeId); buf.writeLong(network); buf.writeLong(buffer);
            buf.writeLong(capacity); buf.writeInt(links);
            writeUtf(buf, filter.allowTypes); writeUtf(buf, filter.denyTypes);
            writeUtf(buf, filter.allowResources); writeUtf(buf, filter.denyResources);
            writeUtf(buf, filter.allowDimensions); writeUtf(buf, filter.denyDimensions);
            writeUtf(buf, filter.allowOwners); writeUtf(buf, filter.denyOwners);
        }
    }

    public static final class StateHandler implements IMessageHandler<StateMessage, IMessage> {
        @Override public IMessage onMessage(StateMessage msg, MessageContext ctx) {
            if (FMLCommonHandler.instance().getSide().isClient()) {
                com.bandybus.topolib.adapter.forge.v1_7_10.client.TopolibClientState.accept(msg);
                com.bandybus.topolib.adapter.forge.v1_7_10.client.TopolibClientHooks.refresh();
            }
            return null;
        }
    }

    public static final class OpenGuiMessage implements IMessage {
        int x, y, z;
        public OpenGuiMessage() {}
        public OpenGuiMessage(int x, int y, int z) { this.x=x; this.y=y; this.z=z; }
        @Override public void fromBytes(ByteBuf buf) { x=buf.readInt(); y=buf.readInt(); z=buf.readInt(); }
        @Override public void toBytes(ByteBuf buf) { buf.writeInt(x); buf.writeInt(y); buf.writeInt(z); }
    }

    public static final class OpenGuiHandler implements IMessageHandler<OpenGuiMessage, IMessage> {
        @Override public IMessage onMessage(OpenGuiMessage msg, MessageContext ctx) {
            if (FMLCommonHandler.instance().getSide().isClient()) {
                com.bandybus.topolib.adapter.forge.v1_7_10.client.TopolibClientHooks.open(msg.x, msg.y, msg.z);
            }
            return null;
        }
    }

    public static final class FilterData {
        public String allowTypes, denyTypes, allowResources, denyResources;
        public String allowDimensions, denyDimensions, allowOwners, denyOwners;

        public FilterData() {
            allowTypes=denyTypes=allowResources=denyResources="";
            allowDimensions=denyDimensions=allowOwners=denyOwners="";
        }

        static FilterData fromSpec(NodeFilterSpec spec) {
            FilterData data = new FilterData();
            data.allowTypes = join(spec.allowTypes()); data.denyTypes = join(spec.denyTypes());
            data.allowResources = joinResources(spec.allowResources());
            data.denyResources = joinResources(spec.denyResources());
            data.allowDimensions = join(spec.allowDimensions());
            data.denyDimensions = join(spec.denyDimensions());
            data.allowOwners = joinOwners(spec.allowOwners());
            data.denyOwners = joinOwners(spec.denyOwners());
            return data;
        }
    }

    private static NodeFilterSpec toSpec(FilterData data) {
        NodeFilterSpec.Builder builder = NodeFilterSpec.builder();
        parseTypes(data.allowTypes, builder::allowType);
        parseTypes(data.denyTypes, builder::denyType);
        parseTypes(data.allowDimensions, builder::allowDimension);
        parseTypes(data.denyDimensions, builder::denyDimension);
        parseResources(data.allowResources, builder::allowResource);
        parseResources(data.denyResources, builder::denyResource);
        parseOwners(data.allowOwners, builder::allowOwner);
        parseOwners(data.denyOwners, builder::denyOwner);
        return builder.build();
    }

    private static void parseTypes(String text, java.util.function.Consumer<TypeId[]> consumer) {
        if (text == null || text.trim().isEmpty()) return;
        String[] parts = text.split(",");
        TypeId[] values = new TypeId[parts.length];
        for (int i=0;i<parts.length;i++) values[i]=TypeId.parse(parts[i].trim());
        consumer.accept(values);
    }

    private static void parseResources(String text,
                                       java.util.function.Consumer<com.bandybus.topolib.api.ResourceKey[]> consumer) {
        if (text == null || text.trim().isEmpty()) return;
        String[] parts = text.split(",");
        com.bandybus.topolib.api.ResourceKey[] values =
                new com.bandybus.topolib.api.ResourceKey[parts.length];
        for (int i=0;i<parts.length;i++) values[i]=com.bandybus.topolib.api.ResourceKey.of(TypeId.parse(parts[i].trim()));
        consumer.accept(values);
    }

    private static void parseOwners(String text, java.util.function.Consumer<java.util.UUID[]> consumer) {
        if (text == null || text.trim().isEmpty()) return;
        String[] parts = text.split(",");
        java.util.UUID[] values = new java.util.UUID[parts.length];
        for (int i=0;i<parts.length;i++) values[i]=java.util.UUID.fromString(parts[i].trim());
        consumer.accept(values);
    }

    private static String join(Set<TypeId> values) {
        StringBuilder b = new StringBuilder();
        for (TypeId value : values) { if (b.length()>0) b.append(','); b.append(value); }
        return b.toString();
    }
    private static String joinResources(Set<com.bandybus.topolib.api.ResourceKey> values) {
        StringBuilder b = new StringBuilder();
        for (com.bandybus.topolib.api.ResourceKey value : values) { if (b.length()>0) b.append(','); b.append(value); }
        return b.toString();
    }
    private static String joinOwners(Set<java.util.UUID> values) {
        StringBuilder b = new StringBuilder();
        for (java.util.UUID value : values) { if (b.length()>0) b.append(','); b.append(value); }
        return b.toString();
    }

    private static void writeUtf(ByteBuf buf, String value) {
        byte[] bytes = (value == null ? "" : value).getBytes(java.nio.charset.StandardCharsets.UTF_8);
        buf.writeInt(bytes.length);
        buf.writeBytes(bytes);
    }
    private static String readUtf(ByteBuf buf) {
        int length = buf.readInt();
        byte[] bytes = new byte[length];
        buf.readBytes(bytes);
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }
}
