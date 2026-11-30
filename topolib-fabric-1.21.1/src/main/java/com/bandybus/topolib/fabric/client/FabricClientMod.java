package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.TopolibPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Fabric 1.21.1 客户端入口。 */
public final class FabricClientMod implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(TopolibPayloads.State.TYPE,
                (payload, context) -> context.client().execute(() -> FabricClientHooks.accept(payload)));
        ClientTickEvents.END_CLIENT_TICK.register(FabricClientAutoTest::onTick);
        ClientPlayNetworking.registerGlobalReceiver(TopolibPayloads.OpenGui.TYPE,
                (payload, context) -> context.client().execute(() -> FabricClientHooks.open(payload.pos())));
    }
}
