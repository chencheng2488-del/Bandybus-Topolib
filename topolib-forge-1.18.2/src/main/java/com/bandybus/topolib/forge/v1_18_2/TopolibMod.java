package com.bandybus.topolib.forge.v1_18_2;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;

/** 1.16.5 Forge 入口。 */
@Mod(TopolibMod.MOD_ID)
public final class TopolibMod {

    public static final String MOD_ID = "bandybus_topolib";

    public TopolibMod() {
        TopolibTestNodes.ensureTypes();
        net.minecraftforge.eventbus.api.IEventBus modBus =
                net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus();
        com.bandybus.topolib.forge.v1_18_2.item.TopolibItems.register(modBus);
        com.bandybus.topolib.forge.v1_18_2.net.TopolibNetwork118.register();
        com.bandybus.topolib.forge.v1_18_2.discovery.ForgeContainerDiscovery.init();
        MinecraftForge.EVENT_BUS.register(com.bandybus.topolib.forge.v1_18_2.discovery.NodeDiscovery.class);
        if (Boolean.getBoolean("topolib.selftest")) {
            MinecraftForge.EVENT_BUS.addGenericListener(net.minecraft.world.level.block.entity.BlockEntity.class,
                com.bandybus.topolib.forge.v1_18_2.selftest.TestFluidCapability::attach);
        }
        MinecraftForge.EVENT_BUS.addListener(TopolibServer::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(TopolibServer::onRegisterCommands);
        MinecraftForge.EVENT_BUS.addListener(TopolibSelfTest::onServerTick);
        MinecraftForge.EVENT_BUS.addListener(TopolibMod::onPlayerLogin);
    }

    private static void onPlayerLogin(
            net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (!Boolean.getBoolean("topolib.autotest1182")
                || !(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player)) {
            return;
        }
        net.minecraft.core.BlockPos pos = TopolibTestNodes.create(player);
        com.bandybus.topolib.forge.v1_18_2.net.TopolibNetwork118.sendOpen(player, pos);
    }
}
