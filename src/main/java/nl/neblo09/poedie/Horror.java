package nl.neblo09.poedie;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.List;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetHeldSlotPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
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
import net.minecraft.world.phys.Vec3;

/** De tijdlijn en alles wat de wereld doet. Je bouwwerken gaan niet kapot. */
final class Horror {
    static final String[] NAMES = {"stalk", "achter", "boom", "geluid", "torch", "glitch", "bord", "papier", "chat",
            "dubbel", "deur", "dieren", "voetstappen", "nacht", "eigenchat", "klop", "scherm", "donker", "kring",
            "graf", "dood", "muziek", "hond", "hand", "einde"};
    static final int END_MINUTE = 35;

    private static UUID main; // poedie: zijn skin en de persoonlijke teksten
    private static int ticks;
    private static int sighting;
    private static int turn;
    private static int retry;
    private static final double[] SIGHTINGS = {5, 13, 21, 29};
    private static final Map<UUID, State> states = new HashMap<>();
    private static final Set<UUID> excluded = new HashSet<>();

    /** Wat elke speler apart heeft. */
    private static final class State {
        int timer;
        int glitchTicks;
        int stareTicks;
        int musicTicks;
        int handTicks;
        int handSlot;
        boolean attacked;
        ItemStack glitched;
        ServerPlayer player;
        final List<String> recent = new ArrayList<>();

        State(int timer) {
            this.timer = timer;
        }
    }

    static void start(ServerPlayer p) {
        stop(p.level().getServer());
        Texts.load();
        main = p.getUUID();
        ticks = 0;
        sighting = 0;
        turn = 0;
        retry = 0;
        excluded.remove(main);
    }

    static void stop(MinecraftServer server) {
        states.values().forEach(s -> {
            unglitch(s);
            if (s.musicTicks > 0 && s.player != null) stopMusic(s.player);
            if (s.handTicks > 0 && s.player != null) hold(s.player, s.handSlot);
        });
        states.clear();
        main = null;
        for (ServerLevel level : server.getAllLevels()) {
            List<Ding> found = new ArrayList<>();
            for (var e : level.getAllEntities()) if (e instanceof Ding d) found.add(d);
            found.forEach(Ding::discard);
        }
    }

    /** true = deze speler doet nu niet meer mee, false = weer wel. */
    static boolean toggle(ServerPlayer p) {
        if (excluded.remove(p.getUUID())) return false;
        excluded.add(p.getUUID());
        State state = states.remove(p.getUUID());
        if (state != null) unglitch(state);
        return true;
    }

    static boolean skipTo(int minutes) {
        if (main == null) return false;
        ticks = minutes * 1200;
        sighting = 0;
        while (sighting < SIGHTINGS.length && SIGHTINGS[sighting] < minutes) sighting++;
        states.values().forEach(s -> {
            s.timer = 100;
            s.attacked = false;
        });
        return true;
    }

    private static State state(ServerPlayer p) {
        State state = states.computeIfAbsent(p.getUUID(), id -> new State(20 * 100 + p.getRandom().nextInt(400)));
        state.player = p;
        return state;
    }

    static boolean doNow(MinecraftServer server, String name, ServerPlayer who) {
        if (main == null) return false;
        ServerPlayer p = who != null ? who : server.getPlayerList().getPlayer(main);
        if (p == null) return false;
        if (name.equals("stalk") || name.equals("achter")) { // testen: oud monster eerst weg
            p.level().getEntitiesOfClass(Ding.class, p.getBoundingBox().inflate(80)).forEach(Ding::discard);
        }
        return run(name, p);
    }

    static void tick(MinecraftServer server) {
        if (main == null) return;
        List<ServerPlayer> targets = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            if (p.isAlive() && !p.isSpectator() && !excluded.contains(p.getUUID())) targets.add(p);
        }
        step(targets);
    }

    /** Eén tik van het verhaal voor alle spelers die meedoen. */
    static void step(List<ServerPlayer> targets) {
        if (targets.isEmpty()) return;
        try {
            ticks++;
            double minute = ticks / 1200.0;
            for (ServerPlayer p : targets) each(p, state(p), minute);
            // het monster blijft zeldzaam: per keer een glimp bij een andere speler
            // gemiste glimpen niet opstapelen
            while (sighting + 1 < SIGHTINGS.length && minute >= SIGHTINGS[sighting + 1]) sighting++;
            if (retry > 0) retry--;
            else if (minute < END_MINUTE && sighting < SIGHTINGS.length && minute >= SIGHTINGS[sighting]) {
                ServerPlayer p = targets.get(turn % targets.size());
                for (ServerPlayer t : targets) if (sighting == 0 && t.getUUID().equals(main)) p = t;
                turn++;
                if (run(sighting == 2 ? "achter" : "stalk", p)) sighting++;
                else retry = 100; // geen goede plek, zo nog eens; het verhaal loopt gewoon door
            }
        } catch (RuntimeException e) { // nooit crashen tijdens de prank
            com.mojang.logging.LogUtils.getLogger().error("poedie", e);
        }
    }

    private static void each(ServerPlayer p, State state, double minute) {
        if (state.glitchTicks > 0 && --state.glitchTicks == 0) unglitch(state);
        if (state.stareTicks > 0) {
            state.stareTicks--;
            for (Animal a : p.level().getEntitiesOfClass(Animal.class, p.getBoundingBox().inflate(24))) {
                a.getNavigation().stop();
                a.getLookControl().setLookAt(p, 90F, 90F);
            }
        }
        if (state.musicTicks > 0 && --state.musicTicks == 0) stopMusic(p);
        if (state.handTicks > 0) {
            state.handTicks--;
            if (state.handTicks == 0) hold(p, state.handSlot);
            else if (state.handTicks % 4 == 0) hold(p, p.getRandom().nextInt(9));
        }
        if (minute >= END_MINUTE) { // op het einde krijgt iedereen zijn eigen monster
            if (!state.attacked && ticks % 20 == 0) state.attacked = run("einde", p);
            return;
        }
        if (--state.timer > 0) return;
        // hoe later, hoe vaker en hoe persoonlijker
        String[] pool = minute < 5 ? new String[] {"geluid", "voetstappen", "torch", "boom", "hond"}
                : minute < 13 ? new String[] {"geluid", "voetstappen", "torch", "boom", "glitch", "deur", "bord", "dieren", "klop", "hond", "hand"}
                : minute < 23 ? new String[] {"boom", "glitch", "torch", "bord", "papier", "chat", "deur", "dieren", "nacht", "klop", "scherm", "donker", "muziek", "hand"}
                : new String[] {"boom", "glitch", "bord", "papier", "chat", "dubbel", "eigenchat", "dieren", "nacht", "geluid", "klop", "scherm", "donker", "muziek", "kring", "graf", "dood"};
        for (int i = 0; i < 10; i++) {
            String pick = pool[p.getRandom().nextInt(pool.length)];
            if (state.recent.contains(pick) && i < 8) continue;
            if (!run(pick, p)) continue;
            state.recent.add(pick);
            if (state.recent.size() > 3) state.recent.remove(0);
            break;
        }
        int base = minute < 5 ? 80 : minute < 13 ? 55 : minute < 23 ? 40 : 25;
        state.timer = 20 * (base + p.getRandom().nextInt(30));
    }

    /** Persoonlijke teksten zijn voor poedie, de rest krijgt algemene. */
    private static String text(ServerPlayer p, String kind, String other) {
        return p.getUUID().equals(main) ? Texts.next(kind) : other;
    }

    /** Geluid dat alleen je vriend hoort. */
    static void sound(ServerPlayer p, SoundEvent sound, float volume, float pitch) {
        Holder<SoundEvent> holder = Holder.direct(sound);
        p.connection.send(new ClientboundSoundPacket(holder, SoundSource.AMBIENT, p.getX(), p.getY(), p.getZ(),
                volume, pitch, p.getRandom().nextLong()));
    }

    static boolean run(String name, ServerPlayer p) {
        ServerLevel level = p.level();
        var random = p.getRandom();
        return switch (name) {
            case "stalk" -> appear(p, Ding.STALK, new double[] {70, -70, 100, -100, 130, -130, 30, -30}, 30)
                    || appear(p, Ding.STALK, new double[] {180, 70, -70, 30, -30, 0}, 18);
            case "achter" -> appear(p, Ding.BEHIND, new double[] {180, 160, -160, 135, -135}, 3)
                    || appear(p, Ding.BEHIND, new double[] {180, 150, -150, 90, -90}, 2)
                    || appear(p, Ding.BEHIND, new double[] {180, 150, -150}, 5);
            case "einde" -> {
                double[] front = {0, 30, -30, 90, -90, 180};
                if (!appear(p, Ding.ATTACK, front, 9) && !appear(p, Ding.ATTACK, front, 4)) yield false;
                command(level, "time set midnight");
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                sound(p, SoundEvents.LIGHTNING_BOLT_THUNDER, 2F, 0.5F);
                chat(p, text(p, "EINDE", "en jou ken ik nu ook, " + p.getGameProfile().name() + "..."));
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
            case "glitch" -> glitch(p, state(p));
            case "bord" -> {
                BlockPos at = Spots.around(p, random.nextInt(40) - 20, 9);
                yield at != null && sign(p, at, text(p, "BORD", "ik zie|jou ook").split("\\|"));
            }
            case "papier" -> {
                ItemStack paper = new ItemStack(Items.PAPER);
                paper.set(DataComponents.CUSTOM_NAME, Component.literal(text(p, "PAPIER", "jij bent ook gezien")));
                if (!p.getInventory().add(paper)) yield false;
                sound(p, SoundEvents.ITEM_PICKUP, 0.3F, 0.5F);
                yield true;
            }
            case "chat" -> {
                chat(p, text(p, "CHAT", "dacht je dat ik alleen hem zag?"));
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
                state(p).stareTicks = 20 * 8;
                yield true;
            }
            case "nacht" -> {
                command(level, "time set midnight");
                sound(p, SoundEvents.BELL_BLOCK, 1F, 0.3F);
                yield true;
            }
            case "klop" -> knock(p);
            case "scherm" -> {
                p.connection.send(new ClientboundSetTitlesAnimationPacket(0, 30, 10));
                p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(text(p, "SCHERM", "kijk achter je"))
                        .withStyle(ChatFormatting.DARK_RED)));
                sound(p, SoundEvents.WARDEN_HEARTBEAT, 2F, 0.7F);
                yield true;
            }
            case "donker" -> {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 140, 0, false, false));
                sound(p, SoundEvents.WARDEN_HEARTBEAT, 2F, 1F);
                sound(p, SoundEvents.PLAYER_BREATH, 1F, 0.3F);
                yield true;
            }
            case "kring" -> { // ineens een kring van torches om hem heen
                boolean any = false;
                for (int angle = 0; angle < 360; angle += 45) {
                    BlockPos at = Spots.around(p, angle, 3.5);
                    if (at != null && level.getBlockState(at).isAir()) {
                        level.setBlockAndUpdate(at, Blocks.REDSTONE_TORCH.defaultBlockState());
                        any = true;
                    }
                }
                if (any) sound(p, SoundEvents.BELL_BLOCK, 1F, 0.2F);
                yield any;
            }
            case "graf" -> {
                BlockPos at = Spots.around(p, random.nextInt(40) - 20, 6);
                if (at == null || !sign(p, at, new String[] {"hier ligt", p.getGameProfile().name(), "", "hij keek om"})) yield false;
                level.setBlockAndUpdate(at.below(), Blocks.COARSE_DIRT.defaultBlockState());
                yield true;
            }
            case "dood" -> {
                String who = p.getGameProfile().name();
                p.sendSystemMessage(Component.literal(who + " was slain by " + who));
                sound(p, SoundEvents.PLAYER_DEATH, 1F, 0.5F);
                yield true;
            }
            case "muziek" -> {
                sound(p, named("music_disc.11"), 1F, 0.7F);
                state(p).musicTicks = 20 * 12;
                yield true;
            }
            case "hond" -> {
                sound(p, named("entity.wolf.growl"), 1F, 0.6F);
                sound(p, named("entity.wolf.whine"), 1F, 0.7F);
                yield true;
            }
            case "hand" -> { // iets anders heeft zijn muiswiel vast
                State state = state(p);
                if (state.handTicks > 0) yield false;
                state.handSlot = p.getInventory().getSelectedSlot();
                state.handTicks = 40;
                sound(p, SoundEvents.ENDERMAN_TELEPORT, 0.3F, 0.1F);
                yield true;
            }
            default -> false;
        };
    }

    private static boolean appear(ServerPlayer p, int mode, double[] angles, double distance) {
        ServerLevel level = p.level();
        // bij de aanval mag er een monster per speler zijn
        if (mode != Ding.ATTACK && !level.getEntitiesOfClass(Ding.class, p.getBoundingBox().inflate(80)).isEmpty()) return false;
        for (double angle : angles) {
            BlockPos at = Spots.around(p, angle, distance);
            if (at == null) continue;
            Ding ding = PoedieMod.DING.get().create(level, EntitySpawnReason.EVENT);
            if (ding == null) return false;
            ding.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
            ServerPlayer skin = main == null ? null : level.getServer().getPlayerList().getPlayer(main);
            ding.setup(p, skin == null ? p : skin, mode);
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

    /** Cobblestone krijgt een paar seconden een onleesbare naam. Er raakt niks kwijt. */
    private static boolean glitch(ServerPlayer p, State state) {
        if (state.glitched != null) return false;
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (!stack.is(Items.COBBLESTONE) || stack.has(DataComponents.CUSTOM_NAME)) continue;
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("IK ZIE JE").withStyle(ChatFormatting.OBFUSCATED, ChatFormatting.RED));
            state.glitched = stack;
            state.glitchTicks = 20 * 6;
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

    private static void unglitch(State state) {
        if (state.glitched != null) state.glitched.remove(DataComponents.CUSTOM_NAME);
        state.glitched = null;
        state.glitchTicks = 0;
    }

    private static boolean sign(ServerPlayer p, BlockPos at, String[] lines) {
        ServerLevel level = p.level();
        if (!level.getBlockState(at).isAir()) return false;
        level.setBlockAndUpdate(at, Blocks.OAK_SIGN.defaultBlockState()
                .setValue(net.minecraft.world.level.block.StandingSignBlock.ROTATION,
                        Math.floorMod(Math.round(p.getYRot() / 22.5F) + 8, 16)));
        if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
            List<Component> text = new ArrayList<>();
            for (int i = 0; i < 4; i++) text.add(Component.literal(i < lines.length ? lines[i].trim() : ""));
            sign.setText(new net.minecraft.world.level.block.entity.SignText(text, text,
                    net.minecraft.world.item.DyeColor.BLACK, false), net.minecraft.world.level.block.entity.SignTextSlot.FRONT);
        }
        return true;
    }

    private static SoundEvent named(String id) {
        return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
    }

    private static void sound(ServerPlayer p, SoundEvent sound, BlockPos at, float volume, float pitch) {
        p.connection.send(new ClientboundSoundPacket(Holder.direct(sound), SoundSource.AMBIENT,
                at.getX() + 0.5, at.getY(), at.getZ() + 0.5, volume, pitch, p.getRandom().nextLong()));
    }

    private static void stopMusic(ServerPlayer p) {
        p.connection.send(new ClientboundStopSoundPacket(Identifier.withDefaultNamespace("music_disc.11"), null));
    }

    private static void hold(ServerPlayer p, int slot) {
        p.getInventory().setSelectedSlot(slot);
        p.connection.send(new ClientboundSetHeldSlotPacket(slot));
    }

    /** Gebonk op de dichtstbijzijnde deur, anders vlak achter hem. */
    private static boolean knock(ServerPlayer p) {
        BlockPos home = p.blockPosition();
        BlockPos where = null;
        for (BlockPos d : BlockPos.betweenClosed(home.offset(-12, -2, -12), home.offset(12, 2, 12))) {
            if (p.level().getBlockState(d).is(BlockTags.DOORS)) {
                where = d.immutable();
                break;
            }
        }
        if (where == null) {
            Vec3 back = p.position().subtract(Vec3.directionFromRotation(0F, p.getYRot()).scale(3));
            where = BlockPos.containing(back);
        }
        sound(p, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, where, 1F, 0.6F);
        sound(p, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, where, 0.8F, 0.5F);
        return true;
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
