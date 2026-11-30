package com.bandybus.topolib.fabric.client;

import com.bandybus.topolib.fabric.net.FabricPayloads;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;

/** Fabric 客户端入口。 */
public final class FabricClientMod implements ClientModInitializer {

    @Override
    public void onInitializeClient() {
        ClientPlayNetworking.registerGlobalReceiver(FabricPayloads.STATE,
                (packet, player, sender) -> FabricClientHooks.accept(packet));
        ClientPlayNetworking.registerGlobalReceiver(FabricPayloads.OPEN_GUI,
                (packet, player, sender) -> FabricClientHooks.open(packet.pos()));
        ClientTickEvents.END_CLIENT_TICK.register(FabricClientAutoTest::onTick);
    }
}
