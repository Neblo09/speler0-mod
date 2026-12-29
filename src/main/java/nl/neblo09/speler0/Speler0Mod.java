package nl.neblo09.speler0;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import nl.neblo09.speler0.client.ClientSetup;

@Mod(Speler0Mod.MODID)
public final class Speler0Mod {
    public static final String MODID = "speler0";

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

    public static final RegistryObject<EntityType<PlayerZero>> PLAYER_ZERO = ENTITIES.register("player0",
            () -> EntityType.Builder.of(PlayerZero::new, MobCategory.MISC)
                    .sized(0.6F, 1.8F)
                    .eyeHeight(1.62F)
                    .clientTrackingRange(10)
                    .fireImmune()
                    .build(ENTITIES.key("player0")));

    public Speler0Mod(FMLJavaModLoadingContext context) {
        var modBus = context.getModBusGroup();
        ENTITIES.register(modBus);
        EntityAttributeCreationEvent.BUS.addListener(e -> e.put(PLAYER_ZERO.get(), PlayerZero.createAttributes().build()));
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientSetup.init();
        }

        java.util.function.Consumer<BlockEvent.EntityPlaceEvent> place = Summoning::onPlace;
        BlockEvent.EntityPlaceEvent.BUS.addListener(place);
        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> {
            Summoning.tick(e.server());
            Chaos.tick();
        });
        java.util.function.Consumer<net.minecraftforge.event.server.ServerStoppingEvent> stopping = e -> Chaos.stop();
        net.minecraftforge.event.server.ServerStoppingEvent.BUS.addListener(stopping);
        java.util.function.Consumer<ServerChatEvent> chat = e -> PlayerZero.heard(e.getPlayer(), e.getRawText());
        ServerChatEvent.BUS.addListener(chat);
        java.util.function.Consumer<RegisterCommandsEvent> commands = e -> e.getDispatcher().register(
                Commands.literal("player0")
                        .then(Commands.literal("weg").executes(c -> {
                            Summoning.remove(c.getSource().getServer());
                            return 1;
                        }))
                        .then(Commands.literal("doe").then(Commands.argument("wat", StringArgumentType.word())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(
                                        (Scary.NAMES_LIST + " einde").split(" "), b))
                                .executes(c -> {
                                    PlayerZero zero = Summoning.find(c.getSource().getServer());
                                    boolean ok = zero != null && zero.doNow(StringArgumentType.getString(c, "wat"));
                                    if (!ok) c.getSource().sendFailure(Component.literal("Dat kan nu niet (geen raam/deur, of hij mag nog niet spelen)."));
                                    return ok ? 1 : 0;
                                })))
                        .then(Commands.literal("tijd").then(Commands.argument("minuten", IntegerArgumentType.integer(0, 60)).executes(c -> {
                            PlayerZero zero = Summoning.find(c.getSource().getServer());
                            if (zero == null) return 0;
                            zero.skipTo(IntegerArgumentType.getInteger(c, "minuten"));
                            return 1;
                        }))));
        RegisterCommandsEvent.BUS.addListener(commands);
        if (System.getProperty("speler0.test") != null) {
            java.util.function.Consumer<RegisterCommandsEvent> test = e -> e.getDispatcher().register(
                    Commands.literal("player0test").executes(c -> {
                        ServerLevel level = c.getSource().getServer().overworld();
                        PlayerZero zero = Summoning.find(c.getSource().getServer());
                        var server = c.getSource().getServer();
                        var profile = new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "zelftest");
                        var fake = new net.minecraft.server.level.ServerPlayer(server, level, profile,
                                net.minecraft.server.level.ClientInformation.createDefault());
                        new net.minecraft.server.network.ServerGamePacketListenerImpl(server,
                                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND), fake,
                                net.minecraft.server.network.CommonListenerCookie.createInitial(profile, false));
                        fake.snapTo(zero.getX() + 3, zero.getY(), zero.getZ(), 0F, 0F);
                        String result = zero.selfTest(level, fake);
                        com.mojang.logging.LogUtils.getLogger().info("ZELFTEST {}", result);
                        return 1;
                    }));
            RegisterCommandsEvent.BUS.addListener(test);
        }
    }
}
