package nl.neblo09.poedie;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;

/** De tijdlijn en alles wat de wereld doet. Je bouwwerken gaan niet kapot. */
final class Horror {
    static final String[] NAMES = {"stalk", "achter", "boom", "geluid", "torch", "glitch", "bord", "papier", "chat",
            "dubbel", "deur", "dieren", "voetstappen", "nacht", "eigenchat", "einde"};
    static final int END_MINUTE = 35;

    private static UUID victim;
    private static int ticks;
    private static int timer;
    private static int sighting;
    private static boolean ended;
    private static final List<String> recent = new ArrayList<>();
    private static final double[] SIGHTINGS = {5, 13, 21, 29};

    // glitchende cobblestone
    private static int glitchTicks;
    private static ItemStack glitched;
    // dieren die staren
    private static int stareTicks;

    static void start(ServerPlayer p) {
        stop(p.level().getServer());
        Texts.load();
        victim = p.getUUID();
        ticks = 0;
        timer = 20 * 100;
        sighting = 0;
        ended = false;
        recent.clear();
    }

    static void stop(MinecraftServer server) {
        unglitch();
        victim = null;
        stareTicks = 0;
        for (ServerLevel level : server.getAllLevels()) {
            List<Ding> found = new ArrayList<>();
            for (var e : level.getAllEntities()) if (e instanceof Ding d) found.add(d);
            found.forEach(Ding::discard);
        }
    }

    static boolean skipTo(int minutes) {
        if (victim == null) return false;
        ticks = minutes * 1200;
        ended = false;
        sighting = 0;
        while (sighting < SIGHTINGS.length && SIGHTINGS[sighting] < minutes) sighting++;
        timer = 100;
        return true;
    }

    private static ServerPlayer player(MinecraftServer server) {
        return victim == null ? null : server.getPlayerList().getPlayer(victim);
    }

    static boolean doNow(MinecraftServer server, String name) {
        ServerPlayer p = player(server);
        return p != null && run(name, p);
    }

    static void tick(MinecraftServer server) {
        ServerPlayer p = player(server);
        if (p == null || !p.isAlive()) return;
        try {
            ticks++;
            if (glitchTicks > 0 && --glitchTicks == 0) unglitch();
            if (stareTicks > 0) {
                stareTicks--;
                for (Animal a : p.level().getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(24))) {
                    a.getNavigation().stop();
                    a.getLookControl().setLookAt(p, 90F, 90F);
                }
            }
            if (ended) return;
            double minute = ticks / 1200.0;
            if (minute >= END_MINUTE) {
                run("einde", p);
                return;
            }
            if (sighting < SIGHTINGS.length && minute >= SIGHTINGS[sighting]) {
                if (run(sighting == 2 ? "achter" : "stalk", p)) sighting++;
                else ticks -= 100; // geen goede plek, zo nog eens
                return;
            }
            if (--timer > 0) return;
            // hoe later, hoe vaker en hoe persoonlijker
            String[] pool = minute < 5 ? new String[] {"geluid", "voetstappen", "torch", "boom"}
                    : minute < 13 ? new String[] {"geluid", "voetstappen", "torch", "boom", "glitch", "deur", "bord", "dieren"}
                    : minute < 23 ? new String[] {"boom", "glitch", "torch", "bord", "papier", "chat", "deur", "dieren", "nacht"}
                    : new String[] {"boom", "glitch", "bord", "papier", "chat", "dubbel", "eigenchat", "dieren", "nacht", "geluid"};
            for (int i = 0; i < 10; i++) {
                String pick = pool[p.getRandom().nextInt(pool.length)];
                if (recent.contains(pick) && i < 8) continue;
                if (!run(pick, p)) continue;
                recent.add(pick);
                if (recent.size() > 3) recent.remove(0);
                break;
            }
            int base = minute < 5 ? 80 : minute < 13 ? 55 : minute < 23 ? 40 : 25;
            timer = 20 * (base + p.getRandom().nextInt(30));
        } catch (RuntimeException e) { // nooit crashen tijdens de prank
            com.mojang.logging.LogUtils.getLogger().error("poedie", e);
            timer = 200;
        }
    }

    /** Geluid dat alleen je vriend hoort. */
    static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        Holder<SoundEvent> holder = BuiltInRegistries.SOUND_EVENT.wrapAsHolder(sound);
        p.connection.send(new ClientboundSoundPacket(holder, SoundSource.AMBIENT, p.getX(), p.getY(), p.getZ(),
                volume, pitch, p.getRandom().nextLong()));
    }

    static boolean run(String name, ServerPlayer p) {
        ServerLevel level = p.level();
        var random = p.getRandom();
        return switch (name) {
            case "stalk" -> appear(p, Ding.STALK, new double[] {70, -70, 100, -100, 130, -130, 30, -30}, 30);
            case "achter" -> appear(p, Ding.BEHIND, new double[] {180, 160, -160}, 3);
            case "einde" -> {
                double[] front = {0, 30, -30, 90, -90, 180};
                if (!appear(p, Ding.ATTACK, front, 9) && !appear(p, Ding.ATTACK, front, 4)) yield false;
                ended = true;
                command(level, "time set midnight");
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 2F, 0.5F);
                chat(p, Texts.next("EINDE"));
                yield true;
            }
            case "boom" -> removeTree(p);
            case "geluid" -> {
                sound(p, SoundEvents.ENDERMAN_SCREAM, 0.6F, 0.1F);
                sound(p, SoundEvents.ELDER_GUARDIAN_HURT, 0.5F, 2F);
                sound(p, SoundEvents.GLASS_BREAK, 0.7F, 0.1F);
                yield true;
            }
            case "voetstappen" -> {
                sound(p, SoundEvents.GRASS_STEP, 1F, 0.6F);
                sound(p, SoundEvents.PLAYER_BREATH, 1F, 0.5F);
                sound(p, SoundEvents.WOOD_STEP, 1F, 0.7F);
                yield true;
            }
            case "torch" -> {
                boolean any = false;
                for (int i = 0; i < 4; i++) {
                    BlockPos at = Spots.around(p, 110 + random.nextInt(140), 4 + i * 2);
                    if (at != null && level.getBlockState(at).isAir()) {
                        level.setBlockAndUpdate(at, Blocks.REDSTONE_TORCH.defaultBlockState());
                        any = true;
                    }
                }
                yield any;
            }
            case "glitch" -> glitch(p);
            case "bord" -> {
                BlockPos at = Spots.around(p, random.nextInt(40) - 20, 9);
                if (at == null || !level.getBlockState(at).isAir()) yield false;
                level.setBlockAndUpdate(at, Blocks.OAK_SIGN.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.StandingSignBlock.ROTATION,
                                Math.floorMod(Math.round(p.getYRot() / 22.5F) + 8, 16)));
                if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
                    String[] lines = Texts.next("BORD").split("\\|");
                    List<Component> text = new ArrayList<>();
                    for (int i = 0; i < 4; i++) text.add(Component.literal(i < lines.length ? lines[i].trim() : ""));
                    sign.setText(new net.minecraft.world.level.block.entity.SignText(text, text,
                            net.minecraft.world.item.DyeColor.BLACK, false), net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
                }
                yield true;
            }
            case "papier" -> {
                ItemStack paper = new ItemStack(Items.PAPER);
                paper.set(DataComponents.CUSTOM_NAME, Component.literal(Texts.next("PAPIER")));
                if (!p.getInventory().add(paper)) yield false;
                sound(p, SoundEvents.ITEM_PICKUP, 0.3F, 0.5F);
                yield true;
            }
            case "chat" -> {
                chat(p, Texts.next("CHAT"));
                yield true;
            }
            case "eigenchat" -> { // een bericht "van hemzelf"
                p.sendSystemMessage(Component.literal("<" + p.getGameProfile().name() + "> help, ik ben niet degene die nu speelt"));
                yield true;
            }
            case "dubbel" -> {
                p.sendSystemMessage(Component.literal(p.getGameProfile().name() + " joined the game").withStyle(ChatFormatting.YELLOW));
                yield true;
            }
            case "deur" -> openDoor(p);
            case "dieren" -> {
                if (level.getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(24)).isEmpty()) yield false;
                stareTicks = 20 * 8;
                yield true;
            }
            case "nacht" -> {
                command(level, "time set midnight");
                sound(p, SoundEvents.BELL_BLOCK, 1F, 0.3F);
                yield true;
            }
            default -> false;
        };
    }

    private static boolean appear(ServerPlayer p, int mode, double[] angles, double distance) {
        ServerLevel level = p.level();
        if (!level.getEntitiesOfClass(Ding.class, p.getBoundingBox().inflate(80)).isEmpty()) return false;
        for (double angle : angles) {
            BlockPos at = Spots.around(p, angle, distance);
            if (at == null) continue;
            Ding ding = PoedieMod.DING.get().create(level, EntitySpawnReason.EVENT);
            if (ding == null) return false;
            ding.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
            ding.setup(p, mode);
            // "van ver af" betekent dat hij je ook echt kan zien
            if (mode == Ding.STALK && !p.hasLineOfSight(ding)) continue;
            level.addFreshEntity(ding);
            return true;
        }
        return false;
    }

    static void afterEnd(ServerPlayer p) {
        chat(p, "tot de volgende keer");
        BlockPos at = Spots.around(p, 0, 3);
        if (at != null && p.level().getBlockState(at).isAir()) run("bord", p);
    }

    private static void chat(ServerPlayer p, String text) {
        p.sendSystemMessage(Component.literal("<???> " + text));
    }

    private static void command(ServerLevel level, String command) {
        var server = level.getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withSuppressedOutput(), command);
    }

    /** Alleen echte bomen (natuurlijke bladeren), niet te dichtbij. */
    private static boolean removeTree(ServerPlayer p) {
        ServerLevel level = p.level();
        BlockPos home = p.blockPosition();
        List<BlockPos> trunks = new ArrayList<>();
        for (BlockPos b : BlockPos.betweenClosed(home.offset(-20, -4, -20), home.offset(20, 6, 20))) {
            if (b.distSqr(home) > 36 && level.getBlockState(b).is(BlockTags.LOGS) && level.getBlockState(b.below()).is(BlockTags.DIRT)
                    && natural(level, b)) trunks.add(b.immutable());
        }
        if (trunks.isEmpty()) return false;
        BlockPos base = trunks.get(p.getRandom().nextInt(trunks.size()));
        for (BlockPos b : BlockPos.betweenClosed(base.offset(-2, 0, -2), base.offset(2, 10, 2))) {
            BlockState s = level.getBlockState(b);
            boolean leaf = s.is(BlockTags.LEAVES) && s.hasProperty(LeavesBlock.PERSISTENT) && !s.getValue(LeavesBlock.PERSISTENT);
            boolean trunk = s.is(BlockTags.LOGS) && b.getX() == base.getX() && b.getZ() == base.getZ();
            if (leaf || trunk) level.setBlock(b, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return true;
    }

    private static boolean natural(ServerLevel level, BlockPos trunk) {
        for (int y = 2; y < 9; y++) {
            BlockState s = level.getBlockState(trunk.above(y));
            if (s.is(BlockTags.LEAVES) && s.hasProperty(LeavesBlock.PERSISTENT) && !s.getValue(LeavesBlock.PERSISTENT)) return true;
        }
        return false;
    }

    /** Zijn cobblestone krijgt een paar seconden een onleesbare naam. Er raakt niks kwijt. */
    private static boolean glitch(ServerPlayer p) {
        if (glitched != null) return false;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.is(Items.COBBLESTONE) || stack.has(DataComponents.CUSTOM_NAME)) continue;
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("IK ZIE JE").withStyle(ChatFormatting.OBFUSCATED, ChatFormatting.RED));
            glitched = stack;
            glitchTicks = 20 * 6;
            sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.8F, 0.1F);
            // als er een lege plek is, verspringt de stapel ook
            int free = inv.getFreeSlot();
            if (free >= 0) {
                inv.setItem(i, ItemStack.EMPTY);
                inv.setItem(free, stack);
            }
            return true;
        }
        return false;
    }

    private static void unglitch() {
        if (glitched != null) glitched.remove(DataComponents.CUSTOM_NAME);
        glitched = null;
        glitchTicks = 0;
    }

    private static boolean openDoor(ServerPlayer p) {
        ServerLevel level = p.level();
        BlockPos home = p.blockPosition();
        for (BlockPos d : BlockPos.betweenClosed(home.offset(-10, -2, -10), home.offset(10, 2, 10))) {
            BlockState s = level.getBlockState(d);
            if (s.is(BlockTags.DOORS) && s.getBlock() instanceof DoorBlock door && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                door.setOpen(null, level, s, d.immutable(), !s.getValue(DoorBlock.OPEN));
                return true;
            }
        }
        return false;
    }
}
