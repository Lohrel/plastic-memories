package dev.lohrel.plasticmemories.decision;

import java.util.Map;

/** One stage of the decision cascade: how likely each described option is, given what the player said. */
interface OptionScorer {
    /**
     * @param options option names and their descriptions, as the model was trained to read them
     * @return each option's probability; they sum to one
     */
    Map<String, Double> probabilities(String message, Map<String, String> options) throws Exception;
}
