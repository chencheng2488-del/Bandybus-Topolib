package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NodeTypesTest {

    private static NodeType type(String path) {
        return NodeType.builder(TypeId.of("test", path), LocalizedText.literal(path))
                .roles(NodeRole.STORE)
                .build();
    }

    @Test
    void builderRequiresAtLeastOneRole() {
        assertThrows(IllegalStateException.class, () -> NodeType
                .builder(TypeId.of("test", "empty"), LocalizedText.literal("空")).build());
    }

    @Test
    void builderAllowsRulesAboutItsOwnType() {
        // 同类型互连是常见需求（两个信标互连），所以"对方类型 = 自己"必须被允许。
        // 禁止的是节点连自身，那属于引擎的连接判定，不是类型声明能表达的东西。
        TypeId id = TypeId.of("test", "self");
        NodeType selfLinked = NodeType.builder(id, LocalizedText.literal("自己"))
                .roles(NodeRole.STORE)
                .linkRule(LinkRule.both(id))
                .build();
        assertTrue(selfLinked.declaresRuleFor(id));
        assertEquals(1, selfLinked.rulesFor(id).size());
    }

    @Test
    void builderRejectsNulls() {
        assertThrows(NullPointerException.class, () -> NodeType.builder(null, LocalizedText.literal("x")));
        assertThrows(NullPointerException.class,
                () -> NodeType.builder(TypeId.of("test", "x"), null));
        assertThrows(NullPointerException.class, () -> NodeType
                .builder(TypeId.of("test", "x"), LocalizedText.literal("x")).roles((NodeRole[]) null));
        assertThrows(NullPointerException.class, () -> NodeType
                .builder(TypeId.of("test", "x"), LocalizedText.literal("x")).linkRule(null));
    }

    @Test
    void rolesAndRulesAreImmutable() {
        NodeType type = type("a");
        assertThrows(UnsupportedOperationException.class, () -> type.roles().add(NodeRole.RELAY));
        assertThrows(UnsupportedOperationException.class, () -> type.linkRules()
                .add(LinkRule.both(TypeId.of("test", "b"))));
    }

    @Test
    void registryStoresAndFinds() {
        NodeTypes registry = new NodeTypes();
        NodeType alpha = type("alpha");
        NodeType beta = type("beta");

        registry.register(alpha);
        registry.register(beta);

        assertEquals(2, registry.size());
        assertTrue(registry.contains(alpha.id()));
        assertSame(alpha, registry.get(alpha.id()));
        assertNull(registry.get(TypeId.of("test", "missing")));
        assertTrue(registry.all().contains(alpha));
        assertTrue(registry.all().contains(beta));
    }

    @Test
    void registryRejectsDuplicatesWithoutReplacing() {
        NodeTypes registry = new NodeTypes();
        NodeType first = type("dup");
        registry.register(first);

        NodeType second = NodeType.builder(first.id(), LocalizedText.literal("另一个"))
                .roles(NodeRole.RELAY)
                .build();
        assertThrows(IllegalStateException.class, () -> registry.register(second));
        assertSame(first, registry.get(first.id()), "重复注册失败后不能把已有类型换掉");
    }

    @Test
    void registryRequireThrowsForMissing() {
        NodeTypes registry = new NodeTypes();
        assertThrows(IllegalStateException.class,
                () -> registry.require(TypeId.of("test", "nope")));
        assertThrows(NullPointerException.class, () -> registry.require(null));
        assertThrows(NullPointerException.class, () -> registry.register(null));
        assertFalse(registry.contains(null));
        assertNull(registry.get(null));
    }

    @Test
    void rulesForFiltersByTarget() {
        TypeId other = TypeId.of("test", "other");
        TypeId third = TypeId.of("test", "third");
        NodeType type = NodeType.builder(TypeId.of("test", "multi"), LocalizedText.literal("多"))
                .roles(NodeRole.STORE)
                .linkRule(LinkRule.outbound(other))
                .linkRule(LinkRule.inbound(third))
                .build();

        assertEquals(1, type.rulesFor(other).size());
        assertEquals(1, type.rulesFor(third).size());
        assertTrue(type.rulesFor(TypeId.of("test", "none")).isEmpty());
        assertTrue(type.declaresRuleFor(other));
        assertFalse(type.declaresRuleFor(TypeId.of("test", "none")));
    }
}
