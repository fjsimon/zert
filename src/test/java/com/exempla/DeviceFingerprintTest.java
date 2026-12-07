package com.exempla;

import org.apache.commons.lang.StringUtils;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DeviceFingerprintTest {

    private static final Path FINGERPRINT_FILE = Paths.get("src/test/resources/fingerprint.txt");

    @Test
    void generate_fingerprint_test() throws IOException {
        DeviceFingerprint.Result actual = DeviceFingerprint.generate();

        Files.createDirectories(FINGERPRINT_FILE.getParent());

        // Load the previous fingerprint, if one exists.
        Map<String, String> expectedComponents = new TreeMap<>();
        String expectedHash = null;

        if (Files.exists(FINGERPRINT_FILE)) {
            List<String> lines = Files.readAllLines(
                    FINGERPRINT_FILE, StandardCharsets.UTF_8);

            for (String line : lines) {
                if (StringUtils.isBlank(line) || line.startsWith("---")) {
                    continue;
                }

                int separator = line.indexOf('=');
                if (separator < 0) {
                    continue;
                }

                String key = line.substring(0, separator);
                String value = line.substring(separator + 1);

                if ("hash".equals(key)) {
                    expectedHash = value;
                    expectedComponents.clear();
                } else {
                    expectedComponents.put(key, value);
                }
            }
        }

        // Append the newly generated fingerprint.
        StringBuilder content = new StringBuilder();

        content.append("\n--- Fingerprint ---\n");
        content.append("hash=").append(actual.hash).append("\n");

        actual.components.forEach((key, value) ->
                content.append(key)
                        .append("=")
                        .append(value)
                        .append("\n")
        );

        Files.write(
                FINGERPRINT_FILE,
                content.toString().getBytes(StandardCharsets.UTF_8),
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND
        );

        System.out.println("Fingerprint appended to: "
                + FINGERPRINT_FILE.toAbsolutePath());

        // First run: no previous fingerprint to compare.
        if (expectedHash == null) {
            System.out.println("Initial fingerprint generated.");
            return;
        }

        // Compare against the previous fingerprint.
        assertEquals(
                expectedHash,
                actual.hash,
                "Fingerprint hash has changed"
        );

        assertEquals(
                expectedComponents,
                actual.components,
                "Fingerprint components have changed"
        );
    }
}