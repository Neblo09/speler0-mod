package nl.neblo09.rodeballon;

import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import java.util.Comparator;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.RegisterCommandsEvent;

/** Handig voor je opname: /ballon ... (alleen met cheats aan). */
final class Opdrachten {
    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("ballon").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("huis").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Huis h = Huis.ALLE.values().stream().filter(x -> !x.gebruikt)
                            .min(Comparator.comparingDouble(x -> x.deur.o().distSqr(p.blockPosition()))).orElse(null);
                    if (h == null) return zeg(c.getSource(), "Nog geen huisje. Loop eerst een village in (/locate structure #minecraft:village).");
                    Vec3 at = h.deur.vec(-6, 0, 0);
                    p.teleportTo(at.x, at.y + 1, at.z);
                    return zeg(c.getSource(), "Het huisje staat op " + h.deur.o().toShortString());
                }))
                .then(Commands.literal("tijd").then(Commands.argument("minuut", DoubleArgumentType.doubleArg(0, 60)).executes(c -> {
                    if (Spel.fase != Spel.DORP) return zeg(c.getSource(), "Dit werkt pas als je uit de gang bent.");
                    double m = DoubleArgumentType.getDouble(c, "minuut");
                    Spel.ticks = (int) (m * Spel.MINUUT);
                    Spel.dorp.naarMinuut(m);
                    return zeg(c.getSource(), "Het is nu minuut " + m + ", niveau " + Spel.niveau() + " van 5.");
                })))
                .then(Commands.literal("doe").then(Commands.argument("wat", StringArgumentType.word())
                        .suggests((c, b) -> SharedSuggestionProvider.suggest(Eng.NAMEN, b)).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            boolean ok = Spel.fase == Spel.DORP && Spel.dorp.eng.doe(StringArgumentType.getString(c, "wat"), p.level(), p);
                            return zeg(c.getSource(), ok ? "Gedaan." : "Dat kan hier nu niet.");
                        })))
                .then(Commands.literal("geef").executes(c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    for (int i = 0; i < 3; i++) p.getInventory().add(Dorp.ding(i));
                    if (Spel.dorp != null) Spel.dorp.gevonden = 3;
                    return zeg(c.getSource(), "Zet ze naast elkaar.");
                }))
                .then(Commands.literal("status").executes(c -> zeg(c.getSource(), "Fase " + new String[] {"wacht op huisje", "gang", "village", "einde"}[Spel.fase]
                        + ", minuut " + String.format("%.1f", Spel.minuut()) + ", niveau " + Spel.niveau()
                        + (Spel.dorp != null ? ", gevonden " + Spel.dorp.gevonden + "/3, kistjes " + Spel.dorp.kistjes.stream().map(b -> "(" + b.toShortString() + ")").toList() : ""))))
                .then(Commands.literal("stop").executes(c -> {
                    if (Spel.huis != null) Spel.huis.gebruikt = false;
                    Spel.stop(c.getSource().getServer());
                    return zeg(c.getSource(), "Gestopt. Het huisje werkt weer.");
                })));
    }

    private static int zeg(CommandSourceStack s, String text) {
        s.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
