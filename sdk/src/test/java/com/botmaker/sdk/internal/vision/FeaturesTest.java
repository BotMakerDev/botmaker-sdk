// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.vision;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/** Local only: the probe folder holds the model, the frames and the Python reference; without it, skipped. */
class FeaturesTest {

    private static final Path PROBE = Path.of(System.getProperty("user.home"),
            ".cache/botmaker-probes/relit-2026-12-08");
    private static final Path MODEL = PROBE.resolve("model/onnx/model_int8.onnx");

    private static Features features;

    @BeforeAll
    static void load() {
        if (Files.isRegularFile(MODEL)) features = Features.load(MODEL).orElseThrow();
    }

    private static Features features() {
        assumeTrue(features != null, "no probe model at " + MODEL);
        return features;
    }

    @AfterAll
    static void close() {
        if (features != null) features.close();
    }

    @Test
    void matchesThePythonReference() throws Exception {
        Path reference = PROBE.resolve("reference.json");
        assumeTrue(Files.isRegularFile(reference), "no " + reference);
        JsonNode cuts = new ObjectMapper().readTree(reference.toFile());
        assertEquals(4, cuts.size(), "cuts in " + reference);
        for (JsonNode cut : cuts) {
            BufferedImage frame = ImageIO.read(PROBE.resolve("frames/" + cut.get("frame").asText() + ".png").toFile());
            JsonNode r = cut.get("rect");
            BufferedImage crop = frame.getSubimage(r.get(0).asInt(), r.get(1).asInt(), r.get(2).asInt(), r.get(3).asInt());
            Features.Tokens tokens = features().tokens(crop, cut.get("width").asInt(), cut.get("height").asInt());
            String name = cut.get("frame").asText() + " " + cut.get("cut").asText();
            assertClose(name + " image", vector(cut.get("image")), tokens.image());
            JsonNode patches = cut.get("patches");
            assertEquals(8, patches.size());
            int width = cut.get("width").asInt() / Features.PATCH;
            assertEquals(width * (cut.get("height").asInt() / Features.PATCH), tokens.patches().length, name);
            for (int i = 0; i < patches.size(); i++) {
                assertClose(name + " patch " + i, vector(patches.get(i)), tokens.patches()[i]);
            }
        }
    }

    @Test
    void aGeneratedImageGivesNormalisedTokens() {
        BufferedImage image = new BufferedImage(300, 200, BufferedImage.TYPE_INT_RGB);
        Random random = new Random(7);
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) image.setRGB(x, y, random.nextInt(0x1000000));
        }
        Features.Tokens tokens = features().tokens(image, 224, 224);
        assertEquals(16, tokens.columns());
        assertEquals(16, tokens.rows());
        assertEquals(256, tokens.patches().length);
        assertEquals(1.0, Features.cosine(tokens.image(), tokens.image()), 1e-4);
        for (float[] patch : tokens.patches()) assertEquals(1.0, Features.cosine(patch, patch), 1e-4);
    }

    @Test
    void threadsAreHalfTheProcessorsUpToFour() {
        assertEquals(1, Features.threads(1));
        assertEquals(2, Features.threads(4));
        assertEquals(4, Features.threads(16));
    }

    private static void assertClose(String what, float[] expected, float[] actual) {
        assertEquals(expected.length, actual.length, what + " length");
        double cosine = Features.cosine(expected, actual);
        assertTrue(cosine >= 0.999, what + ": cosine " + cosine);
    }

    private static float[] vector(JsonNode values) {
        float[] vector = new float[values.size()];
        for (int i = 0; i < vector.length; i++) vector[i] = (float) values.get(i).asDouble();
        return vector;
    }
}
