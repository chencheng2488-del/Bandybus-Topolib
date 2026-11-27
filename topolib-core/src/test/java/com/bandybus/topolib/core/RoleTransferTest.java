package com.bandybus.topolib.core;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeTypes;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 角色语义的测试：{@code RELAY} 与无线收发端要真的参与传输，而不只是写在声明里。
 *
 * <p>设计里 {@code RELAY} 的语义是"收到即转"，实现方式是让它<b>同时</b>参加收集与分发两阶段。
 * 这里刻意只给测试类型声明 {@code RELAY} 一个角色（不写 {@code OFFER}/{@code ACCEPT}），
 * 以证明它不依赖那种写法。</p>
 */
class RoleTransferTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private TestSupport.TestStorage storageNode(int x, com.bandybus.topolib.api.TypeId type, long amount) {
        NodePos pos = TestSupport.pos(x);
        TestSupport.TestStorage storage =
                world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 1000L, amount));
        topology.register(pos, types.require(type), null);
        return storage;
    }

    private void proxy(int x, com.bandybus.topolib.api.TypeId type) {
        topology.register(TestSupport.pos(x), types.require(type), null);
    }

    @Test
    void relayRoleAloneParticipatesInBothPhases() {
        assertTrue(NodeRole.RELAY.pulls(), "中继要能收");
        assertTrue(NodeRole.RELAY.pushes(), "中继要能发");

        TestSupport.TestStorage source = storageNode(0, TestSupport.SOURCE_ID, 100L);
        proxy(1, TestSupport.RELAY_ID);
        TestSupport.TestStorage sink = storageNode(2, TestSupport.SINK_ID, 0L);

        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connect(TestSupport.pos(1), TestSupport.pos(2)));

        assertEquals(100L, topology.settle().moved());
        assertEquals(0L, source.amountNow());
        assertEquals(100L, sink.amountNow(), "中继自己没有容器，资源应穿过它");
    }

    @Test
    void wirelessTxAndRxShareTheNetworkBuffer() {
        TestSupport.TestStorage source = storageNode(0, TestSupport.SOURCE_ID, 100L);
        proxy(1, TestSupport.TX_ID);
        proxy(2, TestSupport.RX_ID);
        TestSupport.TestStorage sink = storageNode(3, TestSupport.SINK_ID, 0L);

        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connect(TestSupport.pos(0), TestSupport.pos(1)), "源 → 发送端");
        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connect(TestSupport.pos(1), TestSupport.pos(2)), "发送端 ↔ 接收端");
        assertEquals(com.bandybus.topolib.api.ConnectResult.OK,
                topology.connect(TestSupport.pos(2), TestSupport.pos(3)), "接收端 → 汇");

        assertEquals(1, topology.networks().size(), "发送端与接收端必须同网才能共享缓冲");
        assertEquals(100L, topology.settle().moved());
        assertEquals(0L, source.amountNow());
        assertEquals(100L, sink.amountNow());
    }

    @Test
    void aStoreOnlyNodeNeverPullsOrPushes() {
        assertEquals(false, NodeRole.STORE.pulls());
        assertEquals(false, NodeRole.STORE.pushes());

        TestSupport.TestStorage source = storageNode(0, TestSupport.SOURCE_ID, 100L);
        storageNode(1, TestSupport.STORE_ID, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        // 源是 OFFER，但分发只从网络缓冲取；没有收集方，缓冲为空，所以不动
        assertEquals(0L, topology.settle().moved());
        assertEquals(100L, source.amountNow());
    }

    @Test
    void offlineCollectorKeepsResourcesInTheirSource() {
        TestSupport.TestStorage source = storageNode(0, TestSupport.SOURCE_ID, 100L);
        proxy(1, TestSupport.RELAY_ID);
        storageNode(2, TestSupport.SINK_ID, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));
        topology.connect(TestSupport.pos(1), TestSupport.pos(2));

        world.unloaded.add(TestSupport.pos(1));
        assertEquals(0L, topology.settle().moved(), "中继未加载就不该替别人把源抽干");
        assertEquals(100L, source.amountNow());
    }
}
