package nl.neblo09.rodeballon;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Properties;
import java.util.Random;
import java.util.stream.Collectors;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CandleCakeBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** Alles tussen de gang en het einde: zoeken naar de drie kistjes terwijl het steeds erger wordt. */
final class Dorp {
    /** wanneer de jarige in de verte staat (minuut, afstand) */
    private static final double[][] BEZOEK = {{13, 32}, {18, 27}, {22.5, 20}, {26.5, 14}, {30, 10}, {33, 8}};

    final Huis huis;
    final List<BlockPos> kistjes = new ArrayList<>();
    final boolean[] open = new boolean[3];
    int gevonden, bezoek;
    private int schrikTimer = 20 * 25, stalkerTimer = 20 * 25, hintTimer = 20 * 60;
    private final Deque<String> laatst = new ArrayDeque<>();
    final Eng eng;
    private BallonVillager kijker;
    private Stalker stalker;

    Dorp(ServerLevel level, Huis huis, ServerPlayer p) {
        this.huis = huis;
        this.eng = new Eng(this);
        kistjesPlaatsen(level);
        Hulp.bord(level, huis.deur.at(-3, 1, 0), p, "DIT HAD JE|NIET MOETEN|DOEN");
        Hulp.fluister(p, "vind mijn kaars. vind mijn taart. vind mijn ballon.");
    }

    Dorp(Huis huis, Properties q) {
        this.huis = huis;
        this.eng = new Eng(this);
        for (String s : q.getProperty("kistjes", "").split("/")) {
            if (s.isEmpty()) continue;
            int[] i = Arrays.stream(s.split(",")).mapToInt(Integer::parseInt).toArray();
            kistjes.add(new BlockPos(i[0], i[1], i[2]));
        }
        String o = q.getProperty("open", "000");
        for (int i = 0; i < 3; i++) open[i] = o.charAt(i) == '1';
        gevonden = Integer.parseInt(q.getProperty("gevonden", "0"));
        bezoek = Integer.parseInt(q.getProperty("bezoek", "0"));
    }

    void opslaan(Properties q) {
        q.setProperty("kistjes", kistjes.stream().map(b -> b.getX() + "," + b.getY() + "," + b.getZ()).collect(Collectors.joining("/")));
        q.setProperty("open", (open[0] ? "1" : "0") + (open[1] ? "1" : "0") + (open[2] ? "1" : "0"));
        q.setProperty("gevonden", "" + gevonden);
        q.setProperty("bezoek", "" + bezoek);
    }

    // ---------------- kistjes ----------------
    private void kistjesPlaatsen(ServerLevel level) {
        List<int[]> huizen = new ArrayList<>(huis.gebouwen);
        huizen.removeIf(b -> level.getChunkSource().getChunkNow(b[0] >> 4, b[2] >> 4) == null
                || level.getChunkSource().getChunkNow(b[3] >> 4, b[5] >> 4) == null);
        Collections.shuffle(huizen, new Random(huis.key));
        for (int apart = 40; apart >= 0 && kistjes.size() < 3; apart -= 8) {
            for (int[] b : huizen) {
                if (kistjes.size() >= 3) break;
                BlockPos midden = new BlockPos((b[0] + b[3]) / 2, b[1], (b[2] + b[5]) / 2);
                final int a = apart;
                if (kistjes.stream().anyMatch(k -> k.distSqr(midden) < a * a || in(b, k))) continue;
                BlockPos plek = kistPlek(level, b);
                if (plek != null) kist(level, plek);
            }
        }
        // village zonder bruikbare huizen: dan buiten
        for (int hoek = 0; kistjes.size() < 3 && hoek < 720; hoek += 40) {
            double r = 14 + hoek / 24.0;
            BlockPos plek = Hulp.plek(level, huis.deur.o().getX() + Math.cos(hoek) * r, huis.deur.o().getY(), huis.deur.o().getZ() + Math.sin(hoek) * r);
            if (plek != null && level.getBlockState(plek).canBeReplaced()) kist(level, plek);
        }
    }

    private static boolean in(int[] b, BlockPos p) {
        return p.getX() >= b[0] && p.getX() <= b[3] && p.getZ() >= b[2] && p.getZ() <= b[5];
    }

    private BlockPos kistPlek(ServerLevel level, int[] b) {
        List<BlockPos> cellen = Hulp.binnen(level, b, true);
        Collections.shuffle(cellen, new Random(huis.key ^ b[0]));
        BlockPos best = null;
        int bestScore = -1;
        for (BlockPos c : cellen) {
            if (!level.getBlockState(c.above()).isAir()) continue;
            int muren = 0;
            boolean deur = false;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                BlockState s = level.getBlockState(c.relative(d));
                if (s.is(BlockTags.DOORS)) deur = true;
                else if (s.isFaceSturdy(level, c.relative(d), d.getOpposite())) muren++;
            }
            if (deur || muren > 3) continue;
            int score = muren * 2 + (c.getY() <= b[1] + 2 ? 3 : 0);
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    private void kist(ServerLevel level, BlockPos plek) {
        Direction kijkt = Direction.NORTH;
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(plek.relative(d)).isAir()) kijkt = d;
        level.setBlockAndUpdate(plek, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, kijkt));
        kistjes.add(plek);
    }

    private void kistjesKijken(ServerLevel level, ServerPlayer p) {
        for (int i = 0; i < kistjes.size(); i++) {
            if (open[i]) continue;
            BlockPos k = kistjes.get(i);
            if (level.getChunkSource().getChunkNow(k.getX() >> 4, k.getZ() >> 4) == null) continue;
            if (level.getBlockEntity(k) instanceof ChestBlockEntity c) {
                if (ChestBlockEntity.getOpenCount(level, k) < 1) continue;
                c.setItem(13, ding(gevonden));
            } else { // kapotgeslagen
                Block.popResource(level, k, ding(gevonden));
            }
            vond(level, p, i);
            return;
        }
    }

    void vond(ServerLevel level, ServerPlayer p, int i) {
        open[i] = true;
        gevonden++;
        Hulp.fluister(p, new String[] {"1 van 3. voor elk jaar dat niemand kwam", "2 van 3. hij ruikt de taart", "3 van 3. zet ze naast elkaar"}[Math.min(gevonden, 3) - 1]);
        switch (gevonden) {
            case 1 -> {
                Hulp.geluid(level, p.blockPosition(), BallonMod.GIECHEL.get(), 1.5F, 1F);
                eng.doe("deuren", level, p);
            }
            case 2 -> {
                Hulp.geluid(level, p.blockPosition(), SoundEvents.CONDUIT_DEACTIVATE, 2F, 0.5F);
                eng.doe("lichten", level, p);
                eng.doe("achter", level, p);
            }
            default -> {
                Hulp.geluid(level, p.blockPosition(), BallonMod.LIEDJE_VER.get(), 2F, 1F);
                eng.doe("staren", level, p);
                Hulp.bord(level, Hulp.rondom(p, 0, 3), p, "zet de kaars|de taart en|de ballon|naast elkaar");
            }
        }
        schrikTimer = Math.max(schrikTimer, 20 * 12);
        Spel.opslaan(level.getServer());
    }

    static ItemStack ding(int n) {
        ItemStack s = new ItemStack(n == 0 ? Items.CANDLE : n == 1 ? Items.CAKE : BallonMod.BALLON_ITEM.get());
        s.set(DataComponents.CUSTOM_NAME, Component.literal(new String[] {"zijn kaars", "zijn taart", "zijn ballon"}[Math.min(n, 2)])
                .withStyle(ChatFormatting.RED, ChatFormatting.ITALIC));
        return s;
    }

    /** Staan kaars, taart en ballon naast elkaar? Een kaars óp de taart telt ook. */
    static BlockPos feest(ServerLevel level, BlockPos rond) {
        for (BlockPos b : BlockPos.betweenClosed(rond.offset(-7, -4, -7), rond.offset(7, 4, 7))) {
            BlockState s = level.getBlockState(b);
            boolean kaarsOpTaart = s.getBlock() instanceof CandleCakeBlock;
            if (!s.is(Blocks.CAKE) && !kaarsOpTaart) continue;
            boolean kaars = kaarsOpTaart, ballon = false;
            for (BlockPos n : BlockPos.betweenClosed(b.offset(-2, -1, -2), b.offset(2, 1, 2))) {
                BlockState t = level.getBlockState(n);
                kaars |= t.getBlock() instanceof CandleBlock;
                ballon |= t.is(BallonMod.BALLON_BLOK.get()) && !t.getValue(BallonBlok.LOS);
            }
            if (kaars && ballon) return b.immutable();
        }
        return null;
    }

    // ---------------- elke tick ----------------
    void tick(ServerLevel level, ServerPlayer p) {
        eng.tick(level, p);
        if (!p.isAlive()) return;
        if (Spel.ticks % 2 == 0) kistjesKijken(level, p);
        if (gevonden >= 3 && Spel.ticks % 10 == 0) {
            BlockPos taart = feest(level, p.blockPosition());
            if (taart != null) {
                Spel.naarFinale(level, taart);
                return;
            }
        }
        tijd(level);
        if (p.position().distanceTo(huis.deur.vec(0, 0, 0)) > 150) return; // te ver van de village
        stalken(level, p);
        bezoeken(level, p);
        hint(level, p);
        if (--schrikTimer <= 0) schrik(level, p);
    }

    /** Vanaf minuut 4 zakt de zon veel te snel. Daarna wordt het nooit meer dag. */
    private void tijd(ServerLevel level) {
        if (Spel.minuut() < 4 || Spel.ticks % 5 != 0) return;
        long nu = level.getDayTime(), dag = nu % 24000;
        if (dag < 13000) level.setDayTime(nu + 14);
        else if (dag < 18000) level.setDayTime(nu + 3);
        else if (dag > 18600) level.setDayTime(nu - dag + 18000);
    }

    private void stalken(ServerLevel level, ServerPlayer p) {
        if (stalker != null && !stalker.isRemoved()) return;
        if (--stalkerTimer > 0) return;
        BlockPos at = Hulp.rondom(p, 150 + p.getRandom().nextInt(60), 18);
        if (at == null) {
            stalkerTimer = 40;
            return;
        }
        stalker = Stalker.maak(level, at.getBottomCenter(), 0, huis.stijl.equals("snowy") ? "snow" : huis.stijl, false);
    }

    void stalkerWeg() {
        stalker = null;
        stalkerTimer = 20 * Math.max(25, 100 - Spel.niveau() * 15);
    }

    Stalker stalker() { return stalker; }
    BallonVillager kijker() { return kijker; }

    private void bezoeken(ServerLevel level, ServerPlayer p) {
        if (bezoek >= BEZOEK.length || Spel.minuut() < BEZOEK[bezoek][0]) return;
        if (kijker != null && !kijker.isRemoved()) return;
        if (Spel.ticks % 20 != 0) return;
        kijker = verschijn(level, p, BEZOEK[bezoek][1]);
        if (kijker == null) return;
        kijker.maxLeeftijd = 20 * 40; // niet gezien? dan staat hij zo ergens anders
        kijker.bijGezien = () -> {
            bezoek++;
            Hulp.geluid(level, p.blockPosition(), bezoek >= 4 ? BallonMod.SCHREEUW.get() : BallonMod.WEG.get(), 1.8F, bezoek >= 4 ? 0.7F : 0.6F);
            if (bezoek == 1) Hulp.geluid(level, p.blockPosition(), SoundEvents.ENDERMAN_STARE, 1.2F, 0.5F);
            Hulp.effect(p, MobEffects.DARKNESS, 50, 0);
        };
    }

    /** Ergens waar je hem kunt zien staan, schuin in je blikveld. */
    private BallonVillager verschijn(ServerLevel level, ServerPlayer p, double afstand) {
        for (double a : new double[] {afstand, afstand * 0.8, afstand * 1.2, afstand * 0.6}) {
            for (int hoek : new int[] {28, -28, 42, -42, 15, -15, 65, -65, 95, -95, 130, -130, 180}) {
                BlockPos at = Hulp.rondom(p, hoek, a);
                if (at == null || Hulp.dak(level, at)) continue;
                if (!vrij(level, p, at, 1.6) || !vrij(level, p, at, 0.5)) continue; // helemaal zichtbaar, niet achter een heuvel
                return BallonVillager.maak(level, at.getBottomCenter(), 0, BallonVillager.KIJKER);
            }
        }
        return null;
    }

    private static boolean vrij(ServerLevel level, ServerPlayer p, BlockPos at, double hoogte) {
        return level.clip(new net.minecraft.world.level.ClipContext(p.getEyePosition(), at.getBottomCenter().add(0, hoogte, 0),
                net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, p))
                .getType() == net.minecraft.world.phys.HitResult.Type.MISS;
    }

    /** Boven een kistje dat je nog niet hebt stijgt af en toe een ballon op. Hoe later, hoe vaker. */
    private void hint(ServerLevel level, ServerPlayer p) {
        if (--hintTimer > 0) return;
        hintTimer = 20 * new int[] {75, 55, 35, 22, 14}[Spel.niveau() - 1];
        BlockPos k = dichtstbij(p);
        if (k == null || level.getChunkSource().getChunkNow(k.getX() >> 4, k.getZ() >> 4) == null) return;
        int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, k.getX(), k.getZ());
        for (int i = 0; i < (Spel.niveau() >= 4 ? 3 : 1); i++) {
            Ballon.maak(level, new net.minecraft.world.phys.Vec3(k.getX() + 0.5, y + 0.2 + i * 2.5, k.getZ() + 0.5), Ballon.OMHOOG);
        }
    }

    BlockPos dichtstbij(ServerPlayer p) {
        BlockPos best = null;
        for (int i = 0; i < kistjes.size(); i++) {
            if (!open[i] && (best == null || kistjes.get(i).distSqr(p.blockPosition()) < best.distSqr(p.blockPosition()))) best = kistjes.get(i);
        }
        return best;
    }

    private void schrik(ServerLevel level, ServerPlayer p) {
        String[] pool = switch (Spel.niveau()) {
            case 1 -> new String[] {"bord", "voetstappen", "deur", "liedje", "ballon", "klok", "fluister"};
            case 2 -> new String[] {"bord", "voetstappen", "deuren", "lichten", "ballon", "staren", "klok", "raam", "gastenlijst", "kloppen", "spoor"};
            case 3 -> new String[] {"bord", "deuren", "lichten", "staren", "kring", "villagerweg", "raam", "nepjoin", "taart", "spoor", "ballonnen", "kloppen"};
            case 4 -> new String[] {"bord", "lichten", "staren", "kring", "villagerweg", "achter", "hart", "raam", "ballonnen", "spoor", "klok", "nabij"};
            default -> new String[] {"borden", "achter", "flits", "regen", "kring", "villagerweg", "hart", "lichten", "staren", "ballonnen", "raam", "nabij"};
        };
        for (int i = 0; i < 14; i++) {
            String naam = pool[p.getRandom().nextInt(pool.length)];
            if (laatst.contains(naam) && i < 11 || !eng.doe(naam, level, p)) continue;
            laatst.add(naam);
            if (laatst.size() > 4) laatst.poll();
            break;
        }
        int[] basis = {42, 32, 23, 16, 10};
        int b = basis[Spel.niveau() - 1];
        schrikTimer = 20 * (b + p.getRandom().nextInt(b / 2 + 1));
    }

    void naarMinuut(double m) {
        bezoek = 0;
        while (bezoek < BEZOEK.length && BEZOEK[bezoek][0] < m) bezoek++;
        schrikTimer = 100;
    }

    void herstel(ServerLevel level) { eng.herstel(level); }

    void stop(ServerLevel level) {
        eng.herstel(level);
        if (stalker != null) stalker.discard();
        if (kijker != null) kijker.discard();
        stalker = null;
        kijker = null;
    }

    /** Dichtstbijzijnde gebouwen eerst. */
    List<int[]> gebouwen(BlockPos p) {
        List<int[]> l = new ArrayList<>(huis.gebouwen);
        l.sort(Comparator.comparingDouble(b -> p.distSqr(new BlockPos((b[0] + b[3]) / 2, p.getY(), (b[2] + b[5]) / 2))));
        return l;
    }
}
