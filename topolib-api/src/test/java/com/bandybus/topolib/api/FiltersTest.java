package com.bandybus.topolib.api;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FiltersTest {

    private static final TypeId OVERWORLD = TypeId.of("minecraft", "overworld");
    private static final TypeId NETHER = TypeId.of("minecraft", "the_nether");
    private static final TypeId TYPE_A = TypeId.of("test", "a");
    private static final TypeId TYPE_B = TypeId.of("test", "b");
    private static final ResourceKey MANA = ResourceKey.of("botania", "mana");
    private static final ResourceKey SOURCE = ResourceKey.of("infwhat_ars", "source");

    private static final NodeType A = NodeType.builder(TYPE_A, LocalizedText.literal("A"))
            .roles(NodeRole.STORE).build();
    private static final NodeType B = NodeType.builder(TYPE_B, LocalizedText.literal("B"))
            .roles(NodeRole.STORE).build();

    private static NodeView view(NodeType type, TypeId dimension, UUID owner) {
        return new NodeView() {
            @Override
            public NodePos pos() {
                return new NodePos(dimension, 0, 0, 0);
            }

            @Override
            public NodeType type() {
                return type;
            }

            @Override
            public NodeSettings settings() {
                return NodeSettings.DEFAULT;
            }

            @Override
            public UUID owner() {
                return owner;
            }
        };
    }

    @Test
    void allowAllAcceptsEverything() {
        NodeFilter filter = Filters.ALLOW_ALL;
        assertTrue(filter.canConnect(view(A, OVERWORLD, null), view(B, NETHER, null)));
        assertTrue(filter.accepts(MANA));
        assertSame(Filters.ALLOW_ALL, Filters.builder().build());
    }

    @Test
    void denyTypeWins() {
        NodeFilter filter = Filters.builder().denyType(TYPE_B).build();
        NodeView self = view(A, OVERWORLD, null);
        assertFalse(filter.canConnect(self, view(B, OVERWORLD, null)));
        assertTrue(filter.canConnect(self, view(A, OVERWORLD, null)));
    }

    @Test
    void denyWinsOverAllow() {
        NodeFilter filter = Filters.builder()
                .allowType(TYPE_A, TYPE_B)
                .denyType(TYPE_B)
                .build();
        NodeView self = view(A, OVERWORLD, null);
        assertTrue(filter.canConnect(self, view(A, OVERWORLD, null)));
        assertFalse(filter.canConnect(self, view(B, OVERWORLD, null)), "黑名单优先于白名单");
    }

    @Test
    void allowTypeRestrictsToWhitelist() {
        NodeFilter filter = Filters.builder().allowType(TYPE_A).build();
        NodeView self = view(A, OVERWORLD, null);
        assertTrue(filter.canConnect(self, view(A, OVERWORLD, null)));
        assertFalse(filter.canConnect(self, view(B, OVERWORLD, null)));
    }

    @Test
    void dimensionFilters() {
        NodeFilter deny = Filters.builder().denyDimension(NETHER).build();
        NodeView self = view(A, OVERWORLD, null);
        assertFalse(deny.canConnect(self, view(A, NETHER, null)));
        assertTrue(deny.canConnect(self, view(A, OVERWORLD, null)));

        NodeFilter allow = Filters.builder().allowDimension(OVERWORLD).build();
        assertTrue(allow.canConnect(self, view(A, OVERWORLD, null)));
        assertFalse(allow.canConnect(self, view(A, NETHER, null)));
    }

    @Test
    void ownerFilters() {
        UUID alice = UUID.randomUUID();
        UUID bob = UUID.randomUUID();
        NodeView self = view(A, OVERWORLD, alice);

        NodeFilter denyBob = Filters.builder().denyOwner(bob).build();
        assertFalse(denyBob.canConnect(self, view(A, OVERWORLD, bob)));
        assertTrue(denyBob.canConnect(self, view(A, OVERWORLD, alice)));
        assertTrue(denyBob.canConnect(self, view(A, OVERWORLD, null)),
                "无主节点不命中任何具体 UUID，所以不被拒绝");

        NodeFilter allowAlice = Filters.builder().allowOwner(alice).build();
        assertTrue(allowAlice.canConnect(self, view(A, OVERWORLD, alice)));
        assertFalse(allowAlice.canConnect(self, view(A, OVERWORLD, bob)));
        assertFalse(allowAlice.canConnect(self, view(A, OVERWORLD, null)),
                "设置了白名单时，无主节点不通过");
    }

    @Test
    void resourceFilters() {
        NodeFilter deny = Filters.builder().denyResource(SOURCE).build();
        assertFalse(deny.accepts(SOURCE));
        assertTrue(deny.accepts(MANA));

        NodeFilter allow = Filters.builder().allowResource(MANA).build();
        assertTrue(allow.accepts(MANA));
        assertFalse(allow.accepts(SOURCE));
    }

    @Test
    void customPredicatesAllMustPass() {
        NodeFilter filter = Filters.builder()
                .custom(node -> node.type().id().equals(TYPE_A))
                .custom(node -> node.owner() != null)
                .build();
        UUID owner = UUID.randomUUID();
        NodeView self = view(A, OVERWORLD, owner);

        assertTrue(filter.canConnect(self, view(A, OVERWORLD, owner)));
        assertFalse(filter.canConnect(self, view(A, OVERWORLD, null)));
        assertFalse(filter.canConnect(self, view(B, OVERWORLD, owner)));
    }

    @Test
    void nullArgumentsAreRejected() {
        NodeFilter filter = Filters.builder().denyType(TYPE_B).build();
        NodeView self = view(A, OVERWORLD, null);
        assertFalse(filter.canConnect(self, null));
        assertFalse(filter.accepts(null));
        assertThrows(NullPointerException.class, () -> Filters.builder().denyType((TypeId[]) null));
        assertThrows(NullPointerException.class, () -> Filters.builder().denyType(TYPE_A, null));
        assertThrows(NullPointerException.class, () -> Filters.builder().custom(null));
    }

    @Test
    void builderSnapshotIsNotAffectedByLaterChanges() {
        Filters.Builder builder = Filters.builder().denyType(TYPE_B);
        NodeFilter snapshot = builder.build();
        builder.denyType(TYPE_A);

        NodeView self = view(A, OVERWORLD, null);
        assertTrue(snapshot.canConnect(self, view(A, OVERWORLD, null)),
                "已构建的过滤器不应随后续 builder 修改而变化");
    }
}
