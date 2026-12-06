package com.bandybus.topolib.forge.v1_16_5;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.api.distmarker.Dist;
import com.bandybus.topolib.forge.v1_16_5.client.TopolibClient;

/** 1.16.5 Forge 入口。 */
@Mod(TopolibMod.MOD_ID)
public final class TopolibMod {

    public static final String MOD_ID = "bandybus_topolib";

    public TopolibMod() {
        TopolibTestNodes.ensureTypes();
        ContainerDiscovery.init();
        TopolibItems.register();
        TopolibNetwork.register();
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> TopolibClient::install);
        MinecraftForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(TopolibServer::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(TopolibSelfTest::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(NodeDiscovery::onChunkLoad);
        MinecraftForge.EVENT_BUS.addListener(NodeDiscovery::onBlockBreak);
        MinecraftForge.EVENT_BUS.addListener(NodeDiscovery::onPlace);
        if (Boolean.getBoolean("topolib.selftest")) {
            MinecraftForge.EVENT_BUS.addGenericListener(net.minecraft.tileentity.TileEntity.class,
                TestFluidCapability::attach);
        }
    }}
