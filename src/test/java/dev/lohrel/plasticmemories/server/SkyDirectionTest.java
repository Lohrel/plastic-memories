package dev.lohrel.plasticmemories.server;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

final class SkyDirectionTest {
    @Test
    void noonIsStraightUp() {
        assertEquals(1.0, SkyDirection.toward(0.0f).y, 1.0e-6);
    }

    @Test
    void sunsetIsWest() {
        Vec3 sunset = SkyDirection.toward(0.25f);
        assertEquals(-1.0, sunset.x, 1.0e-6);
        assertEquals(0.0, sunset.y, 1.0e-6);
    }

    @Test
    void sunriseIsEast() {
        assertEquals(1.0, SkyDirection.toward(0.75f).x, 1.0e-6);
    }

    @Test
    void atNightTheyLookAtTheMoonNotTheGround() {
        Vec3 midnight = SkyDirection.toward(0.5f);
        assertEquals(1.0, midnight.y, 1.0e-6);
        assertTrue(SkyDirection.toward(0.4f).y > 0, "late evening: the moon is rising in the east");
    }
}
