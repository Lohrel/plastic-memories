package dev.lohrel.plasticmemories;

import java.io.InputStream;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Properties;

/** Which build this is (b<N>, written into the jar by the build): for /plasticmemories status and the game log. */
public record BuildInfo(String name, String date, String commit, String summary) {
    private static final String RESOURCE = "/plastic_memories_build.properties";
    private static final DateTimeFormatter SHORT_DATE = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH);

    public static BuildInfo current() {
        Properties properties = new Properties();
        try (InputStream in = BuildInfo.class.getResourceAsStream(RESOURCE)) {
            if (in != null) {
                // The build writes UTF-8; Properties.load(InputStream) would read it as Latin-1.
                properties.load(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8));
            }
        } catch (Exception unreadable) {
            // Left empty: the build is reported as unknown.
        }
        return from(properties);
    }

    static BuildInfo from(Properties properties) {
        return new BuildInfo(properties.getProperty("name", ""), properties.getProperty("date", ""),
                properties.getProperty("commit", ""), properties.getProperty("summary", ""));
    }

    public String describe() {
        if (name.isEmpty()) {
            return "Build unknown";
        }
        String when;
        try {
            when = " (" + LocalDate.parse(date).format(SHORT_DATE) + ")";
        } catch (Exception noDate) {
            when = "";
        }
        return "Build " + name + when + (summary.isEmpty() ? "" : ": " + summary);
    }
}
