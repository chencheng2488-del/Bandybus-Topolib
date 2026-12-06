package com.bandybus.topolib.adapter.forge.v1_12_2.net;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import io.netty.buffer.ByteBuf;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraftforge.fml.common.network.ByteBufUtils;
import net.minecraftforge.fml.common.network.NetworkRegistry;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.common.network.simpleimpl.SimpleNetworkWrapper;
import net.minecraftforge.fml.relauncher.Side;

/** 1.12.2 客户端/服务端同步。 */
public final class Forge1122Network {

    /**
     * 不在静态初始化时创建：Forge 的 FMLContainer 会在 mod construction 阶段创建
     * 自己的网络通道；如果本类被提前加载，静态 newSimpleChannel 会撞上
     * NetworkRegistry 尚未完成初始化，表现为 FML 的 NetworkRegistry NPE。
     * 因此延迟到 preInit 的 register() 里创建。
     */
    public static SimpleNetworkWrapper CHANNEL;

    private Forge1122Network() {
    }

    public static void register() {
        if (CHANNEL == null) {
            CHANNEL = NetworkRegistry.INSTANCE.newSimpleChannel("bandybus_topolib");
        }
        CHANNEL.registerMessage(RequestHandler.class, RequestState.class, 0, Side.SERVER);
        CHANNEL.registerMessage(FilterHandler.class, SetFilter.class, 2, Side.SERVER);
        // 服务端要能编码 State/Open，必须也有对应 discriminator；专用服务端用 no-op
        // handler 占位，真实客户端 handler 由 Forge1122ClientNetwork 注册。
        if (net.minecraftforge.fml.common.FMLCommonHandler.instance()
                .getSide().isServer()) {
            CHANNEL.registerMessage(NoopStateHandler.class, StateMessage.class, 1, Side.CLIENT);
            CHANNEL.registerMessage(NoopOpenHandler.class, OpenGui.class, 3, Side.CLIENT);
        }
    }

    public static final class RequestState implements IMessage {
        public BlockPos pos;

        public RequestState() {
        }

        public RequestState(BlockPos pos) {
            this.pos = pos;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            pos = BlockPos.fromLong(buf.readLong());
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(pos.toLong());
        }
    }

    public static final class StateMessage implements IMessage {
        public BlockPos pos;
        public String typeId;
        public long networkId;
        public long buffer;
        public long capacity;
        public int links;
        public String stackDirection;
        public Forge1122FilterData filter;

        public StateMessage() {
        }

        public StateMessage(BlockPos pos, String typeId, long networkId, long buffer,
                            long capacity, int links, String stackDirection,
                            Forge1122FilterData filter) {
            this.pos = pos;
            this.typeId = typeId;
            this.networkId = networkId;
            this.buffer = buffer;
            this.capacity = capacity;
            this.links = links;
            this.stackDirection = stackDirection;
            this.filter = filter;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            pos = BlockPos.fromLong(buf.readLong());
            typeId = ByteBufUtils.readUTF8String(buf);
            networkId = buf.readLong();
            buffer = buf.readLong();
            capacity = buf.readLong();
            links = buf.readInt();
            stackDirection = ByteBufUtils.readUTF8String(buf);
            filter = new Forge1122FilterData(
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf));
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(pos.toLong());
            ByteBufUtils.writeUTF8String(buf, typeId == null ? "" : typeId);
            buf.writeLong(networkId);
            buf.writeLong(buffer);
            buf.writeLong(capacity);
            buf.writeInt(links);
            ByteBufUtils.writeUTF8String(buf, stackDirection == null ? "NONE" : stackDirection);
            ByteBufUtils.writeUTF8String(buf, filter.allowTypes);
            ByteBufUtils.writeUTF8String(buf, filter.denyTypes);
            ByteBufUtils.writeUTF8String(buf, filter.allowResources);
            ByteBufUtils.writeUTF8String(buf, filter.denyResources);
            ByteBufUtils.writeUTF8String(buf, filter.allowDimensions);
            ByteBufUtils.writeUTF8String(buf, filter.denyDimensions);
            ByteBufUtils.writeUTF8String(buf, filter.allowOwners);
            ByteBufUtils.writeUTF8String(buf, filter.denyOwners);
        }
    }

    public static final class SetFilter implements IMessage {
        public BlockPos pos;
        public Forge1122FilterData filter;

        public SetFilter() {
        }

        public SetFilter(BlockPos pos, Forge1122FilterData filter) {
            this.pos = pos;
            this.filter = filter;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            pos = BlockPos.fromLong(buf.readLong());
            filter = new Forge1122FilterData(
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf),
                    ByteBufUtils.readUTF8String(buf), ByteBufUtils.readUTF8String(buf));
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(pos.toLong());
            ByteBufUtils.writeUTF8String(buf, filter.allowTypes);
            ByteBufUtils.writeUTF8String(buf, filter.denyTypes);
            ByteBufUtils.writeUTF8String(buf, filter.allowResources);
            ByteBufUtils.writeUTF8String(buf, filter.denyResources);
            ByteBufUtils.writeUTF8String(buf, filter.allowDimensions);
            ByteBufUtils.writeUTF8String(buf, filter.denyDimensions);
            ByteBufUtils.writeUTF8String(buf, filter.allowOwners);
            ByteBufUtils.writeUTF8String(buf, filter.denyOwners);
        }
    }

    public static final class OpenGui implements IMessage {
        public BlockPos pos;

        public OpenGui() {
        }

        public OpenGui(BlockPos pos) {
            this.pos = pos;
        }

        @Override
        public void fromBytes(ByteBuf buf) {
            pos = BlockPos.fromLong(buf.readLong());
        }

        @Override
        public void toBytes(ByteBuf buf) {
            buf.writeLong(pos.toLong());
        }
    }

    public static final class NoopStateHandler implements IMessageHandler<StateMessage, IMessage> {
        @Override
        public IMessage onMessage(StateMessage message, MessageContext ctx) {
            return null;
        }
    }

    public static final class NoopOpenHandler implements IMessageHandler<OpenGui, IMessage> {
        @Override
        public IMessage onMessage(OpenGui message, MessageContext ctx) {
            return null;
        }
    }

    public static final class RequestHandler implements IMessageHandler<RequestState, IMessage> {        @Override
        public IMessage onMessage(RequestState message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                StateMessage state = buildState(player, message.pos);
                if (state != null) {
                    CHANNEL.sendTo(state, player);
                }
            });
            return null;
        }
    }

    public static final class FilterHandler implements IMessageHandler<SetFilter, IMessage> {
        @Override
        public IMessage onMessage(SetFilter message, MessageContext ctx) {
            EntityPlayerMP player = ctx.getServerHandler().player;
            player.getServerWorld().addScheduledTask(() -> {
                if (!withinReach(player, message.pos)
                        || Forge1122Mod.instance() == null
                        || Forge1122Mod.instance().topology() == null) {
                    return;
                }
                NodeFilterSpec spec = message.filter.toSpec();
                if (spec == null) {
                    return;
                }
                Topology topology = Forge1122Mod.instance().topology();
                NodePos node = Forge1122NodeBindings.nodePos(
                        player.getServerWorld(), message.pos);
                topology.setNodeFilter(node, spec);
                StateMessage state = buildState(player, message.pos);
                if (state != null) {
                    CHANNEL.sendTo(state, player);
                }
            });
            return null;
        }
    }

    private static StateMessage buildState(EntityPlayerMP player, BlockPos pos) {
        if (player == null || pos == null || Forge1122Mod.instance() == null
                || Forge1122Mod.instance().topology() == null) {
            return null;
        }
        Topology topology = Forge1122Mod.instance().topology();
        NodePos node = Forge1122NodeBindings.nodePos(player.getServerWorld(), pos);
        TypeId type = topology.typeAt(node) == null ? null : topology.typeAt(node).id();
        if (type == null) {
            return null;
        }
        Network network = topology.networkAt(node);
        NodeFilterSpec spec = topology.nodeFilterSpec(node);
        com.bandybus.topolib.api.StackDirection direction = topology.stackDirectionAt(node);
        return new StateMessage(pos, type.toString(),
                network == null ? -1L : network.id().value(),
                network == null ? 0L : network.buffer(),
                network == null ? 0L : network.capacity(),
                topology.linksFrom(node).size(),
                direction == null ? "NONE" : direction.name(),
                Forge1122FilterData.fromSpec(spec));
    }

    /** 服务端状态变化后主动推一份最新状态；界面不用等下一次请求。 */
    public static void sendState(EntityPlayerMP player, BlockPos pos) {
        StateMessage state = buildState(player, pos);
        if (state != null) {
            CHANNEL.sendTo(state, player);
        }
    }

    private static boolean withinReach(EntityPlayerMP player, BlockPos pos) {
        if (player == null || pos == null
                || !player.getServerWorld().isBlockLoaded(pos)) {
            return false;
        }
        return player.getDistanceSq(pos.getX() + 0.5D, pos.getY() + 0.5D,
                pos.getZ() + 0.5D) <= 64.0D;
    }
}
