package com.bandybus.topolib.adapter.forge.v1_6_4;

import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.LinkRule;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.core.Topology;
import com.bandybus.topolib.core.TopologySettings;
import com.bandybus.topolib.core.WorldAccess;

/**
 * 1.6.4 的 core/api/graph 接入点。
 *
 * <p>刻意不引用任何 Minecraft 类：旧工具链缺少可用的 MCP 名称映射，
 * 先证明 core 状态机能在 1.6.4 的 Java 8 JVM 上运行。</p>
 */
public final class Forge164Core {

    private static final TypeId SOURCE = TypeId.of("bandybus_topolib_test", "source");
    private static final TypeId SINK = TypeId.of("bandybus_topolib_test", "sink");
    private static final NodeTypes TYPES = new NodeTypes();

    static {
        TYPES.register(NodeType.builder(SOURCE,
                        com.bandybus.topolib.api.LocalizedText.literal("1.6.4 source"))
                .roles(NodeRole.OFFER).linkRule(LinkRule.outbound(SINK)).build());
        TYPES.register(NodeType.builder(SINK,
                        com.bandybus.topolib.api.LocalizedText.literal("1.6.4 sink"))
                .roles(NodeRole.ACCEPT).linkRule(LinkRule.inbound(SOURCE)).build());
    }

    private Forge164Core() {
    }

    public static NodeType type(TypeId id) {
        return TYPES.get(id);
    }

    public static NodeType sourceType() {
        return TYPES.require(SOURCE);
    }

    public static NodeType sinkType() {
        return TYPES.require(SINK);
    }

    public static Topology newTopology() {
        return new Topology(TYPES, DeclarativeConnectPolicy.INSTANCE, new WorldAccess() {
            @Override
            public boolean isLoaded(NodePos pos) {
                return false;
            }

            @Override
            public ResourceStorage storageAt(NodePos pos) {
                return null;
            }
        }, TopologySettings.DEFAULT);
    }

    /** @return 失败数；0 表示 core 注册/连接路径通过。 */
    public static int selftest() {
        int failures = 0;
        Topology topology = newTopology();
        NodePos source = new NodePos(TypeId.of("minecraft", "overworld"), 0, 64, 0);
        NodePos sink = new NodePos(TypeId.of("minecraft", "overworld"), 2, 64, 0);
        boolean sourceOk = topology.register(source, TYPES.require(SOURCE), null);
        boolean sinkOk = topology.register(sink, TYPES.require(SINK), null);
        com.bandybus.topolib.api.ConnectResult result = topology.connect(source, sink);
        System.out.println("[SELFTEST164] source_ok=" + sourceOk + " sink_ok=" + sinkOk
                + " connect=" + result + " linked=" + topology.isDirectlyLinked(source, sink));
        if (!sourceOk) failures++;
        if (!sinkOk) failures++;
        if (!result.isSuccess()) failures++;
        if (!topology.isRegistered(source) || !topology.isRegistered(sink)) failures++;
        if (!topology.isDirectlyLinked(source, sink)) failures++;
        return failures;
    }
}
