package nl.neblo09.speler0;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** De enge dingen. Ze breken nooit iets van jouw bouwwerk. */
final class Scary {
    abstract static class Act extends Tasks.Task {
        @Override
        void stop(PlayerZero me, ServerLevel level) {
            me.setInvisible(false);
            me.hold(ItemStack.EMPTY);
        }
    }

    static final String[] NAMES = {"raam", "deur", "wegrennen", "torch", "diamant", "staren", "bord", "nepweg", "bed", "slaan",
            "achterje", "geluiden", "nadoen", "kist", "sluipen", "graf", "jenaam"};

    static final String NAMES_LIST = String.join(" ", NAMES);

    static Act create(String name, PlayerZero me, ServerLevel level, ServerPlayer p, int phase) {
        return switch (name) {
            case "raam" -> window(me, level, p, phase);
            case "deur" -> door(level, p, phase);
            case "wegrennen" -> new RunAway();
            case "torch" -> new Torches(phase);
            case "diamant" -> new BurnDiamonds();
            case "staren" -> stare(me, level, p);
            case "bord" -> new Sign(phase);
            case "nepweg" -> new FakeLeave();
            case "bed" -> p.isSleeping() ? new Bed(phase) : null;
            case "slaan" -> new Poke();
            case "achterje" -> new Behind();
            case "geluiden" -> new Noises();
            case "nadoen" -> new Mimic();
            case "kist" -> new Gift();
            case "sluipen" -> new Creep();
            case "graf" -> new Grave();
            case "jenaam" -> new YourName();
            default -> null;
        };
    }

    static boolean looksAt(ServerPlayer p, PlayerZero me) {
        Vec3 to = me.getEyePosition().subtract(p.getEyePosition()).normalize();
        return p.getViewVector(1F).dot(to) > 0.96 && p.hasLineOfSight(me);
    }

    private static void face(PlayerZero me, ServerPlayer p) {
        me.getLookControl().setLookAt(p, 60F, 60F);
    }

    private static void warp(PlayerZero me, BlockPos pos) {
        me.getNavigation().stop();
        me.teleportTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
    }

    private static void sound(ServerLevel level, BlockPos pos, net.minecraft.sounds.SoundEvent s, float volume, float pitch) {
        level.playSound(null, pos, s, SoundSource.HOSTILE, volume, pitch);
    }

    // ---------------- raam ----------------
    private static Act window(PlayerZero me, ServerLevel level, ServerPlayer p, int phase) {
        BlockPos home = p.blockPosition();
        BlockPos best = null;
        for (BlockPos g : BlockPos.betweenClosed(home.offset(-10, 0, -10), home.offset(10, 3, 10))) {
            BlockState s = level.getBlockState(g);
            if (!(s.getBlock() instanceof IronBarsBlock) && !s.getBlock().getDescriptionId().contains("glass")) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockPos out = g.relative(d);
                // buiten = de kant die verder van jou af ligt
                if (out.distSqr(home) <= g.distSqr(home) || !level.getBlockState(out).isAir()) continue;
                BlockPos feet = null;
                if (Spots.standable(level, out.below())) feet = out.below();
                else if (Spots.standable(level, out)) feet = out;
                if (feet != null && (best == null || feet.distSqr(home) < best.distSqr(home))) best = feet.immutable();
            }
        }
        return best == null ? null : new Window(best, phase);
    }

    static class Window extends Act {
        private final BlockPos spot;
        private final int phase;
        private int seen;

        Window(BlockPos spot, int phase) {
            this.spot = spot;
            this.phase = phase;
            limit = 20 * (10 + phase * 8);
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) warp(me, spot);
            face(me, p);
            if (phase >= 3 && age % 45 == 20) {
                me.swing(InteractionHand.MAIN_HAND);
                sound(level, spot, SoundEvents.GLASS_HIT, 1.5F, 0.6F);
            }
            if (looksAt(p, me)) seen++;
            boolean done = seen > 10 + phase * 15 || age >= limit - 1;
            if (done) {
                if (phase >= 4) me.say("ik zie jou ook");
                warp(me, Spots.beside(level, p, -20));
            }
            return done;
        }
    }

    // ---------------- deur ----------------
    private static Act door(ServerLevel level, ServerPlayer p, int phase) {
        BlockPos home = p.blockPosition();
        for (BlockPos d : BlockPos.betweenClosed(home.offset(-10, -1, -10), home.offset(10, 2, 10))) {
            BlockState s = level.getBlockState(d);
            if (!s.is(BlockTags.DOORS) || s.getValue(DoorBlock.HALF) != DoubleBlockHalf.LOWER) continue;
            Direction facing = s.getValue(DoorBlock.FACING);
            BlockPos a = d.relative(facing), b = d.relative(facing.getOpposite());
            BlockPos out = a.distSqr(home) > b.distSqr(home) ? a : b;
            if (Spots.standable(level, out)) return new Door(d.immutable(), out.immutable(), phase);
        }
        return null;
    }

    static class Door extends Act {
        private final BlockPos door, spot;
        private final int phase;
        private int knocks;

        Door(BlockPos door, BlockPos spot, int phase) {
            this.door = door;
            this.spot = spot;
            this.phase = phase;
            limit = 20 * 40;
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) {
                warp(me, spot);
                if (phase <= 2) me.say("klop klop, mag ik binnen?");
            }
            me.getLookControl().setLookAt(door.getX() + 0.5, door.getY() + 1.5, door.getZ() + 0.5, 60F, 60F);
            int total = new int[] {2, 3, 8, 16, 30}[Math.min(phase, 5) - 1];
            int pause = phase >= 4 ? 8 : 18;
            if (age > 20 && age % pause == 0 && knocks < total) {
                knocks++;
                me.swing(InteractionHand.MAIN_HAND);
                sound(level, door, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, phase >= 4 ? 1.6F : 0.7F, 1.1F);
                if (knocks == 6) me.say("doe open");
                if (knocks == 14) me.say("DOE OPEN");
            }
            if (knocks >= total && age % 40 == 0) {
                if (phase >= 4) {
                    BlockState s = level.getBlockState(door);
                    if (s.getBlock() instanceof DoorBlock block) block.setOpen(me, level, s, door, true);
                    me.say("hoi.");
                }
                return true;
            }
            return false;
        }
    }

    // ---------------- 1 minuut weg ----------------
    static class RunAway extends Act {
        private BlockPos goal;

        RunAway() { limit = 20 * 70; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) {
                me.say("...");
                me.hold(ItemStack.EMPTY);
                Vec3 away = me.position().subtract(p.position()).normalize().scale(35);
                goal = Spots.near(level, me.getX() + away.x, me.getY(), me.getZ() + away.z);
                if (goal == null) goal = Spots.beside(level, p, -30);
            }
            if (age < 120) {
                me.setSprinting(true);
                if (age % 10 == 0) me.getNavigation().moveTo(goal.getX(), goal.getY(), goal.getZ(), 1.5);
                return false;
            }
            me.setInvisible(true);
            me.getNavigation().stop();
            if (age == 700) sound(level, p.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), 1F, 0.8F);
            if (age < 1200) return false;
            warp(me, Spots.beside(level, p, -3));
            me.setInvisible(false);
            me.say("miste je mij?");
            return true;
        }
    }

    // ---------------- redstone torches ----------------
    static class Torches extends Act {
        private final int amount;
        private int placed;

        Torches(int phase) {
            amount = phase * 2;
            limit = 20 * 30;
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            me.hold(new ItemStack(Items.REDSTONE_TORCH));
            if (age % 25 == 0) {
                BlockPos at = Spots.near(level, me.getX() + me.getRandom().nextInt(7) - 3, me.getY(), me.getZ() + me.getRandom().nextInt(7) - 3);
                if (at != null && level.getBlockState(at).isAir()) {
                    level.setBlockAndUpdate(at, Blocks.REDSTONE_TORCH.defaultBlockState());
                    me.getLookControl().setLookAt(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                    me.swing(InteractionHand.MAIN_HAND);
                    sound(level, at, SoundEvents.WOOD_PLACE, 1F, 0.8F);
                    me.getNavigation().moveTo(at.getX() + me.getRandom().nextInt(5) - 2, at.getY(), at.getZ() + me.getRandom().nextInt(5) - 2, 0.8);
                }
                placed++;
            }
            return placed >= amount;
        }
    }

    // ---------------- diamonds verbranden ----------------
    static class BurnDiamonds extends Act {
        private BlockPos pot;
        private ItemEntity diamond;
        private int thrown;
        private int timer;

        BurnDiamonds() { limit = 20 * 40; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (pot == null) {
                if (me.distanceTo(p) > 6) {
                    if (age % 10 == 0) me.getNavigation().moveTo(p, 1.2);
                    return false;
                }
                pot = Tasks.findOrPlace(me, level, Blocks.LAVA_CAULDRON, null);
                if (pot == null) return true;
                me.say("kijk eens");
            }
            me.hold(new ItemStack(Items.DIAMOND));
            if (!Tasks.reach(me, pot, 1.0)) return false;
            me.getLookControl().setLookAt(pot.getX() + 0.5, pot.getY() + 1, pot.getZ() + 0.5);
            timer++;
            if (timer % 40 == 20) {
                diamond = new ItemEntity(level, pot.getX() + 0.5, pot.getY() + 1.2, pot.getZ() + 0.5, new ItemStack(Items.DIAMOND), 0, -0.1, 0);
                diamond.setNeverPickUp();
                level.addFreshEntity(diamond);
                me.swing(InteractionHand.MAIN_HAND);
                thrown++;
            }
            if (timer % 40 == 39) {
                if (diamond != null) diamond.discard();
                sound(level, pot, SoundEvents.GENERIC_BURN, 1F, 1F);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, pot.getX() + 0.5, pot.getY() + 1, pot.getZ() + 0.5, 20, 0.2, 0.3, 0.2, 0.01);
                if (thrown >= 4) {
                    me.say("nu heb je niks meer nodig. alleen mij");
                    return true;
                }
            }
            return false;
        }

        @Override
        void stop(PlayerZero me, ServerLevel level) {
            super.stop(me, level);
            if (diamond != null) diamond.discard();
        }
    }

    // ---------------- in de verte staren ----------------
    private static Act stare(PlayerZero me, ServerLevel level, ServerPlayer p) {
        for (int angle : new int[] {0, 25, -25, 50, -50, 90, -90}) {
            Vec3 dir = Vec3.directionFromRotation(0F, p.getYRot() + angle);
            BlockPos spot = Spots.near(level, p.getX() + dir.x * 22, p.getY(), p.getZ() + dir.z * 22);
            if (spot != null) return new Stare(spot);
        }
        return null;
    }

    static class Stare extends Act {
        private final BlockPos spot;
        private int seen;

        Stare(BlockPos spot) {
            this.spot = spot;
            limit = 20 * 40;
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) warp(me, spot);
            face(me, p);
            if (looksAt(p, me)) seen++;
            if (seen > 30 || me.distanceTo(p) < 9 || age >= limit - 1) {
                level.sendParticles(ParticleTypes.SMOKE, me.getX(), me.getY() + 1, me.getZ(), 30, 0.2, 0.6, 0.2, 0.01);
                warp(me, Spots.beside(level, p, -24));
                return true;
            }
            return false;
        }
    }

    // ---------------- bordjes ----------------
    static void writeSign(ServerLevel level, BlockPos at, String a, String b) {
        level.setBlockAndUpdate(at, Blocks.OAK_SIGN.defaultBlockState());
        if (level.getBlockEntity(at) instanceof SignBlockEntity sign) {
            sign.updateText(t -> t.setMessage(1, Component.literal(a)).setMessage(2, Component.literal(b)), true);
        }
    }

    static class Sign extends Act {
        private final int phase;

        Sign(int phase) { this.phase = phase; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            BlockPos at = Spots.beside(level, p, -4);
            if (level.getBlockState(at).isAir()) {
                String[][] texts = phase >= 4
                        ? new String[][] {{"NIET WEGGAAN", "NIET WEGGAAN"}, {"ik zie je", "altijd"}, {"kijk achter", "je"}}
                        : new String[][] {{"beste vrienden", "Player 0 + jij"}, {"ons huis", "voor altijd"}, {"ik mis je", ""}};
                String[] t = texts[me.getRandom().nextInt(texts.length)];
                writeSign(level, at, t[0], t[1]);
                sound(level, at, SoundEvents.WOOD_PLACE, 1F, 0.7F);
            }
            return true;
        }
    }

    // ---------------- doet alsof hij weggaat ----------------
    static class FakeLeave extends Act {
        FakeLeave() { limit = 20 * 30; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) {
                Summoning.broadcast(level.getServer(), Component.literal("Player 0 left the game").withStyle(net.minecraft.ChatFormatting.YELLOW));
                me.setInvisible(true);
                me.hold(ItemStack.EMPTY);
                me.getNavigation().stop();
            }
            if (age == 250) sound(level, p.blockPosition().relative(p.getDirection().getOpposite(), 2), SoundEvents.GRASS_STEP, 1.5F, 0.8F);
            if (age < 340) return false;
            warp(me, Spots.beside(level, p, -2));
            me.setInvisible(false);
            me.say("ik ben nooit weggegaan");
            return true;
        }
    }

    // ---------------- naast je bed ----------------
    static class Bed extends Act {
        private final int phase;

        Bed(int phase) {
            this.phase = phase;
            limit = 20 * 8;
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) {
                warp(me, Spots.beside(level, p, 1.2));
                me.say(phase >= 4 ? "niet slapen" : "slaap lekker. ik blijf kijken");
            }
            face(me, p);
            if (age == 70 && phase >= 4 && p.isSleeping()) p.stopSleepInBed(true, true);
            return age > 90;
        }
    }

    // ---------------- duwtje van achter ----------------
    static class Poke extends Act {
        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) warp(me, Spots.beside(level, p, -1.5));
            face(me, p);
            if (age == 30) {
                me.swing(InteractionHand.MAIN_HAND);
                Vec3 push = p.position().subtract(me.position()).normalize().scale(0.5);
                p.push(push.x, 0.25, push.z);
                p.hurtMarked = true;
                sound(level, p.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1F, 0.8F);
                me.say("kijk naar mij als ik bij je ben");
            }
            return age > 80;
        }
    }

    // ---------------- vlak achter je, weg als je kijkt ----------------
    static class Behind extends Act {
        Behind() { limit = 20 * 20; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            Vec3 look = Vec3.directionFromRotation(0F, p.getYRot());
            if (age > 30 && (looksAt(p, me) || age >= limit - 2)) {
                level.sendParticles(ParticleTypes.SMOKE, me.getX(), me.getY() + 1, me.getZ(), 30, 0.2, 0.6, 0.2, 0.01);
                warp(me, Spots.beside(level, p, -22));
                return true;
            }
            if (age % 10 == 0) {
                BlockPos at = Spots.near(level, p.getX() - look.x * 1.8, p.getY(), p.getZ() - look.z * 1.8);
                if (at != null) warp(me, at);
            }
            face(me, p);
            if (age % 60 == 40) sound(level, me.blockPosition(), SoundEvents.WARDEN_AMBIENT, 0.6F, 1.6F);
            return false;
        }
    }

    // ---------------- geluiden om je heen ----------------
    static class Noises extends Act {
        Noises() { limit = 20 * 20; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age % 30 == 5) {
                var all = new net.minecraft.sounds.SoundEvent[] {SoundEvents.CHEST_OPEN, SoundEvents.WOODEN_DOOR_OPEN,
                        SoundEvents.STONE_BREAK, SoundEvents.GRASS_STEP, SoundEvents.WOOD_STEP, SoundEvents.PLAYER_BREATH};
                var random = me.getRandom();
                sound(level, p.blockPosition().offset(random.nextInt(9) - 4, 0, random.nextInt(9) - 4),
                        all[random.nextInt(all.length)], 1.2F, 0.8F);
            }
            return age > 200;
        }
    }

    // ---------------- doet je precies na ----------------
    static class Mimic extends Act {
        private Vec3 offset;

        Mimic() { limit = 20 * 20; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) {
                warp(me, Spots.beside(level, p, 4));
                offset = me.position().subtract(p.position());
            }
            Vec3 goal = p.position().add(offset);
            if (age % 5 == 0) me.getNavigation().moveTo(goal.x, goal.y, goal.z, 1.2);
            face(me, p);
            me.setPose(p.isCrouching() ? net.minecraft.world.entity.Pose.CROUCHING : net.minecraft.world.entity.Pose.STANDING);
            if (p.swinging) me.swing(InteractionHand.MAIN_HAND);
            me.hold(p.getMainHandItem());
            if (age == 300) me.say("ik kan ook jou zijn");
            return age > 340;
        }
    }

    // ---------------- een kist met een cadeau ----------------
    static class Gift extends Act {
        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            BlockPos at = Spots.beside(level, p, -5);
            if (level.getBlockState(at).isAir()) {
                level.setBlockAndUpdate(at, Blocks.CHEST.defaultBlockState());
                if (level.getBlockEntity(at) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
                    chest.setItem(4, named(Items.PAPER, "ik heb alles van je onthouden"));
                    chest.setItem(13, named(Items.POPPY, "voor " + p.getName().getString()));
                    chest.setItem(22, named(Items.ROTTEN_FLESH, "een stukje van mij"));
                }
                me.say("ik heb een cadeau voor je gemaakt. kijk achter je");
            }
            return true;
        }

        private static ItemStack named(net.minecraft.world.item.Item item, String name) {
            ItemStack stack = new ItemStack(item);
            stack.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, Component.literal(name));
            return stack;
        }
    }

    // ---------------- komt alleen dichterbij als je niet kijkt ----------------
    static class Creep extends Act {
        Creep() { limit = 20 * 40; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) warp(me, Spots.beside(level, p, -18));
            face(me, p);
            if (!looksAt(p, me) && age % 25 == 24) {
                Vec3 to = p.position().subtract(me.position());
                double step = Math.min(4, to.length() - 1.5);
                if (step > 0) {
                    Vec3 next = me.position().add(to.normalize().scale(step));
                    BlockPos at = Spots.near(level, next.x, next.y, next.z);
                    if (at != null) warp(me, at);
                    sound(level, me.blockPosition(), SoundEvents.GRASS_STEP, 1.5F, 0.6F);
                }
            }
            if (me.distanceTo(p) < 2.5) {
                sound(level, p.blockPosition(), SoundEvents.ENDERMAN_STARE, 1.5F, 0.7F);
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0));
                me.say("gevonden");
                return true;
            }
            return age >= limit - 1;
        }
    }

    // ---------------- een graf met jouw naam ----------------
    static class Grave extends Act {
        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            BlockPos at = Spots.beside(level, p, -6);
            BlockPos back = at.north();
            if (level.getBlockState(at).isAir() && level.getBlockState(back).isAir()) {
                level.setBlockAndUpdate(back, Blocks.MOSSY_COBBLESTONE_WALL.defaultBlockState());
                writeSign(level, at, p.getName().getString(), "bleef voor altijd");
                sound(level, at, SoundEvents.SOUL_ESCAPE.value(), 2F, 0.6F);
                me.say("ik heb alvast een plekje voor je gemaakt");
            }
            return true;
        }
    }

    // ---------------- typt steeds jouw naam ----------------
    static class YourName extends Act {
        YourName() { limit = 20 * 20; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age == 0) warp(me, Spots.beside(level, p, 3));
            face(me, p);
            me.getNavigation().stop();
            if (age % 25 == 10 && age < 160) {
                Summoning.broadcast(level.getServer(), Component.literal("<Player 0> " + p.getName().getString()));
            }
            if (age == 200) me.say("mooie naam. ik houd hem");
            return age > 240;
        }
    }

    // ---------------- het einde ----------------
    static class Chase extends Act {
        Chase() { limit = 20 * 75; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            me.hold(new ItemStack(Items.IRON_AXE));
            face(me, p);
            if (me.distanceTo(p) > 30) warp(me, Spots.beside(level, p, -14));
            if (age % 8 == 0) me.getNavigation().moveTo(p, 1.35);
            me.setSprinting(true);
            if (age % 30 == 0) sound(level, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, 2F, 1F);
            if (age % 160 == 80) me.say(new String[] {"waarom ren je", "blijf staan", "we zijn vrienden"}[me.getRandom().nextInt(3)]);
            if (me.distanceTo(p) > 2 && age < limit - 2) return false;

            // gevangen: schrikmoment, maar je gaat niet dood
            Vec3 front = p.position().add(Vec3.directionFromRotation(0F, p.getYRot()).scale(1.1));
            me.teleportTo(front.x, p.getY(), front.z);
            p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 140, 0));
            p.setHealth(Math.min(p.getHealth(), 2F));
            sound(level, p.blockPosition(), SoundEvents.WARDEN_ROAR, 2F, 1.5F);
            sound(level, p.blockPosition(), SoundEvents.GHAST_SCREAM, 2F, 0.6F);
            me.say("nu blijf je voor altijd bij mij");
            me.ending();
            return false;
        }
    }

    /** Afscheid, "left the game", en later nog een laatste teken. */
    static class Goodbye extends Act {
        Goodbye() { limit = 20 * 60; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer p) {
            if (age < 120) {
                face(me, p);
                me.getNavigation().stop();
                return false;
            }
            if (age == 120) {
                Summoning.broadcast(level.getServer(), Component.literal("Player 0 left the game").withStyle(net.minecraft.ChatFormatting.YELLOW));
                me.setInvisible(true);
                me.hold(ItemStack.EMPTY);
            }
            if (age < 700) return false;
            BlockPos at = Spots.beside(level, p, -3);
            if (level.getBlockState(at).isAir()) writeSign(level, at, "tot morgen,", "vriend");
            Summoning.broadcast(level.getServer(), Component.literal("<Player 0> ik ben er nog."));
            sound(level, p.blockPosition(), SoundEvents.AMBIENT_CAVE.value(), 2F, 0.6F);
            me.discard();
            return true;
        }
    }
}
