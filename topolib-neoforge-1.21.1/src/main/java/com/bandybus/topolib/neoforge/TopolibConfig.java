package com.bandybus.topolib.neoforge;

import com.bandybus.topolib.core.TopologySettings;

/** 1.21.1 骨架阶段的默认参数；后续接 NeoForge ModConfigSpec。 */
public final class TopolibConfig {

    private TopolibConfig() {
    }

    public static TopologySettings settings() {
        return TopologySettings.DEFAULT;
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
