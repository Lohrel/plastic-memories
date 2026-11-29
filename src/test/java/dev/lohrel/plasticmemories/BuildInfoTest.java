package dev.lohrel.plasticmemories;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.Properties;
import org.junit.jupiter.api.Test;

final class BuildInfoTest {
    @Test
    void namesTheBuildItsDateAndWhatItBrought() {
        Properties properties = new Properties();
        properties.setProperty("name", "b64");
        properties.setProperty("date", "2026-11-28");
        properties.setProperty("commit", "ba9dc2f");
        properties.setProperty("summary", "The Home Deed clears the area a click points into");

        BuildInfo build = BuildInfo.from(properties);

        assertEquals("b64", build.name());
        assertEquals("Build b64 (Nov 28): The Home Deed clears the area a click points into", build.describe());
    }

    /** A dev run from an IDE, or a jar built without git: still says something true. */
    @Test
    void aBuildWithoutItsInfoSaysSo() {
        assertEquals("Build unknown", BuildInfo.from(new Properties()).describe());
    }
}
