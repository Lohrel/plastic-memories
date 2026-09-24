package dev.lohrel.plasticmemories.npc;

/** A 64x64 part's pixels, read and written as 0xAARRGGBB whatever the image stores underneath. */
public interface Picture {
    int get(int x, int y);

    void set(int x, int y, int argb);
}
