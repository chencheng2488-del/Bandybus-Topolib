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
 * 自定义规则的执行测试。
 *
 * <p>要验证的是"规则能接管该阶段的搬运"：预制规则与自定义规则<b>不能同时跑</b>
 * （同时跑就是双驱动），预算与缓冲容量由引擎守住，损耗要单列进报告。</p>
 */
class CustomRuleTest {

    private static final TypeId SOURCE = TypeId.of("test", "rule_source");
    private static final TypeId COLLECTOR = TypeId.of("test", "rule_collector");
    private static final TypeId PUSHER = TypeId.of("test", "rule_pusher");
    private static final TypeId SINK = TypeId.of("test", "rule_sink");

    private TestSupport.TestWorld world;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
    }

    // ------------------------------------------------------------------ 默认规则实现

    /** 全取：把每个入边容器的资源都抽进缓冲（有预算时按预算取）。 */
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

    // ------------------------------------------------------------------ 场景搭建

    private static final class Harness {
        final Topology topology;
        final NodeTypes types;
        final TestSupport.TestStorage source;
        final TestSupport.TestStorage sink;
        final TransferReport report;

        Harness(Topology topology, NodeTypes types, TestSupport.TestStorage source,
                TestSupport.TestStorage sink, TransferReport report) {
            this.topology = topology;
            this.types = types;
            this.source = source;
            this.sink = sink;
            this.report = report;
        }

        long buffer() {
            return topology.networkAt(TestSupport.pos(1)).buffer();
        }
    }

    private Harness run(NodeSettings collectorSettings, NodeSettings pusherSettings,
                        PullRule customPull, PushRule customPush,
                        boolean collectorAlsoPreset, boolean pusherAlsoPreset) {
        NodeTypes types = new NodeTypes();
        types.register(NodeType.builder(SOURCE, LocalizedText.literal("源"))
                .rule(NodeRules.SOURCE_PUSH)
                .linkRule(LinkRule.outbound(COLLECTOR))
                .build());

        NodeType.Builder collector = NodeType.builder(COLLECTOR, LocalizedText.literal("收集者"))
                .roles(NodeRole.STORE)
                .linkRule(LinkRule.inbound(SOURCE))
                .linkRule(LinkRule.outbound(PUSHER))
                .defaultSettings(collectorSettings);
        if (customPull != null) {
            collector.rule(NodeRules.pull("test:pull", customPull));
        }
        if (collectorAlsoPreset) {
            collector.rule(NodeRules.SINK_PULL);
        }
        types.register(collector.build());

        NodeType.Builder pusher = NodeType.builder(PUSHER, LocalizedText.literal("推送者"))
                .roles(NodeRole.STORE)
                .linkRule(LinkRule.inbound(COLLECTOR))
                .linkRule(LinkRule.outbound(SINK))
                .defaultSettings(pusherSettings);
        if (customPush != null) {
            pusher.rule(NodeRules.push("test:push", customPush));
        }
        if (pusherAlsoPreset) {
            pusher.rule(NodeRules.SOURCE_PUSH);
        }
        types.register(pusher.build());

        types.register(NodeType.builder(SINK, LocalizedText.literal("汇"))
                .rule(NodeRules.STORAGE)
                .linkRule(LinkRule.inbound(PUSHER))
                .build());

        Topology topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world,
                TopologySettings.DEFAULT);
        TestSupport.TestStorage source =
                world.put(TestSupport.pos(0), new TestSupport.TestStorage(TestSupport.MANA, 1000L, 100L));
        // 收集者与推送者是"代理"：它们只搬运，自己不是容器。
        // 如果给它们放容器，源那边的预制推送会顺手把资源推进代理，测的就不是自定义规则了。
        TestSupport.TestStorage sink =
                world.put(TestSupport.pos(3), new TestSupport.TestStorage(TestSupport.MANA, 1000L, 0L));

        topology.register(TestSupport.pos(0), types.require(SOURCE), null);
        topology.register(TestSupport.pos(1), types.require(COLLECTOR), null);
        topology.register(TestSupport.pos(2), types.require(PUSHER), null);
        topology.register(TestSupport.pos(3), types.require(SINK), null);

        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(0), TestSupport.pos(1)));
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(1), TestSupport.pos(2)));
        assertEquals(ConnectResult.OK, topology.connect(TestSupport.pos(2), TestSupport.pos(3)));

        return new Harness(topology, types, source, sink, topology.settle());
    }

    // ------------------------------------------------------------------ 用例

    @Test
    void customPullRuleFillsTheBufferAndCustomPushDelivers() {
        Harness harness = run(NodeSettings.DEFAULT, NodeSettings.DEFAULT,
                takeAll(), pushToAll(), false, false);

        assertEquals(100L, harness.report.moved());
        assertEquals(0L, harness.report.lost());
        assertEquals(100L, harness.sink.amountNow());
        assertEquals(0L, harness.source.amountNow());
    }

    @Test
    void customPullRuleCannotExceedTheNodeRate() {
        Harness harness = run(NodeSettings.DEFAULT.withRate(10), NodeSettings.DEFAULT,
                takeAll(), pushToAll(), false, false);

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
        Harness harness = run(NodeSettings.DEFAULT, NodeSettings.DEFAULT,
                takeAll(), halfLoss, false, false);

        assertEquals(50L, harness.report.moved());
        assertEquals(50L, harness.report.lost(), "规则报的损耗必须进报告，不能算成丢数据");
        assertEquals(50L, harness.sink.amountNow());
        assertEquals(100L, harness.source.amountNow() + harness.sink.amountNow()
                        + harness.buffer() + harness.report.lost(),
                "初始 100 = 源剩余 + 到账 + 缓冲 + 损耗，别的一项都不能少");
    }

    @Test
    void customPullReplacesPresetInsteadOfRunningTwice() {
        PullRule onlyOne = context -> {
            long got = context.suppliers().get(0).storage().extract(1L, false);
            return context.deposit(got);
        };
        Harness harness = run(NodeSettings.DEFAULT, NodeSettings.DEFAULT,
                onlyOne, pushToAll(), true, false);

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
        Harness harness = run(NodeSettings.DEFAULT, NodeSettings.DEFAULT,
                takeAll(), onlyOne, false, true);

        assertEquals(1L, harness.report.moved(),
                "推送阶段同理：自定义接管后预制不能补一遍");
    }
}
