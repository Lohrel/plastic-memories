package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

final class ReachableTargetsTest {
    /** The nearest tree behind a wall loses to a farther one she can walk to. */
    @Test
    void theNearestReachableCandidateWins() {
        assertEquals(Optional.of("second"), ReachableTargets.first(List.of("walled", "second", "third"),
                ReachableTargets.MAX_CHECKS, Set.of("second", "third")::contains));
    }

    @Test
    void nothingReachableIsNothing() {
        assertEquals(Optional.empty(), ReachableTargets.first(List.of("a", "b"), ReachableTargets.MAX_CHECKS,
                candidate -> false));
    }

    /** Each check plans a path; only a few are tried, however many candidates there are. */
    @Test
    void onlyAFewCandidatesAreTried() {
        List<Integer> tried = new ArrayList<>();
        List<Integer> candidates = List.of(1, 2, 3, 4, 5, 6, 7, 8);

        ReachableTargets.first(candidates, 3, candidate -> {
            tried.add(candidate);
            return false;
        });

        assertEquals(List.of(1, 2, 3), tried);
    }
}
