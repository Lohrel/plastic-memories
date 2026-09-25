package dev.lohrel.plasticmemories.npc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.lohrel.plasticmemories.home.HomeArea;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class HomeFactsTest {
    private static Optional<String> name(String itemId) {
        return switch (itemId) {
            case "minecraft:apple" -> Optional.of("Apple");
            case "minecraft:bread" -> Optional.of("Bread");
            case "minecraft:iron_ingot" -> Optional.of("Iron Ingot");
            default -> Optional.empty();
        };
    }

    @Test
    void whatHerHomeHoldsIsToldAsFact() {
        HomeContents contents = new HomeContents(HomeContents.Access.MEMBER,
                List.of(new HomeContents.Stack("minecraft:bread", 2)),
                Map.of(HomeArea.KITCHEN, List.of(new HomeContents.Stack("minecraft:apple", 12)),
                        HomeArea.STORAGE, List.of(new HomeContents.Stack("minecraft:iron_ingot", 9))));

        String facts = HomeFacts.describe(contents, HomeFactsTest::name);

        assertTrue(facts.contains("In your kitchen: 12 Apple."), facts);
        assertTrue(facts.contains("In your storage: 9 Iron Ingot."), facts);
        assertTrue(facts.contains("You carry 2 Bread."), facts);
    }

    @Test
    void anEmptyKitchenIsSaidToBeEmpty() {
        HomeContents contents = new HomeContents(HomeContents.Access.MEMBER, List.of(), Map.of(HomeArea.KITCHEN, List.of()));

        assertTrue(HomeFacts.describe(contents, HomeFactsTest::name).contains("Your kitchen holds nothing."));
    }

    @Test
    void noHomeAndAStrangerAreSaid() {
        assertTrue(HomeFacts.describe(new HomeContents(HomeContents.Access.NO_HOME, List.of(), Map.of()), HomeFactsTest::name)
                .contains("no home"));
        assertTrue(HomeFacts.describe(new HomeContents(HomeContents.Access.STRANGER, List.of(), Map.of()), HomeFactsTest::name)
                .contains("does not live in your home"));
    }

    @Test
    void nothingKnownIsNothingSaid() {
        assertEquals("", HomeFacts.describe(HomeContents.unknown(), HomeFactsTest::name));
    }

    @Test
    void anItemThisGameDoesNotKnowIsLeftOut() {
        HomeContents contents = new HomeContents(HomeContents.Access.MEMBER,
                List.of(new HomeContents.Stack("othermod:mystery", 3)), Map.of());

        assertEquals("You carry nothing.", HomeFacts.describe(contents, HomeFactsTest::name).strip());
    }

    /** What she carries and whose home it is come first, so a long list is what gets cut, never them. */
    @Test
    void theEssentialsComeFirst() {
        HomeContents contents = new HomeContents(HomeContents.Access.MEMBER,
                List.of(new HomeContents.Stack("minecraft:bread", 2)),
                Map.of(HomeArea.KITCHEN, List.of(new HomeContents.Stack("minecraft:apple", 12))));

        String facts = HomeFacts.describe(contents, HomeFactsTest::name);

        assertTrue(facts.startsWith("You carry 2 Bread."), facts);
    }
}
