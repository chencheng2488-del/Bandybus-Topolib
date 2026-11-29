package com.bandybus.topolib.forge;

import com.bandybus.topolib.core.TopologySettings;
import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

/**
 * 服务端配置。
 *
 * <p>放在加载器层是设计约束（{@code DESIGN.md} §3.3）：{@code ForgeConfigSpec} 属于 Forge，
 * 不能漏进 {@code core}。核心只认 {@link TopologySettings} 这个纯值对象，
 * 由这里把配置读成它。</p>
 *
 * <p><b>生效时机</b>：服务端启动时读一次。改配置需要重启服务器——
 * 中途换容量会让缓冲区凭空变化，比"重启才生效"更难解释。</p>
 */
public final class TopolibConfig {

    private static final int MAX_LIMIT = Integer.MAX_VALUE;
    private static final long MAX_CAPACITY = Long.MAX_VALUE;

    public static final ForgeConfigSpec SPEC;

    private static final ForgeConfigSpec.BooleanValue ENABLED;
    private static final ForgeConfigSpec.LongValue NETWORK_CAPACITY;
    private static final ForgeConfigSpec.IntValue DEFAULT_RATE;
    private static final ForgeConfigSpec.IntValue MAX_NODES_PER_NETWORK;
    private static final ForgeConfigSpec.IntValue MAX_NODES_PER_PLAYER;
    private static final ForgeConfigSpec.BooleanValue ALLOW_CREATIVE;
    private static final ForgeConfigSpec.BooleanValue UNIQUE_STRONG;
    private static final ForgeConfigSpec.IntValue SCAN_INTERVAL_TICKS;
    private static final ForgeConfigSpec.IntValue SAVE_INTERVAL_TICKS;

    static {
        ForgeConfigSpec.Builder builder = new ForgeConfigSpec.Builder();

        builder.comment("引擎总开关。关闭后不结算、不扫描、不允许改动连接，但已有节点照常读写存档。")
                .push("engine");
        ENABLED = builder.comment("Set to false to freeze the engine without losing data.")
                .define("enabled", true);
        NETWORK_CAPACITY = builder.comment("网络共享缓冲容量；0 表示不启用缓冲（结算将搬不动任何东西）。")
                .defineInRange("networkCapacity", 10000L, 0L, MAX_CAPACITY);
        DEFAULT_RATE = builder.comment("每 tick 默认传输上限；0 表示不限。")
                .defineInRange("defaultTransferRate", 0, 0, MAX_LIMIT);
        builder.pop();

        builder.comment("上限。0 表示不限。").push("limits");
        MAX_NODES_PER_NETWORK = builder.comment("单个网络的节点数上限。")
                .defineInRange("maxNodesPerNetwork", 0, 0, MAX_LIMIT);
        MAX_NODES_PER_PLAYER = builder.comment("单个玩家的节点数上限（只统计有归属者的节点）。")
                .defineInRange("maxNodesPerPlayer", 0, 0, MAX_LIMIT);
        builder.pop();

        builder.comment("玩法策略。").push("policy");
        ALLOW_CREATIVE = builder
                .comment("是否允许创造/无限源参与网络。专用服务器建议关闭。")
                .define("allowCreativeStorage", true);
        UNIQUE_STRONG = builder
                .comment("是否强制一个网络最多一个无限源。默认关闭（允许多个）。")
                .define("uniqueStrongSource", false);
        builder.pop();

        builder.comment("节奏。").push("schedule");
        SCAN_INTERVAL_TICKS = builder.comment("自动扫描间隔（tick）。扫描比结算贵得多。")
                .defineInRange("scanIntervalTicks", 20, 1, 72_000);
        SAVE_INTERVAL_TICKS = builder.comment("落盘间隔（tick）。")
                .defineInRange("saveIntervalTicks", 200, 20, 72_000);
        builder.pop();

        SPEC = builder.build();
    }

    private TopolibConfig() {
    }

    /** 在模组构造器里调用一次。 */
    public static void register() {
        ModLoadingContext.get().registerConfig(ModConfig.Type.COMMON, SPEC);
    }

    /** 把配置读成核心层认的参数。 */
    public static TopologySettings settings() {
        return new TopologySettings(
                DEFAULT_RATE.get(),
                NETWORK_CAPACITY.get(),
                MAX_NODES_PER_NETWORK.get(),
                MAX_NODES_PER_PLAYER.get(),
                ALLOW_CREATIVE.get(),
                ENABLED.get()).withUniqueStrongSource(UNIQUE_STRONG.get());
    }

    public static int scanIntervalTicks() {
        return SCAN_INTERVAL_TICKS.get();
    }

    public static int saveIntervalTicks() {
        return SAVE_INTERVAL_TICKS.get();
    }

    public static boolean enabled() {
        return ENABLED.get();
    }
}
