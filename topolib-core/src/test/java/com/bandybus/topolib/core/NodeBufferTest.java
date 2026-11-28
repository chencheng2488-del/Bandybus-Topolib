package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 节点本地缓冲的状态层测试。
 *
 * <p>这一层只负责"每个节点有一个自己的缓冲"——容量、夹取、随节点注销、随存档走。
 * 搬运语义（谁往缓冲里放、谁从里面取）在结算层，由另一组测试盯。</p>
 */
class NodeBufferTest {

    private static final String NAME = "topology";

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
    }

    private NodePos register(int x, NodeSettings settings) {
        NodePos pos = TestSupport.pos(x);
        topology.register(pos, types.require(TestSupport.STORE_ID), null, settings);
        return pos;
    }

    @Test
    void defaultCapacityIsTenThousandAndStartsEmpty() {
        NodePos pos = register(0, NodeSettings.DEFAULT);

        assertEquals(0L, topology.nodeBuffer(pos));
        assertEquals(NodeSettings.DEFAULT_BUFFER_CAPACITY, topology.nodeBufferCapacity(pos));
    }

    @Test
    void amountIsClampedToCapacity() {
        NodePos pos = register(0, NodeSettings.DEFAULT.withBufferCapacity(50));

        assertTrue(topology.setNodeBuffer(pos, 80L));
        assertEquals(50L, topology.nodeBuffer(pos));

        assertTrue(topology.setNodeBuffer(pos, -5L));
        assertEquals(0L, topology.nodeBuffer(pos), "负数量按 0 处理");
    }

    @Test
    void maxCapacityMeansUnlimited() {
        NodePos pos = register(0, NodeSettings.DEFAULT.withBufferCapacity(Integer.MAX_VALUE));

        assertEquals(Integer.MAX_VALUE, topology.nodeBufferCapacity(pos));
        assertTrue(topology.setNodeBuffer(pos, 1_000_000L));
        assertEquals(1_000_000L, topology.nodeBuffer(pos));
    }

    @Test
    void shrinkingCapacityClampsExistingAmount() {
        NodePos pos = register(0, NodeSettings.DEFAULT.withBufferCapacity(100));
        topology.setNodeBuffer(pos, 80L);

        topology.updateSettings(pos, NodeSettings.DEFAULT.withBufferCapacity(30));

        assertEquals(30L, topology.nodeBuffer(pos));
    }

    @Test
    void bufferGoesAwayWithTheNode() {
        NodePos pos = register(0, NodeSettings.DEFAULT);
        topology.setNodeBuffer(pos, 10L);

        assertTrue(topology.unregister(pos));
        assertEquals(0L, topology.nodeBuffer(pos));
        assertFalse(topology.setNodeBuffer(pos, 5L), "未登记的节点不能写缓冲");
    }

    @Test
    void bufferSurvivesSaveAndLoad() {
        TestSupport.MemoryStore store = new TestSupport.MemoryStore();
        NodePos pos = register(0, NodeSettings.DEFAULT.withBufferCapacity(100));
        topology.setNodeBuffer(pos, 42L);
        topology.saveTo(store, NAME);

        Topology restored = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
        assertTrue(restored.loadFrom(store, NAME));

        assertEquals(42L, restored.nodeBuffer(pos));
        assertEquals(100, restored.nodeBufferCapacity(pos));
    }
}
