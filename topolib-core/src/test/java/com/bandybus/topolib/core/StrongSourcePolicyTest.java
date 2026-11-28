package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRules;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 强源唯一策略（默认关闭）。
 *
 * <p>关闭时多个无限源可以进同一张网（吞吐相加）；打开时才拒绝，并且区分
 * "往已有网络里塞第二个强源"（{@link ConnectResult#STRONG_SOURCE_LIMIT}）与
 * "合并两个各自已有强源的网络"（{@link ConnectResult#STRONG_SOURCE_MERGE}）。</p>
 */
class StrongSourcePolicyTest {

    private static final TypeId CREATIVE = TypeId.of("strong", "creative");
    private static final TypeId SINK = TypeId.of("strong", "sink");

    private TestSupport.TestWorld world;
    private NodeTypes types;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = new NodeTypes();
        types.register(NodeType.builder(CREATIVE, LocalizedText.literal("创造源"))
                .rule(NodeRules.CREATIVE)
                .linkRule(LinkRule.both(CREATIVE))
                .linkRule(LinkRule.outbound(SINK))
                .build());
        types.register(NodeType.builder(SINK, LocalizedText.literal("汇"))
                .roles(com.bandybus.topolib.api.NodeRole.OFFER)
                .linkRule(LinkRule.inbound(CREATIVE))
                .build());
    }

    private Topology topology(boolean unique) {
        return new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT.withUniqueStrongSource(unique));
    }

    private NodePos node(Topology topology, int x, TypeId type) {
        NodePos pos = TestSupport.pos(x);
        topology.register(pos, types.require(type), null);
        return pos;
    }

    @Test
    void multipleStrongSourcesAreAllowedByDefault() {
        Topology topology = topology(false);
        NodePos first = node(topology, 0, CREATIVE);
        NodePos second = node(topology, 1, CREATIVE);
        NodePos sink = node(topology, 2, SINK);

        assertEquals(ConnectResult.OK, topology.connect(first, second));
        assertEquals(ConnectResult.OK, topology.connect(second, sink));
        assertEquals(1, topology.networks().size());
    }

    @Test
    void secondStrongSourceIntoAnExistingNetworkIsRejected() {
        Topology topology = topology(true);
        NodePos first = node(topology, 0, CREATIVE);
        NodePos sink = node(topology, 1, SINK);
        assertEquals(ConnectResult.OK, topology.connect(first, sink));

        NodePos isolated = node(topology, 2, CREATIVE);
        assertEquals(ConnectResult.STRONG_SOURCE_LIMIT, topology.connect(first, isolated));
    }

    @Test
    void mergingTwoStrongNetworksHasItsOwnResult() {
        Topology topology = topology(true);
        NodePos first = node(topology, 0, CREATIVE);
        NodePos sinkA = node(topology, 1, SINK);
        NodePos second = node(topology, 2, CREATIVE);
        NodePos sinkB = node(topology, 3, SINK);

        assertEquals(ConnectResult.OK, topology.connect(first, sinkA));
        assertEquals(ConnectResult.OK, topology.connect(second, sinkB));
        assertEquals(ConnectResult.STRONG_SOURCE_MERGE, topology.connect(first, second),
                "两侧都已经是含强源的网络，必须是合并拒绝而不是普通限额");
    }
}
