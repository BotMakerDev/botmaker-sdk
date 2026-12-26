// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.source;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.sdk.plugin.screen.CaptureValue;
import javafx.application.Platform;
import javafx.geometry.Pos;
import javafx.scene.Cursor;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * <i>Which game?</i>, what an empty map asks: a picture of each open window, emulator and phone, and one click makes it
 * what the bot watches. The desktop, the monitors and a region are {@link SourcePicker}'s, one button away: none of
 * them can be played by clicking its picture.
 */
public final class GamePick {

    public static final String QUESTION = "Which game?";
    static final String NONE = "No window is open that could be a game. Open your game, then press ↻ Look again.";
    static final String OTHER = "My game is not here…";

    /** What may be a game now; asked off the FX thread. */
    public interface Games {
        List<OpenGame> windows();

        List<OpenGame> devices();
    }

    private static final Games OF_THIS_COMPUTER = new Games() {
        @Override
        public List<OpenGame> windows() {
            return OpenGame.windows(OpenGame.allWindows());
        }

        @Override
        public List<OpenGame> devices() {
            return OpenGame.devices();
        }
    };
    private static volatile Games games = OF_THIS_COMPUTER;

    private final StudioServices services;
    private final Runnable picked;
    private final Label said = Styles.on(new Label(), Styles.DIALOG_HINT);
    private final FlowPane tiles = new FlowPane(12, 12);
    private final VBox root;
    /** Which look the tiles are of: an older one still listing or grabbing adds nothing more. */
    private volatile int look;

    /** {@code picked} runs once the bot watches the game clicked. */
    public GamePick(StudioServices services, Runnable picked) {
        this.services = services;
        this.picked = picked;
        Label question = Styles.on(new Label(QUESTION), Styles.DIALOG_SUBHEADING);
        Label how = Styles.on(new Label("Click its picture. The game is then played here, and each screen you open is "
                + "put on the map."), Styles.DIALOG_HINT);
        how.setWrapText(true);
        said.setWrapText(true);
        said.managedProperty().bind(said.visibleProperty());
        said.visibleProperty().bind(said.textProperty().isNotEmpty());
        Button again = new Button("↻ Look again");
        again.setTooltip(new Tooltip("List the open windows, emulators and phones again"));
        again.setOnAction(e -> look());
        Button other = new Button(OTHER);
        other.setTooltip(new Tooltip("Start the game, connect a phone, or pick a monitor or a part of one"));
        other.setOnAction(e -> {
            if (SourcePicker.choose(services)) picked.run();
        });
        HBox buttons = new HBox(8, again, other);
        buttons.setAlignment(Pos.CENTER_LEFT);
        root = new VBox(10, question, how, tiles, said, buttons);
        // Listed as it comes on screen: a window opened since is then there without a press.
        root.sceneProperty().addListener((o, was, is) -> {
            if (is != null) look();
            else look++;
        });
    }

    /** Lists what {@code found} answers from now on, null for this computer's: a test lists no window or device. */
    public static void listedBy(Games found) {
        games = found == null ? OF_THIS_COMPUTER : found;
    }

    public Node node() {
        return root;
    }

    /** Lists the games again, their pictures as each is grabbed. FX thread. */
    private void look() {
        int now = ++look;
        tiles.getChildren().clear();
        said.setText("Looking for open windows…");
        Games from = games;
        Thread thread = new Thread(() -> {
            List<OpenGame> windows = from.windows();
            show(now, windows, windows.isEmpty() ? none() : "");
            // After the windows: a device can take seconds to answer.
            show(now, from.devices(), null);
        }, "game-pick");
        thread.setDaemon(true);
        thread.start();
    }

    /** Wayland hides its own windows from every program, so an open game may be missing from the list. */
    private static String none() {
        return System.getenv("WAYLAND_DISPLAY") == null ? NONE
                : NONE + " A game that is a native Wayland window cannot be listed.";
    }

    /** A tile for each of {@code found}, then its picture, unless a later look began; {@code line} null keeps the line. */
    private void show(int now, List<OpenGame> found, String line) {
        List<VBox> drawn = new ArrayList<>();
        for (OpenGame game : found) {
            VBox tile = SourcePicker.tile(game.name(), game.kind());
            tile.setCursor(Cursor.HAND);
            tile.setOnMouseClicked(e -> {
                if (e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 1) pick(game);
            });
            drawn.add(tile);
        }
        Platform.runLater(() -> {
            if (now != look) return;
            tiles.getChildren().addAll(drawn);
            if (line != null) said.setText(line);
        });
        for (int i = 0; i < drawn.size() && now == look; i++) {
            BufferedImage shot = found.get(i).picture().get();
            VBox tile = drawn.get(i);
            String missing = found.get(i).missing();
            Platform.runLater(() -> SourcePicker.thumb(tile, SourcePicker.toFx(shot), missing));
        }
    }

    private void pick(OpenGame game) {
        Optional<String> refused = CaptureValue.write(services, game.source());
        if (refused.isPresent()) said.setText(refused.get());
        else picked.run();
    }
}
