package com.bandybus.topolib.adapter.forge.v1_12_2.selftest;

import com.bandybus.topolib.adapter.forge.v1_12_2.Forge1122Mod;
import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122Api;
import com.bandybus.topolib.adapter.forge.v1_12_2.api.Forge1122NodeBindings;
import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.Map;

/**
 * 仅用于 1.12.2 实机调试的虚拟节点。
 *
 * <p>不是玩法内容：不注册方块/物品，只通过命令在玩家附近创建内存节点，
 * 用来验证 GUI/过滤/连接链路。生产附属应提供自己的方块与解析器。</p>
 */
public final class Forge1122TestNodes {

    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();

    private Forge1122TestNodes() {
    }

    /** 在玩家脚下创建 源→汇，并返回源位置。 */
    public static BlockPos create(EntityPlayerMP player) {
        WorldServer world = player.getServerWorld();
        BlockPos source = player.getPosition();
        BlockPos sink = source.add(2, 0, 0);
        STORAGES.put(source, new TestStorage(100L, 100L));
        STORAGES.put(sink, new TestStorage(100L, 0L));
        Forge1122Api.addStorageResolver((level, pos) -> STORAGES.get(pos));

        ensureTypes();
        Topology topology = Forge1122Mod.instance().topology();
        topology.register(Forge1122NodeBindings.nodePos(world, source),
                Forge1122Api.nodeTypes().get(SOURCE), null);
        topology.register(Forge1122NodeBindings.nodePos(world, sink),
                Forge1122Api.nodeTypes().get(SINK), null);
        topology.connect(Forge1122NodeBindings.nodePos(world, source),
                Forge1122NodeBindings.nodePos(world, sink));
        return source;
    }

    public static void open(EntityPlayerMP player, BlockPos pos) {
        Forge1122Network.CHANNEL.sendTo(new Forge1122Network.OpenGui(pos), player);
    }

    public static void message(EntityPlayerMP player, String text) {
        player.sendStatusMessage(new TextComponentString(text), false);
    }

    private static void ensureTypes() {
        if (Forge1122Api.nodeTypes().get(SOURCE) == null) {
            Forge1122Api.registerNodeType(NodeType.builder(SOURCE,
                            LocalizedText.literal("自测源"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (Forge1122Api.nodeTypes().get(SINK) == null) {
            Forge1122Api.registerNodeType(NodeType.builder(SINK,
                            LocalizedText.literal("自测汇"))
                    .roles(NodeRole.ACCEPT)
                    .linkRule(LinkRule.inbound(SOURCE))
                    .build());
        }
    }

    private static final class TestStorage implements ResourceStorage {
        private final long capacity;
        private long amount;

        private TestStorage(long capacity, long amount) {
            this.capacity = capacity;
            this.amount = amount;
        }

        @Override
        public ResourceKey key() {
            return KEY;
        }

        @Override
        public long amount() {
            return amount;
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public long space() {
            return capacity - amount;
        }

        @Override
        public long insert(long requested, boolean simulate) {
            long accepted = Math.min(Math.max(0L, requested), space());
            if (!simulate) {
                amount += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            long taken = Math.min(Math.max(0L, requested), amount);
            if (!simulate) {
                amount -= taken;
            }
            return taken;
        }

        @Override
        public boolean valid() {
            return true;
        }

        @Override
        public boolean creative() {
            return false;
        }

        @Override
        public LocalizedText label() {
            return LocalizedText.literal("自测容器");
        }
    }
}
