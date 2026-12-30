package nl.neblo09.rodeballon;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.JigsawReplacementProcessor;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;

/** Het huisje dat er niet hoort te staan: een gewoon village-huis, met net iets te veel dingen mis. */
final class Huis {
    /** startchunk van de village -> huis */
    static final Map<Long, Huis> ALLE = new HashMap<>();
    private static final Set<Long> MISLUKT = new HashSet<>();
    private static final Map<Long, Integer> POGINGEN = new HashMap<>();

    final long key;
    final Frame deur;
    final String stijl;
    /** de andere gebouwen van de village: minX minY minZ maxX maxY maxZ */
    final List<int[]> gebouwen;
    boolean gebruikt;
    boolean gangKlaar;

    Huis(long key, Frame deur, String stijl, List<int[]> gebouwen) {
        this.key = key;
        this.deur = deur;
        this.stijl = stijl;
        this.gebouwen = gebouwen;
    }

    static void leeg() {
        ALLE.clear();
        MISLUKT.clear();
        POGINGEN.clear();
    }

    /** Kijkt of er een village in de buurt van een speler is die nog geen extra huis heeft. */
    static void zoek(ServerLevel level, ServerPlayer p) {
        var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        ChunkPos c = p.chunkPosition();
        for (int dx = -7; dx <= 7; dx++) {
            for (int dz = -7; dz <= 7; dz++) {
                var chunk = level.getChunkSource().getChunkNow(c.x + dx, c.z + dz);
                if (chunk == null || chunk.getAllStarts().isEmpty()) continue;
                long key = ChunkPos.asLong(c.x + dx, c.z + dz);
                if (ALLE.containsKey(key) || MISLUKT.contains(key)) continue;
                for (var e : chunk.getAllStarts().entrySet()) {
                    if (!e.getValue().isValid() || !registry.wrapAsHolder(e.getKey()).is(StructureTags.VILLAGE)) continue;
                    Identifier id = registry.getKey(e.getKey());
                    bouw(level, p, key, e.getValue(), stijl(id == null ? "" : id.getPath()));
                    return; // één per keer
                }
            }
        }
    }

    private static String stijl(String path) {
        for (String s : new String[] {"desert", "savanna", "snowy", "taiga"}) if (path.contains(s)) return s;
        return "plains";
    }

    /** null = dit huis heeft geen deur */
    static Direction deurRichting(ServerLevel level, String stijl) {
        var template = level.getStructureManager().getOrCreate(
                Identifier.withDefaultNamespace("village/" + stijl + "/houses/" + stijl + "_small_house_1"));
        for (Block b : new Block[] {deurVan(stijl), Blocks.OAK_DOOR, Blocks.JUNGLE_DOOR, Blocks.ACACIA_DOOR, Blocks.SPRUCE_DOOR}) {
            var found = template.filterBlocks(BlockPos.ZERO, new StructurePlaceSettings(), b);
            if (!found.isEmpty()) return found.get(0).state().getValue(DoorBlock.FACING);
        }
        return null;
    }

    private static Block deurVan(String stijl) {
        return switch (stijl) {
            case "desert" -> Blocks.JUNGLE_DOOR;
            case "savanna" -> Blocks.ACACIA_DOOR;
            case "snowy", "taiga" -> Blocks.SPRUCE_DOOR;
            default -> Blocks.OAK_DOOR;
        };
    }

    private static void bouw(ServerLevel level, ServerPlayer p, long key, StructureStart start, String stijl) {
        final int R = 52;
        BoundingBox eerste = start.getPieces().get(0).getBoundingBox();
        BlockPos center = eerste.getCenter();
        for (int x = (center.getX() - R - 10) >> 4; x <= (center.getX() + R + 10) >> 4; x++) {
            for (int z = (center.getZ() - R - 10) >> 4; z <= (center.getZ() + R + 10) >> 4; z++) {
                if (level.getChunkSource().getChunkNow(x, z) == null) return; // later nog eens
            }
        }
        var template = level.getStructureManager().getOrCreate(
                Identifier.withDefaultNamespace("village/" + stijl + "/houses/" + stijl + "_small_house_1"));
        Direction naarBinnen = deurRichting(level, stijl);
        if (naarBinnen == null) {
            LogUtils.getLogger().warn("rodeballon: geen deur in huis van stijl {}", stijl);
            MISLUKT.add(key);
            return;
        }

        List<int[]> gebouwen = new ArrayList<>();
        int n = 2 * R + 21;
        int ox = center.getX() - R - 10, oz = center.getZ() - R - 10;
        boolean[][] bezet = new boolean[n][n];
        int[][] hoogte = new int[n][n];
        for (var piece : start.getPieces()) {
            BoundingBox b = piece.getBoundingBox();
            if (b.getYSpan() >= 5 && b.getXSpan() >= 5 && b.getZSpan() >= 5 && piece != start.getPieces().get(0)) {
                gebouwen.add(new int[] {b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()});
            }
            for (int x = Math.max(0, b.minX() - 1 - ox); x <= Math.min(n - 1, b.maxX() + 1 - ox); x++) {
                for (int z = Math.max(0, b.minZ() - 1 - oz); z <= Math.min(n - 1, b.maxZ() + 1 - oz); z++) bezet[x][z] = true;
            }
        }
        for (int x = 0; x < n; x++) {
            for (int z = 0; z < n; z++) hoogte[x][z] = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x + ox, z + oz);
        }

        double best = Double.MAX_VALUE;
        BlockPos hoek = null;
        Rotation draai = Rotation.NONE;
        for (int x = 10; x < n - 10; x += 2) {
            for (int z = 10; z < n - 10; z += 2) {
                double dx = x + ox - center.getX(), dz = z + oz - center.getZ();
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist < 9 || dist > R) continue;
                Direction in = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : (dz > 0 ? Direction.SOUTH : Direction.NORTH);
                Rotation rot = Rotation.NONE;
                for (Rotation r : Rotation.values()) if (r.rotate(naarBinnen) == in) rot = r;
                var size = template.getSize(rot);
                int x0 = x - size.getX() / 2, z0 = z - size.getZ() / 2, x1 = x0 + size.getX() - 1, z1 = z0 + size.getZ() - 1;
                // drie blokken vrij voor de deur
                int fx0 = x0 + Math.min(0, -in.getStepX() * 3), fx1 = x1 + Math.max(0, -in.getStepX() * 3);
                int fz0 = z0 + Math.min(0, -in.getStepZ() * 3), fz1 = z1 + Math.max(0, -in.getStepZ() * 3);
                if (fx0 < 0 || fz0 < 0 || fx1 >= n || fz1 >= n) continue;
                int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, sum = 0, count = 0;
                boolean kan = true;
                for (int i = fx0; i <= fx1 && kan; i++) {
                    for (int j = fz0; j <= fz1 && kan; j++) {
                        kan = !bezet[i][j];
                        min = Math.min(min, hoogte[i][j]);
                        max = Math.max(max, hoogte[i][j]);
                        sum += hoogte[i][j];
                        count++;
                    }
                }
                if (!kan || max - min > 7) continue;
                double score = (max - min) * 9 + dist * 0.5 + (p.distanceToSqr(x + ox, p.getY(), z + oz) < 400 ? 200 : 0);
                if (score >= best) continue;
                int y = Math.round((float) sum / count);
                if (!level.getFluidState(new BlockPos(x + ox, hoogte[x][z] - 1, z + oz)).isEmpty()) continue;
                best = score;
                hoek = new BlockPos(x0 + ox, y - 1, z0 + oz);
                draai = rot;
            }
        }
        if (hoek == null) {
            LogUtils.getLogger().info("rodeballon: geen plek voor een huis bij {}", center);
            MISLUKT.add(key);
            return;
        }

        var size = template.getSize(draai);
        // terrein vrijmaken en fundering
        BlockState grond = switch (stijl) {
            case "desert" -> Blocks.SANDSTONE.defaultBlockState();
            default -> Blocks.DIRT.defaultBlockState();
        };
        for (int x = -1; x <= size.getX(); x++) {
            for (int z = -1; z <= size.getZ(); z++) {
                for (int y = 1; y <= size.getY() + 1; y++) {
                    BlockPos b = hoek.offset(x, y, z);
                    if (!level.getBlockState(b).isAir()) Hulp.zet(level, b, Hulp.LUCHT);
                }
                for (int y = -1; y > -9; y--) {
                    BlockPos b = hoek.offset(x, y, z);
                    if (level.getBlockState(b).isFaceSturdy(level, b, Direction.UP)) break;
                    Hulp.zet(level, b, grond);
                }
                BlockPos top = hoek.offset(x, 0, z);
                if (!level.getBlockState(top).isFaceSturdy(level, top, Direction.UP)) {
                    Hulp.zet(level, top, stijl.equals("desert") ? Blocks.SAND.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                }
            }
        }
        BlockPos pos = template.getZeroPositionWithTransform(hoek, Mirror.NONE, draai);
        var settings = new StructurePlaceSettings().setRotation(draai).setIgnoreEntities(true).setKnownShape(true)
                .addProcessor(JigsawReplacementProcessor.INSTANCE);
        template.placeInWorld(level, pos, pos, settings, level.getRandom(), Hulp.STIL);

        BlockPos deur = null;
        for (BlockPos b : BlockPos.betweenClosed(hoek, hoek.offset(size.getX() - 1, size.getY() - 1, size.getZ() - 1))) {
            BlockState s = level.getBlockState(b);
            if (s.getBlock() instanceof DoorBlock && s.getValue(DoorBlock.HALF) == DoubleBlockHalf.LOWER) {
                deur = b.immutable();
                break;
            }
        }
        if (deur == null) {
            MISLUKT.add(key);
            return;
        }
        Huis huis = new Huis(key, new Frame(deur, level.getBlockState(deur).getValue(DoorBlock.FACING)), stijl, gebouwen);
        huis.afwijkingen(level, hoek, size.getX(), size.getY(), size.getZ());
        ALLE.put(key, huis);
        Spel.opslaan(level.getServer());
        LogUtils.getLogger().info("rodeballon: extra huis ({}) bij deur {} score {}", stijl, deur.toShortString(), best);
    }

    /** Wat er mis is: geen licht of bed, zwarte leegte achter een te donkere deur, rode fakkels, een ballon. */
    private void afwijkingen(ServerLevel level, BlockPos hoek, int sx, int sy, int sz) {
        for (BlockPos b : BlockPos.betweenClosed(hoek, hoek.offset(sx - 1, sy - 1, sz - 1))) {
            BlockState s = level.getBlockState(b);
            if (s.getBlock() instanceof DoorBlock) Hulp.zet(level, b, Blocks.DARK_OAK_DOOR.withPropertiesOf(s));
            else if (s.getBlock() instanceof BedBlock || s.is(Blocks.TORCH) || s.is(BlockTags.WOOL_CARPETS)) Hulp.zet(level, b, Hulp.LUCHT);
            else if (s.is(Blocks.WALL_TORCH)) Hulp.zet(level, b, Blocks.REDSTONE_WALL_TORCH.withPropertiesOf(s));
        }
        for (int v = -2; v <= 2; v++) {
            for (int h = 0; h <= 2; h++) {
                for (int u = 1; u <= 4; u++) {
                    BlockPos b = deur.at(u, v, h);
                    if (v == 0 && u == 1 && h < 2) continue;
                    BlockState s = level.getBlockState(b);
                    boolean inHuis = b.getX() > hoek.getX() && b.getX() < hoek.getX() + sx - 1 && b.getZ() > hoek.getZ() && b.getZ() < hoek.getZ() + sz - 1;
                    if (!inHuis) break;
                    if (s.isAir() || !s.isCollisionShapeFullBlock(level, b) && !(s.getBlock() instanceof DoorBlock) && !s.is(Blocks.GLASS_PANE)) {
                        Hulp.zet(level, b, Blocks.BLACK_CONCRETE.defaultBlockState());
                    }
                }
            }
        }
        for (int h = 0; h < 2; h++) Hulp.zet(level, deur.at(1, 0, h), Hulp.LUCHT);
        // stoep, zodat je er altijd in kunt
        for (int u = -1; u >= -3; u--) {
            BlockPos b = deur.at(u, 0, 0);
            if (!level.getBlockState(b).getCollisionShape(level, b).isEmpty() && level.getBlockState(b).isCollisionShapeFullBlock(level, b)) Hulp.zet(level, b, Hulp.LUCHT);
            BlockState onder = level.getBlockState(b.below());
            if (onder.getCollisionShape(level, b.below()).isEmpty()) {
                Hulp.zet(level, b.below(), stijl.equals("desert") ? Blocks.SANDSTONE.defaultBlockState() : Blocks.DIRT_PATH.defaultBlockState());
            }
        }
        for (int v : new int[] {-1, 1, -2, 2}) {
            BlockPos b = deur.at(-1, v, 0);
            if (level.getBlockState(b).isAir() && !level.getBlockState(b.below()).getCollisionShape(level, b.below()).isEmpty()) {
                Hulp.zet(level, b, BallonBlok.staand());
                break;
            }
        }
        for (int v : new int[] {2, -2, 3, -3, 1, -1}) {
            BlockPos b = deur.at(-2, v, 0);
            if (level.getBlockState(b).isAir() && level.getBlockState(b.below()).isFaceSturdy(level, b.below(), Direction.UP)) {
                Hulp.zet(level, b, Blocks.DARK_OAK_SIGN.defaultBlockState().setValue(net.minecraft.world.level.block.StandingSignBlock.ROTATION,
                        Math.floorMod(Math.round(deur.in().getOpposite().toYRot() / 22.5F), 16)));
                Hulp.schrijf(level, b, "FEESTJE|iedereen is|welkom");
                break;
            }
        }
    }

    /** Na de gang is het gewoon een klein, leeg huisje. */
    void openmaken(ServerLevel level) {
        for (int v = -2; v <= 2; v++) {
            for (int h = 0; h <= 2; h++) {
                for (int u = 1; u <= 4; u++) {
                    BlockPos b = deur.at(u, v, h);
                    if (level.getBlockState(b).is(Blocks.BLACK_CONCRETE)) Hulp.zet(level, b, Hulp.LUCHT);
                }
            }
        }
    }

    /** Zacht liedje bij het huis, zodat je het vindt. */
    void lok(ServerLevel level, ServerPlayer p) {
        double d = p.position().distanceTo(deur.vec(0, 0, 0));
        if (d < 48 && d > 4) level.playSound(null, deur.o(), BallonMod.LIEDJE_VER.get(), SoundSource.RECORDS, 2.4F, 0.9F);
    }
}
