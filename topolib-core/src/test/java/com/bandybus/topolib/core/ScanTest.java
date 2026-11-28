package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.graph.Edge;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自动扫描的测试。
 *
 * <p>扫描的价值在于"玩家不用手连也能连上"，因此这里主要验证三件事：
 * 范围内的能连、范围外的连不上、跑出已有的自动连接会被回收而手动连接不受影响。</p>
 */
class ScanTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private TestSupport.TestStorage nodeAt(NodePos pos, TypeId type) {
        TestSupport.TestStorage storage =
                world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 1000L));
        topology.register(pos, types.require(type), null);
        return storage;
    }

    private static NodePos at(int x, int y, int z) {
        return new NodePos(TestSupport.OVERWORLD, x, y, z);
    }

    @Test
    void linksTargetsInsideTheBox() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        nodeAt(at(3, 0, 0), TestSupport.TARGET_ID);

        assertEquals(1, topology.scan());
        assertTrue(topology.isDirectlyLinked(scanner, at(3, 0, 0)));
    }

    @Test
    void ignoresTargetsOutsideTheBox() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        nodeAt(at(9, 0, 0), TestSupport.TARGET_ID);

        assertEquals(0, topology.scan(), "范围是 8，9 格以外的目标不该被连上");
        assertFalse(topology.isDirectlyLinked(scanner, at(9, 0, 0)));
    }

    @Test
    void respectsPerAxisRange() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        topology.updateSettings(scanner, NodeSettings.DEFAULT.withRange(4, 1, 1));
        nodeAt(at(0, 5, 0), TestSupport.TARGET_ID);

        assertEquals(0, topology.scan(), "Y 方向超出 1 格就不该连");
    }

    @Test
    void createdEdgesAreMarkedAuto() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        nodeAt(at(1, 0, 0), TestSupport.TARGET_ID);
        topology.scan();

        List<Edge<NodePos>> out = topology.linksFrom(scanner);
        assertEquals(1, out.size());
        assertTrue(out.get(0).attrs.auto, "扫描建立的边必须标记为自动，否则无法回收");
    }

    @Test
    void shrinkingRangeRemovesAutoLinks() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos target = at(6, 0, 0);
        nodeAt(target, TestSupport.TARGET_ID);

        topology.scan();
        assertTrue(topology.isDirectlyLinked(scanner, target));

        topology.updateSettings(scanner, NodeSettings.DEFAULT.withRange(2, 2, 2));
        assertEquals(1, topology.scan(), "目标跑出范围，自动连接应被回收");
        assertFalse(topology.isDirectlyLinked(scanner, target));
    }

    @Test
    void manualLinksSurviveScan() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos target = at(5, 0, 0);
        nodeAt(target, TestSupport.TARGET_ID);

        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connect(scanner, target), "手动连接应当成立");
        topology.scan();

        assertTrue(topology.isDirectlyLinked(scanner, target), "手动连接不能被扫描回收");
    }

    @Test
    void unregisteringTargetDropsTheAutoLink() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos target = at(2, 0, 0);
        nodeAt(target, TestSupport.TARGET_ID);
        topology.scan();
        assertTrue(topology.isDirectlyLinked(scanner, target));

        topology.unregister(target);
        topology.scan();
        assertEquals(0, topology.linksFrom(scanner).size());
    }

    @Test
    void scannerWithoutRangeDoesNothing() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        topology.updateSettings(scanner, NodeSettings.DEFAULT);
        nodeAt(at(1, 0, 0), TestSupport.TARGET_ID);

        assertEquals(0, topology.scan(), "没设范围就不扫，避免误连整个存档");
    }

    @Test
    void nonScannerNodesDoNothing() {
        nodeAt(at(0, 0, 0), TestSupport.SOURCE_ID);
        nodeAt(at(1, 0, 0), TestSupport.TARGET_ID);

        assertEquals(0, topology.scan());
        assertFalse(topology.isDirectlyLinked(at(0, 0, 0), at(1, 0, 0)));
    }

    @Test
    void disabledScannerDoesNothing() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        nodeAt(at(1, 0, 0), TestSupport.TARGET_ID);
        topology.updateSettings(scanner, NodeSettings.DEFAULT.withRange(8, 8, 8).withEnabled(false));

        assertEquals(0, topology.scan());
    }

    @Test
    void disconnectedNodesAreNotScanned() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos target = at(1, 0, 0);
        nodeAt(target, TestSupport.TARGET_ID);

        world.unloaded.add(target);
        assertEquals(0, topology.scan(), "目标所在区块没加载就不该连");
    }

    @Test
    void autoLinkSurvivesTargetChunkUnload() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos target = at(2, 0, 0);
        nodeAt(target, TestSupport.TARGET_ID);
        topology.scan();
        assertTrue(topology.isDirectlyLinked(scanner, target));

        world.unloaded.add(target);
        topology.scan();
        assertTrue(topology.isDirectlyLinked(scanner, target),
                "目标区块未加载时，自动连接不能被扫描回收");

        world.unloaded.remove(target);
        topology.scan();
        assertTrue(topology.isDirectlyLinked(scanner, target));
    }

    @Test
    void proxyNodesWithoutStorageAreIgnored() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        // 位置上没有容器：模拟一个纯代理
        topology.register(at(1, 0, 0), types.require(TestSupport.TARGET_ID), null);

        assertEquals(0, topology.scan(), "不承载资源的节点不参与扫描");
    }

    @Test
    void scanIsIdempotent() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        nodeAt(at(1, 0, 0), TestSupport.TARGET_ID);

        assertEquals(1, topology.scan());
        assertEquals(0, topology.scan(), "第二次扫描不应重复建边");
        assertEquals(1, topology.linksFrom(scanner).size());
    }

    @Test
    void clearAutoLinksRemovesOnlyAutoEdges() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos auto = at(2, 0, 0);
        nodeAt(auto, TestSupport.TARGET_ID);
        NodePos manual = at(20, 0, 0);
        nodeAt(manual, TestSupport.TARGET_ID);

        assertEquals(1, topology.scan());
        assertTrue(topology.isDirectlyLinked(scanner, auto));

        // 手动连一条同样指向扫描器邻居的边，清自动边时不该被带走
        topology.connect(scanner, manual);

        assertEquals(1, topology.clearAutoLinks(scanner));
        assertFalse(topology.isDirectlyLinked(scanner, auto), "自动边应被删除");
        assertTrue(topology.isDirectlyLinked(scanner, manual), "手动边必须保留");
        assertEquals(0, topology.clearAutoLinks(scanner), "再清一次没有可删的");
    }

    @Test
    void autoEdgesCanBeCreatedAndRemovedIndividually() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos target = at(2, 0, 0);
        nodeAt(target, TestSupport.TARGET_ID);

        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connectAuto(scanner, target));
        assertTrue(topology.isAutoLink(scanner, target));
        assertTrue(topology.isDirectlyLinked(scanner, target));

        assertTrue(topology.disconnectAuto(scanner, target));
        assertFalse(topology.isDirectlyLinked(scanner, target));
        assertFalse(topology.disconnectAuto(scanner, target), "已经没了");
    }

    @Test
    void disconnectAutoLeavesManualEdgesAlone() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos target = at(2, 0, 0);
        nodeAt(target, TestSupport.TARGET_ID);

        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connect(scanner, target));
        assertFalse(topology.isAutoLink(scanner, target));
        assertFalse(topology.disconnectAuto(scanner, target), "手动边不该被自动断开带走");
        assertTrue(topology.isDirectlyLinked(scanner, target));
    }

    @Test
    void crossDimensionTargetsAreIgnored() {
        NodePos scanner = at(0, 0, 0);
        nodeAt(scanner, TestSupport.SCANNER_ID);
        NodePos nether = new NodePos(TypeId.of("minecraft", "the_nether"), 0, 0, 0);
        nodeAt(nether, TestSupport.TARGET_ID);

        assertEquals(0, topology.scan());
        assertFalse(topology.isDirectlyLinked(scanner, nether));
    }
}
