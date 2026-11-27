package com.bandybus.topolib.test;

import com.bandybus.topolib.api.LocalizedText;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeSettings;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.forge.TopolibApi;

/**
 * 测试用的节点类型与虚拟容器。
 *
 * <p><b>为什么不做方块和方块实体</b>：这套载体的目的是验证引擎，不是演示内容。
 * 命令创建虚拟节点就能把"注册 → 连接 → 扫描 → 结算 → 存档重载"跑通，
 * 而方块、物品、BlockEntity 会让代码量翻几倍却不增加对引擎的覆盖。</p>
 *
 * <p><b>已知限制</b>：虚拟容器的内容是内存态，存档重载后会归零；拓扑结构本身会正常保留。</p>
 */
public final class TestNodes {

    public static final String NAMESPACE = "topolib_test";

    public static final ResourceKey ENERGY = ResourceKey.of(NAMESPACE, "energy");

    public static final TypeId SOURCE = TypeId.of(NAMESPACE, "source");
    public static final TypeId SINK = TypeId.of(NAMESPACE, "sink");
    public static final TypeId STORE = TypeId.of(NAMESPACE, "store");
    public static final TypeId RELAY = TypeId.of(NAMESPACE, "relay");
    public static final TypeId SCANNER = TypeId.of(NAMESPACE, "scanner");

    private TestNodes() {
    }

    /** 注册五种测试节点类型；重复调用是安全的（已存在则跳过）。 */
    public static void registerAll() {
        register(SOURCE, NodeType.builder(SOURCE, LocalizedText.literal("测试源"))
                .roles(NodeRole.OFFER)
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(SINK))
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(STORE))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(RELAY))
                .screenSpec(com.bandybus.topolib.api.screen.NodeScreenSpec.builder()
                        .field(com.bandybus.topolib.api.screen.FieldSpec.toggle("enabled",
                                LocalizedText.literal("Enabled")))
                        .field(com.bandybus.topolib.api.screen.FieldSpec.integer("rate",
                                LocalizedText.literal("Rate"), 0, 10000))
                        .field(com.bandybus.topolib.api.screen.FieldSpec.integer("rangeX",
                                LocalizedText.literal("Range X"), 0, 8))
                        .field(com.bandybus.topolib.api.screen.FieldSpec.integer("rangeY",
                                LocalizedText.literal("Range Y"), 0, 8))
                        .field(com.bandybus.topolib.api.screen.FieldSpec.integer("rangeZ",
                                LocalizedText.literal("Range Z"), 0, 8))
                        .field(com.bandybus.topolib.api.screen.FieldSpec.integer("offsetX",
                                LocalizedText.literal("Offset X"), -8, 8))
                        .field(com.bandybus.topolib.api.screen.FieldSpec.toggle("showRange",
                                LocalizedText.literal("Show range")))
                        .build())
                .build());

        register(SINK, NodeType.builder(SINK, LocalizedText.literal("测试汇"))
                .roles(NodeRole.ACCEPT)
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(SOURCE))
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(RELAY))
                .build());

        register(STORE, NodeType.builder(STORE, LocalizedText.literal("测试存储"))
                .roles(NodeRole.STORE)
                .linkRule(com.bandybus.topolib.api.LinkRule.inbound(SOURCE))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(STORE))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(RELAY))
                .build());

        register(RELAY, NodeType.builder(RELAY, LocalizedText.literal("测试中继"))
                .roles(NodeRole.OFFER, NodeRole.ACCEPT, NodeRole.RELAY)
                .linkRule(com.bandybus.topolib.api.LinkRule.both(SOURCE))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(SINK))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(STORE))
                .linkRule(com.bandybus.topolib.api.LinkRule.both(RELAY))
                .build());

        register(SCANNER, NodeType.builder(SCANNER, LocalizedText.literal("测试扫描器"))
                .roles(NodeRole.OFFER, NodeRole.SCANNER)
                .linkRule(com.bandybus.topolib.api.LinkRule.outbound(STORE))
                .defaultSettings(NodeSettings.DEFAULT.withRange(8, 8, 8))
                .build());
    }

    /** 解析命令里的类型名。 */
    public static TypeId parseKind(String name) {
        if ("source".equals(name)) {
            return SOURCE;
        }
        if ("sink".equals(name)) {
            return SINK;
        }
        if ("store".equals(name)) {
            return STORE;
        }
        if ("relay".equals(name)) {
            return RELAY;
        }
        if ("scanner".equals(name)) {
            return SCANNER;
        }
        return null;
    }

    private static void register(TypeId id, NodeType type) {
        if (TopolibApi.nodeTypes().contains(id)) {
            return;
        }
        TopolibApi.registerNodeType(type);
    }

    /** 虚拟容器：内容只在内存里，重启后归零。 */
    public static final class VirtualStorage implements ResourceStorage {

        private final long capacity;
        private long amount;

        public VirtualStorage(long capacity, long initial) {
            this.capacity = capacity;
            this.amount = Math.min(Math.max(0L, initial), capacity);
        }

        public void set(long value) {
            this.amount = Math.min(Math.max(0L, value), capacity);
        }

        @Override
        public ResourceKey key() {
            return ENERGY;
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
            if (requested <= 0L) {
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
            if (requested <= 0L) {
                return 0L;
            }
            long taken = Math.min(requested, amount);
            if (!simulate) {
                amount -= taken;
            }
            return taken;
        }

        @Override
        public boolean valid() {
            return true;
        }

        @Override
        public boolean creative() {
            return false;
        }

        @Override
        public LocalizedText label() {
            return LocalizedText.literal("虚拟容器");
        }
    }
}
