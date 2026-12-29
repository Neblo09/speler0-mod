package nl.neblo09.speler0;

/** Antwoorden op wat jij typt. "vroeg" = fase 1-2, "laat" = fase 3 en hoger. */
final class Talk {
    record Topic(String[] triggers, String[][] early, String[][] late) {}

    private static String[] t(String... s) { return s; }
    private static String[][] r(String... answers) {
        String[][] out = new String[answers.length][];
        for (int i = 0; i < answers.length; i++) out[i] = answers[i].split("\\|");
        return out;
    }
    private static Topic topic(String[] triggers, String[][] early, String[][] late) {
        return new Topic(triggers, early, late);
    }

    /** Volgorde telt: specifieke vragen eerst. */
    static final Topic[] TOPICS = {
            topic(t("wie wachtte", "wie wacht", "wie stond", "wie is hij", "wie is hem", "welke hij", "wie bedoel"),
                    r("een vriend|van heel lang geleden", "iemand die ik kende|hij had jouw stem... denk ik"),
                    r("de vorige speler|hij zei dat hij terug zou komen", "hij. voordat jij er was|jij lijkt op hem", "maakt niet uit. nu heb ik jou")),
            topic(t("vorige vriend", "andere speler", "de andere", "met wie"),
                    r("we bouwden samen|tot hij niet meer kwam", "hij was aardig. eerst"),
                    r("hij drukte op verlaten|jij doet dat niet he", "vraag niet wat er met hem is gebeurd")),
            topic(t("wat is er gebeurd", "wat gebeurde", "vertel over vroeger", "je verleden", "vertel eens"),
                    r("dat is een lang verhaal|misschien later", "er was eens een server met twee spelers"),
                    r("op een dag logde hij niet meer in|ik heb 1000 dagen gewacht", "de server ging uit|ik niet")),
            topic(t("waar kom je vandaan", "waar kom jij vandaan", "waar was je eerst", "waar woon", "waar woonde"),
                    r("ver weg|een wereld die niet meer bestaat", "ik had een huisje. niet zo mooi als dat van jou"),
                    r("van hiervoor|van voor jouw wereld", "ik woon nu hier. bij jou")),
            topic(t("wat doe je", "wat ben je aan het doen", "wat doet u", "wat doe jij", "bezig"),
                    r(), r()),
            topic(t("wat wil je", "wat wil jij", "waarom ben je hier"),
                    r("gewoon spelen|met jou", "een vriend :)"),
                    r("jou", "dat je blijft", "dat je nooit meer uitlogt")),
            topic(t("wie ben jij", "wie ben je", "hoe heet je", "wat is je naam"),
                    r("player 0|gewoon een speler hoor", "player 0. de eerste"),
                    r("je beste vriend", "degene die bleef", "dat weet je toch")),
            topic(t("waarom heet je", "waarom 0", "waarom nul", "speler 0"),
                    r("ik was de eerste|voor alle andere spelers"),
                    r("omdat er niks voor mij was")),
            topic(t("ben je echt", "ben je een mens", "ben je een bot", "ben je een virus", "ben je herobrine", "ben je een hacker", "ben je een mod", "npc"),
                    r("haha wat? natuurlijk ben ik echt", "nee joh|jij stelt rare vragen"),
                    r("ben JIJ echt?", "noem mij niet zo", "ik ben echter dan jij denkt")),
            topic(t("hoe gaat", "alles goed", "gaat het"),
                    r("goed! nu jij er bent", "prima. met jou?"),
                    r("goed als jij kijkt", "nee. je was weg")),
            topic(t("waarom raam", "mijn raam", "bij het raam", "gluur", "begluur", "keek je"),
                    r("ik wilde kijken of je er was", "mooi raam heb je"),
                    r("ik kijk graag naar je", "welk raam? ik sta er altijd")),
            topic(t("bonk", "klop", "mijn deur"),
                    r("sorry, ik deed zachtjes", "ik wilde alleen binnen zijn"),
                    r("waarom was hij dicht?", "doe hem dan niet op slot")),
            topic(t("diamond", "diamonds", "diamant", "diamanten", "verbrand"),
                    r("diamanten? ik heb er een paar|vroeger had ik er heel veel"),
                    r("die namen je mee de grot in. weg van mij", "nu hoef je niet meer te minen")),
            topic(t("redstone", "torch", "torches", "fakkel"),
                    r("die vind ik mooi|rood is mijn kleur"),
                    r("zo vind ik je altijd terug", "die waren niet voor jou")),
            topic(t("waarom ren", "waar ging je", "waar was je", "waar ben je"),
                    r("gewoon even rondkijken", "hier :)"),
                    r("dichterbij dan je denkt", "achter je", "ik ging hem zoeken. hij was er niet")),
            topic(t("vrienden", "vriend", "vind je mij", "vind je me"),
                    r("ja! beste vrienden", "ik hoop het|echt heel erg"),
                    r("voor altijd", "jij hebt geen andere vrienden nodig")),
            topic(t("eng", "raar", "bang", "creepy", "freaky"),
                    r("sorry.. dat wil ik niet", "ik? nee joh"),
                    r("waarom ben je bang van mij", "niet bang zijn. ik ben het maar", "je went er wel aan")),
            topic(t("sorry", "spijt"),
                    r("is oke :)", "geeft niet"),
                    r("beloof dan dat je blijft", "bijna vergeven")),
            topic(t("ik vind je leuk", "ik vind je aardig", "lief", "je bent cool", "goed gedaan"),
                    r("echt?? dankje", "jij ook :)"),
                    r("zeg het nog een keer", "dan blijf je dus")),
            topic(t("stom", "haat", "dom", "irritant", "noob"),
                    r("oh.. oke", "dat is niet aardig"),
                    r("dat meen je niet", "hij zei dat ook. een keer")),
            topic(t("hoe oud"),
                    r("ouder dan deze wereld|haha grapje"),
                    r("2847 dagen. ik heb ze geteld")),
            topic(t("doei", "dag", "ik ga", "uitloggen", "moet gaan"),
                    r("nu al? kom je terug?", "tot zo!"),
                    r("nee", "jij gaat nergens heen")),
            topic(t("hoi", "hey", "hallo", "yo", "hee"),
                    r("hey :)", "hoii", "yo"),
                    r("je praat tegen mij <3", "eindelijk", "hoi. ik keek al")),
    };

    static final String[][] UNKNOWN_EARLY = r("huh?", "wat bedoel je", "haha oke", "hmm weet ik niet", "oke :)");
    static final String[][] UNKNOWN_LATE = r("zeg iets over mij", "ik hoor je", "nee.", "kijk mij aan als je praat", "blijf praten", "hij praatte ook zo");
}
