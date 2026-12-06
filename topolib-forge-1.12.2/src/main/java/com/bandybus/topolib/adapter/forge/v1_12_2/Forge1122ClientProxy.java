package com.bandybus.topolib.adapter.forge.v1_12_2;

import com.bandybus.topolib.adapter.forge.v1_12_2.client.Forge1122ClientNetwork;
import com.bandybus.topolib.adapter.forge.v1_12_2.item.Forge1122Items;
import net.minecraft.client.renderer.block.model.ModelResourceLocation;
import net.minecraftforge.client.event.ModelRegistryEvent;
import net.minecraftforge.client.model.ModelLoader;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

/** 1.12.2 客户端代理：物品模型。 */
public final class Forge1122ClientProxy extends Forge1122CommonProxy {

    @Override
    public void preInit() {
        MinecraftForge.EVENT_BUS.register(this);
        MinecraftForge.EVENT_BUS.register(new com.bandybus.topolib.adapter.forge.v1_12_2.client.Forge1122GuiAutoTest());
        // 客户端注册 State/Open 的真实 handler；专用服务端在 Forge1122Network.register()
        // 里用 no-op handler 占住同样的 discriminator。
        Forge1122ClientNetwork.register();
    }

    @SubscribeEvent
    public void registerModels(ModelRegistryEvent event) {
        ModelLoader.setCustomModelResourceLocation(Forge1122Items.LINKER, 0,
                new ModelResourceLocation("bandybus_topolib:linker", "inventory"));
    }
}
