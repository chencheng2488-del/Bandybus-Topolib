package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 自动扫描排除表的测试。
 *
 * <p>排除表存在的唯一理由：玩家手动断开一条自动连接后，下一次扫描不能把它原样连回来。
 * 所以这里的每个用例都在验证同一件事——<b>"断开"要能生效两次</b>（第一次删边，
 * 第二次让扫描别再建）。</p>
 */
class ExclusionTest {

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

    private static NodePos at(int x) {
        return new NodePos(TestSupport.OVERWORLD, x, 0, 0);
    }

    @Test
    void manualDisconnectRecordsExclusionAndScanDoesNotReconnect() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        assertEquals(1, topology.scan());
        assertTrue(topology.isDirectlyLinked(at(0), at(2)));

        assertTrue(topology.disconnectAuto(at(0), at(2)), "自动边应被断开");
        assertFalse(topology.isDirectlyLinked(at(0), at(2)));
        assertTrue(topology.isExcludedAuto(at(0), at(2)), "断开必须写进排除表");

        assertEquals(0, topology.scan(), "排除过的目标不该被扫描重新连上");
        assertFalse(topology.isDirectlyLinked(at(0), at(2)));
    }

    @Test
    void clearExcludedLetsTheScannerTakeOverAgain() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        topology.scan();
        topology.disconnectAuto(at(0), at(2));

        assertEquals(1, topology.clearExcluded(at(0)));
        assertFalse(topology.isExcludedAuto(at(0), at(2)));
        assertEquals(1, topology.scan(), "排除表清空后扫描重新接管");
        assertTrue(topology.isDirectlyLinked(at(0), at(2)));
        assertEquals(0, topology.clearExcluded(at(0)), "重复清空没有可清的");
    }

    @Test
    void clearAutoLinksAlsoResetsExclusions() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        topology.scan();
        topology.disconnectAuto(at(0), at(2));
        assertTrue(topology.isExcludedAuto(at(0), at(2)));

        assertEquals(0, topology.clearAutoLinks(at(0)), "此时已经没有自动边了");
        assertFalse(topology.isExcludedAuto(at(0), at(2)),
                "「重置自动连接」的语义是让扫描重新接管，必须连排除表一起清");
        assertEquals(1, topology.scan());
    }

    @Test
    void excludeAutoBreaksAnExistingAutoLinkImmediately() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        topology.scan();
        assertTrue(topology.isDirectlyLinked(at(0), at(2)));

        assertTrue(topology.excludeAuto(at(0), at(2)));
        assertFalse(topology.isDirectlyLinked(at(0), at(2)), "排除要立刻生效，不能等下一次扫描");
        assertFalse(topology.excludeAuto(at(0), at(2)), "重复排除不算变化");
    }

    @Test
    void exclusionOnlyStopsAutoLinks() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        topology.excludeAuto(at(0), at(2));

        assertEquals(ConnectResult.OK, topology.connect(at(0), at(2)),
                "排除表只是「扫描别再连」，不是「永久封禁」");
        assertTrue(topology.isDirectlyLinked(at(0), at(2)));
    }

    @Test
    void excludingOneTargetKeepsTheOthers() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        nodeAt(at(3), TestSupport.TARGET_ID);
        topology.scan();
        assertEquals(2, topology.linksFrom(at(0)).size());

        topology.excludeAuto(at(0), at(2));
        assertEquals(0, topology.scan(), "被排除的那条在排除时就断开了，扫描无需再动");
        assertFalse(topology.isDirectlyLinked(at(0), at(2)));
        assertTrue(topology.isDirectlyLinked(at(0), at(3)), "别的目标不能被牵连");
    }

    @Test
    void unregisteringEitherSideDropsTheExclusion() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        topology.excludeAuto(at(0), at(2));
        assertTrue(topology.isExcludedAuto(at(0), at(2)));

        topology.unregister(at(2));
        assertFalse(topology.isExcludedAuto(at(0), at(2)),
                "目标拆了再放，不该继承旧的排除记录");

        nodeAt(at(2), TestSupport.TARGET_ID);
        assertEquals(1, topology.scan(), "重新放下后扫描可以正常连它");
    }

    @Test
    void exclusionSurvivesSaveAndReload() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        topology.scan();
        topology.disconnectAuto(at(0), at(2));

        TestSupport.MemoryStore store = new TestSupport.MemoryStore();
        topology.saveTo(store, "topology");
        Topology reloaded =
                new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
        assertTrue(reloaded.loadFrom(store, "topology"));

        assertTrue(reloaded.isExcludedAuto(at(0), at(2)), "排除表必须进存档");
        assertEquals(0, reloaded.scan(), "读档后扫描仍然不能连回来");
        assertFalse(reloaded.isDirectlyLinked(at(0), at(2)));
    }

    @Test
    void excludedOfIsSortedAndUnmodifiable() {
        nodeAt(at(0), TestSupport.SCANNER_ID);
        nodeAt(at(5), TestSupport.TARGET_ID);
        nodeAt(at(2), TestSupport.TARGET_ID);
        topology.excludeAuto(at(0), at(5));
        topology.excludeAuto(at(0), at(2));

        java.util.Iterator<NodePos> iterator = topology.excludedOf(at(0)).iterator();
        assertEquals(at(2), iterator.next(), "排除表对外要按位置排序，界面才能稳定显示");
        assertEquals(at(5), iterator.next());
        assertTrue(topology.excludedOf(at(9)).isEmpty());
    }
}
