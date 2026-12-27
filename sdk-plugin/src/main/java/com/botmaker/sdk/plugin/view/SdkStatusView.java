// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.view;

import com.botmaker.plugin.api.StyleClasses;
import com.botmaker.plugin.api.run.RunStatus;
import com.botmaker.plugin.api.run.StatusView;
import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.plugin.plan.GoalsPanel;
import com.botmaker.sdk.plugin.plan.PlanViewModel;
import com.botmaker.sdk.plugin.screen.ScreenCapture;
import com.botmaker.shared.emulator.AdbDevice;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Pane;
import javafx.scene.layout.VBox;
import javafx.scene.paint.Color;
import javafx.scene.shape.Rectangle;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * The SDK's own view of a run's status in Studio (2026-11-29, spec {@code 2026-11-29-run-waits-on-you-design.md}): the
 * instance's screen live, as the Emulators window's live screen reads it, with the readout a wait shows framed on it;
 * the plan's tiers beside it, the goal at work marked; and an ask's pictures as a picker that answers it. The capture
 * runs only while the view is shown.
 */
final class SdkStatusView implements StatusView {

    private static final double LIVE_W = 300;
    private static final double LIVE_H = 420;

    private Context context;
    private final ImageView live = new ImageView();
    private final Rectangle frame = new Rectangle();
    private final Label said = Styles.on(new Label(), StyleClasses.MUTED_TEXT);
    private final VBox tiers = new VBox(4);
    private final VBox picker = new VBox(6);
    /** Frames on a schedule, the device opened and used there only; null until the view is shown. */
    private ScheduledExecutorService device;
    private AdbDevice connection;
    /** The readout a wait shows, to frame on each live frame; the device thread's. */
    private volatile BufferedImage readout;
    private PlanViewModel plan;
    /** The pictures the picker shows; empty while it shows none. */
    private List<RunStatus.Picture> pickerOf = List.of();

    @Override
    public Node node(Context context) {
        this.context = context;
        live.setPreserveRatio(true);
        live.setFitWidth(LIVE_W);
        live.setFitHeight(LIVE_H);
        frame.setFill(Color.TRANSPARENT);
        frame.setStroke(Color.web("#f5a623"));
        frame.setStrokeWidth(3);
        frame.setVisible(false);
        Pane screen = new Pane(live, frame);
        screen.setPrefSize(LIVE_W, LIVE_H);
        VBox left = new VBox(6, screen, said);
        VBox right = new VBox(8, Styles.on(new Label("Plan"), StyleClasses.STRONG_TEXT), tiers, picker);
        BorderPane root = new BorderPane();
        root.setLeft(left);
        root.setCenter(right);
        BorderPane.setMargin(right, new Insets(0, 0, 0, 12));
        root.setPadding(new Insets(8));
        update(context.status());
        start(context);
        return root;
    }

    @Override
    public void update(RunStatus status) {
        if (context == null) return;
        readout = SdkStatusViewModel.readout(status).orElse(null);
        drawTiers(status);
        drawPicker(status);
        if (device == null && !status.pictures().isEmpty()) {
            // No live capture: the status's own still stands in.
            live.setImage(new Image(new ByteArrayInputStream(status.pictures().getFirst().bytes())));
        }
    }

    @Override
    public void close() {
        if (device == null) return;
        device.execute(() -> {
            if (connection != null) connection.close();
            connection = null;
        });
        device.shutdown();
    }

    /** Starts the live capture of the run's instance, and reads the plan's tiers once, both off the FX thread. */
    private void start(Context context) {
        Optional<EmulatorInstance> instance = SdkStatusViewModel.place(context.status())
                .flatMap(EmulatorInstances::find);
        Thread.ofVirtual().start(() -> {
            Optional<PlanViewModel> read = GoalsPanel.planNow(context.services());
            Platform.runLater(() -> {
                plan = read.orElse(null);
                drawTiers(context.status());
            });
        });
        if (instance.isEmpty()) {
            said.setText("No live screen: the run names no instance of this PC.");
            return;
        }
        said.setText("Live: " + instance.get().name());
        device = Executors.newSingleThreadScheduledExecutor(Thread.ofPlatform().daemon().name("sdk-status-live")
                .factory());
        try {
            device.scheduleWithFixedDelay(() -> frame(instance.get()), 0, 500, TimeUnit.MILLISECONDS);
        } catch (RejectedExecutionException closed) {
            // closed before it started
        }
    }

    /** One live frame, the readout framed on it when it shows; a frame that fails says so and tries again. */
    private void frame(EmulatorInstance instance) {
        try {
            if (connection == null) connection = AdbDevice.connect(instance);
            BufferedImage shot = connection.screencap();
            BufferedImage wanted = readout;
            Optional<Rect> at = wanted == null ? Optional.empty() : SdkStatusViewModel.framed(shot, wanted);
            Image image = ScreenCapture.toFxImage(shot);
            Platform.runLater(() -> draw(image, shot.getWidth(), at));
        } catch (RuntimeException failed) {
            if (connection != null) connection.close();
            connection = null;
            Platform.runLater(() -> said.setText("The live screen does not read: " + failed.getMessage()));
        }
    }

    private void draw(Image image, int width, Optional<Rect> at) {
        live.setImage(image);
        double scale = Math.min(LIVE_W / width, LIVE_H / image.getHeight());
        frame.setVisible(at.isPresent());
        at.ifPresent(rect -> {
            frame.setX(rect.x() * scale);
            frame.setY(rect.y() * scale);
            frame.setWidth(rect.width() * scale);
            frame.setHeight(rect.height() * scale);
        });
    }

    private void drawTiers(RunStatus status) {
        tiers.getChildren().clear();
        if (plan == null) {
            tiers.getChildren().add(Styles.on(new Label("The plan is read…"), StyleClasses.MUTED_TEXT));
            return;
        }
        List<List<SdkStatusViewModel.Goal>> rows = SdkStatusViewModel.tiers(plan, status);
        for (int i = 0; i < rows.size(); i++) {
            FlowPane row = new FlowPane(6, 4);
            row.getChildren().add(Styles.on(new Label("Tier " + (i + 1)), StyleClasses.MUTED_TEXT));
            for (SdkStatusViewModel.Goal goal : rows.get(i)) {
                Label chip = new Label((goal.atWork() ? "▶ " : "") + goal.name() + " · " + goal.said());
                if (goal.atWork()) chip.setStyle("-fx-font-weight: bold;");
                row.getChildren().add(chip);
            }
            tiers.getChildren().add(row);
        }
    }

    /** An open ask whose card has pictures: each a toggle, Answer sends the picked ones. */
    private void drawPicker(RunStatus status) {
        boolean picks = SdkStatusViewModel.picks(context.asked().isPresent(), status);
        List<RunStatus.Picture> shown = picks ? status.pictures() : List.of();
        // the same ask's pictures again (a fact changed): the user's picks so far stay
        if (shown.equals(pickerOf)) return;
        pickerOf = shown;
        picker.getChildren().clear();
        if (!picks) return;
        Set<Integer> picked = new LinkedHashSet<>();
        FlowPane tiles = new FlowPane(4, 4);
        List<RunStatus.Picture> pictures = status.pictures();
        for (int i = 0; i < pictures.size(); i++) {
            int at = i;
            ImageView tile = new ImageView(new Image(new ByteArrayInputStream(pictures.get(i).bytes())));
            tile.setPreserveRatio(true);
            tile.setFitWidth(90);
            ToggleButton pick = new ToggleButton(pictures.get(i).caption(), tile);
            pick.selectedProperty().addListener((o, was, on) -> {
                if (on) picked.add(at);
                else picked.remove(at);
            });
            tiles.getChildren().add(pick);
        }
        Button answer = new Button("Answer");
        Label result = Styles.on(new Label(), StyleClasses.MUTED_TEXT);
        answer.setOnAction(e -> {
            String words = SdkStatusViewModel.answer(picked, pictures.size(), context.choices());
            if (words.isEmpty()) {
                result.setText("Pick at least one.");
                return;
            }
            result.setText(context.answer(words) ? "Answered." : "The ask was answered elsewhere.");
        });
        picker.getChildren().addAll(Styles.on(new Label(status.headline()), StyleClasses.STRONG_TEXT), tiles,
                answer, result);
    }
}
