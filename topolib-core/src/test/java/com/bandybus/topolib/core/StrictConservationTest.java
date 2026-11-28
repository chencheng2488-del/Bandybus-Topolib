package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeRules;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 严格模型下的守恒性质测试：随机多级链路连续结算，总量不能凭空变化。
 *
 * <p>这是为了抓"同一 tick 被搬两遍 / 缓冲写丢"这类只有多节点随机结构才会暴露的问题。
 * 不使用创造源，所以等式是严格的：容器 + 节点缓冲 + 网络缓冲 + 损耗 == 初始总量。</p>
 */
class StrictConservationTest {

    private static final TypeId SOURCE = TypeId.of("conservation", "source");
    private static final TypeId RELAY = TypeId.of("conservation", "relay");
    private static final TypeId SINK = TypeId.of("conservation", "sink");
    private static final ResourceKey MANA = ResourceKey.of("conservation", "mana");

    @Test
    void randomChainsConserveEveryTick() {
        TestSupport.TestWorld world = new TestSupport.TestWorld();
        NodeTypes types = new NodeTypes();
        types.register(NodeType.builder(SOURCE, LocalizedText.literal("源"))
                .roles(NodeRole.OFFER)
                .resource(MANA)
                .linkRule(LinkRule.outbound(RELAY))
                .linkRule(LinkRule.outbound(SINK))
                .build());
        types.register(NodeType.builder(RELAY, LocalizedText.literal("中继"))
                .rule(NodeRules.RELAY)
                .resource(MANA)
                .linkRule(LinkRule.inbound(SOURCE))
                .linkRule(LinkRule.both(RELAY))
                .linkRule(LinkRule.outbound(SINK))
                .build());
        types.register(NodeType.builder(SINK, LocalizedText.literal("汇"))
                .rule(NodeRules.STORAGE)
                .resource(MANA)
                .linkRule(LinkRule.inbound(RELAY))
                .linkRule(LinkRule.inbound(SOURCE))
                .build());
        Topology topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);

        List<NodePos> sources = new ArrayList<NodePos>();
        List<NodePos> relays = new ArrayList<NodePos>();
        List<NodePos> sinks = new ArrayList<NodePos>();
        long initial = 0L;
        for (int i = 0; i < 3; i++) {
            NodePos pos = TestSupport.pos(i);
            long amount = 20L + i * 10L;
            world.put(pos, new TestSupport.TestStorage(MANA, 1000L, amount));
            topology.register(pos, types.require(SOURCE), null);
            sources.add(pos);
            initial += amount;
        }
        for (int i = 0; i < 3; i++) {
            NodePos pos = TestSupport.pos(3 + i);
            world.put(pos, new TestSupport.TestStorage(MANA, 1000L, 0L));
            topology.register(pos, types.require(SINK), null);
            sinks.add(pos);
        }
        for (int i = 0; i < 3; i++) {
            NodePos pos = TestSupport.pos(6 + i);
            topology.register(pos, types.require(RELAY), null);
            relays.add(pos);
        }

        Random random = new Random(20261128L);
        for (NodePos source : sources) {
            for (NodePos relay : relays) {
                if (random.nextBoolean()) {
                    assertEquals(ConnectResult.OK, topology.connect(source, relay));
                }
            }
            for (NodePos sink : sinks) {
                if (random.nextInt(4) == 0) {
                    assertEquals(ConnectResult.OK, topology.connect(source, sink));
                }
            }
        }
        for (NodePos relay : relays) {
            for (NodePos sink : sinks) {
                if (random.nextBoolean()) {
                    assertEquals(ConnectResult.OK, topology.connect(relay, sink));
                }
            }
        }

        for (int tick = 0; tick < 20; tick++) {
            topology.settle();
            assertEquals(initial, total(topology, world, sources, sinks, relays),
                    "第 " + tick + " tick 之后总量必须等于初始值");
        }
        assertTrue(topology.diagnose().stream()
                .noneMatch(diagnostic -> diagnostic.kind() == Diagnostic.Kind.RESOURCE_MISMATCH));
    }

    private long total(Topology topology, TestSupport.TestWorld world,
                       List<NodePos> sources, List<NodePos> sinks, List<NodePos> relays) {
        long sum = 0L;
        for (NodePos pos : sources) {
            sum += world.storageAt(pos).amount();
        }
        for (NodePos pos : sinks) {
            sum += world.storageAt(pos).amount();
        }
        for (NodePos pos : sources) {
            sum += topology.nodeBuffer(pos);
        }
        for (NodePos pos : sinks) {
            sum += topology.nodeBuffer(pos);
        }
        for (NodePos pos : relays) {
            sum += topology.nodeBuffer(pos);
            Network network = topology.networkAt(pos);
            if (network != null) {
                sum += network.buffer();
            }
        }
        return sum;
    }
}
