package com.bandybus.topolib.neoforge;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * 1.21.1 NeoForge 最小入口。
 *
 * <p>先只验证 ModDevGradle、NeoForge 21.1、Java 21 和命令注册；
 * 世界/存档/容器/发现/GUI 在后续轮次迁移，避免骨架阶段伪造功能。</p>
 */
@Mod(TopolibNeoForgeMod.MOD_ID)
public final class TopolibNeoForgeMod {

    public static final String MOD_ID = "bandybus_topolib";

    public TopolibNeoForgeMod(IEventBus modBus) {
        NeoForge.EVENT_BUS.addListener(this::registerCommands);
    }

    private void registerCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(Commands.literal("topolib")
                .executes(context -> {
                    context.getSource().sendSuccess(
                            () -> Component.literal("[topolib] 1.21.1 NeoForge skeleton"), false);
                    return 1;
                }));
    }
}
