package com.bandybus.topolib.core;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.NodeTypes;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;

import java.util.LinkedHashMap;
import java.util.Map;

/** 测试替身：内存版容器与世界，以及一组固定的节点类型。 */
final class TestSupport {

    static final TypeId OVERWORLD = TypeId.of("minecraft", "overworld");
    static final ResourceKey MANA = ResourceKey.of("test", "mana");
    static final ResourceKey SOURCE = ResourceKey.of("test", "source");

    static final TypeId SOURCE_ID = TypeId.of("test", "source_node");
    static final TypeId SINK_ID = TypeId.of("test", "sink_node");
    static final TypeId STORE_ID = TypeId.of("test", "store_node");
    static final TypeId LONELY_ID = TypeId.of("test", "lonely_node");
    static final TypeId SCANNER_ID = TypeId.of("test", "scanner_node");
    static final TypeId TARGET_ID = TypeId.of("test", "scan_target");
    static final TypeId RELAY_ID = TypeId.of("test", "relay_node");
    static final TypeId TX_ID = TypeId.of("test", "wireless_tx");
    static final TypeId RX_ID = TypeId.of("test", "wireless_rx");

    private TestSupport() {
    }

    /** 源 → 汇/存储；汇不被其它类型连；存储只接受源。 */
    static NodeTypes types() {
        NodeTypes types = new NodeTypes();
        types.register(NodeType.builder(SOURCE_ID, LocalizedText.literal("源"))
                .roles(NodeRole.OFFER)
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(SINK_ID))
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(STORE_ID))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(SOURCE_ID))
                .build());
        types.register(NodeType.builder(SINK_ID, LocalizedText.literal("汇"))
                .roles(NodeRole.ACCEPT)
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(SOURCE_ID))
                .build());
        types.register(NodeType.builder(STORE_ID, LocalizedText.literal("存储"))
                .roles(NodeRole.STORE)
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(SOURCE_ID))
                .build());
        types.register(NodeType.builder(LONELY_ID, LocalizedText.literal("孤立"))
                .roles(NodeRole.STORE)
                .build());
        types.register(NodeType.builder(SCANNER_ID, LocalizedText.literal("扫描器"))
                .roles(NodeRole.OFFER, NodeRole.SCANNER)
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(TARGET_ID))
                .defaultSettings(NodeSettings.DEFAULT.withRange(8, 8, 8))
                .build());
        types.register(NodeType.builder(TARGET_ID, LocalizedText.literal("扫描目标"))
                .roles(NodeRole.ACCEPT, NodeRole.STORE)
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(SCANNER_ID))
                .build());
        // 只声明 RELAY 一个角色：验证"中继不需要额外声明 OFFER/ACCEPT 也能两头参与"
        types.register(NodeType.builder(RELAY_ID, LocalizedText.literal("中继"))
                .roles(NodeRole.RELAY)
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(SOURCE_ID))
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(SINK_ID))
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(TX_ID))
                .build());
        types.register(NodeType.builder(TX_ID, LocalizedText.literal("无线发送"))
                .roles(NodeRole.WIRELESS_TX)
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(SOURCE_ID))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(RX_ID))
                .build());
        types.register(NodeType.builder(RX_ID, LocalizedText.literal("无线接收"))
                .roles(NodeRole.WIRELESS_RX)
                .linkRule(com.bandybus.topolib.api.LinkRule.both(TX_ID))
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(SINK_ID))
                .build());
        return types;
    }

    static NodePos pos(int x) {
        return new NodePos(OVERWORLD, x, 0, 0);
    }

    /** 内存版容器。行为严格符合 {@link ResourceStorage} 的模拟契约。 */
    static final class TestStorage implements ResourceStorage {

        private final ResourceKey key;
        private final long capacity;
        private long amount;
        boolean valid = true;
        boolean creative;

        /** 真实抽取被调用的次数；用来验证"具体是哪个端点参与了"。 */
        int extractCalls;

        TestStorage(ResourceKey key, long capacity) {
            this(key, capacity, 0L);
        }

        TestStorage(ResourceKey key, long capacity, long initial) {
            if (initial < 0L || initial > capacity) {
                throw new IllegalArgumentException("初始存量越界");
            }
            this.key = key;
            this.capacity = capacity;
            this.amount = initial;
        }

        long amountNow() {
            return amount;
        }

        @Override
        public ResourceKey key() {
            return key;
        }

        @Override
        public long amount() {
            return amount;
        }

        @Override
        public long capacity() {
            return capacity;
        }

        @Override
        public long space() {
            return capacity - amount;
        }

        @Override
        public long insert(long requested, boolean simulate) {
            if (!valid || requested <= 0L) {
                return 0L;
            }
            long accepted = Math.min(requested, capacity - amount);
            if (!simulate) {
                amount += accepted;
            }
            return accepted;
        }

        @Override
        public long extract(long requested, boolean simulate) {
            if (!valid || requested <= 0L) {
                return 0L;
            }
            if (!simulate) {
                extractCalls++;
            }
            if (creative) {
                // 无限源：要多少给多少，且不减少
                return requested;
            }
            long taken = Math.min(requested, amount);
            if (!simulate) {
                amount -= taken;
            }
            return taken;
        }

        @Override
        public boolean valid() {
            return valid;
        }

        @Override
        public boolean creative() {
            return creative;
        }

        @Override
        public LocalizedText label() {
            return LocalizedText.literal("test");
        }
    }

    /** 内存版世界：位置 → 容器。 */
    static final class TestWorld implements WorldAccess {
        final Map<NodePos, ResourceStorage> storages = new LinkedHashMap<NodePos, ResourceStorage>();

        /** 标记为"未加载"的位置，用来验证引擎是跳过而不是注销。 */
        final java.util.Set<NodePos> unloaded = new java.util.LinkedHashSet<NodePos>();

        TestStorage put(NodePos pos, TestStorage storage) {
            storages.put(pos, storage);
            return storage;
        }

        /** 放入任意实现（用于故意构造契约违规的容器）。 */
        <T extends ResourceStorage> T put(NodePos pos, T storage) {
            storages.put(pos, storage);
            return storage;
        }

        void remove(NodePos pos) {
            storages.remove(pos);
        }

        @Override
        public boolean isLoaded(NodePos pos) {
            return !unloaded.contains(pos);
        }

        @Override
        public ResourceStorage storageAt(NodePos pos) {
            return storages.get(pos);
        }
    }

    /** 内存版存储：严格按契约整块读、整块写，写入时复制。 */
    static final class MemoryStore implements DataStore {

        final Map<String, com.bandybus.topolib.api.DataView> data =
                new LinkedHashMap<String, com.bandybus.topolib.api.DataView>();
        boolean dirty;

        @Override
        public com.bandybus.topolib.api.DataView load(String name) {
            com.bandybus.topolib.api.DataView view = data.get(name);
            return view == null ? null : view.copy();
        }

        @Override
        public void save(String name, com.bandybus.topolib.api.DataView view) {
            data.put(name, view.copy());
        }

        @Override
        public void markChanged() {
            dirty = true;
        }
    }
}
