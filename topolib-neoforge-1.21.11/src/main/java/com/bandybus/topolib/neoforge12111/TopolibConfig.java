package com.bandybus.topolib.neoforge12111;

import com.bandybus.topolib.core.TopologySettings;

/** NeoForge 1.20.4 服务端配置（骨架阶段固定值；后续接入 NeoForge config）。 */
public final class TopolibConfig {

    private TopolibConfig() {
    }

    public static TopologySettings settings() {
        return new TopologySettings(0, 10000L, 0, 0, true, true);
    }

    public static int scanIntervalTicks() {
        return 20;
    }

    public static int saveIntervalTicks() {
        return 200;
    }

    public static boolean enabled() {
        return true;
    }
}
