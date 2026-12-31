package nl.neblo09.escaperoom;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpreadingSnowyDirtBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Eén potje: bouwen, vier kamers, en de wereld weer netjes terugzetten. */
final class Spel {
    static final int TIJD = 20 * 180;
    static final int UIT = 0, BOUWEN = 1, SPELEN = 2, EINDE = 3;
    private static final int DICHT = 66, KLAAR = 84;
    private static final String[] TELNAAM = {"SCHEDELS", "POMPOENEN", "DIAMANTEN"}, TELKLEUR = {"white", "gold", "aqua"};
    private static final String[] HINT = {"Tel de kaarsen", "Kijk omhoog", "Tel alles in deze kamer", "Spring!"};
    private static final int[] TERUG_Z = {0, 6, 25, 34};

    private record Taak(int op, Runnable doe) {}

    static int fase = UIT, tijd, kamer;
    static Bouwplan plan;
    static Opslag oud;
    static ServerLevel l;
    static BlockPos plaat = BlockPos.ZERO;
    static Direction voor = Direction.NORTH;
    static int goed, lavaKlok, lavaHoogte;
    static final int[] teller = new int[3];
    private static int klok, inKamer;
    private static final boolean[] ingedrukt = new boolean[4], kapot = new boolean[Bouwplan.RIJEN];
    private static final List<BlockPos> gras = new ArrayList<>();
    private static final List<Taak> taken = new ArrayList<>();
    private static final Set<UUID> opPlaat = new HashSet<>();
    private static final Map<UUID, Integer> herstelSpelers = new HashMap<>();
    private static Opslag herstel;
    private static int opruimen;
    private static ServerBossEvent balk;

    // ---------------- hulpjes ----------------
    static BlockPos w(BlockPos b) { return w(b.getX(), b.getY(), b.getZ()); }
    static BlockPos w(int x, int y, int z) { return plaat.relative(voor, z).relative(voor.getClockWise(), x).above(y); }

    static Vec3 lokaal(Vec3 at) {
        Vec3 d = at.subtract(Vec3.atBottomCenterOf(plaat));
        Direction re = voor.getClockWise();
        return new Vec3(d.x * re.getStepX() + d.z * re.getStepZ(), d.y, d.x * voor.getStepX() + d.z * voor.getStepZ());
    }

    private static void zet(BlockPos lok, String blok) {
        String s = blok.replace("{voor}", voor.getName()).replace("{achter}", voor.getOpposite().getName());
        l.setBlock(w(lok), Opslag.blok(l, s), Opslag.STIL);
    }

    private static void na(int ticks, Runnable r) { taken.add(new Taak(klok + ticks, r)); }

    static List<ServerPlayer> spelers() {
        List<ServerPlayer> uit = new ArrayList<>();
        if (oud != null) for (UUID u : oud.spelers.keySet()) {
            ServerPlayer p = l.getServer().getPlayerList().getPlayer(u);
            if (p != null) uit.add(p);
        }
        return uit;
    }

    private static void klank(Vec3 at, String naam, float volume, float toon) {
        l.playSound(null, at.x, at.y, at.z, SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(naam)), SoundSource.BLOCKS, volume, toon);
    }

    private static void klankAllen(String naam, float volume, float toon) { for (ServerPlayer p : spelers()) klank(p.position(), naam, volume, toon); }

    private static void stof(BlockPos b, BlockState st, int n) {
        l.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, st), b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, n, 0.35, 0.35, 0.35, 0.05);
    }

    private static void effect(ServerPlayer p, Holder<MobEffect> e, int ticks, int sterk) {
        p.addEffect(new MobEffectInstance(e, ticks, sterk, false, false, false));
    }

    private static void titel(String groot, ChatFormatting kleur, String klein, int blijf) {
        for (ServerPlayer p : spelers()) {
            p.connection.send(new ClientboundSetTitlesAnimationPacket(3, blijf, 8));
            p.connection.send(new ClientboundSetSubtitleTextPacket(Component.literal(klein)));
            p.connection.send(new ClientboundSetTitleTextPacket(Component.literal(groot).withStyle(kleur, ChatFormatting.BOLD)));
        }
    }

    private static void commando(String c) {
        l.getServer().getCommands().performPrefixedCommand(l.getServer().createCommandSourceStack().withLevel(l).withSuppressedOutput(), c);
    }

    private static void naar(ServerPlayer p, double x, double y, double z) {
        Vec3 m = Vec3.atBottomCenterOf(plaat).add(Vec3.atLowerCornerOf(voor.getUnitVec3i()).scale(z)).add(Vec3.atLowerCornerOf(voor.getClockWise().getUnitVec3i()).scale(x)).add(0, y, 0);
        p.stopRiding();
        p.teleportTo(l, m.x, m.y, m.z, Set.of(), p.getYRot(), p.getXRot(), true);
        p.setDeltaMovement(Vec3.ZERO);
        p.fallDistance = 0;
        p.clearFire();
    }

    static String klokTekst(int ticks) {
        int s = (ticks + 19) / 20;
        return s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    // ---------------- server ----------------
    static void serverStart(MinecraftServer s) {
        fase = UIT;
        taken.clear();
        opPlaat.clear();
        herstelSpelers.clear();
        herstel = Opslag.lees(s);
        if (herstel == null) return;
        for (ServerLevel x : s.getAllLevels()) if (Opslag.naam(x).equals(herstel.wereld)) {
            herstel.allesTerug(x);
            herstelSpelers.putAll(herstel.spelers);
            LogUtils.getLogger().info("escaperoom: wereld hersteld na een onverwachte stop");
        }
        Opslag.wis(s);
    }

    static void erbij(ServerPlayer p) {
        opPlaat.add(p.getUUID()); // niet meteen beginnen als je op een plaat inlogt
        Integer g = herstelSpelers.remove(p.getUUID());
        if (g == null) return;
        p.setGameMode(GameType.byId(g));
        p.teleportTo(herstel.plaat.getX() + 0.5, herstel.plaat.getY(), herstel.plaat.getZ() + 0.5);
        opruimen = 60;
    }

    static void weg(ServerPlayer p) {
        if (fase == UIT || !oud.spelers.containsKey(p.getUUID())) return;
        eruit(p, true);
        if (oud.spelers.isEmpty()) meteenStoppen();
    }

    private static void eruit(ServerPlayer p, boolean verplaats) {
        Integer g = oud.spelers.remove(p.getUUID());
        if (g != null) p.setGameMode(GameType.byId(g));
        balk.removePlayer(p);
        opPlaat.add(p.getUUID());
        if (verplaats) p.snapTo(plaat.getX() + 0.5, plaat.getY(), plaat.getZ() + 0.5);
    }

    static void tick(MinecraftServer s) {
        if (opruimen > 0 && --opruimen == 0)
            s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSuppressedOutput(), "kill @e[type=text_display,tag=escaperoom]");
        for (ServerPlayer p : List.copyOf(s.getPlayerList().getPlayers())) {
            BlockPos b = p.blockPosition();
            boolean op = p.isAlive() && !p.isSpectator() && p.onGround() && p.level().getBlockState(b).is(Blocks.STONE_PRESSURE_PLATE);
            if (!op) opPlaat.remove(p.getUUID());
            else if (opPlaat.add(p.getUUID()) && fase == UIT) start(p, b);
        }
        if (fase == UIT) return;
        try {
            stap();
        } catch (RuntimeException e) { // liever de wereld heel dan een half potje
            LogUtils.getLogger().error("escaperoom", e);
            Proef.fout();
            meteenStoppen();
        }
    }

    // ---------------- begin ----------------
    private static void start(ServerPlayer p, BlockPos b) {
        ServerLevel lv = p.level();
        if (b.getY() + Bouwplan.ONDER < lv.getMinY() || b.getY() + Bouwplan.BOVEN > lv.getMaxY()) {
            p.displayClientMessage(Component.literal("Te hoog of te laag voor een escape room"), true);
            return;
        }
        l = lv;
        plaat = b.immutable();
        voor = p.getDirection();
        plan = new Bouwplan();
        klok = goed = lavaKlok = inKamer = 0;
        lavaHoogte = -1;
        kamer = 1;
        tijd = TIJD;
        taken.clear();
        Arrays.fill(teller, 0);
        Arrays.fill(ingedrukt, false);
        Arrays.fill(kapot, false);
        oud = new Opslag();
        gras.clear();
        oud.plaat = plaat;
        oud.wereld = Opslag.naam(l);
        for (BlockPos c : plan.cellen.keySet()) oud.neemOp(l, w(c));
        // gras onder de vloer sterft af zonder licht; ook dat komt straks terug
        for (BlockPos c : plan.cellen.keySet()) {
            BlockPos onder = w(c.below());
            if (!plan.cellen.containsKey(c.below()) && l.getBlockState(onder).getBlock() instanceof SpreadingSnowyDirtBlock) {
                oud.neemOp(l, onder);
                gras.add(onder);
            }
        }

        AABB doos = AABB.encapsulatingFullBlocks(w(-Bouwplan.X, Bouwplan.ONDER, Bouwplan.Z0), w(Bouwplan.X, Bouwplan.BOVEN, Bouwplan.Z1));
        balk = new ServerBossEvent(Component.literal(""), BossEvent.BossBarColor.GREEN, BossEvent.BossBarOverlay.PROGRESS);
        for (ServerPlayer q : l.players()) {
            if (q.isSpectator() || !q.isAlive() || q != p && !doos.intersects(q.getBoundingBox())) continue;
            oud.spelers.put(q.getUUID(), q.gameMode.getGameModeForPlayer().getId());
        }
        oud.schrijf(l.getServer());
        for (ServerPlayer q : spelers()) {
            q.setGameMode(GameType.ADVENTURE);
            Vec3 at = lokaal(q.position());
            if (Math.abs(at.x) > 4 || Math.abs(at.z) > 3.5 || at.y < -0.5 || at.y > 3) naar(q, 0, 0, 0);
        }
        // dieren en mobs gaan aan de kant, zodat ze niet in het bedrock stikken
        BlockPos kant = w(0, 0, -9);
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, kant.getX(), kant.getZ());
        for (Mob m : l.getEntitiesOfClass(Mob.class, doos)) m.teleportTo(kant.getX() + 0.5, y, kant.getZ() + 0.5);

        fase = BOUWEN;
        bouwen();
    }

    private static void bouwen() {
        klank(Vec3.atCenterOf(plaat), "block.stone_pressure_plate.click_on", 1, 0.6F);
        klank(Vec3.atCenterOf(plaat), "entity.warden.sonic_charge", 1.5F, 0.6F);
        int later = 0;
        for (var e : plan.cellen.entrySet()) {
            BlockPos c = e.getKey();
            String blok = e.getValue();
            if (c.getZ() > Bouwplan.DEUR1 || c.getY() < -1) { // de rest komt pas als jij het niet meer ziet
                na(DICHT + later++ / 500, () -> zet(c, blok));
                continue;
            }
            boolean muur = c.getY() == -1 || c.getY() == 5 || Math.abs(c.getX()) == 5 || Math.abs(c.getZ()) == 5;
            int t = c.getY() < 0 ? plan.r.nextInt(12) : 12 + c.getY() * 7 + plan.r.nextInt(c.getY() == 5 ? 14 : 8);
            if (!muur) {
                na(c.getY() * 5, () -> zet(c, Bouwplan.LUCHT));
                if (!blok.equals(Bouwplan.LUCHT)) na(DICHT + plan.r.nextInt(12), () -> { zet(c, blok); klank(Vec3.atCenterOf(w(c)), "block.stone.place", 0.8F, 1.2F); });
                continue;
            }
            na(t, () -> {
                zet(c, blok);
                if (plan.r.nextInt(3) == 0) stof(w(c), Blocks.BEDROCK.defaultBlockState(), 6);
                if (plan.r.nextInt(5) == 0) klank(Vec3.atCenterOf(w(c)), "block.deepslate.place", 1, 0.5F + plan.r.nextFloat() * 0.3F);
            });
        }
        na(DICHT - 2, () -> klankAllen("block.iron_door.close", 1.5F, 0.5F));
        na(KLAAR, () -> {
            fase = SPELEN;
            titel("ESCAPE ROOM", ChatFormatting.RED, "Je hebt 3 minuten", 40);
            klankAllen("block.bell.use", 2, 0.5F);
            for (ServerPlayer p : spelers()) balk.addPlayer(p);
        });
    }

    // ---------------- elke tick ----------------
    private static void stap() {
        klok++;
        for (ServerPlayer p : spelers()) {
            if (!p.isAlive() || p.level() != l) eruit(p, false);
            else if (klok % 10 == 1) {
                effect(p, MobEffects.RESISTANCE, 40, 4);
                effect(p, MobEffects.FIRE_RESISTANCE, 40, 0);
            }
        }
        if (oud.spelers.isEmpty()) {
            meteenStoppen();
            return;
        }
        List<Taak> nu = new ArrayList<>();
        taken.removeIf(t -> t.op <= klok && nu.add(t));
        for (Taak t : nu) {
            if (fase == UIT) return;
            t.doe.run();
        }
        if (fase != SPELEN) return;

        tijd--;
        inKamer++;
        balk();
        if (tijd <= 0) {
            verloren();
            return;
        }
        for (ServerPlayer p : spelers()) {
            Vec3 at = lokaal(p.position());
            boolean buiten = Math.abs(at.x) > 5 || at.z < -5 || at.z > Bouwplan.Z1 || at.y > Bouwplan.BOVEN || at.y < Bouwplan.ONDER;
            boolean gevallen = at.y < -2.5 && at.z > Bouwplan.DEUR1;
            if (buiten || gevallen) {
                naar(p, 0, 0, gevallen && !buiten ? 6 : TERUG_Z[kamer - 1]);
                klank(p.position(), "entity.player.hurt_on_fire", 1, 1);
                klank(p.position(), "entity.enderman.teleport", 1, 0.8F);
            }
        }
        if (inKamer == 20 * 25 && kamer < 4)
            for (ServerPlayer p : spelers()) p.displayClientMessage(Component.literal("Hint: " + HINT[kamer - 1]).withStyle(ChatFormatting.YELLOW), true);
        switch (kamer) {
            case 1 -> kleuren();
            case 2 -> brug();
            case 3 -> tellen();
            default -> lava();
        }
    }

    private static void balk() {
        balk.setProgress(Math.max(0, tijd / (float) TIJD));
        if (tijd % 20 != 0) return;
        int s = tijd / 20;
        balk.setName(Component.literal("Kamer " + kamer + "/4   " + klokTekst(tijd)).withStyle(s <= 30 ? ChatFormatting.RED : ChatFormatting.WHITE, ChatFormatting.BOLD));
        balk.setColor(s <= 30 ? BossEvent.BossBarColor.RED : s <= 90 ? BossEvent.BossBarColor.YELLOW : BossEvent.BossBarColor.GREEN);
        if (s == 60) titel("", ChatFormatting.RED, "Nog 1 minuut", 30);
        if (s <= 30 && s > 0) klankAllen("block.note_block.hat", 1, s <= 10 ? 1.6F : 1);
        if (s <= 10 && s > 0) titel("" + s, ChatFormatting.RED, "", 14);
    }

    /** true op het moment dat een knop wordt ingedrukt */
    private static boolean knop(int i, int x, int z) {
        BlockState st = l.getBlockState(w(x, 1, z));
        boolean aan = st.hasProperty(BlockStateProperties.POWERED) && st.getValue(BlockStateProperties.POWERED);
        boolean nieuw = aan && !ingedrukt[i];
        ingedrukt[i] = aan;
        return nieuw;
    }

    private static void verder(int deur) {
        kamer++;
        inKamer = 0;
        Arrays.fill(ingedrukt, false);
        klankAllen("entity.player.levelup", 1, 1.2F);
        klankAllen("block.piston.contract", 1.5F, 0.5F);
        int n = 0;
        for (int y = 2; y >= 0; y--) for (int x = -1; x <= 1; x++) {
            BlockPos c = new BlockPos(x, y, deur);
            na(4 + n++, () -> {
                stof(w(c), l.getBlockState(w(c)), 14);
                zet(c, Bouwplan.LUCHT);
                if (l.getBlockState(w(c.offset(0, 0, -1))).is(Blocks.STONE_BUTTON)) zet(c.offset(0, 0, -1), Bouwplan.LUCHT);
                klank(Vec3.atCenterOf(w(c)), "block.deepslate.break", 1.2F, 0.6F);
            });
        }
    }

    private static void kleuren() {
        for (int i = 0; i < 4; i++) {
            if (!knop(i, Bouwplan.KNOP_X[i], Bouwplan.DEUR1 - 1)) continue;
            if (plan.volgorde.get(goed) == i) {
                goed++;
                klankAllen("block.note_block.pling", 1.5F, 0.6F + goed * 0.25F);
            } else {
                goed = 0;
                klankAllen("block.note_block.bass", 2, 0.5F);
                klankAllen("block.fire.extinguish", 0.7F, 1);
            }
            for (int j = 0; j < 4; j++) zet(new BlockPos(Bouwplan.KNOP_X[j], 3, Bouwplan.DEUR1), "redstone_lamp[lit=" + (j < goed) + "]");
            if (goed == 4) {
                verder(Bouwplan.DEUR1);
                return;
            }
        }
    }

    private static void brug() {
        boolean over = false;
        for (ServerPlayer p : spelers()) {
            if (!p.onGround()) continue;
            Vec3 at = lokaal(p.position());
            over |= at.z > Bouwplan.DEUR2 - 2.6 && at.y > -0.1;
            AABB voeten = p.getBoundingBox().move(0, -0.1, 0);
            for (int i = 0; i < Bouwplan.RIJEN; i++) {
                int rij = i, x = plan.linksVeilig[i] ? 1 : -2, z = Bouwplan.rijZ(i);
                if (kapot[i] || !AABB.encapsulatingFullBlocks(w(x, -1, z), w(x + 1, -1, z + 1)).intersects(voeten)) continue;
                kapot[i] = true;
                na(3, () -> {
                    for (int a = 0; a < 2; a++) for (int b = 0; b < 2; b++) {
                        BlockPos c = new BlockPos(x + a, -1, Bouwplan.rijZ(rij) + b);
                        stof(w(c), l.getBlockState(w(c)), 25);
                        zet(c, Bouwplan.LUCHT);
                    }
                    klankAllen("block.glass.break", 2, 0.8F);
                });
            }
        }
        if (over) {
            verder(Bouwplan.DEUR2);
            for (int i = 0; i < 3; i++) telbord(i);
        }
    }

    private static void telbord(int i) {
        commando("kill @e[type=text_display,tag=escaperoom_" + i + "]");
        Vec3 at = Vec3.atBottomCenterOf(w(Bouwplan.TEL_X[i], 2, Bouwplan.DEUR3 - 1)).add(Vec3.atLowerCornerOf(voor.getUnitVec3i()).scale(0.45));
        commando(String.format(java.util.Locale.ROOT, "summon text_display %.3f %.3f %.3f {Tags:[\"escaperoom\",\"escaperoom_%d\"],Rotation:[%.1ff,0f],"
                        + "brightness:{sky:15,block:15},background:0,transformation:{left_rotation:[0f,0f,0f,1f],right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.4f,1.4f,1.4f]},"
                        + "text:[{text:\"%s\\n\",color:\"%s\",bold:true},{text:\"%d\",color:\"green\",bold:true}]}",
                at.x, at.y, at.z, i, voor.getOpposite().toYRot(), TELNAAM[i], TELKLEUR[i], teller[i]));
    }

    private static void tellen() {
        for (int i = 0; i < 3; i++) {
            if (!knop(i, Bouwplan.TEL_X[i], Bouwplan.DEUR3 - 1)) continue;
            teller[i] = (teller[i] + 1) % 6;
            telbord(i);
            klankAllen("block.note_block.hat", 1.5F, 0.8F + teller[i] * 0.15F);
        }
        if (!Arrays.equals(teller, plan.aantal)) return;
        verder(Bouwplan.DEUR3);
        na(6, () -> commando("kill @e[type=text_display,tag=escaperoom]"));
    }

    private static void lava() {
        if (lavaKlok == 0) {
            boolean binnen = false;
            for (ServerPlayer p : spelers()) binnen |= lokaal(p.position()).z > Bouwplan.DEUR3 + 1.5;
            if (!binnen) return;
            for (ServerPlayer p : spelers()) if (lokaal(p.position()).z < Bouwplan.DEUR3 + 1) naar(p, 0, 0, 34);
            for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) zet(new BlockPos(x, y, Bouwplan.DEUR3), Bouwplan.BEDROCK);
            klankAllen("block.iron_door.close", 2, 0.5F);
            titel("LAVA!", ChatFormatting.GOLD, "Klim naar boven", 25);
        }
        lavaKlok++;
        int hoog = lavaKlok < 80 ? -1 : Math.min(9, (lavaKlok - 80) / 45);
        if (hoog > lavaHoogte) {
            lavaHoogte = hoog;
            vulLava(hoog, true);
            klankAllen("item.bucket.empty_lava", 1.5F, 0.6F);
        }
        for (ServerPlayer p : spelers()) {
            if (w(Bouwplan.EINDE).equals(p.blockPosition())) {
                gewonnen();
                return;
            }
            if (lavaHoogte < 0 || lokaal(p.position()).y > lavaHoogte + 0.85) continue;
            for (int y = 0; y <= lavaHoogte; y++) vulLava(y, false);
            lavaHoogte = -1;
            lavaKlok = 1;
            naar(p, 0, 0, 34);
            klankAllen("entity.player.hurt_on_fire", 1, 1);
            klankAllen("block.lava.extinguish", 1.5F, 0.7F);
            return;
        }
    }

    private static void vulLava(int y, boolean erin) {
        for (int x = -4; x <= 4; x++) for (int z = Bouwplan.DEUR3 + 1; z < Bouwplan.Z1; z++) {
            BlockState st = l.getBlockState(w(x, y, z));
            if (erin ? st.isAir() : st.is(Blocks.LAVA)) zet(new BlockPos(x, y, z), erin ? "lava" : Bouwplan.LUCHT);
        }
    }

    // ---------------- einde ----------------
    private static void gewonnen() {
        fase = EINDE;
        titel("ONTSNAPT!", ChatFormatting.GREEN, "Tijd: " + klokTekst(TIJD - tijd), 70);
        klankAllen("ui.toast.challenge_complete", 1.5F, 1);
        for (ServerPlayer p : spelers()) l.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, p.getX(), p.getY() + 1, p.getZ(), 120, 0.6, 0.8, 0.6, 0.4);
        afbreken(40, true);
    }

    private static void verloren() {
        fase = EINDE;
        titel("TE LAAT", ChatFormatting.DARK_RED, "Je bent niet ontsnapt", 60);
        klankAllen("entity.generic.explode", 2, 0.5F);
        klankAllen("entity.warden.roar", 2, 0.8F);
        for (ServerPlayer p : spelers()) effect(p, MobEffects.BLINDNESS, 50, 0);
        afbreken(40, false);
    }

    /** Terug naar de drukplaat, en dan lost het bedrock laag voor laag op. */
    private static void afbreken(int wacht, boolean feest) {
        taken.clear();
        na(wacht, () -> {
            commando("kill @e[type=text_display,tag=escaperoom]");
            for (int x = -1; x <= 1; x++) for (int y = 0; y < 3; y++) zet(new BlockPos(x, y, Bouwplan.DEUR1), Bouwplan.BEDROCK);
            for (ServerPlayer p : spelers()) naar(p, 0, 0, 0);
            // eerst alle lava weg, anders vliegen de bomen die terugkomen in brand
            for (BlockPos c : plan.cellen.keySet()) if (l.getBlockState(w(c)).is(Blocks.LAVA)) zet(c, Bouwplan.LUCHT);
        });
        int t = wacht + 14;
        for (int y = Bouwplan.BOVEN; y >= Bouwplan.ONDER; y--) {
            int laag = y;
            na(t, () -> {
                for (BlockPos c : plan.cellen.keySet()) {
                    if (c.getY() != laag) continue;
                    if (c.getZ() <= Bouwplan.DEUR1 && laag >= 0 && plan.r.nextInt(3) == 0) stof(w(c), l.getBlockState(w(c)), 5);
                    oud.zetTerug(l, w(c));
                }
                if (laag <= 5) klankAllen("block.deepslate.break", 1.5F, 0.5F + 0.05F * (5 - laag));
            });
            t += y > 6 ? 1 : 4;
        }
        if (feest) for (int i = 0; i < 6; i++) {
            BlockPos b = w(i % 2 == 0 ? -4 : 4, 1, 3 + i);
            na(t - 14 + i * 5, () -> commando("summon firework_rocket " + b.getX() + " " + b.getY() + " " + b.getZ() + " {LifeTime:22,FireworksItem:{id:\"minecraft:firework_rocket\",count:1,"
                    + "components:{\"minecraft:fireworks\":{flight_duration:1,explosions:[{shape:\"large_ball\",colors:[I;65280,16766720],has_twinkle:true}]}}}}"));
        }
        na(t + 20, () -> {
            for (BlockPos b : gras) if (l.getBlockState(b).is(Blocks.DIRT)) oud.zetTerug(l, b);
            klaar();
        });
    }

    private static void klaar() {
        for (ServerPlayer p : spelers()) eruit(p, false);
        balk.removeAllPlayers();
        Opslag.wis(l.getServer());
        taken.clear();
        fase = UIT;
    }

    /** Alles in een keer terug: /escaperoom stop, uitloggen of de server die stopt. */
    static void meteenStoppen() {
        if (fase == UIT) return;
        commando("kill @e[type=text_display,tag=escaperoom]");
        for (ServerPlayer p : spelers()) if (p.isAlive() && p.level() == l) naar(p, 0, 0, 0);
        oud.allesTerug(l);
        klaar();
    }
}
