package nl.neblo09.speler0;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Locale;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.OpenDoorGoal;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

public class PlayerZero extends PathfinderMob {
    private static final int ARRIVING = 0, ASKED_SERVER = 1, ASKED_PLAY = 2, PLAYING = 3;

    private record Line(int delay, String text) {}

    private final Deque<Line> lines = new ArrayDeque<>();
    private int lineTimer;
    private int stage = ARRIVING;
    private int stageTicks;
    private UUID friend;

    private int actionTimer = 60;
    private int crouchTicks;
    boolean sneaking;
    private int lookAwayTicks;
    private double lookX, lookY, lookZ;

    int wood, dirt;
    BlockPos table, furnace;
    private Tasks.Task task;
    private int playTicks;
    private int nextEvent;
    private int chatterTimer = 20 * 50;
    private BlockPos mineAfterTalk;
    private String mystery;
    private int mysteryTicks;
    /** 0 = nog niet, 1 = de vraag gesteld, 2 = achtervolging, 3 = afscheid */
    private int finale;
    private int finaleTicks;
    private int scaryTimer = 20 * 30;
    private final Deque<String> recent = new ArrayDeque<>();

    public PlayerZero(EntityType<? extends PlayerZero> type, Level level) {
        super(type, level);
        setCustomName(Component.literal("Player 0"));
        setCustomNameVisible(true);
        setPersistenceRequired();
        getNavigation().setCanOpenDoors(true);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes()
                .add(Attributes.MAX_HEALTH, 20.0)
                .add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.ATTACK_DAMAGE, 3.0)
                .add(Attributes.FOLLOW_RANGE, 48.0);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(0, new FloatGoal(this));
        goalSelector.addGoal(1, new OpenDoorGoal(this, true));
    }

    void arrive(ServerPlayer player) {
        friend = player.getUUID();
        stage = ARRIVING;
        stageTicks = 0;
    }

    private ServerPlayer friendPlayer() {
        if (friend == null || !(level() instanceof ServerLevel level)) return null;
        ServerPlayer p = level.getServer().getPlayerList().getPlayer(friend);
        return p != null && p.level() == level ? p : null;
    }

    /** Zet een chatbericht klaar; de wachttijd lijkt op typen. */
    void say(String text) {
        lines.add(new Line(20 + text.length() * 2 + random.nextInt(15), text));
    }

    private void setStage(int next) {
        stage = next;
        stageTicks = 0;
    }

    static void heard(ServerPlayer player, String raw) {
        PlayerZero zero = Summoning.find(player.level().getServer());
        if (zero == null || !player.getUUID().equals(zero.friend)) return;
        zero.reply(raw.toLowerCase(Locale.ROOT));
    }

    private static boolean has(String text, String... words) {
        String padded = " " + text.replaceAll("[^\\p{L}0-9 ]", " ") + " ";
        for (String w : words) if (padded.contains(" " + w + " ")) return true;
        return false;
    }

    private void converse(String text) {
        ServerPlayer p = friendPlayer();
        if (p == null) return;
        // een echte speler stopt met hakken om te typen
        if (task instanceof Tasks.Mine) stopTask();
        boolean late = Story.phase(playTicks) >= 3;
        boolean busy = task instanceof Scary.Act;
        if (has(text, "bedankt", "dankje", "dank je", "thanks", "thx")) {
            say(pick("graag gedaan :)", "voor jou altijd", "<3"));
        } else if (has(text, "ga weg", "rot op", "stop", "laat me met rust")) {
            say(late ? "nee." : "oh.. sorry");
            if (!late) { stopTask(); wanderAway(); }
        } else if (has(text, "kom", "kom hier")) {
            say(late ? "ik ben al dichtbij" : "kom eraan");
            if (!busy) { stopTask(); getNavigation().moveTo(p, 1.3); actionTimer = 100; }
        } else if (has(text, "hout halen", "haal hout", "hak hout", "ga hakken")) {
            BlockPos tree = Tasks.findTree((ServerLevel) level(), blockPosition());
            say(tree != null ? "oke, ik haal hout" : "ik zie geen bomen");
            if (tree != null && !busy) { say("momentje"); mineAfterTalk = tree; }
        } else if (has(text, "geef", "heb je eten", "eten", "honger")) {
            say(late ? "alleen als je blijft" : "tuurlijk");
            if (!busy) start(new Tasks.Give(new ItemStack(Items.BREAD, 3), "hier"));
        } else if (has(text, "help")) {
            say(late ? "ik help je altijd. altijd" : "ik kom helpen!");
            if (!busy) { stopTask(); getNavigation().moveTo(p, 1.4); actionTimer = 100; }
        } else if (!topic(text, late)) {
            if (mystery != null && has(text, "wat", "huh", "hoezo", "waarom", "bedoel", "vertel")) {
                say(mystery);
                mystery = null;
                stopTask();
                wanderAway();
            } else {
                for (String part : (late ? Talk.UNKNOWN_LATE : Talk.UNKNOWN_EARLY)[random.nextInt((late ? Talk.UNKNOWN_LATE : Talk.UNKNOWN_EARLY).length)]) say(part);
            }
        }
    }

    private boolean topic(String text, boolean late) {
        for (Talk.Topic topic : Talk.TOPICS) {
            if (!has(text, topic.triggers())) continue;
            String[][] answers = late ? topic.late() : topic.early();
            if (answers.length == 0) { // "wat doe je?"
                say(doing(late));
            } else {
                for (String part : answers[random.nextInt(answers.length)]) say(part);
                if (has(text, "hoi", "hey", "hallo", "yo", "hee")) crouchTicks = 20;
            }
            return true;
        }
        return false;
    }

    private String doing(boolean late) {
        if (task instanceof Scary.Act) return pick("niks", "iets voor ons", "wacht maar");
        if (task instanceof Tasks.Craft) return "even iets craften";
        if (task instanceof Tasks.Cook) return "steak braden. voor jou";
        if (task instanceof Tasks.Lead) return "ik laat je iets zien";
        if (task instanceof Tasks.Give) return "ik heb iets voor je";
        return late ? pick("naar jou kijken", "wachten tot je naar mij kijkt", "nadenken over ons")
                : pick("gewoon een beetje rondkijken", "niks speciaals, jij?", "ik was net hout aan het halen");
    }

    private void reply(String text) {
        if (!lines.isEmpty()) return;
        switch (stage) {
            case ASKED_SERVER -> {
                if (has(text, "mijn server", "mijn wereld", "van mij")) {
                    say("ohh oke");
                    say("mag ik er ook op spelen?");
                    setStage(ASKED_PLAY);
                } else {
                    say("huh? van wie is deze server dan?");
                }
            }
            case ASKED_PLAY -> {
                if (has(text, "nee", "niet", "nope")) {
                    say("oh... alsjeblieft?");
                    say("ik zal niks slopen");
                } else if (has(text, "ja", "jaa", "tuurlijk", "is goed", "oke", "ok", "prima", "mag", "yes", "sure")) {
                    say("YES dankje!!");
                    say("jij bent echt aardig");
                    crouchTicks = 30;
                    setStage(PLAYING);
                } else {
                    say("dus... mag het?");
                }
            }
            case PLAYING -> {
                if (finale == 1) {
                    if (has(text, "nee", "niet", "nope", "nooit")) {
                        say("dan moet ik je houden");
                        chase();
                    } else if (has(text, "ja", "jaa", "oke", "ok", "tuurlijk", "altijd", "yes")) {
                        say("dankje.");
                        say("dan hoef ik niet meer te zoeken");
                        ending();
                    } else {
                        say("ja of nee?");
                    }
                    return;
                }
                if (finale > 1 || lines.size() > 3) return;
                converse(text);
            }
            default -> { }
        }
    }

    private String pick(String... options) {
        return options[random.nextInt(options.length)];
    }

    @Override
    public void aiStep() {
        updateSwingTime();
        super.aiStep();
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        stageTicks++;
        chatTick(level);
        ServerPlayer p = friendPlayer();
        if (p == null) return;

        double dist = distanceTo(p);
        switch (stage) {
            case ARRIVING -> {
                // eerst even rondkijken als een speler die net inlogt, dan naar je toe
                if (stageTicks < 60) {
                    if (stageTicks % 15 == 1) lookSomewhere();
                } else if (dist > 2.8) {
                    if (tickCount % 10 == 0) getNavigation().moveTo(p, 1.0);
                } else {
                    getNavigation().stop();
                    say("hey");
                    say("welke server is dit?");
                    setStage(ASKED_SERVER);
                }
            }
            case ASKED_SERVER, ASKED_PLAY -> {
                if (dist > 4 && tickCount % 10 == 0) getNavigation().moveTo(p, 1.0);
                if (stageTicks == 600) {
                    say(stage == ASKED_SERVER ? "hallo?" : "mag ik blijven?");
                    stageTicks = 0;
                }
            }
            default -> {
                try {
                    play(level, p, dist);
                } catch (RuntimeException e) { // nooit het spel laten crashen tijdens een opname
                    com.mojang.logging.LogUtils.getLogger().error("Player 0 fout", e);
                    task = null;
                    setInvisible(false);
                }
            }
        }

        // hoofd
        if (lookAwayTicks > 0) {
            lookAwayTicks--;
            getLookControl().setLookAt(lookX, lookY, lookZ, 30F, 30F);
        } else if (dist < 16 && (stage != PLAYING || (task == null && getNavigation().isDone()))) {
            getLookControl().setLookAt(p, 30F, 30F);
        }

        if (crouchTicks > 0) crouchTicks--;
        // snel bukken = begroeten
        setPose(sneaking || crouchTicks > 0 && (crouchTicks / 4) % 2 == 0 ? Pose.CROUCHING : Pose.STANDING);
        setSprinting(getNavigation().isInProgress() && dist > 10);
    }

    void hold(ItemStack stack) {
        if (!ItemStack.isSameItem(getMainHandItem(), stack)) setItemInHand(InteractionHand.MAIN_HAND, stack.copy());
        setDropChance(EquipmentSlot.MAINHAND, 0F);
    }

    void start(Tasks.Task next) {
        stopTask();
        task = next;
    }

    private void stopTask() {
        if (task != null && level() instanceof ServerLevel level) task.stop(this, level);
        task = null;
        getNavigation().stop();
    }

    private void wanderAway() {
        ServerPlayer p = friendPlayer();
        if (p != null) wander(p, 1.0);
        actionTimer = 20 * 8;
    }

    int playTicks() { return playTicks; }

    void skipTo(int minutes) {
        stopTask();
        finale = 0;
        scaryTimer = 20 * 10;
        playTicks = minutes * Story.MINUTE;
        nextEvent = 0;
        while (nextEvent < Story.EVENTS.length && Story.EVENTS[nextEvent].minute() < minutes) nextEvent++;
    }

    private void chase() {
        finale = 2;
        ServerPlayer p = friendPlayer();
        if (p != null && level() instanceof ServerLevel level) {
            Chaos.start(level, p.blockPosition());
            p.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 20 * 100, 0));
        }
        start(new Scary.Chase());
    }

    void ending() {
        finale = 3;
        start(new Scary.Goodbye());
    }

    private void startFinale(ServerLevel level, ServerPlayer p) {
        finale = 1;
        finaleTicks = 0;
        mystery = null;
        lines.clear();
        lineTimer = 0;
        stopTask();
        level.getServer().getCommands().performPrefixedCommand(
                level.getServer().createCommandSourceStack().withSuppressedOutput(), "time set midnight");
        var bolt = EntityType.LIGHTNING_BOLT.create(level, EntitySpawnReason.EVENT);
        if (bolt != null) {
            BlockPos at = Spots.beside(level, p, 8);
            bolt.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0F, 0F);
            bolt.setVisualOnly(true);
            level.addFreshEntity(bolt);
        }
        BlockPos spot = Spots.beside(level, p, 4);
        teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
        say("ik heb nagedacht");
        say("jij gaat ooit ook op verlaten drukken");
        say("blijf je voor altijd bij mij? ja of nee");
    }

    /** Voor de commando's: meteen een eng moment. */
    boolean doNow(String name) {
        ServerPlayer p = friendPlayer();
        if (p == null || stage != PLAYING || !(level() instanceof ServerLevel level)) return false;
        if (name.equals("einde")) {
            startFinale(level, p);
            return true;
        }
        Scary.Act act = Scary.create(name, this, level, p, Math.max(3, Story.phase(playTicks)));
        if (act == null) return false;
        start(act);
        return true;
    }

    /** Kiest een eng moment dat hij niet net heeft gedaan. Hoe later de fase, hoe vaker en erger. */
    private void scare(ServerLevel level, ServerPlayer p) {
        int phase = Story.phase(playTicks);
        if (phase < 2 || phase > 4) return;
        if (p.isSleeping() && phase >= 3) {
            start(new Scary.Bed(phase));
            return;
        }
        if (--scaryTimer > 0 || !lines.isEmpty()) return;
        boolean indoors = !level.canSeeSky(p.blockPosition().above());
        String[] pool = switch (phase) {
            case 2 -> new String[] {"raam", "deur", "bord"};
            case 3 -> new String[] {"raam", "deur", "torch", "staren", "wegrennen", "bord", "diamant",
                    "achterje", "geluiden", "nadoen", "kist"};
            default -> new String[] {"raam", "deur", "torch", "staren", "wegrennen", "bord", "diamant", "nepweg", "slaan",
                    "achterje", "geluiden", "nadoen", "kist", "sluipen", "graf", "jenaam"};
        };
        for (int tries = 0; tries < 12; tries++) {
            String name = pool[random.nextInt(pool.length)];
            // als je binnen zit komt hij vaker aan raam of deur
            if (indoors && tries < 3) name = random.nextBoolean() ? "raam" : "deur";
            if (recent.contains(name) && tries < 9) continue;
            Scary.Act act = Scary.create(name, this, level, p, phase);
            if (act == null) continue;
            recent.add(name);
            if (recent.size() > 2) recent.poll();
            start(act);
            break;
        }
        scaryTimer = 20 * switch (phase) {
            case 2 -> 90 + random.nextInt(50);
            case 3 -> 35 + random.nextInt(30);
            default -> 18 + random.nextInt(20);
        };
    }

    /** Alleen voor de testserver: laat elk moment een keer draaien met een nepspeler. */
    String selfTest(ServerLevel level, ServerPlayer fake) {
        StringBuilder out = new StringBuilder();
        for (String name : Scary.NAMES) out.append(name).append('=').append(testTask(Scary.create(name, this, level, fake, 4), level, fake)).append(' ');
        chase();
        task = null;
        out.append("chaos=ok ");
        out.append("jacht=").append(testTask(new Scary.Chase(), level, fake));
        out.append(" hout=").append(testTask(new Tasks.Craft(), level, fake));
        out.append(" koken=").append(testTask(new Tasks.Cook(), level, fake));
        out.append(" dier=").append(testTask(Tasks.leadToAnimal(this, level, fake), level, fake));
        out.append(" ruine=").append(Tasks.buildRuin(this, level, fake) != null);
        startFinale(level, fake);
        return out.append(" einde=ok").toString();
    }

    private String testTask(Tasks.Task t, ServerLevel level, ServerPlayer fake) {
        if (t == null) return "nvt";
        try {
            for (; t.age < Math.min(t.limit, 1500) && !isRemoved(); t.age++) if (t.tick(this, level, fake)) break;
            t.stop(this, level);
            task = null;
            return "ok";
        } catch (RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().error("zelftest", e);
            return "FOUT";
        }
    }

    /** Start een verhaalmoment. false = nu niet mogelijk. */
    private boolean run(Story.Event event, ServerLevel level, ServerPlayer p) {
        mystery = event.answer();
        mysteryTicks = 20 * 120;
        switch (event.kind()) {
            case ANIMAL -> {
                Tasks.Lead lead = Tasks.leadToAnimal(this, level, p);
                if (lead == null) return false;
                say(event.line());
                start(lead);
            }
            case RUIN -> {
                BlockPos ruin = Tasks.buildRuin(this, level, p);
                if (ruin == null) return false;
                say(event.line());
                start(new Tasks.Lead(ruin.offset(0, 0, 3), null, "hier woonde ik.", "met iemand"));
            }
            case GIFT -> {
                boolean flower = event.line().contains("bloem");
                start(new Tasks.Give(flower ? new ItemStack(Items.POPPY) : new ItemStack(Items.BREAD, 4), event.line()));
            }
            default -> {
                stopTask();
                getNavigation().moveTo(p, 1.0);
                actionTimer = 20 * 10;
                say(event.line());
            }
        }
        return true;
    }

    /** In de buurt blijven zonder te volgen, en doen wat een speler doet. */
    private void play(ServerLevel level, ServerPlayer p, double dist) {
        playTicks++;
        if (mystery != null && --mysteryTicks <= 0) mystery = null;
        if (finale == 0 && Story.phase(playTicks) >= 5) startFinale(level, p);
        if (finale == 1 && lines.isEmpty() && ++finaleTicks > 20 * 30) { // geen antwoord
            say("dat is ook een antwoord");
            chase();
        }
        // na herladen van de wereld het einde weer oppakken
        if (task == null && finale == 2) chase();
        if (task == null && finale == 3) ending();
        boolean acting = task instanceof Scary.Act;
        if (dist > 48 && !acting) {
            stopTask();
            BlockPos spot = Spots.beside(level, p, -14); // achter de speler
            teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            return;
        }
        boolean leading = task instanceof Tasks.Lead;

        // monsters gaan voor
        if (tickCount % 10 == 0 && finale == 0 && !acting && !leading && !(task instanceof Tasks.Defend)) {
            var monster = Tasks.threat(level, p);
            if (monster != null) {
                if (random.nextInt(3) == 0) say(pick("pas op!", "ik heb hem", "achter mij"));
                start(new Tasks.Defend(monster));
            }
        }
        // verhaal op de tijdlijn (ongeveer elke 2 a 3 minuten)
        if (nextEvent < Story.EVENTS.length && playTicks >= Story.EVENTS[nextEvent].minute() * Story.MINUTE
                && finale == 0 && !acting && !leading && !(task instanceof Tasks.Mine) && !(task instanceof Tasks.Defend) && lines.isEmpty()) {
            if (run(Story.EVENTS[nextEvent], level, p)) nextEvent++;
            else playTicks -= 200;
        }
        if (--chatterTimer <= 0 && !(task instanceof Tasks.Mine) && finale == 0 && !acting && lines.isEmpty() && mystery == null) {
            chatterTimer = 20 * (45 + random.nextInt(50));
            say(pick(Story.CHATTER[Story.phase(playTicks) - 1]));
        }

        if (finale == 0 && !(task instanceof Scary.Act) && !(task instanceof Tasks.Lead) && !(task instanceof Tasks.Defend)) scare(level, p);
        if (finale == 1 && task == null) {
            if (dist > 4 && tickCount % 10 == 0) getNavigation().moveTo(p, 1.0);
            return;
        }
        if (task != null) {
            try {
                Tasks.Task current = task;
                boolean done = current.tick(this, level, p);
                current.age++;
                // een taak kan zelf een nieuwe starten
                if (isAlive() && task == current && (done || current.age > current.limit)) stopTask();
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().error("Player 0 taak mislukt", e);
                task = null;
            }
            return;
        }
        if (!lines.isEmpty()) return; // stilstaan om te typen
        if (mineAfterTalk != null) {
            start(new Tasks.Mine(mineAfterTalk, new ItemStack(Items.STONE_AXE), 40, 5));
            mineAfterTalk = null;
            return;
        }
        if (dist > 18) {
            if (tickCount % 20 == 0) getNavigation().moveTo(p, 1.3);
            return;
        }
        if (--actionTimer > 0) return;
        actionTimer = 30 + random.nextInt(70);
        hold(ItemStack.EMPTY);
        switch (random.nextInt(14)) {
            case 0, 1 -> wander(p, 1.0);
            case 2 -> lookSomewhere();
            case 3 -> {
                swing(InteractionHand.MAIN_HAND);
                getJumpControl().jump();
            }
            case 4 -> {
                if (dist < 6) crouchTicks = 24;
                else wander(p, 1.3);
            }
            case 5, 6, 7 -> {
                BlockPos tree = Tasks.findTree(level, blockPosition());
                if (tree != null) start(new Tasks.Mine(tree, new ItemStack(Items.STONE_AXE), 40, 5));
                else wander(p, 1.0);
            }
            case 8 -> {
                BlockPos grass = Tasks.findGrass(level, this, p.blockPosition());
                if (grass != null) start(new Tasks.Mine(grass, new ItemStack(Items.STONE_SHOVEL), 14, 1));
            }
            case 9 -> {
                if (wood > 0) start(new Tasks.Craft());
            }
            case 10 -> {
                if (random.nextInt(3) == 0) start(new Tasks.Cook());
            }
            case 11 -> { // eten
                hold(new ItemStack(Items.BREAD));
                playSound(SoundEvents.GENERIC_EAT.value(), 0.8F, 1F);
                actionTimer = 35;
            }
            case 12 -> {
                if (wood >= 3 && random.nextBoolean()) {
                    wood -= 3;
                    start(new Tasks.Give(new ItemStack(Items.OAK_PLANKS, 12), "planken voor je huis"));
                } else if (level.getMaxLocalRawBrightness(p.blockPosition()) < 7) {
                    start(new Tasks.Give(new ItemStack(Items.TORCH, 8), "het is donker, hier"));
                }
            }
            default -> getNavigation().stop();
        }
    }

    private void wander(ServerPlayer p, double speed) {
        double angle = random.nextDouble() * Math.PI * 2;
        double r = 4 + random.nextDouble() * 9;
        BlockPos spot = Spots.near((ServerLevel) level(), p.getX() + Math.cos(angle) * r, p.getY(), p.getZ() + Math.sin(angle) * r);
        if (spot != null) getNavigation().moveTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5, speed);
    }

    private void lookSomewhere() {
        double angle = random.nextDouble() * Math.PI * 2;
        lookX = getX() + Math.cos(angle) * 5;
        lookZ = getZ() + Math.sin(angle) * 5;
        lookY = getEyeY() + random.nextDouble() * 3 - 1.5;
        lookAwayTicks = 14 + random.nextInt(20);
    }

    private void chatTick(ServerLevel level) {
        if (lines.isEmpty() || task instanceof Tasks.Mine) return;
        if (lineTimer == 0) lineTimer = lines.peek().delay();
        if (--lineTimer == 0) {
            Summoning.broadcast(level.getServer(), Component.literal("<Player 0> " + lines.poll().text()));
        }
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float amount) {
        // /kill moet blijven werken; verder doet slaan geen schade
        if (source.is(DamageTypes.GENERIC_KILL) || source.is(DamageTypes.FELL_OUT_OF_WORLD)) {
            return super.hurtServer(level, source, amount);
        }
        if (source.getEntity() instanceof ServerPlayer && lines.isEmpty()) {
            say(pick("au", "hey!", "waarom sla je me?"));
        }
        return false;
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("Stage", stage);
        output.putInt("PlayTicks", playTicks);
        output.putInt("NextEvent", nextEvent);
        output.putInt("Finale", finale);
        output.putInt("Wood", wood);
        if (table != null) output.putLong("Table", table.asLong());
        if (furnace != null) output.putLong("Furnace", furnace.asLong());
        if (friend != null) output.putString("Friend", friend.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        stage = input.getIntOr("Stage", ARRIVING);
        playTicks = input.getIntOr("PlayTicks", 0);
        nextEvent = input.getIntOr("NextEvent", 0);
        finale = input.getIntOr("Finale", 0);
        setInvisible(false);
        wood = input.getIntOr("Wood", 0);
        long t = input.getLongOr("Table", Long.MIN_VALUE), f = input.getLongOr("Furnace", Long.MIN_VALUE);
        table = t == Long.MIN_VALUE ? null : BlockPos.of(t);
        furnace = f == Long.MIN_VALUE ? null : BlockPos.of(f);
        String id = input.getStringOr("Friend", "");
        friend = id.isEmpty() ? null : UUID.fromString(id);
    }
}
