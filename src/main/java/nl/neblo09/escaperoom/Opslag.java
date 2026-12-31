package nl.neblo09.escaperoom;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;

/** Onthoudt wat er stond, ook op schijf, zodat de wereld zelfs na een crash weer heel wordt. */
final class Opslag {
    /** clients bijwerken, verder niets: geen buren, geen drops, geen inhoud van kisten op de grond */
    static final int STIL = 2 | 16 | 32 | 256 | 512;

    final Map<BlockPos, BlockState> blokken = new LinkedHashMap<>();
    final Map<BlockPos, CompoundTag> inhoud = new HashMap<>();
    final Map<UUID, Integer> spelers = new HashMap<>();
    BlockPos plaat = BlockPos.ZERO;
    String wereld = "";

    static Path bestand(MinecraftServer s) { return s.getWorldPath(LevelResource.ROOT).resolve("escaperoom.nbt"); }

    static BlockState blok(ServerLevel l, String tekst) {
        try {
            return BlockStateParser.parseForBlock(l.registryAccess().lookupOrThrow(Registries.BLOCK), tekst, false).blockState();
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
            throw new IllegalArgumentException("blok " + tekst, e);
        }
    }

    static String naam(ServerLevel l) { return l.dimension().identifier().toString(); }

    void neemOp(ServerLevel l, BlockPos b) {
        blokken.put(b, l.getBlockState(b));
        BlockEntity e = l.getBlockEntity(b);
        if (e != null) inhoud.put(b, e.saveWithFullMetadata(l.registryAccess()));
    }

    void zetTerug(ServerLevel l, BlockPos b) {
        BlockState st = blokken.get(b);
        l.setBlock(b, st, STIL);
        CompoundTag t = inhoud.get(b);
        if (t == null) return;
        BlockEntity e = BlockEntity.loadStatic(b, st, t, l.registryAccess());
        if (e == null) return;
        l.setBlockEntity(e);
        e.setChanged();
        l.sendBlockUpdated(b, st, st, 2);
    }

    void allesTerug(ServerLevel l) { for (BlockPos b : blokken.keySet()) zetTerug(l, b); }

    void schrijf(MinecraftServer s) {
        CompoundTag t = new CompoundTag();
        Map<BlockState, Integer> palet = new LinkedHashMap<>();
        int[] data = new int[blokken.size() * 4];
        int i = 0;
        for (var e : blokken.entrySet()) {
            data[i++] = e.getKey().getX();
            data[i++] = e.getKey().getY();
            data[i++] = e.getKey().getZ();
            data[i++] = palet.computeIfAbsent(e.getValue(), k -> palet.size());
        }
        ListTag p = new ListTag(), in = new ListTag(), sp = new ListTag();
        for (BlockState b : palet.keySet()) p.add(StringTag.valueOf(BlockStateParser.serialize(b)));
        in.addAll(inhoud.values());
        spelers.forEach((u, g) -> sp.add(StringTag.valueOf(u + " " + g)));
        t.putIntArray("blokken", data);
        t.put("palet", p);
        t.put("inhoud", in);
        t.put("spelers", sp);
        t.putString("wereld", wereld);
        t.putIntArray("plaat", new int[] {plaat.getX(), plaat.getY(), plaat.getZ()});
        try {
            NbtIo.writeCompressed(t, bestand(s));
        } catch (IOException e) {
            LogUtils.getLogger().error("escaperoom: opslaan mislukt", e);
        }
    }

    static void wis(MinecraftServer s) {
        try {
            Files.deleteIfExists(bestand(s));
        } catch (IOException e) {
            LogUtils.getLogger().error("escaperoom: wissen mislukt", e);
        }
    }

    static Opslag lees(MinecraftServer s) {
        if (!Files.exists(bestand(s))) return null;
        try {
            CompoundTag t = NbtIo.readCompressed(bestand(s), NbtAccounter.unlimitedHeap());
            Opslag o = new Opslag();
            ServerLevel l = s.overworld();
            List<BlockState> palet = new ArrayList<>();
            ListTag p = t.getListOrEmpty("palet"), in = t.getListOrEmpty("inhoud"), sp = t.getListOrEmpty("spelers");
            for (int i = 0; i < p.size(); i++) palet.add(blok(l, p.getStringOr(i, "air")));
            int[] d = t.getIntArray("blokken").orElseThrow(), pl = t.getIntArray("plaat").orElseThrow();
            for (int i = 0; i < d.length; i += 4) o.blokken.put(new BlockPos(d[i], d[i + 1], d[i + 2]), palet.get(d[i + 3]));
            for (int i = 0; i < in.size(); i++) {
                CompoundTag c = in.getCompoundOrEmpty(i);
                o.inhoud.put(new BlockPos(c.getIntOr("x", 0), c.getIntOr("y", 0), c.getIntOr("z", 0)), c);
            }
            for (int i = 0; i < sp.size(); i++) {
                String[] u = sp.getStringOr(i, "").split(" ");
                o.spelers.put(UUID.fromString(u[0]), Integer.parseInt(u[1]));
            }
            o.wereld = t.getStringOr("wereld", "");
            o.plaat = new BlockPos(pl[0], pl[1], pl[2]);
            return o;
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().error("escaperoom: herstelbestand niet leesbaar", e);
            return null;
        }
    }
}
