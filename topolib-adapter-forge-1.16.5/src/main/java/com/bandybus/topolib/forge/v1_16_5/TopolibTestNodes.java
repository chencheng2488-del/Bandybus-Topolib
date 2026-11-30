package com.bandybus.topolib.forge.v1_16_5;

import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.util.math.BlockPos;
import net.minecraft.entity.player.ServerPlayerEntity;

import java.util.HashMap;
import java.util.Map;

/** 1.16.5 调试虚拟节点。 */
public final class TopolibTestNodes {

    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<BlockPos, TestStorage> STORAGES = new HashMap<BlockPos, TestStorage>();

    private TopolibTestNodes() {
    }

    public static BlockPos create(ServerPlayerEntity player) {
        BlockPos source = player.blockPosition();
        BlockPos sink = source.offset(2, 0, 0);
        STORAGES.put(source, new TestStorage(100L, 100L));
        STORAGES.put(sink, new TestStorage(100L, 0L));
        TopolibApi.addStorageResolver((level, pos) -> STORAGES.get(pos));
        ensureTypes();
        Topology topology = TopolibServer.topology(player.server);
        topology.register(TopolibServer.posOf(player.getLevel(), source),
                TopolibApi.nodeTypes().require(SOURCE), null);
        topology.register(TopolibServer.posOf(player.getLevel(), sink),
                TopolibApi.nodeTypes().require(SINK), null);
        topology.connect(TopolibServer.posOf(player.getLevel(), source),
                TopolibServer.posOf(player.getLevel(), sink));
        return source;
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

        @Override public ResourceKey key() { return KEY; }
        @Override public long amount() { return amount; }
        @Override public long capacity() { return capacity; }
        @Override public long space() { return capacity - amount; }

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

        @Override public boolean valid() { return true; }
        @Override public boolean creative() { return false; }
        @Override public LocalizedText label() { return LocalizedText.literal("selftest storage"); }
    }
}
