package dev.lohrel.plasticmemories.server;

import net.minecraft.world.phys.Vec3;

/** Which way to look to watch the sky: toward the sun while it is up, toward the moon when it is not. */
final class SkyDirection {
    private SkyDirection() {
    }

    /**
     * @param timeOfDay the level's own sky angle, 0 at noon, 0.25 at sunset, 0.5 at midnight, as
     *                  {@code Level.getTimeOfDay} gives it
     * @return a unit vector; the sun rises in the east (+X) and sets in the west (-X)
     */
    static Vec3 toward(float timeOfDay) {
        double angle = timeOfDay * Math.PI * 2.0;
        Vec3 sun = new Vec3(-Math.sin(angle), Math.cos(angle), 0.0);
        // Just below the horizon still counts: the best of a sunset is the minute after it sets.
        return sun.y > -0.1 ? sun : sun.reverse();
    }
}
