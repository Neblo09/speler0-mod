package nl.neblo09.speler0;

/** Tijdlijn en teksten. Fase 5 (de laatste) begint na 35 minuten. */
final class Story {
    static final int MINUTE = 20 * 60;
    /** Begin van fase 1..5 in minuten. */
    static final int[] PHASE_START = {0, 8, 16, 25, 35};

    static int phase(int ticks) {
        int phase = 1;
        for (int i = 1; i < PHASE_START.length; i++) if (ticks >= PHASE_START[i] * MINUTE) phase = i + 1;
        return phase;
    }

    enum Kind { BIOME, ANIMAL, RUIN, MEMORY, GIFT }

    record Event(double minute, Kind kind, String line, String answer) {}

    /** answer = wat hij zegt als je doorvraagt ("wat bedoel je?"). */
    static final Event[] EVENTS = {
            new Event(1.5, Kind.GIFT, "hier, ik heb wat brood voor je", null),
            new Event(3, Kind.BIOME, "dit was mijn favoriete biome", "niks, laat me met rust"),
            new Event(5, Kind.ANIMAL, "volg mij", null),
            new Event(7, Kind.MEMORY, "ik had ook een wereld zoals deze", "maakt niet uit. vergeet het"),
            new Event(9, Kind.GIFT, "ik heb een bloem voor je geplukt. vrienden doen dat toch?", null),
            new Event(11, Kind.RUIN, "volg mij. ik wil je iets laten zien", "vraag niet wie de andere was"),
            new Event(14, Kind.MEMORY, "mijn vorige vriend speelde elke dag met mij", "toen niet meer."),
            new Event(17, Kind.BIOME, "hier stond hij altijd op mij te wachten", "niks. kijk niet zo"),
            new Event(19, Kind.MEMORY, "jij gaat toch niet ook weg?", "beloof het gewoon"),
            new Event(22, Kind.ANIMAL, "volg mij", null),
            new Event(24, Kind.MEMORY, "hij drukte op verlaten. ik zat er nog", "ik wil er niet over praten"),
            new Event(28, Kind.MEMORY, "het was zo stil toen niemand meer inlogde", "jij snapt het niet"),
            new Event(32, Kind.MEMORY, "ik laat het niet nog een keer gebeuren", "dat zul je wel zien"),
    };

    static final String[][] CHATTER = {
            {"mooie wereld heb je", "zal ik je helpen?", "ik ga even hout halen", "dit is gezellig"},
            {"we zijn toch vrienden?", "ik vind jou de leukste", "wat ga jij doen? ik doe mee", "ik heb dit voor ons gedaan"},
            {"waar was je?", "je keek net niet naar mij", "blijf hier oke?", "praat je met iemand anders?"},
            {"ik kan je horen", "jij mag niet uitloggen", "ik kijk graag naar je", "alleen wij"},
            {"alleen wij", "voor altijd", "waarom wil je weg", "ik ben nooit weggegaan"},
    };
}
