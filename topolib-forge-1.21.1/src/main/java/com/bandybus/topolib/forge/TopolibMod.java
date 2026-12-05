package com.bandybus.topolib.forge;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 模组入口。
 *
 * <p>本模组不注册方块、物品或配方，只订阅服务端生命周期与命令事件，
 * 因此没有 {@code DeferredRegister}。</p>
 *
 * <p><b>未验证</b>：编译通过，运行时行为需要实机验证。</p>
 */
@Mod(TopolibMod.MOD_ID)
public final class TopolibMod {
    public static final com.bandybus.topolib.api.TypeId TEST_TYPE =
            com.bandybus.topolib.api.TypeId.of("bandybus_topolib_test", "source");
    public static final com.bandybus.topolib.api.TypeId TEST_SINK =
            com.bandybus.topolib.api.TypeId.of("bandybus_topolib_test", "sink");
    static {
        com.bandybus.topolib.api.NodeTypes types = TopolibApi.nodeTypes();
        if (types.get(TEST_TYPE) == null) {
            TopolibApi.registerNodeType(com.bandybus.topolib.api.NodeType.builder(TEST_TYPE,
                    com.bandybus.topolib.api.LocalizedText.literal("test node"))
                    .roles(com.bandybus.topolib.api.NodeRole.OFFER)
                    .linkRule(com.bandybus.topolib.api.LinkRule.outbound(TEST_SINK)).build());
        }
        if (types.get(TEST_SINK) == null) {
            TopolibApi.registerNodeType(com.bandybus.topolib.api.NodeType.builder(TEST_SINK,
                    com.bandybus.topolib.api.LocalizedText.literal("test sink"))
                    .roles(com.bandybus.topolib.api.NodeRole.ACCEPT)
                    .linkRule(com.bandybus.topolib.api.LinkRule.inbound(TEST_TYPE)).build());
        }
    }

    public static final String MOD_ID = "bandybus_topolib";

    /**
     * Forge 1.20.1 要求 {@code @Mod} 类有无参构造器。
     *
     * <p>不要改成 {@code TopolibMod(IEventBus)}：那是 NeoForge 1.20.4+ 的行为，
     * 在 1.20.1 上编译能过、启动时直接 {@code NoSuchMethodException} 崩溃。</p>
     */
    @SuppressWarnings("removal")
    public TopolibMod() {
        net.minecraftforge.eventbus.api.IEventBus modBus =
                net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();
        // 配置要先注册：服务端启动时会读它
        TopolibConfig.register();
        com.bandybus.topolib.forge.net.TopolibSimpleNetwork.init();
        com.bandybus.topolib.forge.discovery.ContainerDiscovery.init();
        com.bandybus.topolib.forge.item.TopolibItems.register(modBus);
        if (net.minecraftforge.fml.loading.FMLEnvironment.dist == net.minecraftforge.api.distmarker.Dist.CLIENT) {
            com.bandybus.topolib.forge.client.TopolibClientAutoTest1211.register();
        }
        MinecraftForge.EVENT_BUS.addListener(TopolibMod::onServerStarted);
        // 节点发现：区块加载 / 放置 / 拆除事件驱动，节点集合只由世界状态决定
        MinecraftForge.EVENT_BUS.register(com.bandybus.topolib.forge.discovery.NodeDiscovery.class);
        // 不再注册 onRightClickBlock：库里抢「空手右键」会盖掉附属自己的界面。
        // 实测接 Ars 时，魔源信标的界面被库的通用界面顶掉，玩家看到错误的网络编号
        // 与空连接列表。需要通用界面的附属应当自己打开它。
        MinecraftForge.EVENT_BUS.addListener(TopolibMod::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(TopolibMod::onServerStopping);
        MinecraftForge.EVENT_BUS.addListener(TopolibMod::onRegisterCommands);
    }

    private static void onServerStarted(ServerStartedEvent event) {
        TopolibServer.onServerStarted(event);
    }

    private static void onServerTick(TickEvent.ServerTickEvent event) {
        TopolibServer.onServerTick(event);
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        TopolibServer.onServerStopping(event);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        TopolibCommand.register(event.getDispatcher());
    }
}
