package nl.neblo09.rodeballon;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** De gang die niet in het huisje past. Ligt diep onder het huis; je merkt het niet als je erheen gaat. */
final class Gang {
    static final int LENGTE = 64, KAMER = 73, FEEST_A = 24, FEEST_B = 30, LUS = 44;

    final Huis huis;
    final Frame f;
    private final List<Integer> lampen = new ArrayList<>();

    // stand van zaken; na opnieuw laden begint alleen dit opnieuw
    boolean geknapt;
    private int stap, lussen, teller, stil, ticks, uitTot, geluidOp, terug;
    private double verst;
    private int naKnal = -1;
    private BallonVillager jarige;
    private Ballon ballon;
    private final List<Stalker> gasten = new ArrayList<>();

    Gang(ServerLevel level, Huis huis) {
        this.huis = huis;
        int y = huis.deur.o().getY();
        int diep = y - level.getMinY() > 40 ? level.getMinY() + 12 : level.getMaxY() - 16;
        this.f = new Frame(huis.deur.o().atY(diep), huis.deur.in());
        for (int u = 4; u < LENGTE; u += 4) if (u < 32 && u % 8 == 4 || u >= 32) lampen.add(u);
    }

    private static Block[] planken(String stijl) {
        return switch (stijl) {
            case "desert" -> new Block[] {Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.STRIPPED_JUNGLE_LOG};
            case "savanna" -> new Block[] {Blocks.ACACIA_PLANKS, Blocks.ACACIA_PLANKS, Blocks.STRIPPED_ACACIA_LOG};
            case "snowy", "taiga" -> new Block[] {Blocks.SPRUCE_PLANKS, Blocks.COBBLESTONE, Blocks.STRIPPED_SPRUCE_LOG};
            default -> new Block[] {Blocks.OAK_PLANKS, Blocks.COBBLESTONE, Blocks.STRIPPED_OAK_LOG};
        };
    }

    boolean geladen(ServerLevel level) {
        for (int u = -3; u <= KAMER + 3; u += 5) {
            for (int v = -8; v <= 8; v += 8) {
                BlockPos b = f.at(u, v, 0);
                if (level.getChunkSource().getChunkNow(b.getX() >> 4, b.getZ() >> 4) == null) return false;
            }
        }
        return true;
    }

    private boolean ruimte(int u, int v, int h) {
        if (h < 0) return false;
        if (u >= 0 && u <= LENGTE) {
            if (Math.abs(v) <= 1 && h <= 2) return u > 0 || v == 0 && h < 2;
            if (u >= FEEST_A && u <= FEEST_B && Math.abs(v) <= 4 && h <= 3) return true;
            // zijkamertje achter glas
            return u >= 14 && u <= 18 && v >= 3 && v <= 5 && h <= 2;
        }
        return u > LENGTE + 1 && u <= KAMER && Math.abs(v) <= 5 && h <= 4 || u == LENGTE + 1 && v == 0 && h <= 2;
    }

    void bouw(ServerLevel level) {
        Random r = new Random(huis.key);
        Block[] hout = planken(huis.stijl);
        for (int u = -2; u <= KAMER + 2; u++) {
            for (int v = -7; v <= 7; v++) {
                for (int h = -2; h <= 6; h++) Hulp.zet(level, f.at(u, v, h), muur(u, v, h, hout, r));
            }
        }
        for (int u = 0; u <= KAMER; u++) {
            for (int v = -5; v <= 5; v++) {
                for (int h = 0; h <= 4; h++) if (ruimte(u, v, h)) Hulp.zet(level, f.at(u, v, h), Hulp.LUCHT);
            }
        }
        deur(level, true);
        // raam naar het zijkamertje
        for (int u = 15; u <= 17; u++) Hulp.zet(level, f.at(u, 2, 1), Blocks.GLASS.defaultBlockState());
        // spinnenwebben, steeds meer
        for (int u = 18; u < 30; u++) if (r.nextInt(4) == 0) Hulp.zet(level, f.at(u, r.nextBoolean() ? 1 : -1, 2), Blocks.COBWEB.defaultBlockState());
        feestkamer(level);
        Direction rechts = f.in().getClockWise();
        Hulp.muurbord(level, f.at(9, -1, 1), rechts, "MIJN FEESTJE|deze kant op|:)");
        Hulp.muurbord(level, f.at(21, 1, 1), rechts.getOpposite(), "je bent|eindelijk|gekomen");
        lusbord(level, 0);
        // eindkamer: lange tafel, verlept feest en een plek voor hem
        for (int u = LENGTE + 3; u <= KAMER - 4; u++) {
            for (int v : new int[] {-4, 4}) {
                Hulp.zet(level, f.at(u, v, 0), Blocks.DARK_OAK_FENCE.defaultBlockState());
                Hulp.zet(level, f.at(u, v, 1), (u % 2 == 0 ? Blocks.RED_CARPET : Blocks.WHITE_CARPET).defaultBlockState());
            }
        }
        for (int v : new int[] {-3, 3}) Hulp.zet(level, f.at(KAMER, v, 0), Blocks.CANDLE.defaultBlockState());
        for (int v = -4; v <= 4; v++) {
            if (Math.abs(v) >= 2 && v % 2 == 0) Hulp.zet(level, f.at(KAMER, v, 3), Blocks.COBWEB.defaultBlockState());
        }
        Hulp.muurbord(level, f.at(KAMER, -2, 2), f.in().getOpposite(), "HOERA|ik ben|jarig");
        Hulp.muurbord(level, f.at(KAMER, 2, 2), f.in().getOpposite(), "niemand|kwam|ooit");
        huis.gangKlaar = true;
    }

    private BlockState muur(int u, int v, int h, Block[] hout, Random r) {
        boolean lus = u >= 31 && u <= 55; // hier moet elk stukje precies gelijk zijn
        double verval = lus ? 0 : Math.max(0, (u - 10) / 55.0);
        if (u < 0) return Blocks.BLACK_CONCRETE.defaultBlockState();
        if (!lus && u % 4 == 0 && Math.abs(v) == 2 && h >= 0 && h < 3) {
            return hout[2].defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
        }
        if (lus) return (h < 0 ? Blocks.DARK_OAK_PLANKS : u % 4 == 0 ? Blocks.DARK_OAK_LOG : Blocks.DARK_OAK_PLANKS).defaultBlockState();
        if (r.nextDouble() < verval) {
            if (u > 55 && r.nextInt(3) == 0) return Blocks.RED_NETHER_BRICKS.defaultBlockState();
            return (u > 55 ? r.nextBoolean() ? Blocks.BLACKSTONE : Blocks.NETHER_WART_BLOCK : Blocks.DARK_OAK_PLANKS).defaultBlockState();
        }
        return (h < 0 ? hout[1] : u > 55 ? Blocks.DARK_OAK_PLANKS : hout[0]).defaultBlockState();
    }

    private static BlockState hangend(Block b) {
        return b.defaultBlockState().setValue(LanternBlock.HANGING, true);
    }

    private void lamp(ServerLevel level, int u, boolean aan) {
        int h = u >= FEEST_A && u <= FEEST_B ? 3 : 2;
        Hulp.zet(level, f.at(u, 0, h), !aan ? Hulp.LUCHT : hangend(geknapt || u >= 32 ? Blocks.SOUL_LANTERN : Blocks.LANTERN));
    }

    private void lichtAan(ServerLevel level) {
        if (geknapt) return;
        for (int u : lampen) if (u < 32) lamp(level, u, true);
        Hulp.zet(level, f.at(16, 4, 2), hangend(Blocks.SOUL_LANTERN));
        Hulp.zet(level, f.at(KAMER - 1, 0, 4), hangend(Blocks.LANTERN));
        for (int v : new int[] {-3, 3}) {
            Hulp.zet(level, f.at(KAMER, v, 0), Blocks.CANDLE.defaultBlockState().setValue(net.minecraft.world.level.block.CandleBlock.CANDLES, 3)
                    .setValue(net.minecraft.world.level.block.CandleBlock.LIT, true));
        }
    }

    private void alles(ServerLevel level, boolean aan) {
        for (int u : lampen) lamp(level, u, aan);
    }

    private void deur(ServerLevel level, boolean open) {
        BlockState d = Blocks.DARK_OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, f.in());
        for (int h = 0; h < 2; h++) {
            Hulp.zet(level, f.at(0, 0, h), open ? d.setValue(DoorBlock.HALF, h == 0 ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)
                    : Blocks.BLACK_CONCRETE.defaultBlockState());
        }
    }

    private void feestkamer(ServerLevel level) {
        for (int u = 26; u <= 28; u++) {
            for (int v : new int[] {-3, 3}) {
                Hulp.zet(level, f.at(u, v, 0), Blocks.DARK_OAK_PLANKS.defaultBlockState());
            }
        }
        for (int v : new int[] {-3, 3}) Hulp.zet(level, f.at(27, v, 1), Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES, v < 0 ? 5 : 2));
        Hulp.zet(level, f.at(26, 3, 1), Blocks.CANDLE.defaultBlockState());
        Hulp.zet(level, f.at(28, -3, 1), Blocks.CANDLE.defaultBlockState());
        stoelen(level, false);
        Hulp.muurbord(level, f.at(27, -4, 2), f.in().getClockWise(), "5 stoelen|0 gasten");
    }

    /** eerst netjes naar de tafel, daarna allemaal naar jou gedraaid */
    private void stoelen(ServerLevel level, boolean gedraaid) {
        Direction r = f.in().getClockWise();
        for (int u : new int[] {26, 28}) {
            for (int v : new int[] {-2, 2}) {
                Direction rug = v < 0 ? r : r.getOpposite();
                if (gedraaid) rug = rug.getOpposite();
                Hulp.zet(level, f.at(u, v, 0), Blocks.DARK_OAK_STAIRS.defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, rug));
            }
        }
    }

    private void lusbord(ServerLevel level, int n) {
        // 39 en 47 zien er vanaf 8 blokken verschil hetzelfde uit, dus je merkt de sprong niet
        String[] t = {"BIJNA", "BIJNA|BIJNA", "WAAROM DUURT|HET ZO LANG", "HIJ HOORT JE", "HIJ HOORT JE"};
        for (int i = 0; i < 2; i++) Hulp.muurbord(level, f.at(39 + 8 * i, -1, 1), f.in().getClockWise(), t[Math.min(n + i, 4)]);
    }

    AABB kader() {
        return new AABB(Vec3.atCenterOf(f.at(-3, -9, -4)), Vec3.atCenterOf(f.at(KAMER + 4, 9, 9))).inflate(1);
    }

    boolean erin(ServerPlayer p) { return kader().contains(p.position()); }

    double voortgang() { return verst; }

    /** Van het huisje naar de gang: zelfde plek, zelfde kijkrichting, alleen dieper. */
    void naarBinnen(ServerLevel level, ServerPlayer p) {
        p.teleportRelative(0, f.o().getY() - huis.deur.o().getY(), 0);
        Hulp.effect(p, MobEffects.BLINDNESS, 25, 0);
        Hulp.geluid(level, f.o(), SoundEvents.WOODEN_DOOR_CLOSE, 1F, 0.6F);
    }

    void tick(ServerLevel level, ServerPlayer p) {
        ticks++;
        if (ticks == 3) lichtAan(level); // pas na het bouwen, anders geven ze geen licht
        double u = f.u(p.position());
        verst = Math.max(verst, u);
        if (ticks % 320 == 1) Hulp.geluid(level, p.blockPosition(), BallonMod.GANG.get(), 0.9F, 1F);
        if (geknapt) {
            na(level, p, u);
            return;
        }
        if (jarige == null || jarige.isRemoved()) {
            zetNeer(level);
        }
        if (u > 5 && stap == 0) {
            stap = 1;
            deur(level, false);
            Hulp.geluid(level, f.at(0, 0, 1), SoundEvents.IRON_DOOR_CLOSE, 1.6F, 0.5F);
            Hulp.effect(p, MobEffects.DARKNESS, 60, 0);
        }
        // lampen achter je gaan één voor één uit
        if (ticks % 8 == 0 && u < 53 && stap != 5) {
            for (int l : lampen) {
                if (l < u - 9 && !level.getBlockState(f.at(l, 0, l >= FEEST_A && l <= FEEST_B ? 3 : 2)).isAir()) {
                    if (l >= 32) break; // de lus moet er hetzelfde uit blijven zien
                    lamp(level, l, false);
                    Hulp.geluid(level, f.at(l, 0, 1), SoundEvents.FIRE_EXTINGUISH, 0.5F, 0.6F);
                    break;
                }
            }
        }
        if (stap < 7) lampenVooruit(level, u);
        // voetstappen die net iets langer doorlopen dan jij
        boolean loopt = p.getDeltaMovement().horizontalDistanceSqr() > 0.002 || Math.abs(u - vorigeU) > 0.05;
        vorigeU = u;
        stil = loopt ? 0 : stil + 1;
        if (u > 10 && stil > 2 && stil < 22 && stil % 6 == 0) {
            Hulp.geluid(level, BlockPos.containing(f.vec(Math.max(1, u - 4 + stil / 10.0), 0, 0)), SoundEvents.WOOD_STEP, 1.2F, 0.6F);
        }
        // het raam: er staat iemand achter
        if (stap == 1 && u > 9) {
            stap = 2;
            gasten.add(Stalker.maak(level, f.vec(16, 3.3, 0), 0, huis.stijl, true));
        }
        if (stap == 2 && u > 16.5) {
            stap = 3;
            gastenWeg();
            Hulp.zet(level, f.at(16, 4, 2), Hulp.LUCHT);
            Hulp.geluid(level, f.at(16, 2, 1), SoundEvents.GLASS_HIT, 2F, 0.4F);
            Hulp.geluid(level, f.at(16, 2, 1), SoundEvents.VILLAGER_NO, 1F, 0.4F);
        }
        if (stap == 3 && u > 19) {
            stap = 4;
            Hulp.geluid(level, f.at(KAMER, 0, 1), BallonMod.LIEDJE_VER.get(), 5F, 0.8F);
        }
        // de feestkamer: licht uit, licht aan, en de tafel zit vol
        if (stap == 4 && u > 26.3) {
            stap = 5;
            teller = 0;
            alles(level, false);
            Hulp.geluid(level, p.blockPosition(), SoundEvents.CANDLE_EXTINGUISH, 2F, 0.5F);
            Hulp.effect(p, MobEffects.DARKNESS, 60, 0);
        }
        if (stap == 5) {
            teller++;
            if (teller == 24) {
                stoelen(level, true);
                for (int a : new int[] {25, 29}) for (double v : new double[] {-3.2, 3.2}) gasten.add(Stalker.maak(level, f.vec(a, v, 0), 0, huis.stijl, true));
            }
            if (teller == 36) {
                alles(level, true);
                Hulp.geluid(level, p.blockPosition(), SoundEvents.VILLAGER_CELEBRATE, 2F, 0.4F);
            }
            if (teller == 90) alles(level, false);
            if (teller == 104) {
                gastenWeg();
                alles(level, true);
                Hulp.fluister(p, "ga maar. hij wacht al zo lang.");
                stap = 6;
            }
        }
        // de lus: je loopt door, maar de gang wordt niet korter
        if (u > LUS && lussen < 3) {
            lussen++;
            p.teleportRelative(-8 * f.in().getStepX(), 0, -8 * f.in().getStepZ());
            lusbord(level, lussen);
            lampenVooruit(level, u - 8);
            if (lussen > 1) Hulp.geluid(level, f.at(LUS + 6, 0, 1), BallonMod.GIECHEL.get(), 1.4F, 0.8F);
            return;
        }
        // alles uit, je loopt het laatste stuk in het donker
        if (u > 53 && stap < 7) {
            stap = 7;
            gastenWeg();
            teller = 0;
            alles(level, false);
            Hulp.effect(p, MobEffects.DARKNESS, 110, 0);
            Hulp.geluid(level, p.blockPosition(), SoundEvents.CONDUIT_DEACTIVATE, 2F, 0.5F);
            Hulp.geluid(level, BlockPos.containing(f.vec(u - 3, 0, 1)), SoundEvents.PLAYER_BREATH, 1.5F, 0.5F);
        }
        if (stap == 7 && u > LENGTE - 1) {
            stap = 8;
            Hulp.geluid(level, f.at(KAMER - 2, 0, 1), BallonMod.SNIK.get(), 1F, 1F);
        }
        if (stap == 8 && u > LENGTE + 3 && jarige.gezicht() == BallonVillager.RUST) {
            jarige.gezicht(BallonVillager.NAAR_JOU);
            Hulp.geluid(level, jarige.blockPosition(), SoundEvents.VILLAGER_AMBIENT, 1F, 0.45F);
        }
    }

    private double vorigeU;

    /** In het lange stuk gaan de lampen pas aan als je er bijna bent. */
    private void lampenVooruit(ServerLevel level, double u) {
        for (int l : lampen) {
            if (l < 32) continue;
            boolean aan = l <= u + 9;
            if (level.getBlockState(f.at(l, 0, 2)).isAir() == aan) lamp(level, l, aan);
        }
    }

    private void gastenWeg() {
        for (Stalker s : gasten) if (s != null) s.discard();
        gasten.clear();
    }

    private void zetNeer(ServerLevel level) {
        for (var e : level.getEntitiesOfClass(BallonVillager.class, kader())) e.discard();
        for (var e : level.getEntitiesOfClass(Ballon.class, kader())) e.discard();
        Direction kijkt = f.in().getOpposite();
        jarige = BallonVillager.maak(level, f.vec(KAMER - 1, 0, 0), kijkt.toYRot(), BallonVillager.ZIT);
        ballon = Ballon.maak(level, f.vec(KAMER - 1.45, -0.42, 0.62), Ballon.VAST);
        if (ballon != null) ballon.bijKnal = () -> knal(level);
        if (jarige != null) jarige.bijSlaan = () -> { if (ballon != null) ballon.knal(level); };
    }

    private void knal(ServerLevel level) {
        if (geknapt) return;
        geknapt = true;
        naKnal = 0;
        Spel.ballonGeknapt(level.getServer());
    }

    /** Hij kijkt langzaam naar waar zijn ballon was. Daarna naar jou. */
    private void na(ServerLevel level, ServerPlayer p, double u) {
        if (naKnal >= 0) {
            naKnal++;
            if (jarige == null || jarige.isRemoved()) naKnal = Math.max(naKnal, 300);
            switch (naKnal) {
                case 25 -> jarige.gezicht(BallonVillager.NAAR_BALLON);
                case 110 -> jarige.gezicht(BallonVillager.ZIELIG);
                case 130 -> Hulp.geluid(level, jarige.blockPosition(), BallonMod.SNIK.get(), 1.5F, 1F);
                case 175 -> Hulp.fluister(p, "...dat was mijn enige ballon");
                case 235 -> jarige.gezicht(BallonVillager.NAAR_JOU);
                case 285 -> Hulp.fluister(p, "het was mijn verjaardag");
                case 325 -> { // donker
                    Hulp.zet(level, f.at(KAMER - 1, 0, 4), Hulp.LUCHT);
                    Hulp.effect(p, MobEffects.DARKNESS, 160, 0);
                    Hulp.geluid(level, jarige.blockPosition(), SoundEvents.CANDLE_EXTINGUISH, 2F, 0.5F);
                }
                case 330, 338, 346, 354 -> { // hij komt met schokken dichterbij, je ziet alleen zijn ogen
                    jarige.modus(BallonVillager.SCHRIK);
                    double nu = f.u(jarige.position());
                    double stukje = (nu - u - 1.2) / 3;
                    Vec3 at = f.vec(Math.max(u + 1.1, nu - Math.max(0.3, stukje)), f.v(jarige.position()) * 0.5 + f.v(p.position()) * 0.5, 0);
                    jarige.teleportTo(at.x, at.y, at.z);
                    Hulp.geluid(level, jarige.blockPosition(), SoundEvents.BONE_BLOCK_BREAK, 1.6F, 0.5F);
                }
                case 362 -> {
                    Vec3 voor = p.position().add(Vec3.directionFromRotation(0F, p.getYRot()).scale(1.15));
                    jarige.teleportTo(voor.x, p.getY(), voor.z);
                    jarige.gezicht(BallonVillager.GIL);
                    p.removeEffect(MobEffects.DARKNESS); // je moet zijn gezicht zien
                    Hulp.zet(level, f.at(KAMER - 1, 0, 4), hangend(Blocks.LANTERN));
                    Hulp.geluid(level, p.blockPosition(), BallonMod.SCHREEUW.get(), 2F, 1F);
                }
                case 388 -> {
                    level.sendParticles(ParticleTypes.SQUID_INK, jarige.getX(), jarige.getY() + 1.2, jarige.getZ(), 80, 0.3, 0.7, 0.3, 0.05);
                    Hulp.geluid(level, p.blockPosition(), BallonMod.WEG.get(), 1.6F, 0.8F);
                    jarige.discard();
                    Hulp.effect(p, MobEffects.DARKNESS, 80, 0);
                    Hulp.zet(level, f.at(KAMER - 1, 0, 4), Hulp.LUCHT);
                }
                case 430 -> {
                    klaarVoorTerugweg(level);
                    Hulp.fluister(p, "ga terug");
                    naKnal = -1;
                }
                default -> { }
            }
            return;
        }
        if (!level.getBlockState(f.o()).is(Blocks.DARK_OAK_DOOR)) klaarVoorTerugweg(level); // na opnieuw laden
        // terugweg
        if (terug == 0 && u < 44) {
            terug = 1;
            Hulp.geluid(level, f.at(50, 0, 1), BallonMod.GIECHEL.get(), 2F, 0.7F);
            BallonVillager v = BallonVillager.maak(level, f.vec(Math.min(61, u + 15), 0, 0), f.in().getOpposite().toYRot(), BallonVillager.KIJKER);
            if (v != null) {
                v.kijkhoek = 0.93;
                v.teDichtbij = 2;
                v.bijGezien = () -> {
                    Hulp.geluid(level, p.blockPosition(), BallonMod.WEG.get(), 1.6F, 0.6F);
                    for (int l : lampen) if (l > 30) lamp(level, l, false);
                };
            }
        }
        if (terug == 1 && u < 24) {
            terug = 2;
            for (int i = 34; i > 4; i -= 6) Ballon.maak(level, f.vec(i, i % 4 == 0 ? 0.7 : -0.7, 0.1), Ballon.VAST);
            alles(level, false);
            uitTot = ticks + 45;
            Hulp.geluid(level, p.blockPosition(), SoundEvents.CONDUIT_DEACTIVATE, 2F, 0.5F);
        }
        if (uitTot > 0 && ticks == uitTot) alles(level, true);
        if (terug == 2 && u < 10) {
            terug = 3;
            geluidOp = ticks;
        }
        if (terug == 3) { // er rent iemand achter je aan
            int t = ticks - geluidOp;
            if (t < 40 && t % 4 == 0) Hulp.geluid(level, BlockPos.containing(f.vec(u + 14 - t * 0.33, 0, 0)), SoundEvents.WOOD_STEP, 1.8F, 0.6F);
        }
        if (u < 0.42 && erin(p)) eruit(level, p);
    }

    private void klaarVoorTerugweg(ServerLevel level) {
        geknapt = true;
        deur(level, true);
        alles(level, true);
        Direction r = f.in().getClockWise();
        for (int u : new int[] {39, 47}) Hulp.muurbord(level, f.at(u, -1, 1), r, "DIT HAD JE|NIET MOETEN|DOEN");
        Hulp.muurbord(level, f.at(27, -4, 2), r, "1 gast|1 dader");
        Hulp.muurbord(level, f.at(21, 1, 1), r.getOpposite(), "ik had|er maar|één");
        Hulp.muurbord(level, f.at(9, -1, 1), r, "nu zoek ik|jou");
        Hulp.muurbord(level, f.at(KAMER, -2, 2), f.in().getOpposite(), "DIT HAD JE|NIET MOETEN|DOEN");
        Hulp.muurbord(level, f.at(KAMER, 2, 2), f.in().getOpposite(), "DIT HAD JE|NIET MOETEN|DOEN");
        for (int u = 58; u > 2; u -= 5) if (u < FEEST_A || u > FEEST_B) Hulp.zet(level, f.at(u, u % 2 == 0 ? 1 : -1, 0), BallonBlok.staand());
    }

    private void eruit(ServerLevel level, ServerPlayer p) {
        huis.openmaken(level);
        double lateraal = f.v(p.position());
        Vec3 naar = huis.deur.vec(-1.1, Math.max(-0.2, Math.min(0.2, lateraal)), 0);
        p.teleportRelative(naar.x - p.getX(), huis.deur.o().getY() - p.getY() + 0.02, naar.z - p.getZ());
        BlockState d = level.getBlockState(huis.deur.o());
        if (d.getBlock() instanceof DoorBlock blok) blok.setOpen(null, level, d, huis.deur.o(), false);
        Hulp.geluid(level, huis.deur.o(), SoundEvents.WOODEN_DOOR_CLOSE, 1.5F, 0.6F);
        Hulp.effect(p, MobEffects.BLINDNESS, 20, 0);
        opruimen(level);
        Spel.naarDorp(level, p);
    }

    void opruimen(ServerLevel level) {
        gastenWeg();
        for (var e : level.getEntitiesOfClass(BallonVillager.class, kader())) e.discard();
        for (var e : level.getEntitiesOfClass(Ballon.class, kader())) e.discard();
    }

    // voor de test
    BallonVillager jarige() { return jarige; }
    Ballon ballon() { return ballon; }
    int naKnal() { return naKnal; }
}
