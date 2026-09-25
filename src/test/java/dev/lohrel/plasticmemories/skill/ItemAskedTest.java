package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

final class ItemAskedTest {
    private final List<ItemAsked.Candidate> storage = List.of(
            new ItemAsked.Candidate("minecraft:apple", List.of("Apple", "Maçã"), 12),
            new ItemAsked.Candidate("minecraft:golden_apple", List.of("Golden Apple", "Maçã Dourada"), 1),
            new ItemAsked.Candidate("minecraft:iron_ingot", List.of("Iron Ingot", "Barra de Ferro"), 9),
            new ItemAsked.Candidate("minecraft:iron_pickaxe", List.of("Iron Pickaxe", "Picareta de Ferro"), 1),
            new ItemAsked.Candidate("minecraft:torch", List.of("Torch", "Tocha"), 30));

    @Test
    void theItemNamedInEitherLanguageWithPlurals() {
        assertEquals(Optional.of("minecraft:apple"), ItemAsked.in("bring me 12 apples", storage));
        assertEquals(Optional.of("minecraft:apple"), ItemAsked.in("traz doze maçãs", storage));
        assertEquals(Optional.of("minecraft:torch"), ItemAsked.in("pega umas tochas", storage));
        assertEquals(Optional.of("minecraft:iron_pickaxe"), ItemAsked.in("get my iron pickaxe", storage));
    }

    @Test
    void theFullerNameWinsOverAPartOfIt() {
        assertEquals(Optional.of("minecraft:golden_apple"), ItemAsked.in("a golden apple please", storage));
    }

    @Test
    void aPartOfANameIsEnoughWhenNothingSaysMore() {
        // "iron": the ingot (more of them) rather than the one pickaxe.
        assertEquals(Optional.of("minecraft:iron_ingot"), ItemAsked.in("bring me some iron", storage));
    }

    @Test
    void nothingThereIsNothingChosen() {
        assertEquals(Optional.empty(), ItemAsked.in("bring me diamonds", storage));
        assertEquals(Optional.empty(), ItemAsked.in("bring me something", storage));
    }

    @Test
    void chineseAndJapaneseNamesAreFoundInTheSentence() {
        List<ItemAsked.Candidate> kitchen = List.of(new ItemAsked.Candidate("minecraft:apple", List.of("Apple", "苹果"), 5));
        assertEquals(Optional.of("minecraft:apple"), ItemAsked.in("给我十个苹果", kitchen));
    }

    /** "and", "a", "on" are in names too: they are no reason to choose an item. */
    @Test
    void littleWordsDoNotChooseAnItem() {
        List<ItemAsked.Candidate> things = List.of(
                new ItemAsked.Candidate("minecraft:writable_book", List.of("Book and Quill"), 1),
                new ItemAsked.Candidate("minecraft:carrot_on_a_stick", List.of("Carrot on a Stick"), 1));
        assertEquals(Optional.empty(), ItemAsked.in("get me a snack and a drink", things));
        assertEquals(Optional.empty(), ItemAsked.in("bring me a potato", things));
    }
}
