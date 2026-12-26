// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.PluginState;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.internal.screens.MapScreen;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.plugin.run.ChannelHost;
import com.botmaker.shared.launch.UriLauncher;
import com.botmaker.shared.tools.UserDirs;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * The pictures kept around each press of a game played, when the user asks for them: the one just before, the settled one
 * after, and what the map said of both. They are for measuring how BotMaker reads a real game's screens, so they
 * stay on this PC, outside every bot. Off each time the Screens window opens.
 *
 * <p>On the FX thread, but for the files: one thread writes, counts and deletes them, in the order asked.
 */
final class PlayShots {

    static final String KEEP = "Save a picture before and after each press";
    static final String UNSURE = "Nothing is saved while you type, nor of a screen where you typed. BotMaker cannot always "
            + "tell a sign-in page: untick this before you sign in.";
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");
    /** The files of a press; nothing else in the folder is counted or deleted. */
    private static final Pattern OURS = Pattern.compile("\\d{8}-\\d{6}-\\d{3}-(before\\.png|after\\.png|press\\.json)");
    /** Words of a screen's name or title that say an account may be typed there. */
    private static final Pattern SIGN_IN = Pattern.compile("sign.?(in|up)\\b|log.?in\\b|password|register|verif|e-?mail",
            Pattern.CASE_INSENSITIVE);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final Path folder;
    private final String bot;
    private final ExecutorService files = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "play-shots");
        thread.setDaemon(true);
        return thread;
    });

    private final CheckBox keep = new CheckBox(KEEP);
    private final Label said = text("");
    private final Button open = new Button("Open the folder");
    private final Button delete = new Button();
    private final VBox root;
    /** The presses in the folder, as last counted. */
    private int presses;
    private boolean sure;

    /** The screens something was typed on: their pictures would show it. */
    private final Set<String> typedOn = new HashSet<>();
    /** The map's screens when something was typed on one it lacked, null otherwise: the next new one is that one. */
    private Set<String> knownThen;
    /** Something was typed before the press under way settled. */
    private boolean typedMeanwhile;

    /**
     * @param folder where the pictures go
     * @param bot    the bot whose map names the screens
     */
    PlayShots(Path folder, String bot) {
        this.folder = folder;
        this.bot = bot;
        keep.setWrapText(true);
        keep.setTooltip(new Tooltip(MapGuide.PLAY_SHOTS));
        open.setOnAction(e -> open());
        delete.setOnAction(e -> delete());
        said.managedProperty().bind(said.visibleProperty());
        said.visibleProperty().bind(said.textProperty().isNotEmpty());
        FlowPane actions = new FlowPane(8, 6, open, delete);
        actions.managedProperty().bind(actions.visibleProperty());
        actions.visibleProperty().bind(delete.visibleProperty());
        Label where = text("They stay on this PC, in " + folder + ". " + UNSURE);
        where.getStyleClass().add("screen-panel-notes");
        where.managedProperty().bind(where.visibleProperty());
        where.visibleProperty().bind(keep.selectedProperty().or(delete.visibleProperty()));
        root = new VBox(6, keep, where, said, actions);
        counted(0);
        files.execute(this::count);
    }

    /** The folder of this PC they are kept in, for every bot. */
    static Path defaultFolder() {
        return UserDirs.data().resolve("plugins").resolve(PluginState.part(ChannelHost.GROUP))
                .resolve(PluginState.part(ChannelHost.ARTIFACT)).resolve("play-pictures");
    }

    Node node() {
        return root;
    }

    /** Something was typed into the game at {@code here} (null: a screen with no name yet). */
    void typed(String here, ScreenGraph map, boolean pressing) {
        if (here == null) knownThen = Set.copyOf(map.screens().keySet());
        else typedOn.add(here);
        if (pressing) typedMeanwhile = true;
    }

    /** A keep was taken back, so a screen may get another name than the one something was typed on. */
    void undone(ScreenGraph map) {
        if (!typedOn.isEmpty()) knownThen = Set.copyOf(map.screens().keySet());
    }

    /** {@code press} settled; {@code muddled} when its pictures are not of it alone, or the user is typing. */
    void settled(PressRecord press, ScreenGraph map, boolean muddled) {
        if (press.from() != null && knownThen != null && !knownThen.contains(press.from())) {
            typedOn.add(press.from());
            knownThen = null;
        }
        if (typedMeanwhile) {
            typedMeanwhile = false;
            if (press.from() != null) typedOn.add(press.from());
            if (press.shows() == null) knownThen = Set.copyOf(map.screens().keySet());
            else typedOn.add(press.shows());
        }
        if (!keep.isSelected()) return;
        Optional<String> why = muddled ? Optional.of("you were typing, or pressed again too soon") : unsafe(press, map);
        if (why.isPresent()) {
            said.setText("The last press was not saved: " + why.get() + ".");
            return;
        }
        LocalDateTime at = LocalDateTime.now();
        files.execute(() -> save(press, at));
    }

    /** Why {@code press}' pictures may show what nobody should keep; empty when nothing says so. */
    private Optional<String> unsafe(PressRecord press, ScreenGraph map) {
        if (press.from() == null) return Optional.of("it was made on a screen that is not on your map");
        if (press.shows() == null && knownThen != null) {
            return Optional.of("you typed on a screen with no name yet, and this may be it");
        }
        for (String screen : Stream.of(press.was(), press.now()).flatMap(PlayShots::all).distinct().toList()) {
            if (typedOn.contains(screen)) return Optional.of("you typed on " + map.shown(screen));
            MapScreen known = map.screens().get(screen);
            if (known != null && known.allInputs().values().stream().anyMatch(TextField.class::isInstance)) {
                return Optional.of(map.shown(screen) + " has a field to type in");
            }
            if (SIGN_IN.matcher(map.shown(screen)).find()) return Optional.of(map.shown(screen) + " may be a sign-in page");
        }
        return press.title() != null && SIGN_IN.matcher(press.title().name()).find()
                ? Optional.of("it opened what may be a sign-in page") : Optional.empty();
    }

    /** The page and each window of {@code shown}. */
    private static Stream<String> all(Shown shown) {
        return Stream.concat(Stream.ofNullable(shown.base()), shown.over().stream());
    }

    // --- the files, on their thread ---

    private void save(PressRecord press, LocalDateTime at) {
        try {
            Files.createDirectories(folder);
            String name = STAMP.format(at);
            write(press.before(), name + "-before.png");
            write(press.after(), name + "-after.png");
            // Last, so a press with its facts has both pictures.
            Files.writeString(folder.resolve(name + "-press.json"), facts(press, at));
            count();
            say("");
        } catch (IOException | RuntimeException failed) {
            Platform.runLater(() -> {
                // A full disk would refuse the next one too.
                keep.setSelected(false);
                said.setText("The last press was not saved, so saving is off again: " + failed);
            });
        }
    }

    private void write(BufferedImage picture, String name) throws IOException {
        if (!ImageIO.write(picture, "png", folder.resolve(name).toFile())) throw new IOException("no PNG writer");
    }

    /**
     * What is known of the press; {@code before} and {@code after} are what was on top then, null for nothing of the
     * map, and the page and the windows over it, the lowest first, are each named beside.
     */
    private String facts(PressRecord press, LocalDateTime at) throws IOException {
        ObjectNode facts = JSON.createObjectNode();
        facts.put("bot", bot);
        facts.put("settledAt", at.atZone(ZoneId.systemDefault()).toOffsetDateTime().toString());
        facts.put("press", press.byKey() ? "back key" : press.held() == null ? "click" : "hold");
        if (press.act() instanceof PlayAct.Pressing pressing) {
            facts.put("x", pressing.at().x());
            facts.put("y", pressing.at().y());
        }
        if (press.held() != null) facts.put("heldMs", press.held().toMillis());
        facts.put("before", press.from());
        facts.put("after", press.shows());
        facts.put("pageBefore", press.was().base());
        press.was().over().forEach(facts.putArray("windowsBefore")::add);
        facts.put("pageAfter", press.now().base());
        press.now().over().forEach(facts.putArray("windowsAfter")::add);
        facts.put("changed", press.changed());
        return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(facts);
    }

    private List<Path> ours() throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        try (Stream<Path> all = Files.list(folder)) {
            return all.filter(file -> OURS.matcher(file.getFileName().toString()).matches()).toList();
        }
    }

    private void count() {
        try {
            int found = (int) ours().stream().map(file -> file.getFileName().toString().substring(0, 19)).distinct()
                    .count();
            Platform.runLater(() -> counted(found));
        } catch (IOException | RuntimeException failed) {
            say("The saved pictures could not be counted: " + failed);
        }
    }

    private void deleteAll() {
        try {
            for (Path file : ours()) Files.deleteIfExists(file);
            say("Deleted.");
        } catch (IOException | RuntimeException failed) {
            say("Not all were deleted: " + failed);
        }
        count();
    }

    private void say(String what) {
        Platform.runLater(() -> said.setText(what));
    }

    // --- the buttons ---

    private void counted(int found) {
        presses = found;
        sure = false;
        delete.setText("Delete the pictures of " + presses + (presses == 1 ? " press" : " presses"));
        delete.setVisible(presses > 0);
    }

    /** The first click asks, the second deletes: they are gone for good. */
    private void delete() {
        if (!sure) {
            sure = true;
            delete.setText("Delete for good? Click again");
            return;
        }
        files.execute(this::deleteAll);
    }

    private void open() {
        // Its opener may take seconds to answer.
        files.execute(() -> {
            if (!UriLauncher.open(folder.toUri().toString())) say("Nothing opened the folder: " + folder);
        });
    }

    private static Label text(String said) {
        Label label = new Label(said);
        label.setWrapText(true);
        label.setMinHeight(Region.USE_PREF_SIZE);
        return label;
    }
}
