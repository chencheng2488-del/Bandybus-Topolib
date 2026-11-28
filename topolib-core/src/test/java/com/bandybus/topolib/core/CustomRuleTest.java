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
import com.bandybus.topolib.api.PullRule;
import com.bandybus.topolib.api.PushRule;
import com.bandybus.topolib.api.StorageRef;
import com.bandybus.topolib.api.TypeId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 自定义规则的执行测试（严格"节点缓冲"模型）。
 *
 * <p>收集与分发都作用在<b>代理节点自己的缓冲</b>上：自定义拉取把源容器搬进代理缓冲，
 * 自定义推送再把代理缓冲搬给目标容器。规则与预制不能同时跑，预算与缓冲容量由引擎守住。</p>
 */
class CustomRuleTest {

    private static final TypeId SOURCE = TypeId.of("test", "rule_source");
    private static final TypeId PROXY = TypeId.of("test", "rule_proxy");
    private static final TypeId SINK = TypeId.of("test", "rule_sink");

    private TestSupport.TestWorld world;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
    }

    /** 全取：把每个入边容器的资源都抽进自己的缓冲（受预算限制）。 */
    private static PullRule takeAll() {
        return context -> {
            long taken = 0L;
            for (StorageRef supplier : context.suppliers()) {
                long request = supplier.storage().amount();
                if (context.budget() != 0L) {
                    request = Math.min(request, context.budget() - taken);
                }
                if (request <= 0L) {
                    break;
                }
                long got = supplier.storage().extract(request, false);
                taken += context.deposit(got);
            }
            return taken;
        };
    }

    /** 推到所有目标：按顺序把缓冲发给容器能收的量。 */
    private static PushRule pushToAll() {
        return context -> {
            long moved = 0L;
            for (StorageRef target : context.targets()) {
                if (context.bufferAmount() <= 0L) {
                    break;
                }
                long amount = context.withdraw(
                        Math.min(context.bufferAmount(), target.storage().space()));
                if (amount > 0L) {
                    moved += target.storage().insert(amount, false);
                }
            }
            return moved;
        };
    }

    private static final class Harness {
        final Topology topology;
        final TestSupport.TestStorage source;
        final TestSupport.TestStorage sink;
        final TransferReport report;

        Harness(Topology topology, TestSupport.TestStorage source,
                TestSupport.TestStorage sink, TransferReport report) {
            this.topology = topology;
            this.source = source;
            this.sink = sink;
            this.report = report;
        }

        long buffer() {
            return topology.nodeBuffer(TestSupport.pos(1));
        }
    }

    private Harness run(NodeSettings proxySettings, PullRule customPull, PushRule customPush,
                        boolean proxyAlsoPreset) {
        NodeTypes types = new NodeTypes();
        types.register(NodeType.builder(SOURCE, LocalizedText.literal("源"))
                .roles(NodeRole.OFFER)
                .linkRule(LinkRule.outbound(PROXY))
                .build());

        NodeType.Builder proxy = NodeType.builder(PROXY, LocalizedText.literal("代理"))
                .roles(NodeRole.STORE)
                .linkRule(LinkRule.inbound(SOURCE))
                .linkRule(LinkRule.outbound(SINK))
                .defaultSettings(proxySettings);
        if (customPull != null) {
            proxy.rule(NodeRules.pull("test:pull", customPull));
        }
        if (customPush != null) {
            proxy.rule(NodeRules.push("test:push", customPush));
        }
        if (proxyAlsoPreset) {
            proxy.rule(NodeRules.SINK_PULL, NodeRules.SOURCE_PUSH);
        }
        types.register(proxy.build());

        types.register(NodeType.builder(SINK, LocalizedText.literal("汇"))
                .rule(NodeRules.STORAGE)
                .linkRule(LinkRule.inbound(PROXY))
                .build());

        Topology topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
        TestSupport.TestStorage source =
                world.put(TestSupport.pos(0), new TestSupport.TestStorage(TestSupport.MANA, 1000L, 100L));
        TestSupport.TestStorage sink =
                world.put(TestSupport.pos(2), new TestSupport.TestStorage(TestSupport.MANA, 1000L, 0L));

        topology.register(TestSupport.pos(0), types.require(SOURCE), null);
        topology.register(TestSupport.pos(1), types.require(PROXY), null);
        topology.register(TestSupport.pos(2), types.require(SINK), null);

        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(1), TestSupport.pos(2)));

        return new Harness(topology, source, sink, topology.settle());
    }

    @Test
    void customPullFillsTheProxyBufferAndCustomPushDelivers() {
        Harness harness = run(NodeSettings.DEFAULT, takeAll(), pushToAll(), false);

        assertEquals(100L, harness.report.moved());
        assertEquals(0L, harness.report.lost());
        assertEquals(100L, harness.sink.amountNow());
        assertEquals(0L, harness.source.amountNow());
        assertEquals(0L, harness.buffer(), "代理缓冲在分发后应为空");
    }

    @Test
    void customPullRuleCannotExceedTheNodeRate() {
        Harness harness = run(NodeSettings.DEFAULT.withRate(10), takeAll(), pushToAll(), false);

        assertEquals(10L, harness.report.moved(), "节点速率上限由引擎侧守住");
        assertEquals(90L, harness.source.amountNow());
        assertEquals(10L, harness.sink.amountNow());
    }

    @Test
    void customPushLossIsReportedSeparatelyAndConservationHolds() {
        PushRule halfLoss = context -> {
            long got = context.withdraw(context.bufferAmount());
            long half = got / 2L;
            if (half > 0L) {
                context.targets().get(0).storage().insert(half, false);
                context.lost(got - half);
            }
            return half;
        };
        Harness harness = run(NodeSettings.DEFAULT, takeAll(), halfLoss, false);

        assertEquals(50L, harness.report.moved());
        assertEquals(50L, harness.report.lost(), "规则报的损耗必须进报告，不能算成丢数据");
        assertEquals(50L, harness.sink.amountNow());
        assertEquals(100L, harness.source.amountNow() + harness.sink.amountNow()
                        + harness.buffer() + harness.report.lost(),
                "初始 100 = 源剩余 + 到账 + 缓冲 + 损耗");
    }

    @Test
    void customPullReplacesPresetInsteadOfRunningTwice() {
        PullRule onlyOne = context -> {
            long got = context.suppliers().get(0).storage().extract(1L, false);
            return context.deposit(got);
        };
        Harness harness = run(NodeSettings.DEFAULT, onlyOne, pushToAll(), true);

        assertEquals(1L, harness.report.moved(),
                "同时声明预制与自定义时，自定义接管，不能两个都跑");
    }

    @Test
    void customPushReplacesPresetInsteadOfRunningTwice() {
        PushRule onlyOne = context -> {
            long amount = context.withdraw(1L);
            if (amount <= 0L) {
                return 0L;
            }
            return context.targets().get(0).storage().insert(amount, false);
        };
        Harness harness = run(NodeSettings.DEFAULT, takeAll(), onlyOne, true);

        assertEquals(1L, harness.report.moved(),
                "推送阶段同理：自定义接管后预制不能补一遍");
    }
}
