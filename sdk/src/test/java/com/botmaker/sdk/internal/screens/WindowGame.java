// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Do;
import com.botmaker.sdk.api.screens.Mark;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * A pretend game of drawn frames, played through the real capture, vision and map: Home's {@code item} opens Item info,
 * an overlay that hides none of Home, and an offer opens by itself over whatever shows. What is open is in {@link
 * #open}.
 */
public final class WindowGame implements CaptureSource {

    /** Where each picture is drawn while its screen shows. */
    private static final Map<String, Rect> AT = Map.of(
            "home", new Rect(10, 100, 24, 24), "item", new Rect(60, 100, 24, 24),
            "info", new Rect(10, 10, 24, 24), "use", new Rect(60, 10, 24, 24), "info_close", new Rect(110, 10, 24, 24),
            "offer", new Rect(10, 55, 24, 24), "offer_close", new Rect(110, 55, 24, 24));

    private final Path pictures;
    public final Home home;
    public final ItemInfo info;
    public final Offer offer;
    public final ScreenGraph map;

    /** The overlays that show, {@code info} and {@code offer}. */
    public final Set<String> open = new LinkedHashSet<>();
    /** Whether a window the map lacks covers everything once {@code use} is clicked, and does now. */
    public boolean useIsUnmapped;
    private boolean covered;
    /** The picture of each click, in order; {@code none} for a click on nothing drawn. */
    public final List<String> clicked = new ArrayList<>();

    /** The game, installed as the bot's map and source; {@code pictures} is where its pictures are written. */
    public WindowGame(Path pictures) {
        this.pictures = pictures;
        int seed = 3;
        for (String id : List.of("home", "item", "info", "use", "info_close", "offer", "offer_close")) {
            write(id, seed);
            seed += 4;
        }
        home = new Home(this);
        info = new ItemInfo(this);
        offer = new Offer(this);
        Map<String, Screen> screens = new LinkedHashMap<>();
        screens.put("HOME", home);
        screens.put("ITEM_INFO", info);
        screens.put("OFFER", offer);
        map = ScreenGraph.ofScreens(screens);
        ScreenMaps.use(map);
        Source.set(this);
    }

    /** Leaves nothing of this game in the process. */
    public static void leave() {
        ScreenMaps.use(null);
        Source.set(null);
    }

    /** Public, as a bot's are: the map reads a screen's fields by reflection. */
    public static final class Home extends Screen {
        public final Mark mark;
        public final Button item;

        private Home(WindowGame game) {
            mark = Mark.of(game.picture("home"));
            item = Button.of(game.picture("item")).free();
        }

        @Override
        public Setup setup() {
            return Setup.named("Home");
        }
    }

    /** The window Home's {@code item} opens. */
    public static final class ItemInfo extends Screen {
        private final WindowGame game;
        public final Mark mark;
        public final Button use;
        public final Button close;
        public final Do useIt;

        private ItemInfo(WindowGame game) {
            this.game = game;
            mark = Mark.of(game.picture("info"));
            use = Button.of(game.picture("use")).free();
            close = Button.of(game.picture("info_close")).free();
            useIt = Do.press(use);
        }

        @Override
        public Setup setup() {
            return Setup.named("Item info").overlay().from(game.home.item).back(close);
        }
    }

    /** The window that opens by itself. */
    public static final class Offer extends Screen {
        public final Mark mark;
        public final Button close;

        private Offer(WindowGame game) {
            mark = Mark.of(game.picture("offer"));
            close = Button.of(game.picture("offer_close")).free();
        }

        @Override
        public Setup setup() {
            return Setup.named("Offer").overlay().back(close);
        }
    }

    @Override
    public BufferedImage capture() {
        BufferedImage frame = new BufferedImage(200, 150, BufferedImage.TYPE_3BYTE_BGR);
        Random noise = new Random(7);
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) frame.setRGB(x, y, noise.nextInt(0xFFFFFF));
        }
        for (String id : shown()) draw(frame, id);
        return frame;
    }

    private List<String> shown() {
        if (covered) return List.of();
        List<String> shown = new ArrayList<>(List.of("home", "item"));
        if (open.contains("info")) shown.addAll(List.of("info", "use", "info_close"));
        if (open.contains("offer")) shown.addAll(List.of("offer", "offer_close"));
        return shown;
    }

    @Override
    public Point origin() {
        return new Point(0, 0);
    }

    @Override
    public void click(Point p) {
        String on = shown().stream().filter(id -> AT.get(id).contains(p)).findFirst().orElse("none");
        clicked.add(on);
        switch (on) {
            case "item" -> open.add("info");
            case "use" -> covered = useIsUnmapped;
            case "info_close" -> open.remove("info");
            case "offer_close" -> open.remove("offer");
            default -> { }
        }
    }

    private ImageTemplate picture(String id) {
        return new ImageTemplate(pictures.resolve(id + ".png").toString());
    }

    private void draw(BufferedImage on, String id) {
        try {
            on.getGraphics().drawImage(ImageIO.read(pictures.resolve(id + ".png").toFile()), AT.get(id).x(),
                    AT.get(id).y(), null);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** A 24 px texture of its own, absent from the noise unless drawn in. */
    private void write(String id, int seed) {
        BufferedImage patch = new BufferedImage(24, 24, BufferedImage.TYPE_3BYTE_BGR);
        for (int y = 0; y < 24; y++) {
            for (int x = 0; x < 24; x++) {
                patch.setRGB(x, y, ((x * seed * 3 % 256) << 16) | ((y * seed * 5 % 256) << 8) | (seed * 20 % 256));
            }
        }
        try {
            ImageIO.write(patch, "png", pictures.resolve(id + ".png").toFile());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
