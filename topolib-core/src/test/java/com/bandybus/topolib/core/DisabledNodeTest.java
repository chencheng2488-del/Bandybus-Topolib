package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * "关闭的节点不参与结算"的测试。
 *
 * <p>{@code NodeSettings.enabled} 不只是"这个节点自己不动"：它也不该被别人抽、不该被别人推。
 * 否则界面上写着"关闭"，资源却照样流过它。</p>
 */
class DisabledNodeTest {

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

    private TestSupport.TestStorage node(int x, TypeId type, long capacity, long initial,
                                         boolean enabled) {
        NodePos pos = TestSupport.pos(x);
        TestSupport.TestStorage storage =
                world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, capacity, initial));
        topology.register(pos, types.require(type), null,
                NodeSettings.DEFAULT.withEnabled(enabled));
        return storage;
    }

    private long bufferOf(int x) {
        Network network = topology.networkAt(TestSupport.pos(x));
        return network == null ? 0L : network.buffer();
    }

    @Test
    void disabledTargetDoesNotReceive() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L, true);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L, false);
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), TestSupport.pos(1)));

        TransferReport report = topology.settle();

        assertEquals(0L, report.moved(), "目标是关闭状态，就不该收下资源");
        assertEquals(0L, sink.amountNow());
        assertEquals(100L, source.amountNow(), "资源留在源里，不能凭空消失");
        assertEquals(0L, bufferOf(0));
    }

    @Test
    void disabledSupplierIsNotPulledFrom() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L, false);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L, true);
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), TestSupport.pos(1)));

        TransferReport report = topology.settle();

        assertEquals(0L, report.moved(), "供应商是关闭状态，拉取方不能把它的资源抽走");
        assertEquals(100L, source.amountNow());
        assertEquals(0L, sink.amountNow());
        assertEquals(0L, bufferOf(0), "关闭的供应商不能往网络里产出");
    }

    @Test
    void disabledPusherDoesNotPush() {
        TestSupport.TestStorage source = node(0, TestSupport.SOURCE_ID, 1000L, 100L, false);
        TestSupport.TestStorage sink = node(1, TestSupport.SINK_ID, 1000L, 0L, true);
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), TestSupport.pos(1)));

        assertEquals(0L, topology.settle().moved());
        assertEquals(0L, sink.amountNow());
        assertEquals(100L, source.amountNow());
    }
}
