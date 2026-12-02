package com.bandybus.topolib.fabric;

import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;

import java.util.HashMap;
import java.util.Map;

/** Fabric 调试虚拟节点，不注册玩法内容。 */
public final class FabricTestNodes {

    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();

    private FabricTestNodes() {
    }

    public static BlockPos create(ServerPlayer player) {
        BlockPos source = player.blockPosition();
        BlockPos sink = source.offset(2, 0, 0);
        STORAGES.put(source, new TestStorage(100L, 100L));
        STORAGES.put(sink, new TestStorage(100L, 0L));
        TopolibFabricApi.addStorageResolver((level, pos) -> STORAGES.get(pos));
        ensureTypes();
        Topology topology = TopolibFabricServer.topology(player.getLevel().getServer());
        topology.register(TopolibFabricServer.posOf(player.getLevel(), source),
                TopolibFabricApi.nodeTypes().require(SOURCE), null);
        topology.register(TopolibFabricServer.posOf(player.getLevel(), sink),
                TopolibFabricApi.nodeTypes().require(SINK), null);
        topology.connect(TopolibFabricServer.posOf(player.getLevel(), source),
                TopolibFabricServer.posOf(player.getLevel(), sink));
        return source;
    }

    private static void ensureTypes() {
        if (TopolibFabricApi.nodeTypes().get(SOURCE) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(SOURCE, LocalizedText.literal("selftest source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (TopolibFabricApi.nodeTypes().get(SINK) == null) {
            TopolibFabricApi.registerNodeType(NodeType.builder(SINK, LocalizedText.literal("selftest sink"))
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
