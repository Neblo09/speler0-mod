package nl.neblo09.huizeneter;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Een los huis: echte village-huizen uit Minecraft, die je kunt kantelen en neerkwakken. */
final class Huis {
    final Map<BlockPos, BlockState> b = new HashMap<>();
    int w, h, d;

    Huis(Map<BlockPos, BlockState> in) {
        if (in.isEmpty()) return;
        int x0 = 9999999, y0 = x0, z0 = x0, x1 = -x0, y1 = x1, z1 = x1;
        x1 = y1 = z1 = -99999999;
        x0 = y0 = z0 = 99999999;
        for (BlockPos p : in.keySet()) {
            x0 = Math.min(x0, p.getX()); y0 = Math.min(y0, p.getY()); z0 = Math.min(z0, p.getZ());
            x1 = Math.max(x1, p.getX()); y1 = Math.max(y1, p.getY()); z1 = Math.max(z1, p.getZ());
        }
        for (var e : in.entrySet()) b.put(e.getKey().offset(-x0, -y0, -z0).immutable(), e.getValue());
        w = x1 - x0 + 1;
        h = y1 - y0 + 1;
        d = z1 - z0 + 1;
    }

    // ---------------- alle soorten huizen ----------------
    private static final List<Huis> SOORTEN = new ArrayList<>();

    static List<Huis> soorten(ServerLevel l) {
        if (!SOORTEN.isEmpty()) return SOORTEN;
        List<Identifier> ids = new ArrayList<>(l.getStructureManager().listTemplates().filter(i -> {
            String p = i.getPath();
            if (!i.getNamespace().equals("minecraft") || !p.startsWith("village/") || !p.contains("/houses/") || p.contains("zombie")) return false;
            for (String niet : new String[] {"farm", "pen", "stable", "accessory", "plant", "decor", "terrain"}) if (p.contains(niet)) return false;
            return true;
        }).distinct().toList());
        ids.sort(Comparator.comparing(Identifier::toString));
        for (Identifier i : ids) {
            Huis k = laad(l, i);
            if (k.b.size() > 90 && k.w >= 5 && k.d >= 5 && k.h >= 5 && k.w <= 15 && k.d <= 15 && k.h <= 14) SOORTEN.add(k);
        }
        return SOORTEN;
    }

    private static Huis laad(ServerLevel l, Identifier id) {
        CompoundTag t = l.getStructureManager().getOrCreate(id).save(new CompoundTag());
        ListTag pal = t.getListOrEmpty("palette");
        if (pal.isEmpty()) pal = t.getListOrEmpty("palettes").getListOrEmpty(0);
        var reg = l.registryAccess().lookupOrThrow(Registries.BLOCK);
        List<BlockState> st = new ArrayList<>();
        for (int i = 0; i < pal.size(); i++) st.add(NbtUtils.readBlockState(reg, pal.getCompoundOrEmpty(i)));
        Map<BlockPos, BlockState> m = new HashMap<>();
        ListTag bl = t.getListOrEmpty("blocks");
        for (int i = 0; i < bl.size(); i++) {
            CompoundTag c = bl.getCompoundOrEmpty(i);
            BlockState s = st.get(c.getIntOr("state", 0));
            if (s.is(Blocks.JIGSAW)) {
                String f = c.getCompoundOrEmpty("nbt").getStringOr("final_state", "minecraft:air");
                s = Blokken.blok(l, f);
            }
            if (s.isAir() || s.is(Blocks.STRUCTURE_VOID) || !s.getFluidState().isEmpty()) continue;
            ListTag p = c.getListOrEmpty("pos");
            m.put(new BlockPos(p.getIntOr(0, 0), p.getIntOr(1, 0), p.getIntOr(2, 0)), s);
        }
        return new Huis(m);
    }

    // ---------------- kantelen ----------------
    static final int RECHT = 0, KANTEN = 4, OP_ZIJN_KOP = 5;

    /** rol 0 = rechtop, 1..4 = op een van zijn zijkanten, 5 = ondersteboven */
    static int[][] stand(int kwart, int rol) {
        int[][] r = switch (rol) {
            case 1 -> new int[][] {{0, -1, 0}, {1, 0, 0}, {0, 0, 1}};
            case 2 -> new int[][] {{1, 0, 0}, {0, 0, -1}, {0, 1, 0}};
            case 3 -> new int[][] {{0, 1, 0}, {-1, 0, 0}, {0, 0, 1}};
            case 4 -> new int[][] {{1, 0, 0}, {0, 0, 1}, {0, -1, 0}};
            case 5 -> new int[][] {{1, 0, 0}, {0, -1, 0}, {0, 0, -1}};
            default -> new int[][] {{1, 0, 0}, {0, 1, 0}, {0, 0, 1}};
        };
        for (int i = 0; i < (kwart & 3); i++) r = maal(new int[][] {{0, 0, -1}, {0, 1, 0}, {1, 0, 0}}, r);
        return r;
    }

    private static int[][] maal(int[][] a, int[][] c) {
        int[][] o = new int[3][3];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) o[i][j] += a[i][k] * c[k][j];
        return o;
    }

    private static int[] keer(int[][] m, int x, int y, int z) {
        return new int[] {m[0][0] * x + m[0][1] * y + m[0][2] * z, m[1][0] * x + m[1][1] * y + m[1][2] * z, m[2][0] * x + m[2][1] * y + m[2][2] * z};
    }

    private static Direction keer(int[][] m, Direction d) {
        int[] v = keer(m, d.getStepX(), d.getStepY(), d.getStepZ());
        for (Direction q : Direction.values()) if (q.getStepX() == v[0] && q.getStepY() == v[1] && q.getStepZ() == v[2]) return q;
        return d;
    }

    Huis kantel(int[][] m) {
        Map<BlockPos, BlockState> o = new HashMap<>();
        boolean recht = m[1][1] == 1;
        for (var e : b.entrySet()) {
            BlockState s = keer(m, e.getValue(), recht);
            if (s == null) continue;
            int[] v = keer(m, e.getKey().getX(), e.getKey().getY(), e.getKey().getZ());
            o.put(new BlockPos(v[0], v[1], v[2]), s);
        }
        return new Huis(o);
    }

    private static BlockState keer(int[][] m, BlockState s, boolean recht) {
        Block k = s.getBlock();
        if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH) || s.is(Blocks.FARMLAND)) return Blocks.DIRT.defaultBlockState();
        if (s.hasProperty(BlockStateProperties.AXIS)) {
            Direction a = keer(m, Direction.fromAxisAndDirection(s.getValue(BlockStateProperties.AXIS), Direction.AxisDirection.POSITIVE));
            return s.setValue(BlockStateProperties.AXIS, a.getAxis());
        }
        if (k instanceof StairBlock) {
            Direction a = keer(m, s.getValue(StairBlock.FACING)), c = keer(m, s.getValue(StairBlock.HALF) == Half.BOTTOM ? Direction.DOWN : Direction.UP);
            if (a.getAxis().isVertical() == c.getAxis().isVertical()) return vol(k, "_stairs");
            Direction op = a.getAxis().isVertical() ? a : c, hor = a.getAxis().isVertical() ? c : a;
            return k.defaultBlockState().setValue(StairBlock.FACING, hor).setValue(StairBlock.HALF, op == Direction.DOWN ? Half.BOTTOM : Half.TOP);
        }
        if (k instanceof SlabBlock && s.getValue(SlabBlock.TYPE) != SlabType.DOUBLE) {
            Direction c = keer(m, s.getValue(SlabBlock.TYPE) == SlabType.BOTTOM ? Direction.DOWN : Direction.UP);
            if (!c.getAxis().isVertical()) return s.setValue(SlabBlock.TYPE, SlabType.DOUBLE);
            return s.setValue(SlabBlock.TYPE, c == Direction.DOWN ? SlabType.BOTTOM : SlabType.TOP);
        }
        boolean heel = s.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (!heel && !s.is(BlockTags.FENCES) && !s.is(BlockTags.WALLS) && !k.getClass().getSimpleName().contains("Pane")) return null; // deuren, bedden, fakkels: weg
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            Direction a = keer(m, s.getValue(BlockStateProperties.HORIZONTAL_FACING));
            return a.getAxis().isVertical() ? s : s.setValue(BlockStateProperties.HORIZONTAL_FACING, a);
        }
        if (s.hasProperty(BlockStateProperties.FACING)) return s.setValue(BlockStateProperties.FACING, keer(m, s.getValue(BlockStateProperties.FACING)));
        return heel ? s : k.defaultBlockState();
    }

    private static BlockState vol(Block k, String eraf) {
        String n = BuiltInRegistries.BLOCK.getKey(k).getPath().replace(eraf, "");
        for (String t : new String[] {n + "_planks", n, n + "s", n + "_block"}) {
            Identifier i = Identifier.withDefaultNamespace(t);
            if (BuiltInRegistries.BLOCK.containsKey(i)) return BuiltInRegistries.BLOCK.getValue(i).defaultBlockState();
        }
        return Blocks.OAK_PLANKS.defaultBlockState();
    }

    /** Happen eruit: 0 = heel, 3 = bijna op. */
    Huis hap(int happen, Random r) {
        Map<BlockPos, BlockState> o = new HashMap<>(b);
        for (int i = 0; i < happen; i++) {
            double x = r.nextBoolean() ? r.nextDouble() * 2 : w - r.nextDouble() * 2, y = h * (0.45 + 0.6 * r.nextDouble()), z = r.nextDouble() * d, s = 2.6 + r.nextDouble() * 2.2;
            o.keySet().removeIf(p -> {
                double q = Math.sqrt(p.distToCenterSqr(x, y, z));
                return q < s || q < s + 0.9 && r.nextInt(3) == 0;
            });
        }
        return new Huis(o);
    }

    /** Zet het neer met het midden op (x,z) en de onderkant op y. Geeft de geplaatste plekken. */
    List<BlockPos> zet(ServerLevel l, int x, int y, int z) {
        List<BlockPos> uit = new ArrayList<>();
        for (var e : b.entrySet()) {
            BlockPos p = e.getKey().offset(x - w / 2, y, z - d / 2).immutable();
            l.setBlock(p, e.getValue(), Blokken.STIL);
            uit.add(p);
        }
        Blokken.aansluiten(l, uit);
        return uit;
    }
}
