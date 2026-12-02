package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NetworkId;
import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NodeRole;
import com.bandybus.topolib.api.NodeRule;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.api.PullContext;
import com.bandybus.topolib.api.PullRule;
import com.bandybus.topolib.api.PushContext;
import com.bandybus.topolib.api.PushRule;
import com.bandybus.topolib.api.ResourceKey;
import com.bandybus.topolib.api.ResourceStorage;
import com.bandybus.topolib.api.StorageRef;
import com.bandybus.topolib.graph.Edge;
import com.bandybus.topolib.graph.EdgeAttrs;
import com.bandybus.topolib.graph.alloc.WaterFillingAllocator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link Topology} 的结算实现：两阶段收集/分发、边属性、损耗与自定义规则。
 *
 * <p><b>两阶段模型（v0.2）</b>：会"向内取"的节点先把入边邻居的资源收进网络缓冲；
 * 会"向外推"的节点再把网络缓冲按最大最小公平分给出边邻居。角色语义集中在
 * {@link NodeRole#pulls()} / {@link NodeRole#pushes()}，自定义规则走
 * {@link PullRule} / {@link PushRule}。{@link Topology#settle()} 只保留公开入口。</p>
 *
 * <p><b>边属性在这里生效</b>：{@code enabled = false} 的边整条跳过；每 tick 上限
 * （{@code capacity}，或 {@code rateLimit / 20}）限制这一 tick 能过多少；
 * {@code lossBasisPoints} 在途中真实吃掉一部分，并记进 {@link TransferReport#lost()}。
 * 损耗会打破"总量不变"，所以必须单列，不能让守恒断言把它算成丢数据。</p>
 *
 * <p><b>强源唯一</b>：一个网络最多允许一个无限源（{@link ResourceStorage#creative()}）。
 * 连边时会拒绝第二个；若通过读档等途径出现了多个，结算时只让位置最小的那个参与，
 * 并由诊断报告出来。</p>
 *
 * <p>包内私有：结算不是公开 API，外部只能通过 {@link Topology#settle()} 使用。
 * 本类不依赖 Minecraft 或任何加载器，只依赖 core / api / graph 三层。</p>
 */
final class TopologySettlement {

    private static final long UNLIMITED = 0L;

    private final Topology topology;

    TopologySettlement(Topology topology) {
        if (topology == null) {
            throw new NullPointerException("topology 不能为 null");
        }
        this.topology = topology;
    }

    TransferReport settle() {
        long moved = 0L;
        long lost = 0L;
        long created = 0L;
        int collectorTotal = 0;
        int distributorTotal = 0;
        Map<NetworkId, Long> perNetwork = new LinkedHashMap<NetworkId, Long>();
        List<NodePos> broken = new ArrayList<NodePos>();
        if (!topology.settingsForSettlement().enabled()) {
            TransferReport report = new TransferReport(0L, 0L, 0L, 0, 0, perNetwork);
            topology.fireSettlement(report);
            return report;
        }

        List<NetworkId> ids = topology.sortedNetworkIdsForSettlement();
        Map<NetworkId, List<NodePos>> membersById = networkMembersById();
        for (int i = 0; i < ids.size(); i++) {
            NetworkId id = ids.get(i);
            Network network = topology.networksForSettlement().get(id);
            if (network == null) {
                continue;
            }
            List<NodePos> members = membersById.get(id);
            if (members == null || members.isEmpty()) {
                continue;
            }

            NodePos chosenStrong = electStrongSource(members);
            long capacity = network.capacity();
            long[] collected = collect(members, chosenStrong, network.buffer(), capacity, broken);
            long[] distributed = distribute(members, collected[0], broken);
            long inserted = distributed[0];
            long buffer = distributed[1];
            long networkLost = collected[1] + distributed[2];

            topology.networksForSettlement().put(id, network.withBuffer(buffer));
            if (inserted > 0L) {
                perNetwork.put(id, Long.valueOf(inserted));
                moved += inserted;
            }
            lost += networkLost;
            created += collected[2];
            collectorTotal += countByDirection(members, true);
            distributorTotal += countByDirection(members, false);
        }

        // 残留缓冲排水：没有网络的分量（输入被关掉、本体解散之后）不再收集，
        // 但节点缓冲里已经收到的资源仍应推给相邻容器，否则会永久卡在节点里。
        Set<NodePos> settledNodes = new LinkedHashSet<NodePos>();
        for (int i = 0; i < ids.size(); i++) {
            List<NodePos> members = membersById.get(ids.get(i));
            if (members != null) {
                settledNodes.addAll(members);
            }
        }
        List<NodePos> sorted = topology.sortedStatesForSettlement();
        boolean hasLeftover = false;
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            NodeState node = topology.stateForSettlement(pos);
            if (node != null && node.settings().enabled() && !topology.isAssignedForSettlement(pos)) {
                hasLeftover = true;
                break;
            }
        }
        // 没有未归网节点时，不必每 tick 再做一次全图并查集。
        if (hasLeftover) {
            List<List<NodePos>> leftoverComponents = topology.activeComponentsForSettlement(sorted);
            for (int c = 0; c < leftoverComponents.size(); c++) {
                List<NodePos> component = leftoverComponents.get(c);
                boolean alreadySettled = false;
                for (int i = 0; i < component.size(); i++) {
                    if (settledNodes.contains(component.get(i))) {
                        alreadySettled = true;
                        break;
                    }
                }
                if (alreadySettled) {
                    continue;
                }
                long[] drained = distribute(component, 0L, broken);
                moved += drained[0];
                lost += drained[2];
                distributorTotal += countByDirection(component, false);
            }
        }

        if (!broken.isEmpty()) {
            for (int i = 0; i < broken.size(); i++) {
                topology.removeNodeForSettlement(broken.get(i));
            }
            topology.reconcileForSettlement();
        }
        TransferReport report = new TransferReport(moved, lost, created, collectorTotal,
                distributorTotal, perNetwork);
        topology.fireSettlement(report);
        return report;
    }

    /** 一次遍历建立所有网络的成员表，避免每个网络都全量扫一遍节点。 */
    private Map<NetworkId, List<NodePos>> networkMembersById() {
        Map<NetworkId, List<NodePos>> result = new LinkedHashMap<NetworkId, List<NodePos>>();
        List<NodePos> sorted = topology.sortedStatesForSettlement();
        for (int i = 0; i < sorted.size(); i++) {
            NodePos pos = sorted.get(i);
            NetworkId id = topology.assignedNetworkForSettlement(pos);
            if (id == null) {
                continue;
            }
            List<NodePos> members = result.get(id);
            if (members == null) {
                members = new ArrayList<NodePos>();
                result.put(id, members);
            }
            members.add(pos);
        }
        return result;
    }

    /** 第一阶段：收集。返回 {新的缓冲量, 途中损耗, 创造源产出}。 */
    private long[] collect(List<NodePos> members, NodePos chosenStrong,
                           long buffer, long capacity, List<NodePos> broken) {
        long lost = 0L;
        long created = 0L;
        for (int m = 0; m < members.size(); m++) {
            NodePos node = members.get(m);
            NodeState state = topology.stateForSettlement(node);
            if (state == null || !state.settings().enabled() || !topology.worldForSettlement().isLoaded(node)) {
                continue;
            }
            if (!pulls(state.type())) {
                continue;
            }
            // 自定义拉取规则：上下文操作节点自己的缓冲
            List<PullRule> customPull = state.type().customPullRules();
            if (!customPull.isEmpty()) {
                long[] custom = collectWithRules(node, state, customPull, buffer, capacity, broken);
                buffer = custom[0];
                continue;
            }
            // 严格模型：每个节点只有自己的内部缓冲区；容器只是"外部端点"。
            ResourceStorage own = nodeStore(node, state);
            long limit = transferLimit(state);
            long remaining = limit;
            List<NodePos> suppliers = topology.graphForSettlement().predecessors(node);
            for (int s = 0; s < suppliers.size(); s++) {
                NodePos supplier = suppliers.get(s);
                if (!isNodeEnabled(supplier) || !topology.worldForSettlement().isLoaded(supplier)) {
                    continue;
                }
                long space = Math.max(0L, own.space());
                if (space <= 0L) {
                    break;
                }
                if (topology.isCreativeNode(supplier)) {
                    // 创造源只能被沿边抽；收集端关掉 = 没人抽 = 不产出
                    if (!topology.settingsForSettlement().allowCreativeStorage()
                            || (topology.settingsForSettlement().uniqueStrongSource() && !supplier.equals(chosenStrong))) {
                        continue;
                    }
                    NodeState supplierState = topology.stateForSettlement(supplier);
                    if (supplierState == null) {
                        continue;
                    }
                    EdgePlan plan = edgePlan(supplier, node);
                    if (plan == null) {
                        continue;
                    }
                    long want = space;
                    if (limit != UNLIMITED) {
                        want = Math.min(want, remaining);
                        if (want <= 0L) {
                            break;
                        }
                    }
                    long sourceLimit = transferLimit(supplierState);
                    if (sourceLimit != UNLIMITED) {
                        want = Math.min(want, sourceLimit);
                    }
                    if (plan.capacity != UNLIMITED) {
                        want = Math.min(want, plan.capacity);
                    }
                    if (want <= 0L) {
                        continue;
                    }
                    long loss = lossOf(want, plan.lossBasisPoints);
                    long arrived = want - loss;
                    long inserted = own.insert(arrived, false);
                    if (inserted < 0L || inserted > arrived) {
                        throw new IllegalStateException(
                                "节点缓冲 insert 返回越界值：" + inserted + "（请求 " + arrived + "）");
                    }
                    created += inserted;
                    // 创造源没有外部退款路径；没有进入缓冲的部分必须计入损耗。
                    lost += loss + (arrived - inserted);
                    if (limit != UNLIMITED) {
                        remaining -= inserted;
                    }
                    continue;
                }
                ResourceStorage storage = topology.worldForSettlement().storageAt(supplier);
                if (storage == null) {
                    continue;
                }
                if (!storage.valid()) {
                    broken.add(supplier);
                    continue;
                }
                if (!topology.settingsForSettlement().allowCreativeStorage() && storage.creative()) {
                    continue;
                }
                if (storage.creative() && topology.settingsForSettlement().uniqueStrongSource()
                        && !supplier.equals(chosenStrong)) {
                    continue;
                }
                EdgePlan plan = edgePlan(supplier, node);
                if (plan == null) {
                    continue;
                }
                long want = space;
                if (limit != UNLIMITED) {
                    want = Math.min(want, remaining);
                    if (want <= 0L) {
                        break;
                    }
                }
                if (plan.capacity != UNLIMITED) {
                    want = Math.min(want, plan.capacity);
                }
                // 以实际抽到的数量为准；模拟抽取量不能作为守恒账本的收入。
                long got = storage.extract(want, false);
                if (got < 0L || got > want) {
                    throw new IllegalStateException(
                            "容器 extract 返回越界值：" + got + "（请求 " + want + "）");
                }
                if (got <= 0L) {
                    continue;
                }
                long loss = lossOf(got, plan.lossBasisPoints);
                long arrived = got - loss;
                long inserted = own.insert(arrived, false);
                if (inserted < 0L || inserted > arrived) {
                    throw new IllegalStateException(
                            "节点缓冲 insert 返回越界值：" + inserted + "（请求 " + arrived + "）");
                }
                long refunded = 0L;
                long unaccepted = arrived - inserted;
                if (unaccepted > 0L) {
                    refunded = storage.insert(unaccepted, false);
                    if (refunded < 0L || refunded > unaccepted) {
                        throw new IllegalStateException(
                                "容器退款 insert 返回越界值：" + refunded + "（请求 " + unaccepted + "）");
                    }
                }
                lost += loss + (unaccepted - refunded);
                if (limit != UNLIMITED) {
                    remaining -= inserted;
                }
            }
            // 无线发送端：把本地缓冲搬进网络通道
            if (state.type().hasRole(NodeRole.WIRELESS_TX)) {
                long room = Math.max(0L, capacity - buffer);
                long amount = Math.min(own.amount(), room);
                if (limit != UNLIMITED) {
                    amount = Math.min(amount, limit);
                }
                if (amount > 0L) {
                    buffer += own.extract(amount, false);
                }
            }
        }
        return new long[]{buffer, lost, created};
    }

    private long[] distribute(List<NodePos> members, long buffer, List<NodePos> broken) {
        long insertedTotal = 0L;
        long lostTotal = 0L;
        long available = buffer;

        for (int m = 0; m < members.size(); m++) {
            NodePos node = members.get(m);
            NodeState state = topology.stateForSettlement(node);
            if (state == null || !state.settings().enabled() || !topology.worldForSettlement().isLoaded(node)) {
                continue;
            }
            if (!pushes(state.type())) {
                continue;
            }
            List<PushRule> customPush = state.type().customPushRules();
            if (!customPush.isEmpty()) {
                long[] custom = distributeWithRules(node, state, customPush, available, broken);
                available = custom[0];
                insertedTotal += custom[1];
                lostTotal += custom[2];
                continue;
            }

            ResourceStorage own = nodeStore(node, state);
            long limit = transferLimit(state);
            // 无线接收端：先从网络通道取进本地缓冲
            if (state.type().hasRole(NodeRole.WIRELESS_RX)) {
                long amount = Math.min(available, Math.max(0L, own.space()));
                if (limit != UNLIMITED) {
                    amount = Math.min(amount, limit);
                }
                if (amount > 0L) {
                    available -= own.insert(amount, false);
                }
            }

            List<ResourceStorage> storages = new ArrayList<ResourceStorage>();
            List<EdgePlan> plans = new ArrayList<EdgePlan>();
            List<NodePos> targets = topology.graphForSettlement().successors(node);
            for (int t = 0; t < targets.size(); t++) {
                NodePos target = targets.get(t);
                if (topology.isCreativeNode(target) || !isNodeEnabled(target) || !topology.worldForSettlement().isLoaded(target)) {
                    continue;
                }
                NodeState targetState = topology.stateForSettlement(target);
                if (targetState == null) {
                    continue;
                }
                // 同一条边一 tick 只走一个方向：对端能拉、且本端有容器时，由对端拉。
                if (pulls(targetState.type()) && hasContainer(node)) {
                    continue;
                }
                ResourceStorage storage = topology.worldForSettlement().storageAt(target);
                if (storage == null) {
                    continue;
                }
                if (!storage.valid()) {
                    broken.add(target);
                    continue;
                }
                if (!topology.settingsForSettlement().allowCreativeStorage() && storage.creative()) {
                    continue;
                }
                EdgePlan plan = edgePlan(node, target);
                if (plan == null) {
                    continue;
                }
                storages.add(storage);
                plans.add(plan);
            }
            int count = storages.size();
            if (count == 0) {
                continue;
            }

            long[] demands = new long[count];
            long[] limits = new long[count];
            long totalDemand = 0L;
            for (int i = 0; i < count; i++) {
                long space = Math.max(0L, storages.get(i).space());
                long accepted = storages.get(i).insert(space, true);
                if (accepted < 0L || accepted > space) {
                    throw new IllegalStateException("容器 insert(simulate) 返回越界值："
                            + accepted + "（请求 " + space + "）");
                }
                long demand = accepted;
                EdgePlan plan = plans.get(i);
                if (plan.capacity != UNLIMITED) {
                    demand = Math.min(demand, plan.capacity);
                }
                demands[i] = demand;
                limits[i] = UNLIMITED;
                totalDemand += demand;
            }
            if (totalDemand == 0L) {
                continue;
            }

            long budget = Math.min(own.amount(), totalDemand);
            if (limit != UNLIMITED) {
                budget = Math.min(budget, limit);
            }
            if (budget <= 0L) {
                continue;
            }

            long[] allocation = WaterFillingAllocator.allocate(demands, limits, budget);
            for (int i = 0; i < count; i++) {
                if (allocation[i] <= 0L) {
                    continue;
                }
                long loss = lossOf(allocation[i], plans.get(i).lossBasisPoints);
                long arrived = allocation[i] - loss;
                long taken = own.extract(allocation[i], false);
                long got = arrived > 0L ? storages.get(i).insert(arrived, false) : 0L;
                if (got < 0L || got > arrived) {
                    throw new IllegalStateException("容器 insert 返回越界值："
                            + got + "（请求 " + arrived + "）");
                }
                if (got < arrived) {
                    own.insert(arrived - got, false);
                }
                if (taken < allocation[i]) {
                    own.insert(allocation[i] - taken, false);
                }
                lostTotal += loss;
                insertedTotal += got;
            }
        }
        return new long[]{insertedTotal, available, lostTotal};
    }

    /** 节点内部缓冲（严格模型）：容器不再充当节点的缓冲区，只作为抽/推的外部端点。 */
    private ResourceStorage nodeStore(NodePos pos, NodeState state) {
        return new NodeBufferStorage(pos, state);
    }

    /** 该节点是否带外部容器（决定"拉 vs 推"由哪一侧执行）。 */
    private boolean hasContainer(NodePos pos) {
        ResourceStorage storage = topology.worldForSettlement().storageAt(pos);
        return storage != null && storage.valid();
    }

    /** 把节点内部缓冲包装成 ResourceStorage；容量来自 NodeSettings.bufferCapacity。 */
    private final class NodeBufferStorage implements ResourceStorage {

        private final NodePos pos;
        private final NodeState state;

        NodeBufferStorage(NodePos pos, NodeState state) {
            this.pos = pos;
            this.state = state;
        }

        @Override
        public ResourceKey key() {
            return state.type().resource();
        }

        @Override
        public long amount() {
            return topology.nodeBuffer(pos);
        }

        @Override
        public long capacity() {
            int capacity = topology.nodeBufferCapacity(pos);
            return capacity < 0 ? Long.MAX_VALUE : capacity;
        }

        @Override
        public long space() {
            long capacity = capacity();
            return capacity == Long.MAX_VALUE ? Long.MAX_VALUE
                    : Math.max(0L, capacity - amount());
        }

        @Override
        public long insert(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long accepted = Math.min(amount, space());
            if (!simulate) {
                topology.setNodeBuffer(pos, amount() + accepted);
            }
            return accepted;
        }

        @Override
        public long extract(long amount, boolean simulate) {
            if (amount <= 0L) {
                return 0L;
            }
            long taken = Math.min(amount, amount());
            if (!simulate) {
                topology.setNodeBuffer(pos, amount() - taken);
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
        public com.bandybus.topolib.api.LocalizedText label() {
            return state.type().displayName();
        }
    }

    /**
     * 该类型在拉取阶段是否有行为。
     *
     * <p>判定顺序：自定义拉取规则 → 预制规则 → 角色（兼容只声明角色的旧类型）。
     * 自定义规则存在时由 {@link #collectWithRules} 执行，这里只负责"要不要进入收集阶段"。</p>
     */
    private static boolean pulls(NodeType type) {
        if (!type.customPullRules().isEmpty()) {
            return true;
        }
        for (NodeRule rule : type.rules()) {
            if (rule.pulls()) {
                return true;
            }
        }
        for (NodeRole role : type.roles()) {
            if (role.pulls()) {
                return true;
            }
        }
        return false;
    }

    /** 该类型在推送阶段是否有行为（判定顺序同 {@link #pulls}）。 */
    private static boolean pushes(NodeType type) {
        if (!type.customPushRules().isEmpty()) {
            return true;
        }
        for (NodeRule rule : type.rules()) {
            if (rule.pushes()) {
                return true;
            }
        }
        for (NodeRole role : type.roles()) {
            if (role.pushes()) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ 自定义规则执行

    /**
     * 用自定义规则做收集。
     *
     * <p>引擎只做三件事：筛出合法的入边容器、守住"缓冲容量 + 本 tick 预算"、
     * 把规则存进来的量记进缓冲。规则自己决定抽谁、抽多少、按什么顺序——
     * 这正是"不同 mod 有不同规则"的落点。</p>
     *
     * @return {新的缓冲量, 本阶段损耗（收集不计损，恒为 0，保留形状）}
     */
    private long[] collectWithRules(NodePos node, NodeState state, List<PullRule> rules,
                                    long buffer, long capacity, List<NodePos> broken) {
        List<StorageRef> suppliers = new ArrayList<StorageRef>();
        List<NodePos> candidates = topology.graphForSettlement().predecessors(node);
        for (int i = 0; i < candidates.size(); i++) {
            NodePos supplier = candidates.get(i);
            if (topology.isCreativeNode(supplier)) {
                continue;
            }
            if (!isNodeEnabled(supplier)) {
                continue;
            }
            if (!topology.worldForSettlement().isLoaded(supplier)) {
                continue;
            }
            ResourceStorage storage = topology.worldForSettlement().storageAt(supplier);
            if (storage == null) {
                continue;
            }
            if (!storage.valid()) {
                broken.add(supplier);
                continue;
            }
            if (!topology.settingsForSettlement().allowCreativeStorage() && storage.creative()) {
                continue;
            }
            EdgePlan plan = edgePlan(supplier, node);
            if (plan == null) {
                continue;
            }
            suppliers.add(new StorageRef(supplier, storage));
        }
        if (suppliers.isEmpty()) {
            return new long[]{buffer, 0L};
        }
        long budget = transferLimit(state);
        CustomPullContext context = new CustomPullContext(node, budget, suppliers);
        for (int i = 0; i < rules.size(); i++) {
            long moved = rules.get(i).pull(context);
            if (moved < 0L) {
                throw new IllegalStateException("自定义拉取规则返回负值：" + moved);
            }
        }
        return new long[]{buffer, 0L};
    }

    /**
     * 用自定义规则做分发。
     *
     * <p>规则取出的量由 {@link PushContext#withdraw} 记账，报给 {@link PushContext#lost} 的量
     * 会进 {@link TransferReport#lost()}。规则返回值只用于报告，账本以缓冲为准，
     * 所以"规则算错自己说搬了多少"不会污染守恒。</p>
     *
     * @return {新的缓冲余量, 实际分发量, 损耗}
     */
    private long[] distributeWithRules(NodePos node, NodeState state, List<PushRule> rules,
                                       long available, List<NodePos> broken) {
        List<StorageRef> targets = new ArrayList<StorageRef>();
        List<NodePos> candidates = topology.graphForSettlement().successors(node);
        for (int i = 0; i < candidates.size(); i++) {
            NodePos target = candidates.get(i);
            if (topology.isCreativeNode(target)) {
                continue;
            }
            if (!isNodeEnabled(target)) {
                continue;
            }
            if (!topology.worldForSettlement().isLoaded(target)) {
                continue;
            }
            ResourceStorage storage = topology.worldForSettlement().storageAt(target);
            if (storage == null) {
                continue;
            }
            if (!storage.valid()) {
                broken.add(target);
                continue;
            }
            if (!topology.settingsForSettlement().allowCreativeStorage() && storage.creative()) {
                continue;
            }
            EdgePlan plan = edgePlan(node, target);
            if (plan == null) {
                continue;
            }
            targets.add(new StorageRef(target, storage));
        }
        if (targets.isEmpty()) {
            return new long[]{available, 0L, 0L};
        }
        long budget = transferLimit(state);
        CustomPushContext context = new CustomPushContext(node, budget, targets);
        long reportedMoved = 0L;
        for (int i = 0; i < rules.size(); i++) {
            long moved = rules.get(i).push(context);
            if (moved < 0L) {
                throw new IllegalStateException("自定义推送规则返回负值：" + moved);
            }
            reportedMoved += moved;
        }
        // 自定义推送从节点自己的缓冲取，不再触碰网络缓冲
        return new long[]{available, reportedMoved, context.lost()};
    }

    /** 拉取规则的上下文：预算与节点缓冲容量由引擎守住，规则只能通过 deposit 入账。 */
    private final class CustomPullContext implements PullContext {

        private final NodePos self;
        private final long budget;
        private final List<StorageRef> suppliers;
        private long deposited;

        CustomPullContext(NodePos self, long budget, List<StorageRef> suppliers) {
            this.self = self;
            this.budget = budget;
            this.suppliers = suppliers;
        }

        @Override
        public NodePos self() {
            return self;
        }

        @Override
        public long budget() {
            return budget;
        }

        @Override
        public long bufferSpace() {
            int capacity = topology.nodeBufferCapacity(self);
            if (capacity < 0) {
                return Long.MAX_VALUE;
            }
            return Math.max(0L, capacity - topology.nodeBuffer(self));
        }

        @Override
        public long bufferAmount() {
            return topology.nodeBuffer(self);
        }

        @Override
        public List<StorageRef> suppliers() {
            return suppliers;
        }

        @Override
        public long deposit(long amount) {
            if (amount <= 0L) {
                return 0L;
            }
            long space = bufferSpace();
            if (budget != UNLIMITED) {
                space = Math.min(space, Math.max(0L, budget - deposited));
            }
            long stored = Math.min(space, amount);
            if (stored > 0L) {
                topology.setNodeBuffer(self, topology.nodeBuffer(self) + stored);
                deposited += stored;
            }
            return stored;
        }
    }

    /** 推送规则的上下文：预算、节点缓冲余量、"取走多少"与"损耗多少"由引擎记账。 */
    private final class CustomPushContext implements PushContext {

        private final NodePos self;
        private final long budget;
        private final List<StorageRef> targets;
        private long withdrawn;
        private long lost;

        CustomPushContext(NodePos self, long budget, List<StorageRef> targets) {
            this.self = self;
            this.budget = budget;
            this.targets = targets;
        }

        @Override
        public NodePos self() {
            return self;
        }

        @Override
        public long budget() {
            return budget;
        }

        @Override
        public long bufferAmount() {
            return topology.nodeBuffer(self);
        }

        @Override
        public List<StorageRef> targets() {
            return targets;
        }

        @Override
        public long withdraw(long amount) {
            if (amount <= 0L) {
                return 0L;
            }
            long room = topology.nodeBuffer(self);
            if (budget != UNLIMITED) {
                room = Math.min(room, Math.max(0L, budget - withdrawn));
            }
            long taken = Math.min(room, amount);
            if (taken > 0L) {
                topology.setNodeBuffer(self, topology.nodeBuffer(self) - taken);
                withdrawn += taken;
            }
            return taken;
        }

        @Override
        public void lost(long amount) {
            if (amount > 0L) {
                lost += amount;
            }
        }

        long withdrawn() {
            return withdrawn;
        }

        long lost() {
            return lost;
        }
    }

    /** 一对节点之间"实际生效"的边参数；多条平行边合并。 */
    private static final class EdgePlan {

        /** 每 tick 上限；{@link #UNLIMITED} 表示不限。 */
        final long capacity;

        /** 损耗，万分比。 */
        final int lossBasisPoints;

        EdgePlan(long capacity, int lossBasisPoints) {
            this.capacity = capacity;
            this.lossBasisPoints = lossBasisPoints;
        }
    }

    /**
     * 汇总 {@code from → to} 之间所有<b>启用的</b>平行边。
     *
     * <p>规则：容量按可用边求和（两条并联就是更大的带宽）；损耗取最小值（走最好那条）。
     * 全部边都停用时返回 {@code null}——这比返回"容量 0"更能表达"这条路被关掉了"，
     * 调用方也就不会把它当成"这个端点满了"。</p>
     */
    private EdgePlan edgePlan(NodePos from, NodePos to) {
        List<Edge<NodePos>> edges = topology.graphForSettlement().edgesBetween(from, to);
        boolean any = false;
        boolean limited = false;
        long capacity = 0L;
        int loss = 0;
        boolean lossSeen = false;
        for (int i = 0; i < edges.size(); i++) {
            EdgeAttrs attrs = edges.get(i).attrs;
            if (!attrs.enabled) {
                continue;
            }
            any = true;
            long perTick = perTickCapacity(attrs);
            if (perTick != UNLIMITED) {
                limited = true;
                capacity = saturatedAdd(capacity, perTick);
            }
            if (!lossSeen || attrs.lossBasisPoints < loss) {
                loss = attrs.lossBasisPoints;
                lossSeen = true;
            }
        }
        if (!any) {
            return null;
        }
        return new EdgePlan(limited ? capacity : UNLIMITED, loss);
    }

    /**
     * 一条边的每 tick 上限。
     *
     * <p>{@code capacity} 本身就是每 tick 上限；{@code rateLimit} 是每秒上限，
     * 换算成每 tick（向下取整，<b>至少 1</b>——否则配 10/t 会得到 0，表现为"怎么都不传"）。
     * 两者都是 0 表示不限。</p>
     */
    private static long perTickCapacity(EdgeAttrs attrs) {
        if (attrs.capacity > 0L) {
            return attrs.capacity;
        }
        if (attrs.rateLimit > 0L) {
            return Math.max(1L, attrs.rateLimit / 20L);
        }
        return UNLIMITED;
    }

    private static long saturatedAdd(long a, long b) {
        long sum = a + b;
        return sum < 0L ? Long.MAX_VALUE : sum;
    }

    /** 按万分比算损耗量；先除后乘，避免 {@code amount * basisPoints} 溢出。 */
    private static long lossOf(long amount, int basisPoints) {
        if (amount <= 0L || basisPoints <= 0) {
            return 0L;
        }
        if (basisPoints >= 10000) {
            return amount;
        }
        long whole = amount / 10000L;
        long rest = amount % 10000L;
        return whole * basisPoints + rest * basisPoints / 10000L;
    }

    /** 一个网络里唯一允许参与的无限源；没有或服务端禁用创造源时返回 null。 */
    private NodePos electStrongSource(List<NodePos> members) {
        if (!topology.settingsForSettlement().allowCreativeStorage()) {
            return null;
        }
        for (int i = 0; i < members.size(); i++) {
            NodePos pos = members.get(i);
            if (topology.isStrongSource(pos)) {
                return pos;
            }
        }
        return null;
    }

    /**
     * 统计一组节点里"会向内取"或"会向外推"的节点数。
     *
     * @param pull {@code true} 统计取料方，{@code false} 统计推料方
     */
    private int countByDirection(List<NodePos> members, boolean pull) {
        int count = 0;
        for (int i = 0; i < members.size(); i++) {
            NodeState state = topology.stateForSettlement(members.get(i));
            if (state != null && (pull ? pulls(state.type()) : pushes(state.type()))) {
                count++;
            }
        }
        return count;
    }

    private long transferLimit(NodeState state) {
        int rate = state.settings().effectiveRate(topology.settingsForSettlement().defaultTransferRate());
        return rate <= 0 ? UNLIMITED : rate;
    }

    /** 节点是否处于启用状态；取不到节点按"未启用"处理。 */
    private boolean isNodeEnabled(NodePos pos) {
        NodeState state = topology.stateForSettlement(pos);
        return state != null && state.settings().enabled();
    }
}
