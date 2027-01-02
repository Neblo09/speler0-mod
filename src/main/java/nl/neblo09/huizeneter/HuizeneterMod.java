package nl.neblo09.huizeneter;

import java.util.function.Consumer;
import java.util.function.Predicate;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.ServerChatEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import nl.neblo09.huizeneter.client.ClientDingen;

@Mod(HuizeneterMod.MODID)
public final class HuizeneterMod {
    public static final String MODID = "huizeneter";
    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);

    public static final RegistryObject<SoundEvent> STAP = geluid("stap"), LOSRUKKEN = geluid("losrukken"), INSLAG = geluid("inslag"), KAUWEN = geluid("kauwen"),
            BRUL = geluid("brul"), ADEM = geluid("adem"), NEK = geluid("nek"), SUIS = geluid("suis"), DREUN = geluid("dreun"), GIL_VER = geluid("gil_ver"), HART = geluid("hart");

    public static final RegistryObject<Block> BLOED = BLOCKS.register("bloed", () -> new Bloed(BlockBehaviour.Properties.of().setId(BLOCKS.key("bloed"))
            .noCollision().noOcclusion().instabreak().noLootTable().lightLevel(s -> 5)));

    public static final RegistryObject<EntityType<Eter>> ETER = ENTITIES.register("eter", () -> EntityType.Builder.of(Eter::new, MobCategory.MISC)
            .sized(7F, 22F).eyeHeight(19F).clientTrackingRange(16).updateInterval(1).fireImmune().noSave().build(ENTITIES.key("eter")));
    public static final RegistryObject<EntityType<Arm>> ARM = ENTITIES.register("arm", () -> EntityType.Builder.of(Arm::new, MobCategory.MISC)
            .sized(6F, 12F).eyeHeight(8F).clientTrackingRange(16).updateInterval(1).fireImmune().noSave().build(ENTITIES.key("arm")));
    public static final RegistryObject<EntityType<Drager>> DRAGER = ENTITIES.register("drager", () -> EntityType.Builder.<Drager>of(Drager::new, MobCategory.MISC)
            .sized(0.01F, 0.01F).passengerAttachments(0F).clientTrackingRange(16).updateInterval(1).fireImmune().noSave().build(ENTITIES.key("drager")));
    public static final RegistryObject<EntityType<Dode>> DODE = ENTITIES.register("dode", () -> EntityType.Builder.of(Dode::new, MobCategory.MISC)
            .sized(1.2F, 0.4F).clientTrackingRange(8).fireImmune().build(ENTITIES.key("dode")));

    static Identifier id(String naam) { return Identifier.fromNamespaceAndPath(MODID, naam); }
    private static RegistryObject<SoundEvent> geluid(String naam) { return SOUNDS.register(naam, () -> SoundEvent.createVariableRangeEvent(id(naam))); }

    public HuizeneterMod(FMLJavaModLoadingContext context) {
        var bus = context.getModBusGroup();
        SOUNDS.register(bus);
        BLOCKS.register(bus);
        ENTITIES.register(bus);
        EntityAttributeCreationEvent.BUS.addListener(e -> {
            e.put(ETER.get(), Eter.attributes().build());
            e.put(ARM.get(), Eter.attributes().build());
            e.put(DODE.get(), Eter.attributes().build());
        });
        if (FMLEnvironment.dist == Dist.CLIENT) ClientDingen.init(bus);

        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> Verhaal.tick(e.server()));
        Consumer<ServerStartedEvent> start = e -> Verhaal.start(e.getServer());
        ServerStartedEvent.BUS.addListener(start);
        Consumer<ServerStoppingEvent> stop = e -> Verhaal.opslaan(e.getServer());
        ServerStoppingEvent.BUS.addListener(stop);
        Consumer<RegisterCommandsEvent> commandos = Commandos::register;
        RegisterCommandsEvent.BUS.addListener(commandos);
        Consumer<ServerChatEvent> chat = e -> Verhaal.gezegd(e.getPlayer(), e.getRawText());
        ServerChatEvent.BUS.addListener(chat);
        Consumer<PlayerInteractEvent.RightClickBlock> klik = Verhaal::klik;
        PlayerInteractEvent.RightClickBlock.BUS.addListener(klik);
        Consumer<BlockEvent.EntityPlaceEvent> bouw = Verhaal::geplaatst;
        BlockEvent.EntityPlaceEvent.BUS.addListener(bouw);
        Predicate<net.minecraftforge.event.entity.EntityJoinLevelEvent> erin = Verhaal::magNiet; // true = houd tegen
        net.minecraftforge.event.entity.EntityJoinLevelEvent.BUS.addListener(erin);
        if (Proef.AAN) Proef.init();
    }
}
