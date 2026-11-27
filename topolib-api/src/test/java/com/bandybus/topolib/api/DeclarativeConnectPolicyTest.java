package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证声明式连接策略与现有实现里那张写死的 3×3 方向表完全等价。
 *
 * <p>现有实现（{@code SourceNetworkData.planEdges}）用 (kindA, kindB) 的 9 种组合
 * 直接返回有向边列表。本测试把同样的三种节点用 {@link LinkRule} 声明出来，
 * 断言 9 种组合的推导结果逐项一致——这是"通用模型不是另一种写法，而是严格超集"的证据。</p>
 */
class DeclarativeConnectPolicyTest {

    private static final TypeId BEACON_ID = TypeId.of("test", "beacon");
    private static final TypeId ANCHOR_ID = TypeId.of("test", "anchor");
    private static final TypeId STORAGE_ID = TypeId.of("test", "storage");

    /** 与 Ars 现有实现等价的三类节点：信标收、锚点发、存储被动。 */
    private static final NodeType BEACON = NodeType.builder(BEACON_ID, LocalizedText.literal("信标"))
            .roles(NodeRole.ACCEPT, NodeRole.WIRELESS_TX)
            .linkRule(LinkRule.both(BEACON_ID))
            .linkRule(LinkRule.outbound(ANCHOR_ID))
            .linkRule(LinkRule.inbound(STORAGE_ID))
            .build();

    private static final NodeType ANCHOR = NodeType.builder(ANCHOR_ID, LocalizedText.literal("锚点"))
            .roles(NodeRole.OFFER, NodeRole.WIRELESS_RX, NodeRole.SCANNER)
            .linkRule(LinkRule.both(ANCHOR_ID))
            .linkRule(LinkRule.inbound(BEACON_ID))
            .linkRule(LinkRule.outbound(STORAGE_ID))
            .build();

    private static final NodeType STORAGE = NodeType.builder(STORAGE_ID, LocalizedText.literal("存储"))
            .roles(NodeRole.STORE)
            .linkRule(LinkRule.outbound(BEACON_ID))
            .linkRule(LinkRule.inbound(ANCHOR_ID))
            .build();

    private static final ConnectPolicy POLICY = DeclarativeConnectPolicy.INSTANCE;

    @Test
    void beaconWithBeaconIsBidirectional() {
        assertEquals(Arrays.asList(ConnectDirection.A_TO_B, ConnectDirection.B_TO_A),
                POLICY.plan(BEACON, BEACON));
    }

    @Test
    void beaconToAnchorIsBeaconToAnchor() {
        assertEquals(Arrays.asList(ConnectDirection.A_TO_B), POLICY.plan(BEACON, ANCHOR));
    }

    @Test
    void anchorToBeaconIsStillBeaconToAnchor() {
        // 方向由类型决定，与点击顺序无关
        assertEquals(Arrays.asList(ConnectDirection.B_TO_A), POLICY.plan(ANCHOR, BEACON));
    }

    @Test
    void beaconAndStorageFlowIntoBeacon() {
        assertEquals(Arrays.asList(ConnectDirection.B_TO_A), POLICY.plan(BEACON, STORAGE));
        assertEquals(Arrays.asList(ConnectDirection.A_TO_B), POLICY.plan(STORAGE, BEACON));
    }

    @Test
    void anchorAndStorageFlowIntoStorage() {
        assertEquals(Arrays.asList(ConnectDirection.A_TO_B), POLICY.plan(ANCHOR, STORAGE));
        assertEquals(Arrays.asList(ConnectDirection.B_TO_A), POLICY.plan(STORAGE, ANCHOR));
    }

    @Test
    void anchorWithAnchorIsBidirectional() {
        assertEquals(Arrays.asList(ConnectDirection.A_TO_B, ConnectDirection.B_TO_A),
                POLICY.plan(ANCHOR, ANCHOR));
    }

    @Test
    void storageWithStorageIsIllegal() {
        assertTrue(POLICY.plan(STORAGE, STORAGE).isEmpty());
    }

    /** 把 9 种组合一次性列出，避免逐条测试漏项。 */
    @Test
    void allNineCombinationsMatchTheLegacyTable() {
        NodeType[] types = {BEACON, ANCHOR, STORAGE};
        String[][] expected = {
                // BEACON, ANCHOR, STORAGE
                {"ATB,BTA", "ATB", "BTA"},
                {"BTA", "ATB,BTA", "ATB"},
                {"ATB", "BTA", ""}
        };
        for (int i = 0; i < types.length; i++) {
            for (int j = 0; j < types.length; j++) {
                List<ConnectDirection> plan = POLICY.plan(types[i], types[j]);
                String actual = render(plan);
                assertEquals(expected[i][j], actual,
                        "组合 " + types[i].id() + " + " + types[j].id() + " 与旧表不一致");
            }
        }
    }

    @Test
    void returnsUnmodifiableList() {
        List<ConnectDirection> plan = POLICY.plan(BEACON, ANCHOR);
        assertThrows(UnsupportedOperationException.class, () -> plan.add(ConnectDirection.B_TO_A));
    }

    @Test
    void rejectsNullArguments() {
        assertThrows(NullPointerException.class, () -> POLICY.plan(null, BEACON));
        assertThrows(NullPointerException.class, () -> POLICY.plan(BEACON, null));
    }

    @Test
    void undeclaredCombinationIsIllegal() {
        NodeType lonely = NodeType.builder(TypeId.of("test", "lonely"), LocalizedText.literal("孤立"))
                .roles(NodeRole.STORE)
                .build();
        assertTrue(POLICY.plan(lonely, BEACON).isEmpty());
        assertTrue(POLICY.plan(lonely, lonely).isEmpty());
    }

    @Test
    void oneSidedDeclarationIsEnough() {
        // 只由一侧声明也能成立：outbound 是权限，不需要对方也写一条 inbound。
        // 这里被动方自己声明"我能向信标输出"，信标侧没有任何针对它的声明。
        NodeType passive = NodeType.builder(TypeId.of("test", "passive"), LocalizedText.literal("被动"))
                .roles(NodeRole.STORE)
                .linkRule(LinkRule.outbound(BEACON_ID))
                .build();
        assertEquals(Arrays.asList(ConnectDirection.B_TO_A), POLICY.plan(BEACON, passive));
        assertEquals(Arrays.asList(ConnectDirection.A_TO_B), POLICY.plan(passive, BEACON));
    }

    private static String render(List<ConnectDirection> plan) {
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < plan.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append(plan.get(i) == ConnectDirection.A_TO_B ? "ATB" : "BTA");
        }
        return builder.toString();
    }
}
