package nl.neblo09.speler0;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraft.network.chat.Component;

/** Alles wat Player 0 "doet" zolang hij in de buurt is. Eén taak tegelijk. */
final class Tasks {
    abstract static class Task {
        int age;
        int limit = 20 * 45;
        /** true = klaar */
        abstract boolean tick(PlayerZero me, ServerLevel level, ServerPlayer friend);
        void stop(PlayerZero me, ServerLevel level) {}
    }

    static boolean reach(PlayerZero me, BlockPos pos, double speed) {
        Vec3 c = Vec3.atCenterOf(pos);
        if (me.getEyePosition().distanceTo(c) <= 4.2) {
            me.getNavigation().stop();
            return true;
        }
        if (me.tickCount % 10 == 0 || me.getNavigation().isDone()) {
            me.getNavigation().moveTo(c.x, pos.getY(), c.z, speed);
        }
        return false;
    }

    private static void look(PlayerZero me, BlockPos pos) {
        Vec3 c = Vec3.atCenterOf(pos);
        me.getLookControl().setLookAt(c.x, c.y, c.z, 30F, 30F);
    }

    private static boolean exposed(ServerLevel level, BlockPos p) {
        for (Direction d : Direction.values()) {
            if (level.getBlockState(p.relative(d)).getCollisionShape(level, p.relative(d)).isEmpty()) return true;
        }
        return false;
    }

    /** Alleen echte bomen: stam met natuurlijke bladeren erboven. Zo sloopt hij jouw huis niet. */
    static BlockPos findTree(ServerLevel level, BlockPos around) {
        BlockPos best = null;
        for (BlockPos p : BlockPos.betweenClosed(around.offset(-14, -3, -14), around.offset(14, 4, 14))) {
            if (!level.getBlockState(p).is(BlockTags.LOGS) || !level.getBlockState(p.below()).is(BlockTags.DIRT)) continue;
            if (best != null && p.distSqr(around) >= best.distSqr(around)) continue;
            for (int y = 2; y < 9; y++) {
                BlockState leaf = level.getBlockState(p.above(y));
                if (leaf.is(BlockTags.LEAVES) && leaf.hasProperty(LeavesBlock.PERSISTENT) && !leaf.getValue(LeavesBlock.PERSISTENT)) {
                    best = p.immutable();
                    break;
                }
            }
        }
        return best;
    }

    static BlockPos findGrass(ServerLevel level, PlayerZero me, BlockPos friend) {
        for (int i = 0; i < 40; i++) {
            BlockPos p = me.blockPosition().offset(me.getRandom().nextInt(13) - 6, -1, me.getRandom().nextInt(13) - 6);
            if (level.getBlockState(p).is(Blocks.GRASS_BLOCK) && level.canSeeSky(p.above())
                    && level.getBlockState(p.above()).isAir() && p.distSqr(friend) > 49) return p;
        }
        return null;
    }

    /** Blok hakken met barsten en zwaaiende arm, net als een speler. */
    static class Mine extends Task {
        private BlockPos pos;
        private final ItemStack tool;
        private final int time;
        private int left;
        private int progress;
        private int stuck;

        Mine(BlockPos first, ItemStack tool, int time, int amount) {
            this.pos = first;
            this.tool = tool;
            this.time = time;
            this.left = amount;
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer friend) {
            if (pos == null || level.getBlockState(pos).isAir()) return true;
            me.hold(tool);
            look(me, pos);
            if (!reach(me, pos, 1.0) || !exposed(level, pos)) return ++stuck > 120; // lukt niet: opgeven
            stuck = 0;
            if (me.tickCount % 5 == 0) {
                me.swing(InteractionHand.MAIN_HAND);
                var sound = level.getBlockState(pos).getSoundType();
                level.playSound(null, pos, sound.getHitSound(), SoundSource.BLOCKS, 0.4F, sound.getPitch() * 0.6F);
            }
            level.destroyBlockProgress(me.getId(), pos, Math.min(9, ++progress * 10 / time));
            if (progress < time) return false;
            level.destroyBlockProgress(me.getId(), pos, -1);
            Block mined = level.getBlockState(pos).getBlock();
            boolean log = level.getBlockState(pos).is(BlockTags.LOGS);
            level.destroyBlock(pos, false);
            if (log) me.wood++; else me.dirt++;
            progress = 0;
            if (--left <= 0) return true;
            // de boom verder omhoog
            pos = log && level.getBlockState(pos.above()).is(mined) ? pos.above() : null;
            return false;
        }

        @Override
        void stop(PlayerZero me, ServerLevel level) {
            if (pos != null) level.destroyBlockProgress(me.getId(), pos, -1);
            me.hold(ItemStack.EMPTY);
        }
    }

    private static BlockPos freeSpot(PlayerZero me, ServerLevel level) {
        for (int i = 0; i < 30; i++) {
            BlockPos p = me.blockPosition().offset(me.getRandom().nextInt(5) - 2, 0, me.getRandom().nextInt(5) - 2);
            if (!p.equals(me.blockPosition()) && level.getBlockState(p).isAir() && Spots.standable(level, p)) return p;
        }
        return null;
    }

    static BlockPos findOrPlace(PlayerZero me, ServerLevel level, Block block, BlockPos remembered) {
        if (remembered != null && level.getBlockState(remembered).is(block)
                && remembered.distSqr(me.blockPosition()) < 24 * 24) return remembered;
        BlockPos p = freeSpot(me, level);
        if (p != null) {
            level.setBlockAndUpdate(p, block.defaultBlockState());
            level.playSound(null, p, block.defaultBlockState().getSoundType().getPlaceSound(), SoundSource.BLOCKS, 1F, 0.9F);
            me.swing(InteractionHand.MAIN_HAND);
        }
        return p;
    }

    /** Naar zijn crafting table en iets maken. */
    static class Craft extends Task {
        private int work;

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer friend) {
            if (me.table == null || !level.getBlockState(me.table).is(Blocks.CRAFTING_TABLE)) {
                me.table = findOrPlace(me, level, Blocks.CRAFTING_TABLE, me.table);
                return me.table == null;
            }
            look(me, me.table);
            if (!reach(me, me.table, 1.0)) return false;
            if (work++ % 12 == 0) {
                me.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, me.table, SoundEvents.UI_STONECUTTER_TAKE_RESULT, SoundSource.PLAYERS, 0.4F, 1F);
            }
            if (work < 60) return false;
            me.wood = Math.max(0, me.wood - 1);
            me.hold(new ItemStack(switch (me.getRandom().nextInt(4)) {
                case 0 -> Items.WOODEN_PICKAXE;
                case 1 -> Items.WOODEN_AXE;
                case 2 -> Items.STICK;
                default -> Items.WOODEN_SWORD;
            }));
            return true;
        }
    }

    /** Vlees braden in zijn eigen oven en aan jou geven. */
    static class Cook extends Task {
        private int work;

        Cook() { limit = 20 * 60; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer friend) {
            if (work == 0) {
                me.furnace = findOrPlace(me, level, Blocks.FURNACE, me.furnace);
                if (me.furnace == null) return true;
            }
            look(me, me.furnace);
            if (work == 0 && !reach(me, me.furnace, 1.0)) return false;
            if (work == 0) {
                me.hold(new ItemStack(Items.BEEF));
                me.swing(InteractionHand.MAIN_HAND);
                me.say("even wat eten maken");
                lit(level, me.furnace, true);
            }
            if (++work == 15) me.hold(ItemStack.EMPTY);
            if (work % 30 == 0) level.playSound(null, me.furnace, SoundEvents.FURNACE_FIRE_CRACKLE, SoundSource.BLOCKS, 1F, 1F);
            if (work < 200) return false;
            lit(level, me.furnace, false);
            me.start(new Give(new ItemStack(Items.COOKED_BEEF, 3), "steak voor jou :)"));
            return false;
        }

        @Override
        void stop(PlayerZero me, ServerLevel level) {
            if (me.furnace != null) lit(level, me.furnace, false);
        }

        private static void lit(ServerLevel level, BlockPos p, boolean on) {
            BlockState s = level.getBlockState(p);
            if (s.is(Blocks.FURNACE)) level.setBlockAndUpdate(p, s.setValue(AbstractFurnaceBlock.LIT, on));
        }
    }

    /** Naar je toe lopen en iets voor je neer gooien. */
    static class Give extends Task {
        private final ItemStack gift;
        private final String text;

        Give(ItemStack gift, String text) {
            this.gift = gift;
            this.text = text;
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer friend) {
            me.hold(gift);
            me.getLookControl().setLookAt(friend, 30F, 30F);
            if (me.distanceTo(friend) > 3) {
                if (me.tickCount % 10 == 0) me.getNavigation().moveTo(friend, 1.3);
                return false;
            }
            me.getNavigation().stop();
            ItemEntity item = new ItemEntity(level, me.getX(), me.getEyeY() - 0.3, me.getZ(), gift.copy());
            item.setDeltaMovement(friend.position().subtract(me.position()).normalize().scale(0.25).add(0, 0.15, 0));
            item.setDefaultPickUpDelay();
            level.addFreshEntity(item);
            me.swing(InteractionHand.MAIN_HAND);
            me.say(text);
            me.hold(ItemStack.EMPTY);
            return true;
        }
    }

    /** Monsters bij jou of bij hem wegslaan. */
    static class Defend extends Task {
        private final LivingEntity target;

        Defend(LivingEntity target) { this.target = target; limit = 20 * 20; }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer friend) {
            if (!target.isAlive() || target.distanceTo(friend) > 20) return true;
            me.hold(new ItemStack(Items.STONE_SWORD));
            me.getLookControl().setLookAt(target, 30F, 30F);
            if (me.distanceTo(target) > 2.6) {
                if (me.tickCount % 8 == 0) me.getNavigation().moveTo(target, 1.3);
            } else if (me.tickCount % 14 == 0) {
                me.getJumpControl().jump();
                me.swing(InteractionHand.MAIN_HAND);
                me.doHurtTarget(level, target);
            }
            return false;
        }

        @Override
        void stop(PlayerZero me, ServerLevel level) { me.hold(ItemStack.EMPTY); }
    }

    static Monster threat(ServerLevel level, ServerPlayer friend) {
        var list = level.getEntitiesOfClass(Monster.class, friend.getBoundingBox().inflate(9),
                m -> m.isAlive() && m.getType() != EntityType.ENDERMAN && m.getType() != EntityType.CREEPER && friend.hasLineOfSight(m));
        return list.isEmpty() ? null : list.get(0);
    }

    /** "volg mij": loopt voorop, wacht als je achterblijft, en zegt iets als jullie er zijn. */
    static class Lead extends Task {
        private final BlockPos goal;
        private final LivingEntity animal;
        private final String[] arrival;

        Lead(BlockPos goal, LivingEntity animal, String... arrival) {
            this.goal = goal;
            this.animal = animal;
            this.arrival = arrival;
            limit = 20 * 90;
        }

        @Override
        boolean tick(PlayerZero me, ServerLevel level, ServerPlayer friend) {
            BlockPos to = animal != null && animal.isAlive() ? animal.blockPosition() : goal;
            double left = Math.sqrt(me.blockPosition().distSqr(to));
            if (left < 3.5 && me.distanceTo(friend) < 7) {
                me.getNavigation().stop();
                me.getLookControl().setLookAt(friend, 30F, 30F);
                for (String s : arrival) me.say(s);
                return true;
            }
            if (me.distanceTo(friend) > 9 || left < 3.5) {
                me.getNavigation().stop();
                me.getLookControl().setLookAt(friend, 30F, 30F);
                if (age % 200 == 199) me.say("kom dan");
            } else if (me.tickCount % 10 == 0) {
                me.getNavigation().moveTo(to.getX() + 0.5, to.getY(), to.getZ() + 0.5, 1.1);
            }
            return false;
        }
    }

    static Lead leadToAnimal(PlayerZero me, ServerLevel level, ServerPlayer friend) {
        var found = level.getEntitiesOfClass(Animal.class, friend.getBoundingBox().inflate(40, 12, 40),
                a -> a.isAlive() && a.distanceTo(friend) > 8
                        && (a.getType() == EntityType.COW || a.getType() == EntityType.PIG
                        || a.getType() == EntityType.SHEEP || a.getType() == EntityType.CHICKEN));
        LivingEntity animal = found.isEmpty() ? null : found.get(me.getRandom().nextInt(found.size()));
        if (animal == null) {
            BlockPos p = Spots.beside(level, friend, -18); // achter je, zodat je hem niet ziet verschijnen
            var cow = EntityType.COW.create(level, EntitySpawnReason.EVENT);
            if (cow == null) return null;
            cow.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, 0F, 0F);
            level.addFreshEntity(cow);
            animal = cow;
        }
        String line = animal.getType() == EntityType.COW ? "ik houd van steak!"
                : animal.getType() == EntityType.PIG ? "ik houd van varkentjes... gebakken"
                : animal.getType() == EntityType.SHEEP ? "zo zacht. net als mijn oude bed"
                : "ik had vroeger ook een kip. heel even";
        return new Lead(animal.blockPosition(), animal, line);
    }

    /** Bouwt ver weg het restje van een oud huisje, alleen op lege plekken. */
    static BlockPos buildRuin(PlayerZero me, ServerLevel level, ServerPlayer friend) {
        for (int i = 0; i < 40; i++) {
            double a = me.getRandom().nextDouble() * Math.PI * 2;
            BlockPos c = Spots.near(level, friend.getX() + Math.cos(a) * 26, friend.getY(), friend.getZ() + Math.sin(a) * 26);
            if (c == null || !flatAndEmpty(level, c)) continue;
            for (int x = -2; x <= 2; x++) {
                for (int z = -2; z <= 2; z++) {
                    if (Math.abs(x) != 2 && Math.abs(z) != 2) continue;
                    if (z == 2 && x == 0) continue; // deuropening
                    int h = 1 + me.getRandom().nextInt(Math.abs(x) == 2 && Math.abs(z) == 2 ? 3 : 2);
                    for (int y = 0; y < h; y++) {
                        level.setBlockAndUpdate(c.offset(x, y, z), (me.getRandom().nextBoolean()
                                ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState());
                    }
                }
            }
            level.setBlockAndUpdate(c.offset(-1, 0, -1), Blocks.COBWEB.defaultBlockState());
            level.setBlockAndUpdate(c.offset(1, 0, -1), Blocks.SOUL_LANTERN.defaultBlockState());
            level.setBlockAndUpdate(c.offset(0, 0, -1), Blocks.OAK_SIGN.defaultBlockState());
            if (level.getBlockEntity(c.offset(0, 0, -1)) instanceof SignBlockEntity sign) {
                sign.updateText(t -> t.setMessage(0, Component.literal("Player 0"))
                        .setMessage(1, Component.literal("& Player ?"))
                        .setMessage(2, Component.literal("voor altijd")), true);
            }
            return c;
        }
        return null;
    }

    private static boolean flatAndEmpty(ServerLevel level, BlockPos c) {
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                if (!level.getBlockState(c.offset(x, -1, z)).isSolidRender()) return false;
                for (int y = 0; y < 3; y++) {
                    if (!level.getBlockState(c.offset(x, y, z)).canBeReplaced()) return false;
                }
            }
        }
        return true;
    }
}
