package nl.neblo09.poedie;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraftforge.fml.loading.FMLPaths;

/** Teksten uit config/poedie.txt, zodat persoonlijke dingen niet in de mod zelf zitten. */
final class Texts {
    private static final String DEFAULTS = """
            # Formaat: SOORT: tekst   (bij BORD scheidt | de regels, max 4 regels van ~15 tekens)
            BORD: ik zie|je wel
            BORD: draai je|niet om
            BORD: je was hier|al eerder
            PAPIER: ik weet hoe je heet
            PAPIER: waarom kijk je niet achter je
            CHAT: ik hoor je ademen
            CHAT: die hoodie staat je goed
            SCHERM: kijk achter je
            EINDE: nu ken ik je...
            """;

    private static final Map<String, List<String>> LINES = new HashMap<>();
    private static final Map<String, Integer> NEXT = new HashMap<>();

    static void load() {
        LINES.clear();
        NEXT.clear();
        Path file = FMLPaths.CONFIGDIR.get().resolve("poedie.txt");
        String content = DEFAULTS;
        try {
            if (Files.exists(file)) content = Files.readString(file, StandardCharsets.UTF_8);
            else Files.writeString(file, DEFAULTS, StandardCharsets.UTF_8);
        } catch (IOException e) {
            com.mojang.logging.LogUtils.getLogger().warn("poedie.txt niet leesbaar", e);
        }
        parse(content);
        // soorten die in een ouder bestand ontbreken krijgen de standaardtekst
        Map<String, List<String>> own = new HashMap<>(LINES);
        LINES.clear();
        parse(DEFAULTS);
        LINES.putAll(own);
    }

    private static void parse(String content) {
        for (String line : content.replace("\uFEFF", "").split("\\R")) {
            int colon = line.indexOf(':');
            if (line.startsWith("#") || colon < 0) continue;
            LINES.computeIfAbsent(line.substring(0, colon).trim().toUpperCase(java.util.Locale.ROOT), k -> new ArrayList<>())
                    .add(line.substring(colon + 1).trim());
        }
    }

    /** Op volgorde van het bestand, daarna weer van voren. */
    static String next(String kind) {
        List<String> list = LINES.get(kind);
        if (list == null || list.isEmpty()) return "...";
        int i = NEXT.merge(kind, 1, Integer::sum) - 1;
        return list.get(i % list.size());
    }
}
