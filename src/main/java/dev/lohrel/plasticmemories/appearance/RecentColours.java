package dev.lohrel.plasticmemories.appearance;

import java.util.ArrayList;
import java.util.List;

/** The colours last painted with, newest first, for the part editor's quick row. */
public final class RecentColours {
    public static final int KEPT = 8;
    private final List<Integer> colours = new ArrayList<>();

    /** An invisible colour (alpha 0) is the eraser's, not one to offer. */
    public void use(int argb) {
        if ((argb >>> 24) == 0) {
            return;
        }
        colours.remove(Integer.valueOf(argb));
        colours.add(0, argb);
        while (colours.size() > KEPT) {
            colours.remove(colours.size() - 1);
        }
    }

    public List<Integer> list() {
        return List.copyOf(colours);
    }
}
