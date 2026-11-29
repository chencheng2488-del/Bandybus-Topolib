package com.bandybus.topolib.adapter.forge.v1_12_2;

import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import org.apache.logging.log4j.Logger;

/**
 * Forge 1.12.2 适配器入口。
 *
 * <p>当前是骨架：只证明 1.12.2 的构建、@Mod 发现和日志链路能跑通。
 * 世界访问/存档/容器解析在后续提交接入。</p>
 */
@Mod(
        modid = Forge1122Mod.MOD_ID,
        name = "BandyBus's Topolib",
        version = "0.2.0-beta.0",
        acceptableRemoteVersions = "*"
)
public final class Forge1122Mod {

    public static final String MOD_ID = "bandybus_topolib";

    @Mod.Instance(MOD_ID)
    private static Forge1122Mod instance;

    private Logger logger;

    @Mod.EventHandler
    public void preInit(FMLPreInitializationEvent event) {
        this.logger = event.getModLog();
        logger.info("Topolib 1.12.2 adapter skeleton loaded");
    }

    public static Forge1122Mod instance() {
        return instance;
    }
}
