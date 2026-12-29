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
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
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
    private int lookAwayTicks;
    private double lookX, lookY, lookZ;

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
    private void say(String text) {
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
                if (has(text, "kom", "kom hier")) {
                    say("kom eraan");
                    ServerPlayer p = friendPlayer();
                    if (p != null) getNavigation().moveTo(p, 1.3);
                } else if (has(text, "hoi", "hey", "hallo", "yo")) {
                    say(pick("hey :)", "hoii", "yo"));
                    crouchTicks = 20;
                } else if (has(text, "wie ben jij", "wie ben je")) {
                    say("player 0");
                    say("gewoon een speler hoor");
                }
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
            default -> play(level, p, dist);
        }

        // hoofd
        if (lookAwayTicks > 0) {
            lookAwayTicks--;
            getLookControl().setLookAt(lookX, lookY, lookZ, 30F, 30F);
        } else if (dist < 16 && (stage != PLAYING || getNavigation().isDone())) {
            getLookControl().setLookAt(p, 30F, 30F);
        }

        if (crouchTicks > 0) crouchTicks--;
        // snel bukken = begroeten
        setPose(crouchTicks > 0 && (crouchTicks / 4) % 2 == 0 ? Pose.CROUCHING : Pose.STANDING);
        setSprinting(getNavigation().isInProgress() && dist > 10);
    }

    /** In de buurt blijven zonder te volgen, met kleine dingen die spelers doen. */
    private void play(ServerLevel level, ServerPlayer p, double dist) {
        if (dist > 48) {
            BlockPos spot = Spots.beside(level, p, -14); // achter de speler
            teleportTo(spot.getX() + 0.5, spot.getY(), spot.getZ() + 0.5);
            return;
        }
        if (dist > 20) {
            if (tickCount % 20 == 0) getNavigation().moveTo(p, 1.3);
            return;
        }
        if (--actionTimer > 0) return;
        actionTimer = 30 + random.nextInt(90);
        switch (random.nextInt(8)) {
            case 0, 1, 2 -> wander(p, 1.0);
            case 3 -> wander(p, 1.3);
            case 4 -> lookSomewhere();
            case 5 -> {
                swing(InteractionHand.MAIN_HAND);
                getJumpControl().jump();
            }
            case 6 -> {
                if (dist < 6) crouchTicks = 24;
                else wander(p, 1.0);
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
        if (lines.isEmpty()) return;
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
        if (friend != null) output.putString("Friend", friend.toString());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        stage = input.getIntOr("Stage", ARRIVING);
        String id = input.getStringOr("Friend", "");
        friend = id.isEmpty() ? null : UUID.fromString(id);
    }
}
