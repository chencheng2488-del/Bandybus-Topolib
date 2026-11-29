package com.bandybus.topolib.neoforge.selftest;

import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.neoforge.TopolibApi;
import com.bandybus.topolib.neoforge.TopolibServer;
import com.bandybus.topolib.neoforge.net.TopolibPayloads;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

/** 仅用于 1.21.1 实机调试的虚拟节点，不注册任何玩法内容。 */
public final class TopolibTestNodes {

    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();

    private TopolibTestNodes() {
    }

    public static BlockPos create(ServerPlayer player) {
        BlockPos source = player.blockPosition();
        BlockPos sink = source.offset(2, 0, 0);
        STORAGES.put(source, new TestStorage(100L, 100L));
        STORAGES.put(sink, new TestStorage(100L, 0L));
        TopolibApi.addStorageResolver((level, pos) -> STORAGES.get(pos));
        ensureTypes();
        Topology topology = TopolibServer.topology(player.server);
        topology.register(TopolibServer.posOf(player.serverLevel(), source),
                TopolibApi.nodeTypes().require(SOURCE), null);
        topology.register(TopolibServer.posOf(player.serverLevel(), sink),
                TopolibApi.nodeTypes().require(SINK), null);
        topology.connect(TopolibServer.posOf(player.serverLevel(), source),
                TopolibServer.posOf(player.serverLevel(), sink));
        return source;
    }

    public static void open(ServerPlayer player, BlockPos pos) {
        PacketDistributor.sendToPlayer(player, new TopolibPayloads.OpenGui(pos));
    }

    public static void message(ServerPlayer player, String text) {
        player.sendSystemMessage(Component.literal(text));
    }

    private static void ensureTypes() {
        if (TopolibApi.nodeTypes().get(SOURCE) == null) {
            TopolibApi.registerNodeType(NodeType.builder(SOURCE, LocalizedText.literal("selftest source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (TopolibApi.nodeTypes().get(SINK) == null) {
            TopolibApi.registerNodeType(NodeType.builder(SINK, LocalizedText.literal("selftest sink"))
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
            return LocalizedText.literal("selftest storage");
        }
    }
}
