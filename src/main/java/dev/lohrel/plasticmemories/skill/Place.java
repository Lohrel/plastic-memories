package dev.lohrel.plasticmemories.skill;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The places in a village an NPC can show a player to, and the words that name them.
 *
 * <p>Words rather than the decision model: asked "where does the player want to go", the current
 * model got nine of fifteen right, and a guide who takes you to the wrong building is worse than
 * one who asks. English and Portuguese for now; the list is the thing to grow, or to replace with
 * a trained answer once there is data for one.
 *
 * <p>Sent to the server by name, so constants may be added but never renamed.
 */
public enum Place {
    // Most specific first: "where you sleep" must not be read as a village-wide question.
    HOME("your own home", List.of("your house", "your home", "where you live", "where you sleep", "your bed", "your room",
            "sua casa", "onde voce mora", "onde voce dorme", "sua cama", "seu quarto")),
    SMITHY("the blacksmith's", List.of("blacksmith", "smith", "smithy", "forge", "armorer", "armourer", "weaponsmith",
            "toolsmith", "armor", "armour", "weapons", "anvil",
            "ferreiro", "ferraria", "forja", "armadura", "armas")),
    LIBRARY("the library", List.of("library", "librarian", "books", "book", "biblioteca", "bibliotecario", "livros", "livro")),
    TEMPLE("the church", List.of("church", "temple", "cleric", "priest", "chapel", "shrine",
            "igreja", "templo", "clerigo", "padre", "pastor", "capela")),
    BUTCHER("the butcher's", List.of("butcher", "meat", "acougue", "acougueiro", "carne")),
    FISHERY("the fisherman's hut", List.of("fisherman", "fisher", "fishing", "fishmonger", "pescador", "pesca")),
    FARM("the farm", List.of("farm", "fields", "field", "crops", "farmer", "wheat",
            "fazenda", "plantacao", "campo", "lavoura", "fazendeiro")),
    // No "pastor", which in Brazil is usually a church's, and no "la" (lã), which reads as "lá".
    SHEPHERD("the shepherd's", List.of("shepherd", "wool", "sheep", "ovelha", "ovelhas")),
    FLETCHER("the fletcher's", List.of("fletcher", "arrows", "bows", "flecheiro", "flechas")),
    MASON("the mason's", List.of("mason", "stonemason", "pedreiro")),
    LEATHERWORKER("the leatherworker's", List.of("leatherworker", "leather", "tanner", "couro", "curtidor")),
    CARTOGRAPHER("the cartographer's", List.of("cartographer", "maps", "map", "cartografo", "mapa", "mapas")),
    /** Where the village gathers: the bell. Also where "show me around" starts. */
    SQUARE("the village square and its bell", List.of("bell", "square", "center", "centre", "meeting", "praca", "sino", "centro"));

    private final String description;
    private final List<String> words;

    Place(String description, List<String> words) {
        this.description = description;
        this.words = words;
    }

    /** How the NPC would name it: "the library". */
    public String description() {
        return description;
    }

    /** The place a message names, or the square when it names none: "show me around" starts there. */
    public static Place of(String message) {
        String text = " " + normalise(message) + " ";
        for (Place place : values()) {
            for (String word : place.words) {
                if (text.contains(" " + word + " ")) {
                    return place;
                }
            }
        }
        return SQUARE;
    }

    /** Unknown names are rejected, never guessed: the client may be any version, or hostile. */
    public static Optional<Place> parse(String name) {
        for (Place place : values()) {
            if (place.name().equals(name)) {
                return Optional.of(place);
            }
        }
        return Optional.empty();
    }

    /** Lower case, accents off, and anything that is not a letter or digit as a single space. */
    private static String normalise(String message) {
        String stripped = Normalizer.normalize(message, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return stripped.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+", " ").trim();
    }
}
