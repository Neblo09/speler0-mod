package nl.neblo09.rodeballon;

import java.util.function.Consumer;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;
import nl.neblo09.rodeballon.client.ClientSetup;

@Mod(BallonMod.MODID)
public final class BallonMod {
    public static final String MODID = "rodeballon";

    public static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(ForgeRegistries.SOUND_EVENTS, MODID);

    public static final RegistryObject<SoundEvent> KNAL = sound("knal"), LIEDJE = sound("liedje"), LIEDJE_VER = sound("liedje_ver"),
            GANG = sound("gang"), SCHREEUW = sound("schreeuw"), SNIK = sound("snik"), GIECHEL = sound("giechel"),
            SCHEUR = sound("scheur"), WEG = sound("weg");

    public static final RegistryObject<Block> BALLON_BLOK = BLOCKS.register("rode_ballon", () -> new BallonBlok(
            BlockBehaviour.Properties.of().setId(BLOCKS.key("rode_ballon")).instabreak().noOcclusion().noLootTable()
                    .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false).sound(BallonBlok.GELUID)));
    public static final RegistryObject<Item> BALLON_ITEM = ITEMS.register("rode_ballon", () -> new BlockItem(BALLON_BLOK.get(),
            new Item.Properties().setId(ITEMS.key("rode_ballon")).useBlockDescriptionPrefix()));

    public static final RegistryObject<EntityType<BallonVillager>> VILLAGER = ENTITIES.register("ballon_villager",
            () -> EntityType.Builder.of(BallonVillager::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.6F)
                    .clientTrackingRange(10).fireImmune().noSave().build(ENTITIES.key("ballon_villager")));
    public static final RegistryObject<EntityType<Stalker>> STALKER = ENTITIES.register("stalker",
            () -> EntityType.Builder.of(Stalker::new, MobCategory.MISC).sized(0.6F, 1.95F).eyeHeight(1.62F)
                    .clientTrackingRange(10).fireImmune().noSave().build(ENTITIES.key("stalker")));
    public static final RegistryObject<EntityType<Ballon>> BALLON = ENTITIES.register("ballon",
            () -> EntityType.Builder.of(Ballon::new, MobCategory.MISC).sized(0.8F, 2.3F)
                    .clientTrackingRange(10).fireImmune().noSave().build(ENTITIES.key("ballon")));

    private static RegistryObject<SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(MODID, name)));
    }

    public BallonMod(FMLJavaModLoadingContext context) {
        var bus = context.getModBusGroup();
        SOUNDS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        EntityAttributeCreationEvent.BUS.addListener(e -> {
            e.put(VILLAGER.get(), BallonVillager.attributes().build());
            e.put(STALKER.get(), Stalker.attributes().build());
            e.put(BALLON.get(), Ballon.attributes().build());
        });
        Consumer<BuildCreativeModeTabContentsEvent> tab = e -> {
            if (e.getTabKey() == CreativeModeTabs.FUNCTIONAL_BLOCKS) e.accept(BALLON_ITEM);
        };
        BuildCreativeModeTabContentsEvent.BUS.addListener(tab);
        if (FMLEnvironment.dist == Dist.CLIENT) ClientSetup.init();

        TickEvent.ServerTickEvent.Post.BUS.addListener(e -> Spel.tick(e.server()));
        Consumer<ServerStartedEvent> started = e -> Spel.laden(e.getServer());
        ServerStartedEvent.BUS.addListener(started);
        Consumer<ServerStoppingEvent> stopping = e -> Spel.afsluiten(e.getServer());
        ServerStoppingEvent.BUS.addListener(stopping);
        Consumer<RegisterCommandsEvent> commands = Opdrachten::register;
        RegisterCommandsEvent.BUS.addListener(commands);
        if (System.getProperty("rodeballon.test") != null) Zelftest.init();
    }
}
