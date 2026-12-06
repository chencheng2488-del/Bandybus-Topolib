package com.bandybus.topolib.adapter.forge.v1_6_4.clienttest;

import cpw.mods.fml.common.Mod;
import cpw.mods.fml.common.event.FMLInitializationEvent;
import cpw.mods.fml.relauncher.Side;
import cpw.mods.fml.relauncher.SideOnly;

@SideOnly(Side.CLIENT)
@Mod(modid = "topolib_gui_test", name = "Topolib GUI Test", version = "1")
public final class ClientTestMod {
    @Mod.Init
    public void init(FMLInitializationEvent event) {
        com.bandybus.topolib.adapter.forge.v1_6_4.client.Forge164ClientAuto.start();
    }
}