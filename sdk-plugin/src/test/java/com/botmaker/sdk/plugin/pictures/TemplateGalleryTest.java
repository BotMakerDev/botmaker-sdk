// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.testing.TestScreen;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.ObjectRow;
import com.botmaker.sdk.plugin.SpelledValues;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How often the gallery asks the bot's Java about its pictures. */
class TemplateGalleryTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed. The first window class to
        // run starts it for them all, so each starts it this way: after TestScreen's start the map's clicks do nothing.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    @Override
    public void start(Stage stage) {}

    private static final int PICTURES = 50;

    @Test
    void drawingTheGridAgainReadsNoConstant(@TempDir Path resources) throws IOException {
        for (int i = 0; i < PICTURES; i++) {
            TemplateLibrary.saveTemplate(resources, new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "ore_" + i);
        }
        Host host = new Host();
        TestScreen.onFx(() -> {
            TemplateGallery gallery = new TemplateGallery(host.services(resources), false);
            assertTrue(host.reads.get() >= PICTURES, "each constant is read to list the pictures");
            host.reads.set(0);
            gallery.setFilter(file -> true);
            assertEquals(0, host.reads.get());
            return null;
        });
    }

    /** A bot declaring {@link #PICTURES} pictures, counting each constant it opens. */
    private static final class Host extends SpelledValues {
        final AtomicInteger reads = new AtomicInteger();

        StudioServices services(Path resources) {
            return (StudioServices) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{StudioServices.class}, (proxy, method, args) -> switch (method.getName()) {
                        case "resourcesDir" -> resources;
                        case "pluginValues" -> this;
                        default -> null;
                    });
        }

        @Override public List<String> ids() { return List.of(SdkValues.PICTURES.id()); }
        @Override public Optional<ValueContext> open(String id) { return Optional.empty(); }

        @Override
        public List<String> members(String id) {
            return id.equals(SdkValues.PICTURES.id())
                    ? IntStream.range(0, PICTURES).mapToObj(i -> "ORE_" + i).toList() : List.of();
        }

        @Override
        public Optional<ValueContext> open(String id, String member) {
            if (!members(id).contains(member)) return Optional.empty();
            reads.incrementAndGet();
            return Optional.of(ObjectRow.row(ImageTemplate.class, "").withValue(new ImageTemplate("images/"
                    + member.toLowerCase(Locale.ROOT) + ".png")));
        }
    }
}
