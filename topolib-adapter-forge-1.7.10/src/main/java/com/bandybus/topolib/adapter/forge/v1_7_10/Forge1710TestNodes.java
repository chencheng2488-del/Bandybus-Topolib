package com.bandybus.topolib.adapter.forge.v1_7_10;

import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.WorldServer;

import java.util.HashMap;
import java.util.Map;

/** 1.7.10 虚拟节点自测载体。 */
public final class Forge1710TestNodes {

    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final TypeId DISCOVERY = TypeId.of("bandybus_topolib_test", "discovery");
    private static final ResourceKey KEY = ResourceKey.of("bandybus_topolib_test", "unit");
    private static final Map<String, TestStorage> STORAGES = new HashMap<String, TestStorage>();
    private static Topology topology;
    private static NodePos sourcePos;
    private static NodePos sinkPos;

    private Forge1710TestNodes() {
    }

    public static void create(WorldServer world, MinecraftServer server) {
        topology = Forge1710Server.topology(server);
        ensureTypes();
        int x = world.getSpawnPoint().posX;
        int y = world.getSpawnPoint().posY;
        int z = world.getSpawnPoint().posZ;
        sourcePos = Forge1710Server.posOf(world, x, y, z);
        sinkPos = Forge1710Server.posOf(world, x + 2, y, z);
        STORAGES.put(key(sourcePos), new TestStorage(100L, 100L));
        STORAGES.put(key(sinkPos), new TestStorage(100L, 0L));
        Forge1710Api.addStorageResolver((level, bx, by, bz) -> {
            NodePos pos = Forge1710Server.posOf(level, bx, by, bz);
            return STORAGES.get(key(pos));
        });
        topology.register(sourcePos, Forge1710Api.nodeTypes().require(SOURCE), null);
        topology.register(sinkPos, Forge1710Api.nodeTypes().require(SINK), null);
        topology.connect(sourcePos, sinkPos);
    }

    public static boolean discoveryPlace(WorldServer world, MinecraftServer server) {
        Topology topology = Forge1710Server.topology(server);
        if (Forge1710Api.nodeTypes().get(DISCOVERY) == null) {
            Forge1710Api.registerNodeType(NodeType.builder(DISCOVERY,
                            LocalizedText.literal("discovery test"))
                    .roles(NodeRole.ACCEPT).build());
        }
        com.bandybus.topolib.adapter.forge.v1_7_10.discovery.Forge1710NodeBindings.bindBlock(
                net.minecraft.init.Blocks.chest, DISCOVERY);
        int x = world.getSpawnPoint().posX + 4;
        int y = world.getSpawnPoint().posY;
        int z = world.getSpawnPoint().posZ + 1;
        world.setBlock(x, y, z, net.minecraft.init.Blocks.chest);
        com.bandybus.topolib.adapter.forge.v1_7_10.discovery.Forge1710NodeDiscovery.handlePlace(
                world, x, y, z, null);
        return topology.isRegistered(Forge1710Server.posOf(world, x, y, z));
    }

    public static boolean sourceRegistered() {
        return topology != null && topology.isRegistered(sourcePos);
    }

    public static boolean sinkRegistered() {
        return topology != null && topology.isRegistered(sinkPos);
    }

    public static boolean connected() {
        return topology != null && topology.isDirectlyLinked(sourcePos, sinkPos);
    }

    public static int nodeCount() {
        return topology == null ? 0 : topology.nodeCount();
    }

    private static String key(NodePos pos) {
        return pos.dimension() + ":" + pos.x() + "," + pos.y() + "," + pos.z();
    }

    private static void ensureTypes() {
        if (Forge1710Api.nodeTypes().get(SOURCE) == null) {
            Forge1710Api.registerNodeType(NodeType.builder(SOURCE,
                            LocalizedText.literal("selftest source"))
                    .roles(NodeRole.OFFER)
                    .linkRule(LinkRule.outbound(SINK))
                    .defaultSettings(NodeSettings.DEFAULT)
                    .build());
        }
        if (Forge1710Api.nodeTypes().get(SINK) == null) {
            Forge1710Api.registerNodeType(NodeType.builder(SINK,
                            LocalizedText.literal("selftest sink"))
                    .roles(NodeRole.ACCEPT)
                    .linkRule(LinkRule.inbound(SOURCE))
                    .build());
        }
    }

    private static final class TestStorage implements ResourceStorage {
        private final long capacity;
        private long amount;

        TestStorage(long capacity, long amount) {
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
            if (!simulate) amount += accepted;
            return accepted;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            long taken = Math.min(Math.max(0L, requested), amount);
            if (!simulate) amount -= taken;
            return taken;
        }

        @Override public boolean valid() { return true; }
        @Override public boolean creative() { return false; }
        @Override public LocalizedText label() { return LocalizedText.literal("selftest storage"); }
    }
}
