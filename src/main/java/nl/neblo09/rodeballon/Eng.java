package nl.neblo09.rodeballon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.Vec3;

/** De enge momenten in de village. doe() geeft false als het daar niet kan. */
final class Eng {
    static final String[] NAMEN = {"bord", "borden", "voetstappen", "deur", "deuren", "liedje", "ballon", "klok", "fluister", "lichten",
            "staren", "raam", "gastenlijst", "kloppen", "spoor", "kring", "villagerweg", "nepjoin", "taart", "ballonnen", "achter",
            "nabij", "hart", "flits", "regen"};
    private static final String STIL = "rodeballon_stil";

    private static final String[][] BORDEN = {
            {"DIT HAD JE|NIET MOETEN|DOEN", "wie heeft|zijn ballon|geknapt?", "hij was|bijna blij", "kijk niet|achter je", "je bent|vergeten|te zingen"},
            {"hij zoekt je", "sst|hij telt|tot 10", "wij hebben|je gezien", "er woont|niemand meer|in dat huis", "3 cadeautjes|3 leugens"},
            {"NIEMAND GAAT|NAAR HUIS", "hij staat|achter je", "geef hem|zijn ballon|terug", "dat is geen|villager", "ik was ook|een gast"},
            {"DIT IS JOUW|SCHULD", "blijf|voor de taart", "wij mochten|ook niet weg", "hij kent|je naam", "RENNEN HEEFT|GEEN ZIN"},
            {"NOG ÉÉN|KAARS", "HOERA|HOERA|HOERA", "JIJ BENT|HET CADEAU", "HIJ IS ER|HIJ IS ER|HIJ IS ER|HIJ IS ER", "te laat"}
    };

    /** true = klaar */
    private interface Bezig { boolean tick(ServerLevel level, ServerPlayer p, int t); }

    private static final class Loop {
        final Bezig wat;
        int t;
        Loop(Bezig wat) { this.wat = wat; }
    }

    private final Dorp dorp;
    private final List<Loop> bezig = new ArrayList<>();
    private final Map<BlockPos, BlockState> gedoofd = new LinkedHashMap<>();
    private final List<Villager> stil = new ArrayList<>();
    private final Deque<String> gelezen = new ArrayDeque<>();

    Eng(Dorp dorp) { this.dorp = dorp; }

    void tick(ServerLevel level, ServerPlayer p) {
        for (Loop l : new ArrayList<>(bezig)) if (l.wat.tick(level, p, l.t++)) bezig.remove(l);
        // villagers die na opnieuw laden nog stilstaan weer losmaken
        if (Spel.ticks % 100 == 0 && stil.isEmpty()) loslaten(level);
    }

    private void start(Bezig b) { bezig.add(new Loop(b)); }

    void herstel(ServerLevel level) {
        bezig.clear();
        lichtAan(level);
        loslaten(level);
    }

    private void lichtAan(ServerLevel level) {
        gedoofd.forEach((b, s) -> { if (level.getBlockState(b).isAir()) Hulp.zet(level, b, s); });
        gedoofd.clear();
    }

    private void loslaten(ServerLevel level) {
        for (Villager v : level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(dorp.huis.deur.o()).inflate(140))) {
            if (v.removeTag(STIL)) v.setNoAi(false);
        }
        stil.clear();
    }

    private static List<Villager> villagers(ServerLevel level, ServerPlayer p, double r) {
        List<Villager> l = level.getEntitiesOfClass(Villager.class, p.getBoundingBox().inflate(r, 12, r));
        l.removeIf(v -> v.isSleeping() || !v.isAlive());
        l.sort(Comparator.comparingDouble(p::distanceToSqr));
        return l;
    }

    private void bevries(Villager v) {
        v.addTag(STIL);
        v.setNoAi(true);
        stil.add(v);
    }

    private static BlockPos naast(ServerPlayer p, int spreiding, double afstand) {
        RandomSource r = p.getRandom();
        for (int i = 0; i < 8; i++) {
            BlockPos at = Hulp.rondom(p, r.nextInt(spreiding * 2 + 1) - spreiding, afstand + r.nextInt(3));
            if (at != null) return at;
        }
        return null;
    }

    private List<BlockPos> deuren(ServerLevel level, BlockPos rond, int r) {
        List<BlockPos> out = new ArrayList<>();
        for (BlockPos b : BlockPos.betweenClosed(rond.offset(-r, -4, -r), rond.offset(r, 5, r))) {
            BlockState s = level.getBlockState(b);
            if (s.getBlock() instanceof DoorBlock && s.is(BlockTags.WOODEN_DOORS) && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) out.add(b.immutable());
        }
        out.sort(Comparator.comparingDouble(b -> b.distSqr(rond)));
        return out;
    }

    private static void zwaai(ServerLevel level, BlockPos b) {
        BlockState s = level.getBlockState(b);
        if (s.getBlock() instanceof DoorBlock d) d.setOpen(null, level, s, b, !s.getValue(DoorBlock.OPEN));
    }

    private String bordtekst(RandomSource r) {
        String[] set = BORDEN[Spel.niveau() - 1];
        for (int i = 0; i < 12; i++) {
            String s = set[r.nextInt(set.length)];
            if (gelezen.contains(s)) continue;
            gelezen.add(s);
            if (gelezen.size() > 3) gelezen.poll();
            return s;
        }
        return set[0];
    }

    boolean doe(String naam, ServerLevel level, ServerPlayer p) {
        RandomSource r = p.getRandom();
        BlockPos hier = p.blockPosition();
        switch (naam) {
            case "bord" -> {
                if (!Hulp.bord(level, naast(p, 50, 6), p, bordtekst(r))) return false;
                Hulp.geluid(level, hier, SoundEvents.WOOD_PLACE, 1F, 0.6F);
            }
            case "borden" -> {
                int n = 0;
                for (int h = 0; h < 360; h += 45) if (Hulp.bord(level, Hulp.rondom(p, h, 4), p, bordtekst(r))) n++;
                if (n == 0) return false;
                Hulp.geluid(level, hier, SoundEvents.WOOD_PLACE, 2F, 0.4F);
                Hulp.effect(p, MobEffects.DARKNESS, 40, 0);
            }
            case "voetstappen" -> start((l, q, t) -> {
                if (t % 7 == 0) {
                    BlockPos at = Hulp.rondom(q, 180, Math.max(1.5, 11 - t * 0.12));
                    if (at != null) Hulp.geluid(l, at, l.getBlockState(at.below()).getSoundType().getStepSound(), 1.4F, 0.6F);
                }
                if (t == 85) Hulp.geluid(l, q.blockPosition(), SoundEvents.PLAYER_BREATH, 1.4F, 0.5F);
                return t > 85;
            });
            case "deur" -> {
                List<BlockPos> d = deuren(level, hier, 14);
                if (d.isEmpty()) return false;
                zwaai(level, d.get(r.nextInt(d.size())));
            }
            case "deuren" -> {
                List<BlockPos> d = deuren(level, hier, 26);
                if (d.isEmpty()) return false;
                start((l, q, t) -> { // allemaal tegelijk, drie keer
                    if (t % 9 == 0) d.forEach(b -> zwaai(l, b));
                    return t >= 27;
                });
            }
            case "kloppen" -> {
                List<BlockPos> d = deuren(level, hier, 14);
                if (d.isEmpty()) return false;
                BlockPos b = d.get(0);
                int keer = 3 + Spel.niveau() * 2;
                start((l, q, t) -> {
                    if (t % 10 == 0) Hulp.geluid(l, b, SoundEvents.ZOMBIE_ATTACK_WOODEN_DOOR, 1F + t / 80F, 0.8F);
                    if (t < keer * 10) return false;
                    if (!l.getBlockState(b).isAir()) zwaai(l, b);
                    return true;
                });
            }
            case "liedje" -> {
                List<int[]> g = dorp.gebouwen(hier);
                BlockPos b = g.isEmpty() ? hier.offset(9, 0, 9) : new BlockPos((g.get(0)[0] + g.get(0)[3]) / 2, g.get(0)[1] + 1, (g.get(0)[2] + g.get(0)[5]) / 2);
                Hulp.geluid(level, b, BallonMod.LIEDJE_VER.get(), 1.8F, 0.9F);
            }
            case "ballon" -> {
                BlockPos at = naast(p, 40, 15);
                if (at == null) return false;
                Ballon.maak(level, at.getBottomCenter().add(0, 0.5, 0), Ballon.VOLGEN);
            }
            case "ballonnen" -> {
                List<BlockPos> d = deuren(level, hier, 30);
                int n = 0;
                for (BlockPos b : d) {
                    for (Direction kant : Direction.Plane.HORIZONTAL) {
                        BlockPos at = b.relative(kant).relative(kant.getClockWise());
                        if (level.getBlockState(at).isAir() && Hulp.staanbaar(level, at)) {
                            level.setBlockAndUpdate(at, BallonBlok.staand());
                            n++;
                            break;
                        }
                    }
                }
                if (n == 0) return false;
                Hulp.geluid(level, hier, BallonMod.GIECHEL.get(), 1.4F, 1F);
            }
            case "klok" -> {
                int keer = Spel.niveau() * 2 + 1;
                BlockPos b = hier.offset(r.nextInt(21) - 10, 2, r.nextInt(21) - 10);
                start((l, q, t) -> {
                    if (t % 28 == 0) Hulp.geluid(l, b, SoundEvents.BELL_BLOCK, 2F, 0.5F);
                    return t >= 28 * (keer - 1);
                });
            }
            case "fluister" -> {
                String[] t = {"waar is mijn ballon", "ik zie je wel", "zing dan", "niet weggaan", "wil jij mijn vriend zijn"};
                Hulp.fluister(p, t[r.nextInt(t.length)]);
                Hulp.geluid(level, hier, SoundEvents.PLAYER_BREATH, 1.2F, 0.5F);
            }
            case "lichten" -> {
                if (!gedoofd.isEmpty()) return false;
                List<BlockPos> l = new ArrayList<>();
                for (BlockPos b : BlockPos.betweenClosed(hier.offset(-22, -6, -22), hier.offset(22, 12, 22))) {
                    BlockState s = level.getBlockState(b);
                    if (s.getBlock() instanceof TorchBlock || s.getBlock() instanceof LanternBlock) l.add(b.immutable());
                }
                if (l.isEmpty()) return false;
                l.sort(Comparator.comparingDouble(b -> -b.distSqr(hier))); // het donker komt naar je toe
                start((lv, q, t) -> {
                    int per = Math.max(1, l.size() / 14);
                    if (t % 5 == 0 && !l.isEmpty()) {
                        for (int i = 0; i < per && !l.isEmpty(); i++) {
                            BlockPos b = l.remove(0);
                            gedoofd.put(b, lv.getBlockState(b));
                            Hulp.zet(lv, b, Hulp.LUCHT);
                            Hulp.geluid(lv, b, SoundEvents.CANDLE_EXTINGUISH, 1.4F, 0.6F);
                        }
                    }
                    if (t == 120) Hulp.effect(q, MobEffects.DARKNESS, 80, 0);
                    if (t < 260) return false;
                    lichtAan(lv);
                    Hulp.geluid(lv, q.blockPosition(), SoundEvents.FLINTANDSTEEL_USE, 1F, 0.6F);
                    return true;
                });
            }
            case "staren" -> {
                List<Villager> l = villagers(level, p, 40);
                if (l.isEmpty() || !stil.isEmpty()) return false;
                l.forEach(this::bevries);
                Hulp.geluid(level, hier, SoundEvents.AMBIENT_CAVE.value(), 1.5F, 0.6F);
                start((lv, q, t) -> {
                    l.forEach(v -> Hulp.draai(v, q));
                    if (t < 20 * (6 + Spel.niveau())) return false;
                    loslaten(lv);
                    return true;
                });
            }
            case "kring" -> {
                List<Villager> l = villagers(level, p, 60);
                l.removeIf(v -> Hulp.kijktNaar(p, v, 0.6));
                if (l.size() < 3 || !stil.isEmpty()) return false;
                BlockPos c = null;
                for (int i = 0; i < 10 && c == null; i++) {
                    c = Hulp.rondom(p, 120 + r.nextInt(120), 13 + r.nextInt(5));
                    if (c != null && Hulp.dak(level, c)) c = null;
                }
                if (c == null) return false;
                List<Villager> kring = new ArrayList<>(l.subList(0, Math.min(6, l.size())));
                Vec3 m = c.getBottomCenter();
                for (int i = 0; i < kring.size(); i++) {
                    double a = Math.PI * 2 * i / kring.size();
                    BlockPos at = Hulp.plek(level, m.x + Math.cos(a) * 2.4, m.y, m.z + Math.sin(a) * 2.4);
                    Villager v = kring.get(i);
                    if (at != null) v.teleportTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
                    bevries(v);
                    float y = Hulp.hoekNaar(v.position(), m);
                    v.setYRot(y);
                    v.setYHeadRot(y);
                    v.setYBodyRot(y);
                }
                if (level.getBlockState(c).isAir()) level.setBlockAndUpdate(c, BallonBlok.staand());
                Hulp.geluid(level, c, BallonMod.LIEDJE_VER.get(), 1.6F, 0.8F);
                int[] gezien = {0};
                start((lv, q, t) -> {
                    boolean kijkt = q.position().distanceTo(m) < 8 || kring.stream().anyMatch(v -> v.isAlive() && Hulp.kijktNaar(q, v, 0.95));
                    if (gezien[0] == 0 && kijkt && t > 20) gezien[0] = t;
                    if (gezien[0] > 0 && t > gezien[0] + 25) { // allemaal tegelijk naar jou
                        kring.forEach(v -> Hulp.draai(v, q));
                        if (t == gezien[0] + 26) Hulp.geluid(lv, q.blockPosition(), SoundEvents.ENDERMAN_STARE, 1F, 0.5F);
                    }
                    if (gezien[0] > 0 && t < gezien[0] + 140 || gezien[0] == 0 && t < 700) return false;
                    loslaten(lv);
                    return true;
                });
            }
            case "villagerweg" -> {
                List<Villager> l = villagers(level, p, 28);
                if (l.isEmpty()) return false;
                Villager v = l.get(0);
                level.sendParticles(ParticleTypes.SQUID_INK, v.getX(), v.getY() + 1, v.getZ(), 40, 0.3, 0.6, 0.3, 0.02);
                Hulp.geluid(level, v.blockPosition(), BallonMod.WEG.get(), 1.6F, 0.8F);
                Ballon.maak(level, v.position().add(0, 0.3, 0), Ballon.OMHOOG);
                v.discard();
            }
            case "raam" -> {
                for (int[] b : dorp.gebouwen(hier)) {
                    List<BlockPos> cellen = Hulp.binnen(level, b, true);
                    cellen.removeIf(c -> c.distSqr(hier) < 36 || c.distSqr(hier) > 900);
                    if (cellen.isEmpty()) continue;
                    BlockPos c = cellen.get(r.nextInt(cellen.size()));
                    BallonVillager v = BallonVillager.maak(level, c.getBottomCenter(), 0, BallonVillager.KIJKER);
                    if (v == null) return false;
                    v.maxLeeftijd = 20 * 30;
                    v.kijkhoek = 0.97;
                    v.bijGezien = () -> Hulp.geluid(level, c, BallonMod.WEG.get(), 1.6F, 0.7F);
                    return true;
                }
                return false;
            }
            case "nabij", "achter" -> {
                boolean achter = naam.equals("achter");
                BlockPos at = Hulp.rondom(p, achter ? 180 : 150 + r.nextInt(60), achter ? 2.2 : 7);
                if (at == null) return false;
                BallonVillager v = BallonVillager.maak(level, at.getBottomCenter(), 0, BallonVillager.KIJKER);
                if (v == null) return false;
                v.teDichtbij = achter ? 0.8 : 2.5;
                v.kijkhoek = achter ? 0.7 : 0.9;
                v.kijktijd = achter ? 3 : 8;
                v.maxLeeftijd = 20 * 14;
                v.gezicht(achter ? BallonVillager.GIL : BallonVillager.NAAR_JOU);
                v.bijGezien = () -> {
                    Hulp.geluid(level, p.blockPosition(), achter ? BallonMod.SCHREEUW.get() : BallonMod.WEG.get(), achter ? 1.4F : 1.8F, achter ? 1.1F : 0.6F);
                    if (achter) Hulp.effect(p, MobEffects.DARKNESS, 60, 0);
                };
                Hulp.geluid(level, at, SoundEvents.PLAYER_BREATH, 1.8F, 0.5F);
            }
            case "gastenlijst" -> {
                String ik = p.getGameProfile().name();
                if (!Hulp.bord(level, naast(p, 40, 6), p, "GASTENLIJST|" + ik + "|" + ik + "|" + ik)) return false;
                Hulp.geluid(level, hier, SoundEvents.VILLAGER_WORK_CARTOGRAPHER, 1.4F, 0.5F);
            }
            case "spoor" -> { // rij ballonnen richting een kistje
                BlockPos k = dorp.dichtstbij(p);
                if (k == null) return false;
                Vec3 to = Vec3.atBottomCenterOf(k).subtract(p.position()).multiply(1, 0, 1);
                if (to.length() < 12) return false;
                to = to.normalize();
                int n = 0;
                for (int i = 1; i <= 5; i++) {
                    BlockPos at = Hulp.plek(level, p.getX() + to.x * i * 4, p.getY(), p.getZ() + to.z * i * 4);
                    if (at != null && level.getBlockState(at).isAir()) {
                        level.setBlockAndUpdate(at, BallonBlok.staand());
                        n++;
                    }
                }
                if (n == 0) return false;
                Hulp.geluid(level, hier, BallonMod.GIECHEL.get(), 1.2F, 1.1F);
            }
            case "nepjoin" -> {
                Spel.bericht(level.getServer(), "");
                level.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Jarige joined the game").withStyle(ChatFormatting.YELLOW), false);
                start((l, q, t) -> {
                    if (t == 90) Spel.bericht(l.getServer(), "<Jarige> waar is iedereen");
                    if (t == 190) Spel.bericht(l.getServer(), "<Jarige> oh. daar ben je");
                    if (t < 260) return false;
                    l.getServer().getPlayerList().broadcastSystemMessage(Component.literal("Jarige left the game").withStyle(ChatFormatting.YELLOW), false);
                    return true;
                });
            }
            case "taart" -> { // een half opgegeten taart met jouw naam
                BlockPos at = naast(p, 40, 8);
                if (at == null || !level.getBlockState(at).isAir()) return false;
                level.setBlockAndUpdate(at, Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, 6));
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    if (Hulp.staanbaar(level, at.relative(d)) && Hulp.bord(level, at.relative(d), p, "voor|" + p.getGameProfile().name() + "|eet smakelijk")) break;
                }
                Hulp.geluid(level, at, SoundEvents.GENERIC_EAT.value(), 1.6F, 0.5F);
            }
            case "hart" -> start((l, q, t) -> {
                if (t % Math.max(8, 26 - t / 12) == 0) Hulp.geluid(l, q.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, 2F, 1F);
                if (t == 30) Hulp.effect(q, MobEffects.DARKNESS, 160, 0);
                if (t == 200) Hulp.geluid(l, q.blockPosition(), BallonMod.KNAL.get(), 2F, 0.5F);
                return t >= 200;
            });
            case "flits" -> {
                BallonVillager[] v = {null};
                Hulp.effect(p, MobEffects.BLINDNESS, 30, 0);
                Hulp.geluid(level, hier, SoundEvents.CONDUIT_DEACTIVATE, 2F, 0.5F);
                start((l, q, t) -> {
                    if (t == 28) {
                        Vec3 voor = q.position().add(Vec3.directionFromRotation(0F, q.getYRot()).scale(1.3));
                        v[0] = BallonVillager.maak(l, voor, 0, BallonVillager.SCHRIK);
                        Hulp.geluid(l, q.blockPosition(), BallonMod.SCHREEUW.get(), 1.6F, 1.1F);
                    }
                    if (t < 40) return false;
                    if (v[0] != null) v[0].discard();
                    Hulp.effect(q, MobEffects.DARKNESS, 60, 0);
                    return true;
                });
            }
            case "regen" -> {
                start((l, q, t) -> {
                    if (t % 5 == 0) Ballon.maak(l, q.position().add(l.getRandom().nextInt(31) - 15, 14 + l.getRandom().nextInt(6), l.getRandom().nextInt(31) - 15), Ballon.OMLAAG);
                    return t >= 160;
                });
                Hulp.geluid(level, hier, BallonMod.GIECHEL.get(), 2F, 0.8F);
            }
            default -> { return false; }
        }
        return true;
    }
}
