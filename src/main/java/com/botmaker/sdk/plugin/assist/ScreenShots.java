// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenShape;
import com.botmaker.sdk.plugin.pictures.SdkExprs;
import com.botmaker.sdk.plugin.pictures.SetupExprs;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.internal.screens.AreaSurvey;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * A picture of each whole screen of the map, for 🗺 Screens' cards and side panel: the marker alone says which screen
 * it is but not what is on it (the user's call, 2026-10-15). Kept at the capture's own size, so a picture cut on that
 * frame is boxed on it pixel for pixel (the user's call, 2026-10-15, after a 480-pixel shot read too blurred). One file
 * a screen in the project's resources, beside the pictures and never one of them: nothing matches it, and a missing
 * one only leaves the card showing its marker. try_input saves a draft when it opens a screen, and the cut of the
 * screen's marker replaces it with the frame it was cut from; which_screen saves one when it sees a screen that has
 * none. Any other shot is taken only on a frame the screen's marker shows on (2026-10-16). A frame showing one of the
 * screen's looks ({@code ScreenVariant}) is that look's shot, and leaves the screen's own as it was (2026-10-22).
 *
 * <p><b>The screen's Java names its shot</b>, {@code Setup.shot("screens/HOME.png")} and a look's
 * {@code ScreenVariant.shot(…)} (the user's call, 2026-10-22): a file found by the screen's constant was lost by any
 * rename that did not move it too, Studio's or the IDE's. The first save picks a file no other screen names,
 * {@code screens/<CONSTANT>.png} or {@code screens/<CONSTANT>@<look>.png}, and writes its path in; a rename leaves both
 * as they are. A screen whose Java names no shot has none, whatever files sit in the folder, except that a map made
 * before that names its old files once when 🗺 Screens opens it ({@link #unnamed}, 2026-10-30).
 */
public final class ScreenShots {

    /** The folder in the project's resources. */
    static final String FOLDER = "screens";
    /** A view's file in its area's folder: {@code column-row.png}. */
    private static final Pattern VIEW_FILE = Pattern.compile("\\d+-\\d+\\.png");
    private static final Ref.Of2<Setup, String, Setup> SETUP_SHOT = Setup::shot;
    private static final Ref.Of2<ScreenVariant, String, ScreenVariant> LOOK_SHOT = ScreenVariant::shot;

    private ScreenShots() {}

    /**
     * How big the shot in {@code file} is, read off its header without decoding it, so a card can be laid out at the
     * shot's shape while the shot itself loads; {@code 0 × 0} when there is none.
     */
    public static Size size(Path file) {
        if (file == null) return new Size();
        try (ImageInputStream in = ImageIO.createImageInputStream(file.toFile())) {
            if (in == null) return new Size();
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return new Size();
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                return new Size(reader.getWidth(0), reader.getHeight(0));
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException unread) {
            return new Size();
        }
    }

    /**
     * One line for each shot of {@code graph} ({@code only}: that screen's) whose file is another size than
     * {@code bot}, the bot's screen size: the game showed other values when it was taken, a phone's size or a window
     * resized, so what it shows and where may not be what a run sees (2026-11-02). Each shot's size is the size its
     * file records. None when the bot names no size.
     */
    public static List<String> offSize(Path resources, ScreenGraph graph, String only, Size bot) {
        if (resources == null || bot == null || bot.empty()) return List.of();
        List<String> off = new ArrayList<>();
        boolean website = graph.screens().values().stream().anyMatch(s -> s.setup().route() != null);
        for (Map.Entry<String, MapScreen> entry : graph.screens().entrySet()) {
            if (only != null && !only.equals(entry.getKey())) continue;
            List<String> named = new ArrayList<>();
            if (entry.getValue().setup().shot() != null) named.add(entry.getValue().setup().shot());
            for (ScreenVariant variant : entry.getValue().variants()) {
                if (variant.shot() != null) named.add(variant.shot());
            }
            for (String path : named) {
                Size size = size(resources.resolve(path));
                // A website's shot is its whole page: the bot's width, as tall as the page (2026-11-21).
                if (size.empty() || size.equals(bot)
                        || website && size.width() == bot.width() && size.height() > bot.height()) continue;
                off.add(graph.shown(entry.getKey()) + "'s shot " + path + " is " + size.width() + "×" + size.height()
                        + ", not the bot's " + bot.width() + "×" + bot.height() + " (Sdk.screen()): the game showed"
                        + " another size when it was taken. Set the game to the bot's size and take it again.");
            }
        }
        return List.copyOf(off);
    }

    /** Where {@code constant}'s shot is in {@code resources}, as its Java names it; empty when it names none. */
    public static Optional<Path> file(Path resources, ScreenGraph graph, String constant) {
        return file(resources, graph, constant, null);
    }

    /**
     * Where {@code constant}'s shot in its look {@code look} is, as the look names it; the screen's own for null or
     * blank, the plain look. Empty when it names none, or {@code resources} is not known.
     */
    public static Optional<Path> file(Path resources, ScreenGraph graph, String constant, String look) {
        MapScreen screen = graph == null || constant == null ? null : graph.screens().get(constant);
        if (resources == null || screen == null) return Optional.empty();
        return Optional.ofNullable(named(screen, look)).map(resources::resolve);
    }

    /** Where {@code screen}'s own shot is in {@code resources}, as its Java names it; empty when it names none. */
    public static Optional<Path> file(Path resources, MapScreen screen) {
        if (resources == null || screen == null) return Optional.empty();
        return Optional.ofNullable(screen.setup().shot()).map(resources::resolve);
    }

    /** The shot shown for {@code constant} in {@code look}: that look's, else the screen's own while the look has none. */
    public static Optional<Path> shown(Path resources, ScreenGraph graph, String constant, String look) {
        return file(resources, graph, constant, look).filter(Files::isRegularFile)
                .or(() -> file(resources, graph, constant));
    }

    /** Whether {@code constant}'s own shot is there: named, and its file on disk. */
    public static boolean has(Path resources, ScreenGraph graph, String constant) {
        return file(resources, graph, constant).filter(Files::isRegularFile).isPresent();
    }

    /** {@code look} as its shot's file names it: lower case, a dash for each run of other marks; empty for none. */
    static String lookId(String look) {
        if (look == null) return "";
        return look.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    /**
     * A path for {@code constant}'s first shot in {@code look} (the screen's own for null) that no screen or look of
     * {@code graph} names already: {@code screens/HOME.png}, then {@code screens/HOME_2.png}. A file there that no
     * screen names is nobody's, and is written over.
     */
    static String fresh(ScreenGraph graph, String constant, String look) {
        Set<String> taken = taken(graph);
        String id = lookId(look);
        String base = FOLDER + "/" + constant + (id.isEmpty() ? "" : "@" + id);
        String path = base + ".png";
        for (int n = 2; taken.contains(path); n++) path = base + "_" + n + ".png";
        return path;
    }

    /**
     * Saves {@code frame} as {@code constant}'s shot in {@code look} (its own for null), over the one it had, and
     * writes the path into its Java when it named none: one step of Studio's history. Off the FX thread: it writes a
     * file. A shot that cannot be written is left, as is a look the screen does not have.
     */
    static void save(StudioServices services, ScreenGraph graph, String constant, String look, BufferedImage frame) {
        Path resources = services == null ? null : services.resourcesDir();
        MapScreen screen = graph == null || constant == null ? null : graph.screens().get(constant);
        if (resources == null || screen == null || frame == null) return;
        String plain = lookId(look).isEmpty() ? null : look;
        Optional<ScreenVariant> variant = plain == null ? Optional.empty()
                : screen.variants().stream().filter(v -> v.name().equals(plain)).findFirst();
        if (plain != null && variant.isEmpty()) return;
        String named = named(screen, plain);
        String path = named != null ? named : fresh(graph, constant, plain);
        if (!write(resources.resolve(path), frame) || named != null) return;
        try {
            FxCall.call(() -> ScreenEdits.editSetup(services, constant, x -> shotNamed(x, plain, path, false)));
        } catch (IllegalStateException busy) {
            // The file is kept; the next save names it again.
        }
    }

    /** As {@link #save}, as the screen's own shot, only when it has none yet. */
    static void saveIfMissing(StudioServices services, ScreenGraph graph, String constant, BufferedImage frame) {
        if (services != null && !has(services.resourcesDir(), graph, constant)) {
            save(services, graph, constant, null, frame);
        }
    }

    /**
     * As {@link #save}, as the screen's own shot, when it has none or one no taller at the same width: a website's whole
     * page over a shot of its viewport alone, and over an older one of the same page (2026-11-21: one rendered below
     * the viewport left blank what shows only once scrolled to).
     */
    static void saveIfShorter(StudioServices services, ScreenGraph graph, String constant, BufferedImage frame) {
        if (services == null || frame == null) return;
        Size had = size(file(services.resourcesDir(), graph, constant).orElse(null));
        if (had.empty() || had.width() == frame.getWidth() && had.height() <= frame.getHeight()) {
            save(services, graph, constant, null, frame);
        }
    }

    /** Writes {@code frame} to {@code file}, its folder made; false when it could not. */
    static boolean write(Path file, BufferedImage frame) {
        try {
            Files.createDirectories(file.getParent());
            ImageIO.write(frame, "png", file.toFile());
            return true;
        } catch (IOException | RuntimeException unwritten) {
            // A card without its shot shows its marker: nothing a tool call should fail for.
            return false;
        }
    }

    /** Removes the files {@code screen} names, its own shot and each of its looks': its screen left the map. */
    static void remove(Path resources, MapScreen screen) {
        if (resources == null || screen == null) return;
        try {
            if (screen.setup().shot() != null) Files.deleteIfExists(resources.resolve(screen.setup().shot()));
            for (ScreenVariant variant : screen.variants()) {
                if (variant.shot() != null) Files.deleteIfExists(resources.resolve(variant.shot()));
            }
        } catch (IOException ignored) {
            // A stray shot is named by no screen: nothing reads it.
        }
    }

    /** As {@link #remove(Path, MapScreen)}, the files named as {@code screen}'s Java writes them. */
    static void remove(Path resources, ScreenShape screen) {
        if (resources == null || screen == null) return;
        try {
            for (String shot : Stream.concat(screen.shot().stream(),
                    screen.looks().stream().flatMap(look -> look.shot().stream())).toList()) {
                Files.deleteIfExists(resources.resolve(shot));
            }
        } catch (IOException ignored) {
            // A stray shot is named by no screen: nothing reads it.
        }
    }

    /**
     * A shot taken before the screen's Java named it (2026-10-30): {@code path} is {@code constant}'s own shot, or its
     * look {@code look}'s.
     */
    public record Unnamed(String constant, String look, String path) {}

    /**
     * The shots a map made before 2026-10-22 kept by its constant alone: for a screen naming no shot,
     * {@code screens/<CONSTANT>.png}, and for a look naming none, {@code screens/<CONSTANT>@<look>.png}, each while the
     * file is in {@code resources} and no other screen or look names it. Off the FX thread: it states files.
     */
    public static List<Unnamed> unnamed(Path resources, ScreenGraph graph) {
        if (resources == null || graph == null) return List.of();
        Set<String> taken = taken(graph);
        List<Unnamed> found = new ArrayList<>();
        for (Map.Entry<String, MapScreen> entry : graph.screens().entrySet()) {
            String constant = entry.getKey();
            MapScreen screen = entry.getValue();
            if (screen.setup().shot() == null) {
                unnamed(resources, taken, constant, null).ifPresent(found::add);
            }
            for (ScreenVariant variant : screen.variants()) {
                if (variant.shot() == null && !lookId(variant.name()).isEmpty()) {
                    unnamed(resources, taken, constant, variant.name()).ifPresent(found::add);
                }
            }
        }
        return found;
    }

    private static Optional<Unnamed> unnamed(Path resources, Set<String> taken, String constant, String look) {
        String id = lookId(look);
        String path = FOLDER + "/" + constant + (id.isEmpty() ? "" : "@" + id) + ".png";
        if (!Files.isRegularFile(resources.resolve(path)) || !taken.add(path)) return Optional.empty();
        return Optional.of(new Unnamed(constant, look, path));
    }

    /**
     * Writes each of {@code shots} into its screen's Java, as {@link #save} names a first shot: one step of Studio's
     * history. On the FX thread. Empty when written, else why not.
     */
    public static Optional<String> adopt(StudioServices services, List<Unnamed> shots) {
        if (services == null || shots.isEmpty()) return Optional.empty();
        Map<String, UnaryOperator<Expr<Setup>>> changes = new LinkedHashMap<>();
        for (Unnamed shot : shots) {
            // Read again by then: a shot the screen or look has come to name since is kept.
            UnaryOperator<Expr<Setup>> named = x -> shotNamed(x, shot.look(), shot.path(), true);
            changes.merge(shot.constant(), named, (was, then) -> x -> then.apply(was.apply(x)));
        }
        // Each screen named on its own: one the host refuses leaves the other shots named.
        return ScreenEdits.editSetupEach(services, "Name the screens' shots", changes);
    }

    /**
     * The setup {@code x} naming {@code path} the shot of its look {@code look} (null: its own); {@code keep} leaves a
     * shot it names already.
     */
    private static Expr<Setup> shotNamed(Expr<Setup> x, String look, String path, boolean keep) {
        if (look == null) {
            return keep && x.has(SETUP_SHOT) ? x
                    : SetupExprs.value(x, SETUP_SHOT, s -> s.shot(path), Expr.of(path));
        }
        // A look gone or renamed since the frame keeps no shot, as before.
        boolean there = SdkExprs.value(x).map(s -> s.variants().stream().anyMatch(v -> v.name().equals(look)))
                .orElse(true);
        if (keep && !there) return x;
        return SetupExprs.variant(x, look,
                v -> keep && v.has(LOOK_SHOT) ? v : v.setOrRemove(LOOK_SHOT, Expr.of(path)),
                v -> keep && v.shot() != null ? v : v.shot(path));
    }

    /** Every path a screen or look of {@code graph} names for its shot. */
    private static Set<String> taken(ScreenGraph graph) {
        Set<String> taken = new HashSet<>();
        for (MapScreen screen : graph.screens().values()) {
            if (screen.setup().shot() != null) taken.add(screen.setup().shot());
            for (ScreenVariant variant : screen.variants()) if (variant.shot() != null) taken.add(variant.shot());
            for (Scrolling area : screen.areas().values()) {
                if (area.content() != null) taken.add(area.content());
                if (area.isViewed()) taken.add(area.views());
            }
        }
        return taken;
    }

    /**
     * A path for the whole content of {@code constant}'s area {@code field} that no screen, look or area of
     * {@code graph} names already: {@code screens/SETTINGS@list.png}, then {@code screens/SETTINGS@list_2.png}.
     */
    static String content(ScreenGraph graph, String constant, String field) {
        Set<String> taken = taken(graph);
        String base = FOLDER + "/" + constant + "@" + field;
        String path = base + ".png";
        for (int n = 2; taken.contains(path); n++) path = base + "_" + n + ".png";
        return path;
    }

    /**
     * A folder for the views of {@code constant}'s area {@code field} that no screen, look or area of {@code graph}
     * names already (2026-12-08): {@code screens/HOME@island}, then {@code screens/HOME@island_2}.
     */
    static String views(ScreenGraph graph, String constant, String field) {
        Set<String> taken = taken(graph);
        String base = FOLDER + "/" + constant + "@" + field;
        String path = base;
        for (int n = 2; taken.contains(path); n++) path = base + "_" + n;
        return path;
    }

    /**
     * Writes each of {@code views} as {@code area}'s picture of it, under {@code resources}, then removes the views an
     * earlier survey left in its folder that this one did not take: a view the game no longer shows is not kept. False
     * when one could not be written, the earlier views then left as they were.
     */
    static boolean writeViews(Path resources, Scrolling area, Map<AreaSurvey.View, BufferedImage> views) {
        // A folder the bot's Java or a call names outside the resources (../) is never written or emptied.
        Path root = resources.toAbsolutePath().normalize();
        if (!root.resolve(area.views()).normalize().startsWith(root)) return false;
        Set<Path> written = new HashSet<>();
        for (Map.Entry<AreaSurvey.View, BufferedImage> view : views.entrySet()) {
            Path file = resources.resolve(area.viewFile(view.getKey().column(), view.getKey().row()));
            if (!write(file, view.getValue())) return false;
            written.add(file);
        }
        Path folder = resources.resolve(area.views());
        try (Stream<Path> old = Files.isDirectory(folder) ? Files.list(folder) : Stream.empty()) {
            for (Path file : old.filter(f -> VIEW_FILE.matcher(f.getFileName().toString()).matches())
                    .filter(f -> !written.contains(f)).toList()) {
                Files.deleteIfExists(file);
            }
        } catch (IOException | UncheckedIOException ignored) {
            // A view left over is named by no area's columns and rows: nothing reads it.
        }
        return true;
    }

    /** The path {@code screen}'s Java names for its shot in {@code look}, its own for null or blank; null for none. */
    private static String named(MapScreen screen, String look) {
        if (lookId(look).isEmpty()) return screen.setup().shot();
        return screen.variants().stream().filter(v -> v.name().equals(look)).findFirst().map(ScreenVariant::shot)
                .orElse(null);
    }
}
