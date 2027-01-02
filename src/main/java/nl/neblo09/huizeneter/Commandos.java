package nl.neblo09.huizeneter;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraftforge.event.RegisterCommandsEvent;

/** /huizeneter ... voor tijdens het opnemen (cheats aan). */
final class Commandos {
    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("huizeneter").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("status").executes(c -> zeg(c.getSource(), String.format("Fase: %s, minuut %.1f van de 40", Verhaal.NAMEN[Verhaal.fase], Verhaal.minuut()))))
                .then(Commands.literal("verder").executes(c -> {
                    if (Verhaal.fase == Verhaal.UIT || Verhaal.fase == Verhaal.KLAAR) return zeg(c.getSource(), "Er loopt hier geen verhaal. Maak een nieuwe wereld.");
                    Verhaal.verder(Verhaal.wereld, c.getSource().getPlayerOrException());
                    return zeg(c.getSource(), "Verder.");
                }))
                .then(Commands.literal("minuut").then(Commands.argument("minuut", DoubleArgumentType.doubleArg(0, 40)).executes(c -> {
                    Verhaal.tijd = (long) (DoubleArgumentType.getDouble(c, "minuut") * 1200);
                    return zeg(c.getSource(), "Klok verzet.");
                })))
                .then(Commands.literal("bouw").executes(c -> {
                    if (Verhaal.fase != Verhaal.UIT) return zeg(c.getSource(), "Deze wereld heeft het verhaal al.");
                    zeg(c.getSource(), "Bouwen... dit duurt even.");
                    return zeg(c.getSource(), Verhaal.bouwen(c.getSource().getServer()) ? "Klaar." : "Geen village gevonden.");
                })));
    }

    private static int zeg(CommandSourceStack s, String tekst) {
        s.sendSuccess(() -> Component.literal(tekst), false);
        return 1;
    }
}
