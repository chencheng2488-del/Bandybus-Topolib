package com.bandybus.topolib.adapter.forge.v1_12_2.client;

import com.bandybus.topolib.adapter.forge.v1_12_2.net.Forge1122Network;
import net.minecraft.client.Minecraft;
import net.minecraftforge.fml.common.network.simpleimpl.IMessage;
import net.minecraftforge.fml.common.network.simpleimpl.IMessageHandler;
import net.minecraftforge.fml.common.network.simpleimpl.MessageContext;
import net.minecraftforge.fml.relauncher.Side;

/** 只在客户端加载的网络处理器。 */
public final class Forge1122ClientNetwork {

    private Forge1122ClientNetwork() {
    }

    public static void register() {
        Forge1122Network.CHANNEL.registerMessage(StateHandler.class,
                Forge1122Network.StateMessage.class, 1, Side.CLIENT);
        Forge1122Network.CHANNEL.registerMessage(OpenHandler.class,
                Forge1122Network.OpenGui.class, 3, Side.CLIENT);
    }

    public static final class StateHandler
            implements IMessageHandler<Forge1122Network.StateMessage, IMessage> {
        @Override
        public IMessage onMessage(Forge1122Network.StateMessage message, MessageContext ctx) {
            Minecraft.getMinecraft().addScheduledTask(
                    () -> Forge1122ClientState.accept(message));
            return null;
        }
    }

    public static final class OpenHandler
            implements IMessageHandler<Forge1122Network.OpenGui, IMessage> {
        @Override
        public IMessage onMessage(Forge1122Network.OpenGui message, MessageContext ctx) {
            Minecraft.getMinecraft().addScheduledTask(() -> {
                // 登录后“正在下载地形”等界面还在时也要能打开；只要玩家实体已存在即可。
                if (Minecraft.getMinecraft().player != null) {
                    Minecraft.getMinecraft().displayGuiScreen(
                            new Forge1122EndpointScreen(message.pos));
                }
            });
            return null;
        }
    }
}
