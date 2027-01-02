package nl.neblo09.huizeneter;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.Filterable;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

final class Blokken {
    static final int STIL = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    static final BlockState LUCHT = Blocks.AIR.defaultBlockState();
    private static final Map<String, BlockState> CACHE = new HashMap<>();

    static BlockState blok(ServerLevel l, String s) {
        return CACHE.computeIfAbsent(s, k -> {
            try {
                return BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK), k, false).blockState();
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new IllegalArgumentException("blok " + k, e);
            }
        });
    }

    static void zet(ServerLevel l, BlockPos p, String s) { l.setBlock(p, blok(l, s), STIL); }
    static void zet(ServerLevel l, int x, int y, int z, String s) { l.setBlock(new BlockPos(x, y, z), blok(l, s), STIL); }

    /** Bovenste echte grondblok, bomen en gras tellen niet mee. Water wel. */
    static int grond(ServerLevel l, int x, int z) {
        if (l.getChunkSource().getChunkNow(x >> 4, z >> 4) == null) l.getChunk(x >> 4, z >> 4); // anders is de hoogte de bodem van de wereld
        int y = l.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
        BlockPos.MutableBlockPos b = new BlockPos.MutableBlockPos(x, y, z);
        while (y > l.getMinY()) {
            BlockState s = l.getBlockState(b.setY(y));
            if (!s.is(BlockTags.LOGS) && !s.is(BlockTags.LEAVES) && !(s.canBeReplaced() && s.getFluidState().isEmpty())) break;
            y--;
        }
        return y;
    }

    static boolean natuur(BlockState s) {
        return s.is(BlockTags.DIRT) || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT_PATH) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.COARSE_DIRT)
                || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.BASE_STONE_NETHER) || s.is(Blocks.SOUL_SAND) || s.is(Blocks.SOUL_SOIL) || s.is(Blocks.CRIMSON_NYLIUM) || s.is(Blocks.MAGMA_BLOCK);
    }

    /** Hekken, ramen en trappen laten aansluiten. */
    static void aansluiten(ServerLevel l, Iterable<BlockPos> plekken) {
        for (BlockPos p : plekken) {
            BlockState nu = l.getBlockState(p);
            if (nu.isAir() || !nu.getFluidState().isEmpty()) continue;
            BlockState n = Block.updateFromNeighbourShapes(nu, l, p);
            if (n != nu && !n.isAir()) l.setBlock(p, n, STIL);
        }
    }

    static void bord(ServerLevel l, BlockPos at, int draai, String tekst) {
        l.setBlock(at, blok(l, "oak_sign[rotation=" + Math.floorMod(draai, 16) + "]"), STIL);
        String[] r = tekst.split("\\|", -1);
        int start = r.length <= 2 ? 1 : 0;
        if (l.getBlockEntity(at) instanceof SignBlockEntity s) {
            s.updateText(t -> {
                for (int i = 0; i < 4; i++) t = t.setMessage(i, Component.literal(i - start >= 0 && i - start < r.length ? r[i - start] : ""));
                return t;
            }, true);
        }
    }

    static ItemStack boek(String titel, String schrijver, String... bladen) {
        ItemStack s = new ItemStack(Items.WRITTEN_BOOK);
        List<Filterable<Component>> p = new ArrayList<>();
        for (String b : bladen) p.add(Filterable.passThrough(Component.literal(b)));
        s.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(titel), schrijver, 0, p, true));
        return s;
    }

    static ItemStack spul(String s) {
        String[] k = s.split(" ");
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(k[0])), k.length > 1 ? Integer.parseInt(k[1]) : 1);
    }

    static void kist(ServerLevel l, BlockPos at, String kijkt, ItemStack... spullen) {
        zet(l, at, "chest[facing=" + kijkt + "]");
        if (l.getBlockEntity(at) instanceof Container c) for (int i = 0; i < spullen.length && i < c.getContainerSize(); i++) c.setItem(i, spullen[i]);
    }
}
