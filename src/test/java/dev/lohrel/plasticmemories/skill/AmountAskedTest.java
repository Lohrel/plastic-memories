package dev.lohrel.plasticmemories.skill;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.OptionalInt;
import org.junit.jupiter.api.Test;

final class AmountAskedTest {
    @Test
    void digitsAreTheCount() {
        assertEquals(OptionalInt.of(12), AmountAsked.in("bring me 12 apples"));
        assertEquals(OptionalInt.of(3), AmountAsked.in("3 iron ingots pls"));
    }

    @Test
    void numberWordsInTheEightLanguages() {
        assertEquals(OptionalInt.of(5), AmountAsked.in("get me five torches"));
        assertEquals(OptionalInt.of(12), AmountAsked.in("traz doze maçãs"));
        assertEquals(OptionalInt.of(3), AmountAsked.in("tráeme tres manzanas"));
        assertEquals(OptionalInt.of(4), AmountAsked.in("apporte quatre pommes"));
        assertEquals(OptionalInt.of(2), AmountAsked.in("bring mir zwei Äpfel"));
        assertEquals(OptionalInt.of(7), AmountAsked.in("принеси семь яблок"));
        assertEquals(OptionalInt.of(10), AmountAsked.in("给我十个苹果"));
        assertEquals(OptionalInt.of(3), AmountAsked.in("りんごを三つ持ってきて"));
    }

    @Test
    void dozensStacksAndAll() {
        assertEquals(OptionalInt.of(12), AmountAsked.in("a dozen eggs"));
        assertEquals(OptionalInt.of(6), AmountAsked.in("half a dozen eggs"));
        assertEquals(OptionalInt.of(64), AmountAsked.in("a stack of cobblestone"));
        assertEquals(OptionalInt.of(128), AmountAsked.in("two stacks of cobblestone"));
        assertEquals(OptionalInt.of(AmountAsked.ALL), AmountAsked.in("bring me all the coal"));
        assertEquals(OptionalInt.of(AmountAsked.ALL), AmountAsked.in("traz todo o carvão"));
    }

    @Test
    void noNumberIsNoCount() {
        assertEquals(OptionalInt.empty(), AmountAsked.in("bring me apples"));
        assertEquals(OptionalInt.empty(), AmountAsked.in("an apple would be nice"), "an article is not a count");
    }

    @Test
    void theDefaultIsOneToolOrFourOfAnythingElse() {
        assertEquals(1, AmountAsked.orDefault(OptionalInt.empty(), true));
        assertEquals(4, AmountAsked.orDefault(OptionalInt.empty(), false));
        assertEquals(12, AmountAsked.orDefault(OptionalInt.of(12), false));
    }

    @Test
    void aCountIsBounded() {
        assertEquals(OptionalInt.of(AmountAsked.MAX), AmountAsked.in("bring me 100000 apples"));
        assertEquals(OptionalInt.empty(), AmountAsked.in("bring me 0 apples"));
    }

    @Test
    void halfAStackAndDecimalStacks() {
        assertEquals(OptionalInt.of(32), AmountAsked.in("half a stack of cobblestone"));
        assertEquals(OptionalInt.of(96), AmountAsked.in("1.5 stacks of cobblestone"));
    }

    /** A numeral counts things only with a counter after it: 一緒に is "together", 十分 "enough". */
    @Test
    void kanjiThatAreNotACountAreNotRead() {
        assertEquals(OptionalInt.empty(), AmountAsked.in("一緒に来て"));
        assertEquals(OptionalInt.empty(), AmountAsked.in("もう十分です"));
        assertEquals(OptionalInt.empty(), AmountAsked.in("统一"));
        assertEquals(OptionalInt.of(2), AmountAsked.in("りんごを二つ"));
        assertEquals(OptionalInt.of(12), AmountAsked.in("给我十二个苹果"));
    }
}
