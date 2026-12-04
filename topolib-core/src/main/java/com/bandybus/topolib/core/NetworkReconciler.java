package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.NetworkId;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 把"图的连通分量"翻译成"带稳定身份的网络"。
 *
 * <p>这是一个纯函数：给定分量划分、上一轮的网络归属与网络对象，算出这一轮的归属、
 * 网络集合与新的计数器。<b>不用随机数</b>——所有打平都按"标识更小/位置更小"决定，
 * 因此同样的输入永远得到同样的输出。现有实现在平票时用 {@code ThreadLocalRandom} 打破僵局，
 * 那会让同一份存档在不同运行里长出不同的网络名字。</p>
 *
 * <p>规则：</p>
 * <ol>
 *   <li>每个分量里，节点原本所属的网络各自计票；票数最多者当选，票数相同取标识更小者。</li>
 *   <li>同一个网络被多个分量同时选中时（发生了拆分），票数最多的分量保留它，
 *       其余分量改用新标识。</li>
 *   <li>没有任何分量选中的网络被退休；它的缓冲并入吸收其节点的那个分量。</li>
 *   <li>新网络的显示名为空，owner 取该分量里位置最小的有主节点的 owner。</li>
 * </ol>
 */
final class NetworkReconciler {

    private NetworkReconciler() {
    }

    static ReconcileResult reconcile(List<List<NodePos>> components,
                                     Map<NodePos, NetworkId> previousAssignment,
                                     Map<NetworkId, Network> previousNetworks,
                                     Map<NodePos, UUID> owners,
                                     long nextNetworkId,
                                     long defaultCapacity) {
        List<List<NodePos>> sorted = normalise(components);
        int count = sorted.size();

        // 1. 每个分量里对"原网络"计票
        List<Map<NetworkId, Integer>> votes = new ArrayList<Map<NetworkId, Integer>>(count);
        for (int i = 0; i < count; i++) {
            Map<NetworkId, Integer> counts = new LinkedHashMap<NetworkId, Integer>();
            for (NodePos pos : sorted.get(i)) {
                NetworkId previous = previousAssignment.get(pos);
                if (previous == null || !previousNetworks.containsKey(previous)) {
                    continue;
                }
                Integer current = counts.get(previous);
                counts.put(previous, Integer.valueOf(current == null ? 1 : current.intValue() + 1));
            }
            votes.add(counts);
        }

        // 2. 初选
        NetworkId[] candidate = new NetworkId[count];
        Map<NetworkId, List<Integer>> claims = new LinkedHashMap<NetworkId, List<Integer>>();
        for (int i = 0; i < count; i++) {
            candidate[i] = pickWinner(votes.get(i));
            if (candidate[i] != null) {
                List<Integer> list = claims.get(candidate[i]);
                if (list == null) {
                    list = new ArrayList<Integer>();
                    claims.put(candidate[i], list);
                }
                list.add(Integer.valueOf(i));
            }
        }

        // 3. 同一个网络被多个分量抢：只留票数最多的那个，其余作废
        for (Map.Entry<NetworkId, List<Integer>> entry : claims.entrySet()) {
            List<Integer> contenders = entry.getValue();
            if (contenders.size() <= 1) {
                continue;
            }
            NetworkId id = entry.getKey();
            int keep = contenders.get(0).intValue();
            int keepVotes = votes.get(keep).get(id).intValue();
            for (int k = 1; k < contenders.size(); k++) {
                int index = contenders.get(k).intValue();
                int voteCount = votes.get(index).get(id).intValue();
                if (voteCount > keepVotes) {
                    keep = index;
                    keepVotes = voteCount;
                }
            }
            for (int k = 0; k < contenders.size(); k++) {
                int index = contenders.get(k).intValue();
                if (index != keep) {
                    candidate[index] = null;
                }
            }
        }

        // 4. 给没有保留旧标识的分量分配新标识（按分量顺序，保证可复现）
        long cursor = nextNetworkId;
        NetworkId[] finalIds = new NetworkId[count];
        for (int i = 0; i < count; i++) {
            if (candidate[i] != null) {
                finalIds[i] = candidate[i];
            } else {
                finalIds[i] = NetworkId.of(cursor++);
            }
        }

        // 5. 统计被退休的网络：它们的节点落在哪个分量里，缓冲就并给那个分量
        Set<NetworkId> surviving = new LinkedHashSet<NetworkId>();
        for (int i = 0; i < count; i++) {
            surviving.add(finalIds[i]);
        }
        Map<NetworkId, int[]> retiredTargets = new LinkedHashMap<NetworkId, int[]>();
        for (NetworkId id : previousNetworks.keySet()) {
            if (surviving.contains(id)) {
                continue;
            }
            int bestComponent = -1;
            int bestCount = -1;
            for (int i = 0; i < count; i++) {
                Integer voteCount = votes.get(i).get(id);
                if (voteCount == null) {
                    continue;
                }
                if (voteCount.intValue() > bestCount) {
                    bestCount = voteCount.intValue();
                    bestComponent = i;
                }
            }
            if (bestComponent >= 0) {
                retiredTargets.put(id, new int[]{bestComponent});
            }
        }

        // 6. 组装网络
        Map<NetworkId, Network> networks = new LinkedHashMap<NetworkId, Network>();
        for (int i = 0; i < count; i++) {
            NetworkId id = finalIds[i];
            if (networks.containsKey(id)) {
                continue;
            }
            Network base = previousNetworks.get(id);
            if (base == null) {
                base = Network.create(id, defaultCapacity).withOwner(firstOwner(sorted.get(i), owners));
            }
            long buffer = base.buffer();
            for (Map.Entry<NetworkId, int[]> entry : retiredTargets.entrySet()) {
                if (entry.getValue()[0] != i) {
                    continue;
                }
                Network retired = previousNetworks.get(entry.getKey());
                if (retired != null) {
                    buffer += retired.buffer();
                }
            }
            networks.put(id, base.withBuffer(Math.min(buffer, base.capacity())));
        }

        // 7. 归属表
        Map<NodePos, NetworkId> assignment = new LinkedHashMap<NodePos, NetworkId>();
        for (int i = 0; i < count; i++) {
            for (NodePos pos : sorted.get(i)) {
                assignment.put(pos, finalIds[i]);
            }
        }

        Set<NetworkId> retiredIds = new LinkedHashSet<NetworkId>(previousNetworks.keySet());
        retiredIds.removeAll(networks.keySet());

        return new ReconcileResult(assignment, networks, cursor,
                new ArrayList<NetworkId>(retiredIds));
    }

    /** 排序并去重，保证输出与输入顺序无关。 */
    private static List<List<NodePos>> normalise(List<List<NodePos>> components) {
        List<List<NodePos>> sorted = new ArrayList<List<NodePos>>(components.size());
        for (List<NodePos> component : components) {
            List<NodePos> copy = new ArrayList<NodePos>(component);
            Collections.sort(copy);
            if (!copy.isEmpty()) {
                sorted.add(copy);
            }
        }
        Collections.sort(sorted, new Comparator<List<NodePos>>() {
            @Override
            public int compare(List<NodePos> a, List<NodePos> b) {
                return a.get(0).compareTo(b.get(0));
            }
        });
        return sorted;
    }

    private static NetworkId pickWinner(Map<NetworkId, Integer> votes) {
        NetworkId best = null;
        int bestCount = 0;
        for (Map.Entry<NetworkId, Integer> entry : votes.entrySet()) {
            int count = entry.getValue().intValue();
            if (count > bestCount
                    || (count == bestCount && best != null && entry.getKey().compareTo(best) < 0)) {
                best = entry.getKey();
                bestCount = count;
            }
        }
        return best;
    }

    private static UUID firstOwner(List<NodePos> component, Map<NodePos, UUID> owners) {
        for (NodePos pos : component) {
            UUID owner = owners.get(pos);
            if (owner != null) {
                return owner;
            }
        }
        return null;
    }

    /** 协调结果。 */
    static final class ReconcileResult {

        final Map<NodePos, NetworkId> assignment;
        final Map<NetworkId, Network> networks;
        final long nextNetworkId;
        final List<NetworkId> retired;

        ReconcileResult(Map<NodePos, NetworkId> assignment,
                        Map<NetworkId, Network> networks,
                        long nextNetworkId,
                        List<NetworkId> retired) {
            this.assignment = Collections.unmodifiableMap(new LinkedHashMap<NodePos, NetworkId>(assignment));
            this.networks = Collections.unmodifiableMap(new LinkedHashMap<NetworkId, Network>(networks));
            this.nextNetworkId = nextNetworkId;
            this.retired = Collections.unmodifiableList(new ArrayList<NetworkId>(retired));
        }
    }
}
