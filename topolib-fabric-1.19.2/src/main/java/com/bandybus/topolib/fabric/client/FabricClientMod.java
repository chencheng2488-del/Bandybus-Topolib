package com.bandybus.topolib.fabric.client;

import net.fabricmc.api.ClientModInitializer;

/** Fabric 1.19.2 客户端入口。 */
public final class FabricClientMod implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        FabricClientHooks.register();
        FabricClientAutoTest.register();
    }
}
