package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodePos;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 网络协调是纯函数，直接对输入输出断言，不需要拉起整个引擎。 */
class NetworkReconcilerTest {

    private static final NodePos P0 = TestSupport.pos(0);
    private static final NodePos P1 = TestSupport.pos(1);
    private static final NodePos P2 = TestSupport.pos(2);
    private static final NodePos P3 = TestSupport.pos(3);

    private static List<NodePos> component(NodePos... nodes) {
        return new ArrayList<NodePos>(Arrays.asList(nodes));
    }

    private static Map<NodePos, NetworkId> assignment(Object... pairs) {
        Map<NodePos, NetworkId> result = new LinkedHashMap<NodePos, NetworkId>();
        for (int i = 0; i < pairs.length; i += 2) {
            result.put((NodePos) pairs[i], (NetworkId) pairs[i + 1]);
        }
        return result;
    }

    private static Map<NetworkId, Network> networks(Network... values) {
        Map<NetworkId, Network> result = new LinkedHashMap<NetworkId, Network>();
        for (int i = 0; i < values.length; i++) {
            result.put(values[i].id(), values[i]);
        }
        return result;
    }

    @Test
    void createsNewNetworksForFreshComponents() {
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Arrays.asList(component(P0), component(P1)),
                Collections.<NodePos, NetworkId>emptyMap(),
                Collections.<NetworkId, Network>emptyMap(),
                Collections.<NodePos, java.util.UUID>emptyMap(),
                0L, 64L);

        assertEquals(2, result.networks.size());
        assertEquals(2L, result.nextNetworkId);
        assertTrue(result.retired.isEmpty());
        NetworkId first = result.assignment.get(P0);
        NetworkId second = result.assignment.get(P1);
        assertEquals(NetworkId.of(0), first, "分量按位置排序，靠前的先分配标识");
        assertEquals(NetworkId.of(1), second);
    }

    @Test
    void keepsPreviousIdentityWhenStructureIsUnchanged() {
        NetworkId id = NetworkId.of(5);
        Network existing = Network.restore(id, "旧名", null, 3L, 100L, 0);
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Collections.singletonList(component(P0, P1)),
                assignment(P0, id, P1, id),
                networks(existing),
                Collections.<NodePos, java.util.UUID>emptyMap(),
                6L, 64L);

        assertEquals(1, result.networks.size());
        assertEquals(id, result.assignment.get(P0));
        assertEquals(3L, result.networks.get(id).buffer());
        assertEquals("旧名", result.networks.get(id).displayName());
        assertEquals(6L, result.nextNetworkId, "没有新网络时计数器不动");
    }

    @Test
    void mergeSumsBuffersIntoWinner() {
        NetworkId a = NetworkId.of(5);
        NetworkId b = NetworkId.of(6);
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Collections.singletonList(component(P0, P1)),
                assignment(P0, a, P1, b),
                networks(Network.restore(a, null, null, 3L, 100L, 0),
                        Network.restore(b, null, null, 4L, 100L, 0)),
                Collections.<NodePos, java.util.UUID>emptyMap(),
                7L, 64L);

        // 票数打平（各 1 票），取标识更小的 5
        assertEquals(1, result.networks.size());
        assertEquals(a, result.assignment.get(P1));
        assertEquals(7L, result.networks.get(a).buffer(), "退休网络的缓冲并入胜者");
        assertEquals(Collections.singletonList(b), result.retired);
        assertEquals(7L, result.nextNetworkId);
    }

    @Test
    void mergePrefersNetworkWithMoreVotes() {
        NetworkId small = NetworkId.of(2);
        NetworkId big = NetworkId.of(9);
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Collections.singletonList(component(P0, P1, P2)),
                assignment(P0, small, P1, big, P2, big),
                networks(Network.restore(small, null, null, 1L, 100L, 0),
                        Network.restore(big, null, null, 2L, 100L, 0)),
                Collections.<NodePos, java.util.UUID>emptyMap(),
                10L, 64L);

        assertEquals(big, result.assignment.get(P0), "票数多的网络胜出，而不是标识小的");
        assertEquals(3L, result.networks.get(big).buffer());
        assertEquals(Collections.singletonList(small), result.retired);
    }

    @Test
    void splitKeepsIdentityOnLargerSide() {
        NetworkId id = NetworkId.of(4);
        Network existing = Network.restore(id, "父网络", null, 10L, 100L, 0);
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Arrays.asList(component(P0, P1), component(P2)),
                assignment(P0, id, P1, id, P2, id),
                networks(existing),
                Collections.<NodePos, java.util.UUID>emptyMap(),
                5L, 64L);

        assertEquals(2, result.networks.size());
        NetworkId larger = result.assignment.get(P0);
        NetworkId smaller = result.assignment.get(P2);
        assertEquals(id, larger, "节点更多的一侧保留原标识");
        assertEquals(NetworkId.of(5), smaller, "较小的一侧拿新标识");
        assertEquals(10L, result.networks.get(larger).buffer(), "缓冲留在原网络");
        assertEquals(0L, result.networks.get(smaller).buffer(), "新网络从空缓冲开始");
        assertEquals(6L, result.nextNetworkId);
    }

    @Test
    void resultIsIndependentOfInputOrdering() {
        NetworkId a = NetworkId.of(1);
        NetworkId b = NetworkId.of(2);
        List<List<NodePos>> forward = Arrays.asList(component(P0, P1), component(P2, P3));
        List<List<NodePos>> backward = Arrays.asList(component(P3, P2), component(P1, P0));

        NetworkReconciler.ReconcileResult first = NetworkReconciler.reconcile(
                forward, assignment(P0, a, P1, a, P2, b, P3, b),
                networks(Network.restore(a, null, null, 1L, 10L, 0),
                        Network.restore(b, null, null, 2L, 10L, 0)),
                Collections.<NodePos, java.util.UUID>emptyMap(), 10L, 10L);
        NetworkReconciler.ReconcileResult second = NetworkReconciler.reconcile(
                backward, assignment(P0, a, P1, a, P2, b, P3, b),
                networks(Network.restore(a, null, null, 1L, 10L, 0),
                        Network.restore(b, null, null, 2L, 10L, 0)),
                Collections.<NodePos, java.util.UUID>emptyMap(), 10L, 10L);

        assertEquals(first.assignment, second.assignment);
        assertEquals(first.networks.keySet(), second.networks.keySet());
        assertEquals(first.nextNetworkId, second.nextNetworkId);
    }

    @Test
    void emptyTopologyProducesNothing() {
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Collections.<List<NodePos>>emptyList(),
                Collections.<NodePos, NetworkId>emptyMap(),
                Collections.<NetworkId, Network>emptyMap(),
                Collections.<NodePos, java.util.UUID>emptyMap(),
                0L, 64L);

        assertTrue(result.networks.isEmpty());
        assertTrue(result.assignment.isEmpty());
        assertEquals(0L, result.nextNetworkId);
    }

    @Test
    void bufferIsClampedToCapacityOnMerge() {
        NetworkId a = NetworkId.of(1);
        NetworkId b = NetworkId.of(2);
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Collections.singletonList(component(P0, P1)),
                assignment(P0, a, P1, b),
                networks(Network.restore(a, null, null, 8L, 10L, 0),
                        Network.restore(b, null, null, 8L, 10L, 0)),
                Collections.<NodePos, java.util.UUID>emptyMap(), 3L, 10L);

        assertEquals(10L, result.networks.get(a).buffer(), "合并后缓冲按容量截断");
    }

    @Test
    void emptyComponentsAreIgnored() {
        NetworkReconciler.ReconcileResult result = NetworkReconciler.reconcile(
                Arrays.asList(component(), component(P0)),
                Collections.<NodePos, NetworkId>emptyMap(),
                Collections.<NetworkId, Network>emptyMap(),
                Collections.<NodePos, java.util.UUID>emptyMap(),
                0L, 64L);

        assertEquals(1, result.networks.size());
        assertEquals(NetworkId.of(0), result.assignment.get(P0));
    }
}
