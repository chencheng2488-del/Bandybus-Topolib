package com.bandybus.topolib.core;

import com.bandybus.topolib.api.NodePos;
import com.bandybus.topolib.api.ResourceStorage;

/**
 * 世界访问 SPI。
 *
 * <p>引擎只通过这个接口触碰世界，所以它能在没有 Minecraft 的环境里跑测试。
 * 刻意只暴露"取某个位置的资源容器"这一件事：节点的类型、设置、归属都由引擎自己持有，
 * 避免同一份状态有两个来源。</p>
 */
public interface WorldAccess {

    /**
     * 该位置所在的区块是否已加载。
     *
     * <p>未加载与"容器失效"是两件事：未加载的节点必须被<b>跳过</b>，不能注销——
     * 否则玩家走远一点就会把网络拆掉。引擎依赖这个方法来区分两者。</p>
     */
    boolean isLoaded(NodePos pos);

    /**
     * 取该位置的资源容器。
     *
     * @return 不是节点、或方块实体尚未就绪时返回 {@code null}
     */
    ResourceStorage storageAt(NodePos pos);
}
