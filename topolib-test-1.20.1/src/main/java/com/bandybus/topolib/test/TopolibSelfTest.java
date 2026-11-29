package com.bandybus.topolib.test;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.LinkChangedEvent;
import com.bandybus.topolib.api.NetworkChangedEvent;
import com.bandybus.topolib.api.NodeFilterSpec;
import com.bandybus.topolib.api.NodeRegisteredEvent;
import com.bandybus.topolib.api.SettlementEvent;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.DataStore;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.core.TransferReport;
import com.bandybus.topolib.forge.TopolibServer;
import com.bandybus.topolib.mc.storage.TopolibSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;

/**
 * 游戏内自测：在真实服务器里跑一遍引擎链路，把结果打进日志。
 *
 * <p>做法照抄本机既有的 <code>D:\MCServer1206</code>：自测模组在开服后自己跑断言、
 * 打 <code>[SELFTEST]</code> 标记日志、跑完自己关服。日志就是验收报告。</p>
 *
 * <p>只在设置了系统属性 <code>topolib.selftest=true</code> 时运行，
 * 平时加载这个模组不会有副作用。</p>
 */
public final class TopolibSelfTest {

    private static final int START_TICK = 40;
    private static final String PREFIX = "[SELFTEST] ";

    private static boolean finished;

    private TopolibSelfTest() {
    }

    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (finished || event.phase != TickEvent.Phase.END) {
            return;
        }
        if (!Boolean.getBoolean("topolib.selftest")) {
            return;
        }
        MinecraftServer server = event.getServer();
        if (server.getTickCount() < START_TICK) {
            return;
        }
        finished = true;
        run(server);
    }

    private static void run(MinecraftServer server) {
        int failures = 0;
        try {
            failures += scenario(server);
        } catch (RuntimeException exception) {
            log("exception=" + exception);
            exception.printStackTrace();
            failures++;
        }
        log("failures=" + failures);
        log("DONE");
        server.halt(false);
    }

    private static int scenario(MinecraftServer server) {
        int failures = 0;
        ServerLevel level = server.overworld();
        BlockPos base = level.getSharedSpawnPos();

        log("ready=" + TopolibServer.isReady(server));
        if (!TopolibServer.isReady(server)) {
            return 1;
        }
        Topology topology = TopolibServer.topology(server);
        // 上一次跑完的存档里还留着节点；自测必须从空拓扑开始，
        // 否则第二轮会在"位置已登记"上失败，看起来像功能坏了其实是测试不可重入
        log("cleared=" + resetTopology(topology));

        // 1. 创建源与汇
        TestNodes.VirtualStorage source = TestHarness.create(level, base, TestNodes.SOURCE, 100L);
        TestNodes.VirtualStorage sink =
                TestHarness.create(level, base.offset(2, 0, 0), TestNodes.SINK, 0L);
        failures += check("created", source != null && sink != null);
        failures += check("nodes=2", topology.nodeCount() == 2);

        // 2. 连接与结算
        NodePos sourcePos = TopolibServer.posOf(level, base);
        NodePos sinkPos = TopolibServer.posOf(level, base.offset(2, 0, 0));
        ConnectResult result = topology.connect(sourcePos, sinkPos);
        failures += check("connect=" + result, result == ConnectResult.OK);

        topology.settle();
        failures += check("sink_buffer=" + topology.nodeBuffer(sinkPos),
                topology.nodeBuffer(sinkPos) == 100L);
        failures += check("source_empty=" + source.amount(), source.amount() == 0L);

        // 3. 自动扫描
        BlockPos storePos = base.offset(4, 0, 0);
        TestHarness.create(level, base.offset(0, 0, 4), TestNodes.SCANNER, 0L);
        TestHarness.create(level, storePos, TestNodes.STORE, 0L);
        int scanned = topology.scan();
        failures += check("scanned=" + scanned, scanned > 0);
        failures += check("scanner_linked="
                        + topology.isDirectlyLinked(TopolibServer.posOf(level, base.offset(0, 0, 4)),
                        TopolibServer.posOf(level, storePos)),
                topology.isDirectlyLinked(TopolibServer.posOf(level, base.offset(0, 0, 4)),
                        TopolibServer.posOf(level, storePos)));

        // 4. 诊断
        int diagnostics = topology.diagnose().size();
        log("diagnostics=" + diagnostics);

        // 5. 存档往返（在真实 SavedData 上）
        int before = topology.nodeCount();
        DataStore store = TopolibSavedData.storeFor(level, TopolibServer.SAVE_NAME);
        topology.saveTo(store, TopolibServer.SAVE_NAME);
        boolean loaded = topology.loadFrom(store, TopolibServer.SAVE_NAME);
        failures += check("reload=" + loaded, loaded);
        failures += check("nodes_after_reload=" + topology.nodeCount(), topology.nodeCount() == before);

        // 6. 断开
        boolean disconnected = topology.disconnect(sourcePos, sinkPos);
        failures += check("disconnect=" + disconnected, disconnected);

        // 7. 物品视图（IItemHandler → ResourceStorage）
        failures += itemScenario();

        // 8. 链接器物品是否真的注册进了注册表（DeferredRegister 与构造器注入的验证）
        net.minecraft.world.item.Item linker = net.minecraftforge.registries.ForgeRegistries.ITEMS
                .getValue(net.minecraft.resources.ResourceLocation.tryParse(
                        "bandybus_topolib:linker"));
        failures += check("linker_registered=" + (linker != null), linker != null);

        // 9. 边属性：容量与损耗在真实结算里生效
        failures += edgeAttributeScenario(level, base.offset(16, 0, 0));

        // 10. 自动扫描排除表：断开之后扫描不能连回来，重置后才恢复
        failures += exclusionScenario(level, base.offset(-24, 0, -24));

        // 11. 配置确实被读成了核心参数（加载器 ↔ 核心的接缝）
        failures += eventScenario(level, base.offset(32, 0, 32));
        failures += filterScenario(level, base.offset(40, 0, 40));
        failures += batchScenario(level, base.offset(48, 0, 48));
        failures += check("config_capacity=" + com.bandybus.topolib.forge.TopolibConfig
                .settings().networkCapacity(),
                com.bandybus.topolib.forge.TopolibConfig.settings().networkCapacity() > 0L);
        return failures;
    }

    /** 事件 API：断言真实服务器生命周期里能收到注册/连接/网络/结算事件。 */
    private static int eventScenario(ServerLevel level, BlockPos base) {
        int failures = 0;
        Topology topology = TopolibServer.topology(level.getServer());
        java.util.concurrent.atomic.AtomicInteger registered =
                new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger links =
                new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger networks =
                new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.atomic.AtomicInteger settlements =
                new java.util.concurrent.atomic.AtomicInteger();
        com.bandybus.topolib.api.EventBus.Subscription a = topology.events()
                .subscribe(NodeRegisteredEvent.class, event -> registered.incrementAndGet());
        com.bandybus.topolib.api.EventBus.Subscription b = topology.events()
                .subscribe(LinkChangedEvent.class, event -> links.incrementAndGet());
        com.bandybus.topolib.api.EventBus.Subscription c = topology.events()
                .subscribe(NetworkChangedEvent.class, event -> networks.incrementAndGet());
        com.bandybus.topolib.api.EventBus.Subscription d = topology.events()
                .subscribe(SettlementEvent.class, event -> settlements.incrementAndGet());
        try {
            TestHarness.create(level, base, TestNodes.SOURCE, 10L);
            TestHarness.create(level, base.offset(2, 0, 0), TestNodes.SINK, 0L);
            NodePos from = TopolibServer.posOf(level, base);
            NodePos to = TopolibServer.posOf(level, base.offset(2, 0, 0));
            topology.connect(from, to);
            topology.settle();
            failures += check("event_registered=" + registered.get(), registered.get() >= 2);
            failures += check("event_links=" + links.get(), links.get() >= 1);
            failures += check("event_networks=" + networks.get(), networks.get() >= 1);
            failures += check("event_settlements=" + settlements.get(), settlements.get() >= 1);
        } finally {
            a.close();
            b.close();
            c.close();
            d.close();
        }
        return failures;
    }

    /** 过滤器：真实服务器里 deny 类型必须拒绝连边，清空后恢复。 */
    private static int filterScenario(ServerLevel level, BlockPos base) {
        int failures = 0;
        TestHarness.create(level, base, TestNodes.SOURCE, 10L);
        TestHarness.create(level, base.offset(2, 0, 0), TestNodes.SINK, 0L);
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos from = TopolibServer.posOf(level, base);
        NodePos to = TopolibServer.posOf(level, base.offset(2, 0, 0));
        topology.setNodeFilter(from, NodeFilterSpec.builder()
                .denyType(TestNodes.SINK).build());
        failures += check("filter_denied=" + topology.connect(from, to),
                topology.connect(from, to) == ConnectResult.FILTERED);
        topology.setNodeFilter(from, NodeFilterSpec.EMPTY);
        failures += check("filter_cleared=" + topology.connect(from, to),
                topology.isDirectlyLinked(from, to));
        return failures;
    }

    /** 批量连接：批内不协调，批末一次协调并建立网络。 */
    private static int batchScenario(ServerLevel level, BlockPos base) {
        int failures = 0;
        TestHarness.create(level, base, TestNodes.SOURCE, 10L);
        TestHarness.create(level, base.offset(2, 0, 0), TestNodes.SINK, 0L);
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos from = TopolibServer.posOf(level, base);
        NodePos to = TopolibServer.posOf(level, base.offset(2, 0, 0));
        topology.beginBatch();
        ConnectResult result = topology.connect(from, to);
        topology.endBatch();
        failures += check("batch_connect=" + result, result == ConnectResult.OK);
        failures += check("batch_linked=" + topology.isDirectlyLinked(from, to),
                topology.isDirectlyLinked(from, to));
        return failures;
    }

    /** 清掉虚拟容器与已登记节点，让自测可以反复跑。 */
    private static int resetTopology(Topology topology) {
        TestHarness.clear();
        int cleared = 0;
        for (NodePos pos : topology.nodes()) {
            if (topology.unregister(pos)) {
                cleared++;
            }
        }
        return cleared;
    }

    /** 边属性：每 tick 上限 30、损耗 10% → 实收 27，损耗 3 单列。 */
    private static int edgeAttributeScenario(ServerLevel level, BlockPos base) {
        int failures = 0;
        TestNodes.VirtualStorage source = TestHarness.create(level, base, TestNodes.SOURCE, 100L);
        TestNodes.VirtualStorage sink =
                TestHarness.create(level, base.offset(2, 0, 0), TestNodes.SINK, 0L);
        if (source == null || sink == null) {
            return check("edge_setup", false);
        }
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos from = TopolibServer.posOf(level, base);
        NodePos to = TopolibServer.posOf(level, base.offset(2, 0, 0));
        failures += check("edge_connect=" + topology.connect(from, to),
                topology.isDirectlyLinked(from, to));
        topology.setEdgeAttrs(from, to,
                new com.bandybus.topolib.graph.EdgeAttrs(30L, 0L, 0, 1000, 0, 0, false, true));

        TransferReport report = topology.settle();
        // moved 记的是"真正进了容器"的量：发出 30、损耗 3、到账 27。
        // 上限生效的证据是"发出正好 30"，所以这里看 moved + lost 的和。
        failures += check("edge_buffer=" + topology.nodeBuffer(to),
                topology.nodeBuffer(to) == 27L);
        failures += check("edge_capacity=" + (topology.nodeBuffer(to) + report.lost()),
                topology.nodeBuffer(to) + report.lost() == 30L);
        failures += check("edge_loss=" + report.lost(), report.lost() == 3L);
        failures += check("edge_sink_buffer=" + topology.nodeBuffer(to),
                topology.nodeBuffer(to) == 27L);
        return failures;
    }

    /** 排除表：扫描建边 → 手动断开 → 扫描不该再连 → 清空排除表 → 扫描恢复。 */
    private static int exclusionScenario(ServerLevel level, BlockPos base) {
        int failures = 0;
        TestHarness.create(level, base, TestNodes.SCANNER, 0L);
        BlockPos targetBlock = base.offset(2, 0, 0);
        TestHarness.create(level, targetBlock, TestNodes.STORE, 0L);
        Topology topology = TopolibServer.topology(level.getServer());
        NodePos scanner = TopolibServer.posOf(level, base);
        NodePos target = TopolibServer.posOf(level, targetBlock);

        topology.scan();
        failures += check("exclude_scan", topology.isDirectlyLinked(scanner, target));

        topology.disconnectAuto(scanner, target);
        failures += check("exclude_recorded", topology.isExcludedAuto(scanner, target));

        topology.scan();
        failures += check("exclude_respected", !topology.isDirectlyLinked(scanner, target));

        topology.clearExcluded(scanner);
        topology.scan();
        failures += check("exclude_reset", topology.isDirectlyLinked(scanner, target));
        return failures;
    }

    /** 物品适配层：一个容器装两种物品，视图只认其中一种。 */
    private static int itemScenario() {
        int failures = 0;
        TestItemHandler handler = new TestItemHandler(2, 64);
        net.minecraft.world.item.ItemStack diamond =
                new net.minecraft.world.item.ItemStack(
                        net.minecraft.world.item.Items.DIAMOND);
        net.minecraft.world.item.ItemStack emerald =
                new net.minecraft.world.item.ItemStack(
                        net.minecraft.world.item.Items.EMERALD);

        com.bandybus.topolib.forge.item.ItemStorageView diamonds =
                new com.bandybus.topolib.forge.item.ItemStorageView(handler, diamond,
                        com.bandybus.topolib.api.ResourceKey.of("topolib_test", "diamond"));

        failures += check("item_capacity=" + diamonds.capacity(), diamonds.capacity() == 128L);
        failures += check("item_insert=" + diamonds.insert(100L, false), diamonds.amount() == 100L);
        failures += check("item_space=" + diamonds.space(), diamonds.space() == 28L);

        // 掺进另一种物品，视图不该看见它
        handler.insertItem(0, emerald, false);
        long beforeAmount = diamonds.amount();
        failures += check("item_ignores_others=" + diamonds.amount(), beforeAmount == 100L);
        failures += check("item_extract=" + diamonds.extract(30L, false), diamonds.amount() == 70L);
        return failures;
    }

    private static int check(String message, boolean condition) {
        log(message + (condition ? "   [OK]" : "   [FAIL]"));
        return condition ? 0 : 1;
    }

    private static void log(String message) {
        org.apache.logging.log4j.LogManager.getLogger("TopolibSelfTest").info(PREFIX + message);
    }
}
