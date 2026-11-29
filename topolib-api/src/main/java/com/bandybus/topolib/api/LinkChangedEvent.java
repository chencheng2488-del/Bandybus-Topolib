package com.bandybus.topolib.api;

/** 一条直接连接被建立或断开。 */
public final class LinkChangedEvent implements TopolibEvent {

    private final NodePos from;
    private final NodePos to;
    private final boolean connected;
    private final boolean auto;
    private final long version;

    public LinkChangedEvent(NodePos from, NodePos to, boolean connected, boolean auto, long version) {
        this.from = from;
        this.to = to;
        this.connected = connected;
        this.auto = auto;
        this.version = version;
    }

    public NodePos from() {
        return from;
    }

    public NodePos to() {
        return to;
    }

    public boolean connected() {
        return connected;
    }

    /** 是否为自动扫描建立的边/被自动逻辑断开。 */
    public boolean auto() {
        return auto;
    }

    @Override
    public long topologyVersion() {
        return version;
    }
}
