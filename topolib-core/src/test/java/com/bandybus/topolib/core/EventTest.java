package com.bandybus.topolib.core;

import com.bandybus.topolib.api.ConnectResult;
import com.bandybus.topolib.api.DeclarativeConnectPolicy;
import com.bandybus.topolib.api.EventBus;
import com.bandybus.topolib.api.LinkChangedEvent;
import com.bandybus.topolib.api.NetworkChangedEvent;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRegisteredEvent;
import com.bandybus.topolib.api.NodeUnregisteredEvent;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.SettlementEvent;
import com.bandybus.topolib.api.TopolibEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EventTest {

    private TestSupport.TestWorld world;
    private NodeTypes types;
    private Topology topology;

    @BeforeEach
    void setUp() {
        world = new TestSupport.TestWorld();
        types = TestSupport.types();
        topology = new Topology(types, DeclarativeConnectPolicy.INSTANCE, world, TopologySettings.DEFAULT);
    }

    private void addNode(int x, com.bandybus.topolib.api.TypeId type, long capacity, long initial) {
        NodePos pos = TestSupport.pos(x);
        world.put(pos, new TestSupport.TestStorage(TestSupport.MANA, capacity, initial));
        topology.register(pos, types.require(type), null);
    }

    @Test
    void nodeRegistrationAndUnregistrationEmitSnapshots() {
        List<TopolibEvent> events = new ArrayList<TopolibEvent>();
        topology.events().subscribe(TopolibEvent.class, events::add);

        NodePos pos = TestSupport.pos(0);
        topology.register(pos, types.require(TestSupport.SOURCE_ID), null);
        topology.unregister(pos);

        assertEquals(2, events.size());
        assertTrue(events.get(0) instanceof NodeRegisteredEvent);
        assertTrue(events.get(1) instanceof NodeUnregisteredEvent);
        NodeRegisteredEvent registered = (NodeRegisteredEvent) events.get(0);
        NodeUnregisteredEvent unregistered = (NodeUnregisteredEvent) events.get(1);
        assertEquals(pos, registered.pos());
        assertEquals(pos, unregistered.pos());
        assertEquals(TestSupport.SOURCE_ID, registered.type().id());
        assertEquals(TestSupport.SOURCE_ID, unregistered.type().id());
        assertTrue(registered.topologyVersion() > 0L);
    }

    @Test
    void linkAndNetworkEventsFireAfterConnectAndDisconnect() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 50L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        NodePos source = TestSupport.pos(0);
        NodePos sink = TestSupport.pos(1);

        List<LinkChangedEvent> links = new ArrayList<LinkChangedEvent>();
        List<NetworkChangedEvent> networks = new ArrayList<NetworkChangedEvent>();
        topology.events().subscribe(LinkChangedEvent.class, links::add);
        topology.events().subscribe(NetworkChangedEvent.class, networks::add);

        assertEquals(ConnectResult.OK, topology.connect(source, sink));
        assertFalse(links.isEmpty());
        LinkChangedEvent connected = links.get(links.size() - 1);
        assertTrue(connected.connected());
        assertFalse(connected.auto());
        assertTrue(networks.stream().anyMatch(e -> e.kind() == NetworkChangedEvent.Kind.CREATED));

        assertTrue(topology.disconnect(source, sink));
        LinkChangedEvent disconnected = links.get(links.size() - 1);
        assertFalse(disconnected.connected());
        assertTrue(networks.stream().anyMatch(e -> e.kind() == NetworkChangedEvent.Kind.REMOVED));
    }

    @Test
    void settlementEmitsReportSnapshot() {
        addNode(0, TestSupport.SOURCE_ID, 100L, 60L);
        addNode(1, TestSupport.SINK_ID, 100L, 0L);
        topology.connect(TestSupport.pos(0), TestSupport.pos(1));

        List<SettlementEvent> events = new ArrayList<SettlementEvent>();
        topology.events().subscribe(SettlementEvent.class, events::add);
        topology.settle();

        assertEquals(1, events.size());
        SettlementEvent event = events.get(0);
        assertTrue(topology.nodeBuffer(TestSupport.pos(1)) > 0L,
                "结算应把源抽进收集端缓冲");
        assertTrue(event.moved() >= 0L);
        assertTrue(event.topologyVersion() > 0L);
    }

    @Test
    void listenerFailureIsIsolatedAndSubscriptionCanClose() {
        List<String> calls = new ArrayList<String>();
        EventBus.Subscription failing = topology.events().subscribe(NodeRegisteredEvent.class,
                event -> {
                    throw new RuntimeException("listener boom");
                });
        EventBus.Subscription healthy = topology.events().subscribe(NodeRegisteredEvent.class,
                event -> calls.add("healthy"));

        topology.register(TestSupport.pos(0), types.require(TestSupport.SOURCE_ID), null);
        assertEquals(1, calls.size(), "异常监听器不能阻止后续监听器");

        failing.close();
        healthy.close();
        topology.register(TestSupport.pos(1), types.require(TestSupport.SOURCE_ID), null);
        assertEquals(1, calls.size(), "关闭后不应再收到事件");
    }
}
