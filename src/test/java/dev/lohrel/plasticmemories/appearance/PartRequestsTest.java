package dev.lohrel.plasticmemories.appearance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

final class PartRequestsTest {
    private static final long SECOND = 1_000_000_000L;

    /** A village of NPCs in drawn clothes asks for every part, one per tick, none lost. */
    @Test
    void manyWantedPartsGoOutOneAtATime() {
        PartRequests requests = new PartRequests();
        requests.want("a", 0);
        requests.want("b", 0);
        requests.want("c", 0);
        requests.want("a", 0);

        assertEquals("a", requests.next(0));
        assertEquals("b", requests.next(1));
        assertEquals("c", requests.next(2));
        assertNull(requests.next(3));
    }

    @Test
    void aPartNotAnsweredIsAskedForAgainLater() {
        PartRequests requests = new PartRequests();
        requests.want("a", 0);
        requests.next(0);

        requests.want("a", SECOND);
        assertNull(requests.next(SECOND));
        requests.want("a", PartRequests.RETRY_NANOS + 1);
        assertEquals("a", requests.next(PartRequests.RETRY_NANOS + 1));
    }

    @Test
    void afterEnoughTriesItStopsAsking() {
        PartRequests requests = new PartRequests();
        long now = 0;
        for (int i = 0; i < PartRequests.MAX_TRIES; i++) {
            requests.want("a", now);
            assertEquals("a", requests.next(now));
            now += PartRequests.RETRY_NANOS + 1;
        }
        requests.want("a", now);
        assertNull(requests.next(now));
    }

    /** The world does not have it: asking again will not help. */
    @Test
    void aPartTheWorldLacksIsNotAskedForAgain() {
        PartRequests requests = new PartRequests();
        requests.want("a", 0);
        requests.next(0);
        requests.absent("a");

        requests.want("a", PartRequests.RETRY_NANOS * 10);
        assertNull(requests.next(PartRequests.RETRY_NANOS * 10));
    }

    /** An answer for a part nobody asked about changes nothing, so a server cannot fill the list. */
    @Test
    void answersNobodyAskedForAreIgnored() {
        PartRequests requests = new PartRequests();
        requests.absent("never-asked");
        requests.want("never-asked", 0);

        assertEquals("never-asked", requests.next(0));
    }

    @Test
    void anArrivedPartIsForgotten() {
        PartRequests requests = new PartRequests();
        requests.want("a", 0);
        requests.next(0);
        requests.arrived("a");

        requests.want("a", 1);
        assertEquals("a", requests.next(1));
    }

    @Test
    void theNumberOfPartsWaitingIsCapped() {
        PartRequests requests = new PartRequests();
        for (int i = 0; i < PartRequests.MAX_TRACKED + 10; i++) {
            requests.want("p" + i, 0);
        }
        int sent = 0;
        while (requests.next(0) != null) {
            sent++;
        }
        assertEquals(PartRequests.MAX_TRACKED, sent);
    }

    /** Given up on long ago: the world may have it by now, and the list must not fill for good. */
    @Test
    void aPartGivenUpOnIsTriedAgainMuchLater() {
        PartRequests requests = new PartRequests();
        requests.want("a", 0);
        requests.next(0);
        requests.absent("a");

        long later = PartRequests.GIVE_UP_NANOS + 1;
        requests.want("a", later);
        assertEquals("a", requests.next(later));
    }
}
