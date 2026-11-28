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
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 网络本体的选举与迁移。
 *
 * <p>本体决定网络 owner / 默认名；分数来自角色权重（见 {@code CorePriority}），
 * 关闭的节点不参选；没有可当本体的节点、或分量只剩一个节点时，不成立网络。</p>
 */
class CoreElectionTest {

    private static final TypeId SOURCE = TypeId.of("test", "core_source");
    private static final TypeId SINK = TypeId.of("test", "core_sink");
    private static final TypeId CREATIVE = TypeId.of("test", "core_creative");
    private static final TypeId ANCHOR = TypeId.of("test", "core_anchor");
    private static final TypeId CONTROLLER = TypeId.of("test", "core_controller");

    private static final TypeId[] ALL = {SOURCE, SINK, CREATIVE, ANCHOR, CONTROLLER};

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = new NodeTypes();
        register(NodeType.builder(SOURCE, LocalizedText.literal("源"))
                .roles(NodeRole.OFFER));
        register(NodeType.builder(SINK, LocalizedText.literal("汇"))
                .roles(NodeRole.ACCEPT));
        register(NodeType.builder(CREATIVE, LocalizedText.literal("创造源"))
                .rule(NodeRules.CREATIVE));
        register(NodeType.builder(ANCHOR, LocalizedText.literal("锚点"))
                .roles(NodeRole.OFFER, NodeRole.WIRELESS_RX));
        register(NodeType.builder(CONTROLLER, LocalizedText.literal("主控"))
                .roles(NodeRole.CONTROLLER));
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
    }

    private void register(NodeType.Builder builder) {
        for (TypeId other : ALL) {
            builder.linkRule(LinkRule.both(other));
        }
        types.register(builder.build());
    }

    private NodePos node(int x, TypeId type, UUID owner) {
        NodePos pos = TestSupport.pos(x);
        world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, 1000L, 0L));
        topology.register(pos, types.require(type), owner);
        return pos;
    }

    private UUID ownerOfNetwork(NodePos pos) {
        Network network = topology.networkAt(pos);
        return network == null ? null : network.owner();
    }

    @Test
    void anchorsOnlyDoNotFormANetwork() {
        UUID owner = UUID.randomUUID();
        NodePos first = node(0, ANCHOR, owner);
        NodePos second = node(1, ANCHOR, owner);

        assertEquals(ConnectResult.OK, topology.connect(first, second));

        assertNull(topology.networkAt(first), "锚点不能自立网络");
        assertNull(topology.networkAt(second));
        assertEquals(0, topology.networks().size());
    }

    @Test
    void coreFollowsTheHighestScore() {
        UUID sourceOwner = UUID.randomUUID();
        UUID sinkOwner = UUID.randomUUID();
        UUID creativeOwner = UUID.randomUUID();
        NodePos source = node(0, SOURCE, sourceOwner);
        NodePos sink = node(1, SINK, sinkOwner);
        NodePos creative = node(2, CREATIVE, creativeOwner);

        topology.connect(source, sink);
        assertEquals(sourceOwner, ownerOfNetwork(source), "相对强源压过收集端");

        topology.connect(creative, source);
        assertEquals(creativeOwner, ownerOfNetwork(source), "更高优先级加入后本体迁移");
    }

    @Test
    void closingTheCoreDowngradesThenDissolves() {
        UUID sourceOwner = UUID.randomUUID();
        UUID sinkOwner = UUID.randomUUID();
        UUID creativeOwner = UUID.randomUUID();
        NodePos creative = node(0, CREATIVE, creativeOwner);
        NodePos source = node(1, SOURCE, sourceOwner);
        NodePos sink = node(2, SINK, sinkOwner);
        NodePos sink2 = node(3, SINK, null);
        topology.connect(creative, source);
        topology.connect(source, sink);
        topology.connect(sink, sink2);
        assertEquals(creativeOwner, ownerOfNetwork(source));

        disable(creative);
        assertEquals(sourceOwner, ownerOfNetwork(source), "本体关闭后降级到相对强源");

        disable(source);
        assertEquals(sinkOwner, ownerOfNetwork(sink), "再降级到收集端");

        disable(sink);
        assertNull(topology.networkAt(sink), "最后一个可当本体的节点也关闭后网络解散");
        assertEquals(0, topology.networks().size());
    }

    @Test
    void notCoreCanExcludeAHighScoringType() {
        types.register(NodeType.builder(TypeId.of("test", "excluded_controller"),
                        LocalizedText.literal("被排除"))
                .roles(NodeRole.CONTROLLER)
                .linkRule(LinkRule.both(SOURCE))
                .coreScore(500)
                .notCore()
                .build());

        UUID sourceOwner = UUID.randomUUID();
        NodePos source = node(0, SOURCE, sourceOwner);
        NodePos excluded = TestSupport.pos(1);
        world.put(excluded, new TestSupport.TestStorage(TestSupport.MANA, 1000L, 0L));
        topology.register(excluded, types.require(TypeId.of("test", "excluded_controller")),
                UUID.randomUUID());
        topology.connect(source, excluded);

        assertEquals(sourceOwner, ownerOfNetwork(source), "显式排除的类型不参与竞选");
    }

    @Test
    void singletonAfterDisconnectLosesItsNetwork() {
        NodePos source = node(0, SOURCE, UUID.randomUUID());
        NodePos sink = node(1, SINK, UUID.randomUUID());
        topology.connect(source, sink);
        assertEquals(1, topology.networks().size());

        topology.disconnect(source, sink);

        assertNull(topology.networkAt(source));
        assertNull(topology.networkAt(sink));
        assertEquals(0, topology.networks().size());
    }

    private void disable(NodePos pos) {
        NodeSettings settings = topology.settingsAt(pos);
        topology.updateSettings(pos, settings.withEnabled(false));
    }
}
