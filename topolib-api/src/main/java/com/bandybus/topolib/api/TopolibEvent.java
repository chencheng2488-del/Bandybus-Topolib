package com.bandybus.topolib.api;

/**
 * 拓扑事件的公共标记。
 *
 * <p>事件只在服务端主线程、在触发它的操作返回前同步派发；监听器里不要直接修改拓扑，
 * 需要修改就调度到下一 tick。</p>
 */
public interface TopolibEvent {

    /** 事件派发时的拓扑结构版本。 */
    long topologyVersion();
}
