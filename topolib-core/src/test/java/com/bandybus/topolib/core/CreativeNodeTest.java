package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeRules;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 创造源的测试。
 *
 * <p>要钉住的是"对网络取之不尽、但速率仍然受限"：每 tick 按节点速率产出，缓冲满了就停；
 * 产出量单列在 {@link TransferReport#created()}，不混进守恒。</p>
 */
class CreativeNodeTest {

    private static final TypeId WELL = TypeId.of("test", "creative_well");
    private static final TypeId ANCHOR = TypeId.of("test", "creative_anchor");
    private static final TypeId SINK = TypeId.of("test", "creative_sink");

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = new NodeTypes();
        types.register(NodeType.builder(WELL, LocalizedText.literal("创造泉"))
                .rule(NodeRules.CREATIVE)
                .resource(ResourceKey.of("othermod", "special_mana"))
                .linkRule(LinkRule.both(WELL))
                .linkRule(LinkRule.outbound(ANCHOR))
                .build());
        types.register(NodeType.builder(ANCHOR, LocalizedText.literal("锚点"))
                .roles(NodeRole.STORE)
                .rule(NodeRules.SINK_PULL, NodeRules.SOURCE_PUSH)
                .linkRule(LinkRule.inbound(WELL))
                .linkRule(LinkRule.outbound(SINK))
                .build());
        types.register(NodeType.builder(SINK, LocalizedText.literal("汇"))
                .rule(NodeRules.STORAGE)
                .linkRule(LinkRule.inbound(ANCHOR))
                .build());
    }

    private Topology topology(TopologySettings settings) {
        return new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, settings);
    }

    private TestSupport.TestStorage sink() {
        return world.put(TestSupport.pos(2),
                new TestSupport.TestStorage(TestSupport.MANA, 1000L, 0L));
    }

    private void wire(Topology topology) {
        topology.register(TestSupport.pos(0), types.require(WELL), null,
                NodeSettings.DEFAULT.withRate(7));
        topology.register(TestSupport.pos(1), types.require(ANCHOR), null);
        topology.register(TestSupport.pos(2), types.require(SINK), null);
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(1), TestSupport.pos(2)));
    }

    @Test
    void creativeNodeSuppliesWithoutAnyContainer() {
        topology = topology(TopologySettings.DEFAULT);
        TestSupport.TestStorage sink = sink();
        wire(topology);

        TransferReport report = topology.settle();

        assertEquals(7L, report.created(), "创造源每 tick 产出节点速率那么多");
        assertEquals(7L, report.moved(), "产出的量经锚点分发给汇");
        assertEquals(7L, sink.amountNow());
        assertEquals(0L, report.lost());
        // 守恒不成立是特性，不是 bug：没有输入，却产出了 7
        assertTrue(report.created() > 0L);
    }

    @Test
    void creativeNodeKeepsSupplyingOnLaterTicks() {
        topology = topology(TopologySettings.DEFAULT);
        TestSupport.TestStorage sink = sink();
        wire(topology);

        topology.settle();
        TransferReport second = topology.settle();

        assertEquals(7L, second.created(), "对网络来说它是无限源：第二 tick 照样产出");
        assertEquals(14L, sink.amountNow());
    }

    @Test
    void outputIsCappedByNodeRateNotByAnyContainerAmount() {
        topology = topology(TopologySettings.DEFAULT);
        sink();
        wire(topology);
        topology.updateSettings(TestSupport.pos(0), NodeSettings.DEFAULT.withRate(3));

        assertEquals(3L, topology.settle().created());
    }

    @Test
    void bufferCapacityStillLimitsOneTick() {
        topology = topology(TopologySettings.DEFAULT);
        TestSupport.TestStorage sink = sink();
        wire(topology);
        NodePos anchor = TestSupport.pos(1);
        topology.updateSettings(anchor, topology.settingsAt(anchor).withBufferCapacity(5));

        TransferReport report = topology.settle();

        assertEquals(5L, report.created(), "收集端缓冲只有 5：一 tick 最多产 5");
        assertEquals(5L, sink.amountNow(), "产出的 5 在同一个 tick 里被推给容器");
    }

    @Test
    void secondCreativeNodeCannotJoinTheSameNetwork() {
        topology = topology(TopologySettings.DEFAULT.withUniqueStrongSource(true));
        sink();
        wire(topology);
        topology.register(TestSupport.pos(3), types.require(WELL), null,
                NodeSettings.DEFAULT.withRate(7));

        assertEquals(ConnectResult.STRONG_SOURCE_LIMIT,
                topology.connect(TestSupport.pos(0), TestSupport.pos(3)),
                "同一个网络只允许一个强源");
    }

    @Test
    void creativeNodesCanBeRefusedByPolicy() {
        topology = topology(TopologySettings.DEFAULT.withAllowCreativeStorage(false));
        sink();
        topology.register(TestSupport.pos(0), types.require(WELL), null,
                NodeSettings.DEFAULT.withRate(7));
        topology.register(TestSupport.pos(1), types.require(ANCHOR), null);
        topology.register(TestSupport.pos(2), types.require(SINK), null);

        assertEquals(ConnectResult.CREATIVE_DISABLED,
                topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        assertEquals(0L, topology.settle().created());
    }

    @Test
    void resourceKeyComesFromTheNodeTypeWhenThereIsNoContainer() {
        topology = topology(TopologySettings.DEFAULT);
        // 汇的容器用同一个 key：网络里只允许一种资源
        ResourceKey key = ResourceKey.of("othermod", "special_mana");
        world.put(TestSupport.pos(2), new TestSupport.TestStorage(key, 1000L, 0L));
        wire(topology);

        // 创造节点没有容器，资源身份来自注册时声明的 key——这就是"注册任意 mod 的资源"
        assertEquals(key, types.require(WELL).resource());
        assertFalse(topology.diagnose().stream()
                .anyMatch(diagnostic -> diagnostic.kind() == Diagnostic.Kind.RESOURCE_MISMATCH));
    }

    @Test
    void multipleCreativeNodesAreAllowedByDefault() {
        topology = topology(TopologySettings.DEFAULT);
        TestSupport.TestStorage sink = sink();
        wire(topology);
        NodePos second = TestSupport.pos(3);
        topology.register(second, types.require(WELL), null, NodeSettings.DEFAULT.withRate(7));
        assertEquals(ConnectResult.OK, topology.connect(second, TestSupport.pos(1)),
                "默认不强制强源唯一：第二个泉可以进同一张网");

        TransferReport report = topology.settle();

        assertEquals(14L, report.created(), "两个泉各产出 7");
        assertEquals(14L, sink.amountNow());
    }
}
