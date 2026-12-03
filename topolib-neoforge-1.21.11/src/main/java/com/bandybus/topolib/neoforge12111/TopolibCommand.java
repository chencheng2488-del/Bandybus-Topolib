package com.bandybus.topolib.neoforge12111;

import com.bandybus.topolib.core.Diagnostic;
import com.bandybus.topolib.core.Network;
import com.bandybus.topolib.core.Topology;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;

/** NeoForge 1.20.4 的只读诊断命令。 */
public final class TopolibCommand {

    private TopolibCommand() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("topolib")
                .then(Commands.literal("stats").executes(context -> stats(context.getSource())))
                .then(Commands.literal("validate").executes(context -> validate(context.getSource()))));
    }

    private static int stats(CommandSourceStack source) {
        Topology topology = TopolibServer.topology(source.getServer());
        source.sendSuccess(() -> Component.literal("nodes=" + topology.nodeCount()
                + " networks=" + topology.networks().size()), false);
        for (Network network : topology.networks()) {
            source.sendSuccess(() -> Component.literal("network " + network.id()
                    + " buffer=" + network.buffer() + "/" + network.capacity()), false);
        }
        return 1;
    }

    private static int validate(CommandSourceStack source) {
        Topology topology = TopolibServer.topology(source.getServer());
        java.util.List<Diagnostic> diagnostics = topology.diagnose();
        if (diagnostics.isEmpty()) {
            source.sendSuccess(() -> Component.literal("validate: no problems"), false);
            return 1;
        }
        source.sendSuccess(() -> Component.literal("validate: " + diagnostics.size() + " problem(s)"), false);
        for (int i = 0; i < diagnostics.size() && i < 20; i++) {
            Diagnostic diagnostic = diagnostics.get(i);
            source.sendSuccess(() -> Component.literal("  " + diagnostic), false);
        }
        return diagnostics.size();
    }
}
