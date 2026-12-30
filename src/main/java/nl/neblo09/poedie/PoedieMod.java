package nl.neblo09.poedie;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import nl.neblo09.poedie.client.ClientSetup;

@Mod(PoedieMod.MODID)
public final class PoedieMod {
    public static final String MODID = "poedie";
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    public static final RegistryObject<EntityType<Ding>> DING = ENTITIES.register("ding",
            () -> EntityType.Builder.of(Ding::new, MobCategory.MISC)
                    .sized(0.6F, 2.7F).eyeHeight(2.45F).clientTrackingRange(10).fireImmune().noSave()
                    .build(ENTITIES.key("ding")));

    public PoedieMod(FMLJavaModLoadingContext context) {
        ENTITIES.register(context.getModBusGroup());
        EntityAttributeCreationEvent.BUS.addListener(e -> e.put(DING.get(), Ding.createAttributes().build()));
        if (FMLEnvironment.dist == Dist.CLIENT) ClientSetup.init();
        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> Horror.tick(e.server()));
        java.util.function.Consumer<RegisterCommandsEvent> commands = e -> e.getDispatcher().register(
                Commands.literal("poedie")
                        .requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                        .then(Commands.literal("start").then(Commands.argument("speler", EntityArgument.player()).executes(c -> {
                            Horror.start(EntityArgument.getPlayer(c, "speler"));
                            return say(c.getSource(), "Gestart voor alle spelers. Het monster komt voor het eerst op minuut 5.");
                        })))
                        .then(Commands.literal("stop").executes(c -> {
                            Horror.stop(c.getSource().getServer());
                            return say(c.getSource(), "Gestopt.");
                        }))
                        .then(Commands.literal("tijd").then(Commands.argument("minuten", IntegerArgumentType.integer(0, 60)).executes(c -> {
                            boolean ok = Horror.skipTo(IntegerArgumentType.getInteger(c, "minuten"));
                            return say(c.getSource(), ok ? "Tijd aangepast." : "Start eerst met /poedie start <naam>.");
                        })))
                        .then(Commands.literal("niet").then(Commands.argument("speler", EntityArgument.player()).executes(c -> {
                            boolean out = Horror.toggle(EntityArgument.getPlayer(c, "speler"));
                            return say(c.getSource(), out ? "Die speler doet niet meer mee." : "Die speler doet weer mee.");
                        })))
                        .then(Commands.literal("doe").then(Commands.argument("wat", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Horror.NAMES, b))
                                .executes(c -> say(c.getSource(), Horror.doNow(c.getSource().getServer(),
                                        StringArgumentType.getString(c, "wat"), null) ? "Gedaan." : "Dat kan nu niet (geen plek of niet van toepassing)."))
                                .then(Commands.argument("speler", EntityArgument.player())
                                        .executes(c -> say(c.getSource(), Horror.doNow(c.getSource().getServer(),
                                                StringArgumentType.getString(c, "wat"), EntityArgument.getPlayer(c, "speler"))
                                                ? "Gedaan." : "Dat kan nu niet."))))));
        RegisterCommandsEvent.BUS.addListener(commands);
        SelfTest.register();
    }

    /** Alleen jij ziet dit, je vriend niet. */
    private static int say(CommandSourceStack source, String text) {
        source.sendSuccess(() -> Component.literal(text), false);
        return 1;
    }
}
