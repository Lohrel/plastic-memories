package dev.lohrel.plasticmemories.npc;

import dev.lohrel.plasticmemories.home.HomeArea;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * What she knows of her home, in words for the dialogue model (ADR 025): told as fact, so "is there
 * anything to eat?" is answered truthfully and she can offer to fetch it. Items are named by the
 * client's own game; one it does not know is left out, never named by the server.
 */
public final class HomeFacts {
    // A search tells her only whether the thing asked for is there: told she looked, a model fills the chests in.
    private static final String LOOKING = "When you look in the chests here for something, you learn only whether it"
            + " is there: name nothing else in them.";

    private HomeFacts() {
    }

    /**
     * What she carries and whose home it is come first: a list too long for the prompt is cut at a
     * sentence (PromptBuilder), and what is cut is then the end of the areas, never these.
     *
     * @param name the item's name in the player's language, if this game knows the item
     */
    public static String describe(HomeContents contents, Function<String, Optional<String>> name) {
        if (contents.access() == HomeContents.Access.UNKNOWN) {
            return "";
        }
        String carried = "You carry " + list(contents.carried(), name).orElse("nothing") + ".";
        return switch (contents.access()) {
            case NO_HOME -> carried + " You have no home of your own, so you do not know what the chests around here"
                    + " hold. " + LOOKING;
            case AWAY -> carried + " Your home is in another world: you cannot tell from here what it holds, nor"
                    + " what the chests around here hold. " + LOOKING;
            case STRANGER -> carried + " The player does not live in your home: do not tell them what is in it.";
            default -> (carried + " Your home holds only what is listed below: name nothing else in it. "
                    + areas(contents, name)).strip();
        };
    }

    private static String areas(HomeContents contents, Function<String, Optional<String>> name) {
        StringBuilder facts = new StringBuilder();
        for (HomeArea area : HomeArea.values()) {
            List<HomeContents.Stack> stacks = contents.areas().get(area);
            if (stacks == null) {
                continue;
            }
            String where = area.name().toLowerCase(Locale.ROOT);
            facts.append(list(stacks, name).map(items -> "In your " + where + ": " + items + ". ")
                    .orElse("Your " + where + " holds nothing. "));
        }
        return facts.toString();
    }

    private static Optional<String> list(List<HomeContents.Stack> stacks, Function<String, Optional<String>> name) {
        String items = stacks.stream()
                .flatMap(stack -> name.apply(stack.itemId()).map(named -> stack.count() + " " + named).stream())
                .collect(Collectors.joining(", "));
        return items.isEmpty() ? Optional.empty() : Optional.of(items);
    }
}
