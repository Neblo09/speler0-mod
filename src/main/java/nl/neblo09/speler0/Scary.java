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

    static final String[] NAMES = {"raam", "deur", "wegrennen", "torch", "diamant", "staren", "bord", "nepweg", "bed", "slaan"};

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
