// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.Markers;
import com.botmaker.sdk.internal.screens.Reach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** How light a frame shows a screen's markers, by the pixels: what tells a popup's dark layer over it. */
class MarkerLightTest {

    private static final Rect TITLE = new Rect(20, 10, 80, 20);
    private static final Rect SHOP = new Rect(20, 60, 40, 20);

    /** The cuts' files: a fit reads a picture's pixels from its file. */
    @TempDir
    Path pictures;
    private final Map<String, Rect> places = new HashMap<>();

    /** The market and its popup: a black layer that leaves 40% of the light. */
    @Test
    void aDarkLayerOverTheScreenDarkensItsMarkers() throws IOException {
        BufferedImage market = market();
        ImageTemplate title = cut("title", market, TITLE);
        Markers markers = new Markers(List.of(title), List.of());

        assertEquals(1, light(markers, null, market).get(title.id()), 0.02);
        assertEquals(0.4, light(markers, null, layered(market, new Color(0, 0, 0, 153), null)).get(title.id()), 0.02);
        BufferedImage faded = layered(market, new Color(255, 255, 255, 153), null);
        assertEquals(1, light(markers, null, faded).get(title.id()), 0.02, "a fade to white darkens nothing");
    }

    /** A press that darkens its own button says nothing of the screen, even when that button marks it. */
    @Test
    void thePressedButtonsOwnLightIsNotTold() throws IOException {
        BufferedImage market = market();
        Button shop = Button.of(cut("shop", market, SHOP));
        BufferedImage pressed = layered(market, new Color(0, 0, 0, 153), SHOP);

        assertEquals(Map.of(), light(new Markers(List.of(shop.picture()), List.of()), shop, pressed));
        ImageTemplate title = cut("title", market, TITLE);
        Map<String, Double> both = light(new Markers(List.of(title, shop.picture()), List.of()), shop, pressed);
        assertEquals(Set.of(title.id()), both.keySet());
        assertEquals(1, both.get(title.id()), 0.02);
    }

    private Map<String, Double> light(Markers markers, Button pressed, BufferedImage frame) {
        Reach reach = (Reach) Proxy.newProxyInstance(Reach.class.getClassLoader(), new Class<?>[]{Reach.class},
                (proxy, method, args) -> ((List<?>) args[0]).stream()
                        .map(picture -> Optional.of(places.get(((ImageTemplate) picture).id()))).toList());
        return LivePlay.markerLight(reach, markers, pressed, frame);
    }

    private ImageTemplate cut(String name, BufferedImage frame, Rect at) throws IOException {
        BufferedImage copy = new BufferedImage(at.width(), at.height(), BufferedImage.TYPE_INT_RGB);
        copy.getGraphics().drawImage(frame.getSubimage(at.x(), at.y(), at.width(), at.height()), 0, 0, null);
        Path file = pictures.resolve(name + ".png");
        ImageIO.write(copy, "png", file.toFile());
        ImageTemplate picture = new ImageTemplate(file.toString());
        places.put(picture.id(), at);
        return picture;
    }

    private static BufferedImage market() {
        BufferedImage frame = new BufferedImage(200, 100, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = frame.createGraphics();
        g.setColor(new Color(40, 100, 50));
        g.fillRect(0, 0, 200, 100);
        g.setColor(Color.WHITE);
        for (int x = 24; x < 96; x += 12) g.fillRect(x, 14, 6, 12);
        g.fillOval(24, 62, 16, 16);
        g.dispose();
        return frame;
    }

    /** {@code frame} under {@code layer}, over {@code at} only; the whole frame when null. */
    private static BufferedImage layered(BufferedImage frame, Color layer, Rect at) {
        BufferedImage over = new BufferedImage(frame.getWidth(), frame.getHeight(), BufferedImage.TYPE_INT_RGB);
        Graphics2D g = over.createGraphics();
        g.drawImage(frame, 0, 0, null);
        g.setColor(layer);
        Rect box = at == null ? new Rect(0, 0, frame.getWidth(), frame.getHeight()) : at;
        g.fillRect(box.x(), box.y(), box.width(), box.height());
        g.dispose();
        return over;
    }
}
