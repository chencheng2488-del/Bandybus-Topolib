package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 规则与别名：节点注册时"选预制规则或自定义规则"的 API 形状。
 */
class NodeRulesTest {

    private static NodeType.Builder builder(String path) {
        return NodeType.builder(TypeId.of("test", path), LocalizedText.literal(path));
    }

    @Test
    void presetsDeriveRolesSoCallersDoNotMaintainTwoLists() {
        NodeType type = builder("beacon")
                .rule(NodeRules.SINK_PULL, NodeRules.WIRELESS_TX)
                .build();

        assertTrue(type.hasRole(NodeRole.ACCEPT), "SINK_PULL 应当推出 ACCEPT");
        assertTrue(type.hasRole(NodeRole.WIRELESS_TX));
        assertEquals(2, type.roles().size());
        assertTrue(type.hasPreset(NodeRule.Preset.SINK_PULL));
        assertTrue(type.customPullRules().isEmpty());
    }

    @Test
    void storagePresetMapsToStoreRole() {
        NodeType type = builder("jar").rule(NodeRules.STORAGE).build();
        assertTrue(type.hasRole(NodeRole.STORE));
        assertFalse(type.hasRole(NodeRole.ACCEPT));
    }

    @Test
    void scannerPresetMapsToScannerRoleAndScanFlag() {
        NodeType type = builder("anchor").rule(NodeRules.AUTO_SCAN).build();
        assertTrue(type.hasRole(NodeRole.SCANNER));
        assertTrue(type.hasPreset(NodeRule.Preset.AUTO_SCAN));
    }

    @Test
    void customRulesAreExposedAndMarked() {
        PullRule pull = context -> 0L;
        PushRule push = context -> 0L;
        NodeRule rule = NodeRules.custom("test:custom", pull, push);
        NodeType type = builder("custom").roles(NodeRole.STORE).rule(rule).build();

        assertEquals(1, type.customPullRules().size());
        assertEquals(1, type.customPushRules().size());
        assertSame(pull, type.customPullRules().get(0));
        assertEquals(NodeRole.STORE, type.roles().iterator().next(),
                "自定义规则没有预制种类，角色要显式给");
    }

    @Test
    void customRuleAloneNeedsAnExplicitRole() {
        // 自定义规则推不出角色，所以"只有自定义规则"必须显式给角色，否则引擎无从知道它属于哪类节点
        NodeRule onlyCustom = NodeRules.pull("test:only", context -> 0L);
        assertThrows(IllegalStateException.class, () -> builder("bare").rule(onlyCustom).build());
    }

    @Test
    void aliasWinsOverDisplayNameForShortLabels() {
        NodeType withAlias = builder("named")
                .alias("信标")
                .rule(NodeRules.STORAGE)
                .build();
        assertEquals("信标", withAlias.alias());
        assertEquals("信标", withAlias.shortName());

        NodeType withoutAlias = builder("plain").rule(NodeRules.STORAGE).build();
        assertNull(withoutAlias.alias());
    }

    @Test
    void aliasRejectsBlankButAllowsNull() {
        assertThrows(IllegalArgumentException.class, () -> builder("x").alias("   "));
        builder("y").alias(null);
    }

    @Test
    void creativePresetMapsToCreativeRoleAndCarriesAnyResourceKey() {
        ResourceKey anyModKey = ResourceKey.of("some_other_mod", "strange_energy");
        NodeType type = builder("creative")
                .rule(NodeRules.CREATIVE)
                .resource(anyModKey)
                .build();

        assertTrue(type.hasRole(NodeRole.CREATIVE));
        assertTrue(type.hasPreset(NodeRule.Preset.CREATIVE));
        assertEquals(anyModKey, type.resource(), "资源 key 原样保存，库不解释语义");
    }

    @Test
    void rulesAreImmutable() {
        NodeType type = builder("frozen").rule(NodeRules.STORAGE).build();
        assertThrows(UnsupportedOperationException.class,
                () -> type.rules().add(NodeRules.SOURCE_PUSH));
        assertThrows(UnsupportedOperationException.class,
                () -> type.customPullRules().add(context -> 0L));
    }
}
