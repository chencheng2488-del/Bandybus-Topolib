package com.bandybus.topolib.neoforge12111;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.core.Topology;
import net.minecraft.server.level.ServerPlayer;

import java.util.UUID;

/**
 * 节点级权限判定。
 *
 * <p>规则（v0.1）：</p>
 * <ul>
 *   <li><b>无主节点</b>：视为公共，谁都能改。命令、测试载体、以及"放下时不记归属"的附属
 *       都属于这一类；如果这类也要求 OP，单人游戏的玩家会被自己的方块锁在门外。</li>
 *   <li><b>有主节点</b>：归属者本人，或权限等级 ≥ 2（OP）才能改。</li>
 * </ul>
 *
 * <p>判定必须发生在<b>服务端</b>：客户端的按钮只是请求，服务端不校验就等于没有权限系统
 * （违反设计不变量 I4）。</p>
 */
public final class TopolibAccess {

    private TopolibAccess() {
    }

    /** 该玩家能不能改这个节点。 */
    public static boolean canModify(Topology topology, NodePos pos, ServerPlayer player) {
        if (topology == null || pos == null || player == null) {
            return false;
        }
        if (!topology.isRegistered(pos)) {
            return false;
        }
        UUID owner = topology.ownerAt(pos);
        if (owner == null) {
            return true;
        }
        return owner.equals(player.getUUID()) || player.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER);
    }

    /** 连接/断开要求两端都能改：只对自己的节点有权限时，不能让别人的节点被连上。 */
    public static boolean canModifyBoth(Topology topology, NodePos first, NodePos second,
                                       ServerPlayer player) {
        return canModify(topology, first, player) && canModify(topology, second, player);
    }
}
