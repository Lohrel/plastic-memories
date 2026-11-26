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
    void aHomeInAnotherWorldIsSaid() {
        assertTrue(HomeFacts.describe(new HomeContents(HomeContents.Access.AWAY, List.of(), Map.of()), HomeFactsTest::name)
                .contains("another world"));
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

        assertTrue(HomeFacts.describe(contents, HomeFactsTest::name).startsWith("You carry nothing."));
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

    /** Play, 2026-09-25: with no home she described "rice, miso, pickled radishes" on her shelf. */
    @Test
    void whatIsNotThereIsNotToBeInvented() {
        String homeless = HomeFacts.describe(new HomeContents(HomeContents.Access.NO_HOME, List.of(), Map.of()),
                HomeFactsTest::name);
        String away = HomeFacts.describe(new HomeContents(HomeContents.Access.AWAY, List.of(), Map.of()),
                HomeFactsTest::name);
        String member = HomeFacts.describe(new HomeContents(HomeContents.Access.MEMBER, List.of(),
                Map.of(HomeArea.KITCHEN, List.of(new HomeContents.Stack("minecraft:apple", 3)))), HomeFactsTest::name);

        // Play, 2026-11-26: told she looked in the chests near her for iron, she listed "cloth bandages, a spare haori".
        assertTrue(homeless.contains("you learn only whether it is there: name nothing else in them"), homeless);
        assertTrue(away.contains("you learn only whether it is there: name nothing else in them"), away);
        assertTrue(member.contains("only what is listed below"), member);
        assertTrue(member.indexOf("only what is listed") < member.indexOf("In your kitchen"), "the guard comes before the list");
    }
}
