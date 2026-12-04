package com.bandybus.topolib.test;

import com.bandybus.topolib.api.TypeId;
import com.bandybus.topolib.api.NodeType;
import com.bandybus.topolib.forge.TopolibApi;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 测试载体入口。
 *
 * <p><b>未实机验证</b>：编译通过，运行时行为需要进游戏确认。</p>
 */
@Mod(TestMod.MOD_ID)
public final class TestMod {

    public static final String MOD_ID = "bandybus_topolib_test";
    private static boolean stackRan;

    public TestMod() {
        TestNodes.registerAll();
        TopolibApi.addStorageResolver(new TestHarness());

        MinecraftForge.EVENT_BUS.addListener(TestMod::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(TestMod::onServerStopping);
        MinecraftForge.EVENT_BUS.addListener((net.minecraftforge.event.TickEvent.ServerTickEvent event) -> {
            if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && !stackRan) {
                stackRan = true;
                StackAdapterSelfTest.run(event.getServer().overworld());
            }
        });
        MinecraftForge.EVENT_BUS.addListener(TopolibSelfTest::onServerTick);
    }

    /** 供命令层把 {@link TypeId} 换成引擎需要的类型实例。 */
    static NodeType kindType(TypeId id) {
        return TopolibApi.nodeTypes().require(id);
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        TestCommand.register(event.getDispatcher());
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        TestHarness.clear();
    }
}
