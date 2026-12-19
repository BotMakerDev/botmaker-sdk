// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator.window;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.StyleClasses;
import com.botmaker.plugin.toolkit.Async;
import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.sdk.plugin.emulator.KeptAccounts;
import com.botmaker.sdk.plugin.emulator.KeptRow;
import com.botmaker.sdk.plugin.emulator.SetupLayers;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptDevices;
import com.botmaker.shared.emulator.reference.KeptDevices.Made;
import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.PcSettings.Limits;
import com.botmaker.shared.emulator.reference.PcSettings.WindowScale;
import com.botmaker.shared.emulator.reference.ReferenceBoot;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevices;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;
import javafx.application.Platform;
import javafx.geometry.Insets;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Spinner;
import javafx.scene.control.SpinnerValueFactory.IntegerSpinnerValueFactory;
import javafx.scene.control.TitledPane;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import static com.botmaker.sdk.plugin.emulator.window.Look.line;
import static com.botmaker.sdk.plugin.emulator.window.Look.muted;

/**
 * The Reference devices tab (spec {@code 2026-12-06-reference-pc-settings-design.md}): a card per version and
 * renderer, this PC's settings for all of them on the right, and, folded at the bottom, the other emulators, for bots
 * naming no reference device.
 */
final class ReferenceDevicesTab {

    private static final String CHANGED = "Change this PC's reference settings";
    /** The devices being rebuilt from this window, by AVD name; the process's, so a rebuild survives the window. */
    private static final Set<String> REBUILDING = ConcurrentHashMap.newKeySet();
    /** The devices whose game setup layer is being rebuilt from this window, by AVD name (2026-12-07). */
    private static final Set<String> SETTING_UP = ConcurrentHashMap.newKeySet();
    /** The kept devices being deleted from this window, by AVD name. */
    private static final Set<String> DELETING = ConcurrentHashMap.newKeySet();

    private final EmulatorsWindow window;
    private final FlowPane cards = new FlowPane(10, 10);
    private final Spinner<Integer> memory = new Spinner<>();
    private final Spinner<Integer> cores = new Spinner<>();
    private final ComboBox<WindowScale> scale = new ComboBox<>();
    private final CheckBox sound = new CheckBox("Play the game's sound");
    private final Spinner<Integer> copies = new Spinner<>(1, PcSettings.MAX_COPIES, 1);
    private final Label rebuildsNote = Styles.on(new Label(), StyleClasses.WARNING_TEXT);
    private final Button apply = Styles.on(new Button("Apply"), StyleClasses.PRIMARY_BUTTON);
    private final Button undo = new Button("Undo");
    private final Label limits = muted("");
    private final BorderPane root = new BorderPane();

    /** This PC's settings as kept, the recipe's values in place of a 0; null until read or when unreadable. */
    private PcSettings kept;
    /** This PC's settings as stored, a 0 still the recipe's own; null with {@link #kept}. */
    private PcSettings stored;
    private List<ReferenceDevicesModel.Card> read = List.of();
    /** The bounds the spinners were made for, null before the first read. */
    private Limits shownLimits;
    private boolean reading;
    private boolean readAgain;
    private boolean filling;

    ReferenceDevicesTab(EmulatorsWindow window, EmulatorsTab others) {
        this.window = window;
        cards.setPadding(new Insets(10));
        cards.getChildren().add(muted("Reading the reference devices…"));

        TitledPane other = new TitledPane("Other emulators", new VBox(6, muted("For bots that name no reference"
                + " device. They are being phased out: a bot's map holds on its reference device only."),
                others.node()));
        other.setExpanded(false);
        VBox.setMargin(other, new Insets(0, 10, 10, 10));
        others.node().setStyle("-fx-pref-height: 320;");
        ScrollPane center = new ScrollPane(new VBox(6, cards, other));
        center.setFitToWidth(true);
        root.setCenter(center);
        root.setRight(settings());
    }

    Node node() {
        return root;
    }

    // ---- this PC's settings ----

    private Node settings() {
        memory.setEditable(true);
        cores.setEditable(true);
        memory.setPrefWidth(110);
        cores.setPrefWidth(110);
        scale.getItems().setAll(WindowScale.P50, WindowScale.P75, WindowScale.P100);
        scale.setCellFactory(list -> scaleCell());
        scale.setButtonCell(scaleCell());
        memory.valueProperty().addListener((o, was, now) -> edited());
        cores.valueProperty().addListener((o, was, now) -> edited());
        // a spinner takes typed text only on Enter or leaving it: a number in its bounds counts as typed at once
        memory.getEditor().textProperty().addListener((o, was, now) -> typedInto(memory, now));
        cores.getEditor().textProperty().addListener((o, was, now) -> typedInto(cores, now));
        scale.valueProperty().addListener((o, was, now) -> edited());
        sound.selectedProperty().addListener((o, was, now) -> edited());
        copies.setEditable(true);
        copies.setPrefWidth(110);
        copies.valueProperty().addListener((o, was, now) -> edited());
        copies.getEditor().textProperty().addListener((o, was, now) -> typedInto(copies, now));
        copies.setTooltip(new Tooltip("How many runs may play on one reference device at once, each on its own copy"));

        GridPane grid = new GridPane();
        grid.setHgap(8);
        grid.setVgap(8);
        grid.addRow(0, new Label("Memory (MB)"), memory);
        grid.addRow(1, new Label("Cores"), cores);
        grid.addRow(2, new Label("Window scale"), scale);
        grid.addRow(3, new Label("Copies at once"), copies);
        grid.add(sound, 0, 4, 2, 1);

        rebuildsNote.setWrapText(true);
        rebuildsNote.managedProperty().bind(rebuildsNote.textProperty().isNotEmpty());
        rebuildsNote.visibleProperty().bind(rebuildsNote.managedProperty());
        apply.setOnAction(e -> apply());
        undo.setOnAction(e -> fill(kept));
        undo.setTooltip(new Tooltip("Put back the settings as kept"));
        for (Button button : List.of(apply, undo)) button.setMinWidth(Region.USE_PREF_SIZE);
        apply.setDisable(true);
        undo.setDisable(true);

        VBox side = new VBox(10, Look.cap("On this PC"),
                muted("For every reference device on this PC. Memory and cores change nothing on the screen; a change"
                        + " rebuilds the devices. Scale and sound are read at each start. Each copy is one more"
                        + " place a run plays at, booted read-only: two copies, two runs at once."),
                grid, limits, rebuildsNote, new HBox(8, apply, undo));
        side.setPadding(new Insets(10));
        side.setPrefWidth(290);
        side.setMinWidth(260);
        return side;
    }

    private static ListCell<WindowScale> scaleCell() {
        return new ListCell<>() {
            @Override
            protected void updateItem(WindowScale item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : item.displayName());
            }
        };
    }

    /** The settings the fields hold now; null before the kept ones are read. */
    private PcSettings typed() {
        if (kept == null || memory.getValue() == null || cores.getValue() == null || copies.getValue() == null) {
            return null;
        }
        return new PcSettings(memory.getValue(), cores.getValue(), scale.getValue(), sound.isSelected(),
                copies.getValue());
    }

    /**
     * {@code typed} as it is stored: a memory or core count still the newest recipe's stays 0, the recipe's own, when it
     * was, so each version keeps its own values.
     */
    private PcSettings storable(PcSettings typed) {
        ReferenceDevice newest = ReferenceDevices.newest().recipe();
        return new PcSettings(stored.ramMb() == 0 && typed.ramMb() == newest.ramMb() ? 0 : typed.ramMb(),
                stored.cores() == 0 && typed.cores() == newest.cores() ? 0 : typed.cores(), typed.scale(),
                typed.sound(), typed.copies());
    }

    private void fill(PcSettings settings) {
        if (settings == null) return;
        filling = true;
        memory.getValueFactory().setValue(settings.ramMb());
        cores.getValueFactory().setValue(settings.cores());
        scale.setValue(settings.scale());
        sound.setSelected(settings.sound());
        copies.getValueFactory().setValue(settings.copies());
        filling = false;
        edited();
    }

    /** Gives {@code spinner} the number typed in its field once it is whole and within bounds, without Enter. */
    private static void typedInto(Spinner<Integer> spinner, String text) {
        if (!(spinner.getValueFactory() instanceof IntegerSpinnerValueFactory factory)) return;
        try {
            int typed = Integer.parseInt(text.strip());
            if (typed >= factory.getMin() && typed <= factory.getMax() && !Integer.valueOf(typed).equals(factory.getValue())) {
                factory.setValue(typed);
            }
        } catch (NumberFormatException notYet) {
            // half typed: Enter or leaving the field settles it
        }
    }

    /** Says what the typed settings would rebuild, and offers Apply and Undo while they differ from the kept. */
    private void edited() {
        if (filling) return;
        PcSettings typed = typed();
        boolean changed = typed != null && !typed.equals(kept);
        apply.setDisable(!changed);
        undo.setDisable(!changed);
        List<String> rebuilt = changed ? ReferenceDevicesModel.rebuilds(read, stored, storable(typed)) : List.of();
        rebuildsNote.setText(rebuilt.isEmpty() ? "" : "Apply rebuilds " + String.join(", ", rebuilt) + ". Each"
                + " game is installed again at its next run. A device with copies running is rebuilt once none"
                + " runs.");
    }

    /** Keeps the typed settings, then rebuilds at once each device they changed that no copy runs. */
    private void apply() {
        PcSettings typed = typed();
        if (typed == null) return;
        apply.setDisable(true);
        PcSettings written = storable(typed);
        Async.load("reference-pc-write", () -> HostConfig.changeReferencePc(window.services(), CHANGED, written),
                refused -> {
                    if (refused.isPresent()) {
                        window.say("This PC's settings were not kept: " + refused.get());
                        edited();
                        return;
                    }
                    PcSettings was = stored;
                    stored = written;
                    kept = typed;
                    edited();
                    List<ReferenceDevice> owed = read.stream().filter(card -> card.built() && card.running() == 0
                                    && !ReferenceDevicesModel.rebuilds(List.of(card), was, written).isEmpty())
                            .map(ReferenceDevicesModel.Card::recipe).toList();
                    if (!owed.isEmpty()) rebuild(owed);
                    window.refresh();
                }, failed -> {
                    window.say("This PC's settings were not kept: " + failed);
                    edited();
                });
    }

    // ---- the cards ----

    /** Reads the devices and this PC's settings again, off the UI thread; the window's Refresh calls it. */
    void refresh() {
        if (reading) {
            readAgain = true;
            return;
        }
        reading = true;
        Optional<ReferenceDevice> playsOn;
        try {
            playsOn = ScreenSize.playsOn(window.services());
        } catch (RuntimeException unread) {
            playsOn = Optional.empty();
        }
        Optional<ReferenceDevice> bot = playsOn;
        Async.load("reference-read", () -> {
            Optional<PcSettings> pc = HostConfig.referencePc(window.services());
            Limits host = Limits.host();
            List<ReferenceDevicesModel.Card> cards = ReferenceDevicesModel.read(pc.orElse(PcSettings.defaults()), bot,
                    KeptRow.read(window.services()));
            return new Read(pc, host, cards);
        }, fresh -> {
            show(fresh);
            readEnded();
        }, failed -> {
            window.say("The reference devices could not be read: " + failed);
            readEnded();
        });
    }

    /** Ends a read; a refresh asked for meanwhile runs now. */
    private void readEnded() {
        reading = false;
        if (readAgain) {
            readAgain = false;
            refresh();
        }
    }

    private record Read(Optional<PcSettings> pc, Limits limits, List<ReferenceDevicesModel.Card> cards) {}

    private void show(Read now) {
        read = now.cards();
        ReferenceDevice newest = ReferenceDevices.newest().recipe();
        boolean editing = kept != null && !kept.equals(typed());
        stored = now.pc().orElse(null);
        kept = now.pc().map(pc -> new PcSettings(pc.ramMb(newest), pc.cores(newest), pc.scale(), pc.sound(),
                pc.copies())).orElse(null);
        if (!now.limits().equals(shownLimits)) {
            // only when the bounds change: a new factory would drop what is being typed
            shownLimits = now.limits();
            filling = true;
            memory.setValueFactory(new IntegerSpinnerValueFactory(PcSettings.MIN_RAM_MB,
                    Math.max(PcSettings.MIN_RAM_MB, shownLimits.maxRamMb()),
                    memory.getValue() == null ? PcSettings.MIN_RAM_MB : memory.getValue(), 512));
            cores.setValueFactory(new IntegerSpinnerValueFactory(PcSettings.MIN_CORES,
                    Math.max(PcSettings.MIN_CORES, shownLimits.cores()),
                    cores.getValue() == null ? PcSettings.MIN_CORES : cores.getValue()));
            filling = false;
        }
        limits.setText("This PC: memory up to " + now.limits().maxRamMb() + " MB (it keeps "
                + PcSettings.PC_KEEPS_MB + " MB for itself), " + now.limits().cores() + " cores.");
        for (Node field : List.of(memory, cores, scale, sound, copies)) field.setDisable(kept == null);
        if (kept == null) {
            window.say("This PC's settings for the reference devices could not be read; Refresh to try again.");
        } else if (!editing) {
            fill(kept);
        } else {
            edited();
        }
        cards.getChildren().setAll(now.cards().stream().map(this::card).toList());
    }

    private Node card(ReferenceDevicesModel.Card card) {
        ReferenceDevice recipe = card.recipe();
        boolean rebuilding = REBUILDING.contains(recipe.avdName());
        boolean settingUp = SETTING_UP.contains(recipe.avdName());
        // a kept device being copied of it, from here or the setup tool: its folder must stay as it is
        boolean making = KeptAccounts.making(recipe);
        List<Node> lines = new ArrayList<>(List.of(Look.heading(card.title(), null),
                muted(card.version().displayName() + " · " + card.renderer()),
                line(rebuilding ? "Being built now…" : card.built() ? "Built on this PC"
                        : "Not built yet: a bot's first run on it builds it."),
                line("Emulator " + recipe.emulator().version() + " (build " + recipe.emulator().buildId() + ")")));
        if (card.built()) lines.add(line(card.layers()));
        if (card.running() > 0) {
            lines.add(line(card.running() + (card.running() == 1 ? " copy" : " copies") + " running"));
        }
        if (card.thisBot()) lines.add(line("The open bot plays on it."));
        card.waiting().ifPresent(words -> {
            Label waiting = Styles.on(line(words), StyleClasses.WARNING_TEXT);
            lines.add(waiting);
        });
        Button rebuild = new Button(card.built() ? "Rebuild…" : "Build…");
        rebuild.setMinWidth(Region.USE_PREF_SIZE);
        rebuild.setDisable(rebuilding || settingUp || making || card.running() > 0);
        if (card.running() > 0) {
            rebuild.setTooltip(new Tooltip("Copies of it run: stop them first"));
            // a disabled button shows no tooltip of its own: its wrapper does
            Tooltip.install(rebuild, rebuild.getTooltip());
        }
        rebuild.setOnAction(e -> askRebuild(card));
        lines.add(rebuild);
        if (card.thisBot() && card.built()) {
            Button setUp = new Button(settingUp ? "Setting the game up…" : "Set the game up again");
            setUp.setMinWidth(Region.USE_PREF_SIZE);
            setUp.setDisable(rebuilding || settingUp || making || card.running() > 0);
            setUp.setTooltip(new Tooltip("Installs the open bot's game on the bare device, walks its setup plan to "
                    + "the ready screen and keeps it as the game's layer"));
            setUp.setOnAction(e -> setUp(recipe));
            lines.add(setUp);
        }
        lines.add(kept(card, rebuilding || settingUp, making));
        VBox box = new VBox(6);
        box.getChildren().setAll(lines);
        box.getStyleClass().add("em-device-card");
        box.setPrefWidth(300);
        return box;
    }

    // ---- kept devices (spec 2026-12-08-kept-devices-design.md § Studio, layout A) ----

    /** The card's Kept devices (N) section: a row each, then New kept device. */
    private Node kept(ReferenceDevicesModel.Card card, boolean busy, boolean making) {
        VBox section = new VBox(4, Look.cap("Kept devices (" + card.kept().size() + ")"));
        if (card.kept().isEmpty()) {
            section.getChildren().add(muted("None yet: a kept device keeps its games' saves between runs, for a bot"
                    + " whose game keeps its progress on the device."));
        }
        GridPane table = new GridPane();
        table.setHgap(8);
        table.setVgap(4);
        int at = 0;
        for (KeptRow row : card.kept()) {
            Label games = line(row.games().isEmpty() ? "—" : String.join(", ", row.games()));
            Label state = line(row.state());
            Button delete = new Button("Delete…");
            delete.setMinWidth(Region.USE_PREF_SIZE);
            delete.setDisable(!row.down() || DELETING.contains(row.device().avd()));
            if (!row.down()) Tooltip.install(delete, new Tooltip("It runs: delete it once it is down"));
            delete.setOnAction(e -> askDelete(row));
            table.addRow(at++, Look.heading(row.name(), null), line(row.googleSaid()), games, line(row.disk()),
                    state, delete);
        }
        if (at > 0) section.getChildren().add(table);
        Button make = new Button(making ? "Making a kept device…" : "New kept device");
        make.setMinWidth(Region.USE_PREF_SIZE);
        Optional<String> refusal = card.keptRefusal();
        make.setDisable(making || busy || refusal.isPresent());
        refusal.ifPresent(why -> Tooltip.install(make, new Tooltip(why)));
        make.setOnAction(e -> makeKept(card.recipe()));
        section.getChildren().add(make);
        return section;
    }

    /** Makes a kept device of {@code recipe} on a thread of its own, saying each step in the header. */
    private void makeKept(ReferenceDevice recipe) {
        StudioServices services = window.services();
        Optional<KeptAccounts.Guest> guest;
        try {
            guest = KeptAccounts.Guest.of(services, recipe);
        } catch (RuntimeException unread) {
            guest = Optional.empty();
        }
        Optional<KeptAccounts.Guest> forBot = guest;
        Thread thread = new Thread(() -> {
            try {
                Made made = KeptAccounts.make(services, recipe, forBot,
                        step -> Platform.runLater(() -> window.say(recipe.displayName() + ": " + step)));
                if (made instanceof Made.Refused refused) {
                    Platform.runLater(() -> window.say("No kept device was made: " + refused.why()));
                }
            } catch (RuntimeException failed) {
                Platform.runLater(() -> window.say("No kept device was made: " + failed.getMessage()));
            } finally {
                Platform.runLater(window::refresh);
            }
        }, "kept-make");
        thread.setDaemon(true);
        thread.start();
        window.say("Making a kept device of " + recipe.displayName() + "…");
    }

    /** Asks before deleting {@code row}'s device, naming what goes with it: its games' saves and its account. */
    private void askDelete(KeptRow row) {
        ButtonType go = new ButtonType("Delete", ButtonBar.ButtonData.OK_DONE);
        String games = row.games().isEmpty() ? "every game's save on it"
                : "the saves of " + String.join(", ", row.games());
        String google = row.google().isEmpty() ? ""
                : " and the Google account signed in on it (" + row.googleSaid() + ")";
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, "Its folder is deleted for good, with " + games + google
                + ". The account book keeps its accounts; they play nowhere until linked to another place.", go,
                ButtonType.CANCEL);
        alert.initOwner(window.stage());
        alert.setTitle("Emulators");
        alert.setHeaderText("Delete " + row.name() + "?");
        window.services().theme().apply(alert);
        if (alert.showAndWait().filter(go::equals).isEmpty()) return;
        KeptDevice device = row.device();
        if (!DELETING.add(device.avd())) return;
        Async.load("kept-delete", () -> KeptDevices.delete(device), refused -> {
            DELETING.remove(device.avd());
            window.say(refused.orElse(row.name() + " is deleted."));
            window.refresh();
        }, failed -> {
            DELETING.remove(device.avd());
            window.say(row.name() + " was not deleted: " + failed);
            window.refresh();
        });
    }

    private void askRebuild(ReferenceDevicesModel.Card card) {
        ButtonType go = new ButtonType(card.built() ? "Rebuild" : "Build", ButtonBar.ButtonData.OK_DONE);
        String layers = card.games().isEmpty() ? "" : " Its " + EmulatorsModel.count(card.games().size(), "game layer")
                + (card.games().size() == 1 ? " is" : " are") + " deleted: each game is installed again at its next run.";
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION, (card.built() ? "It is built afresh" : "It is built")
                + " with this PC's settings. This takes several minutes, and downloads the system image and the"
                + " emulator build when this PC lacks them." + layers, go, ButtonType.CANCEL);
        alert.initOwner(window.stage());
        alert.setTitle("Emulators");
        alert.setHeaderText((card.built() ? "Rebuild " : "Build ") + card.title() + "?");
        window.services().theme().apply(alert);
        if (alert.showAndWait().filter(go::equals).isPresent()) rebuild(List.of(card.recipe()));
    }

    /**
     * Rebuilds the open bot's game setup layer on {@code recipe} on a thread of its own (spec
     * {@code 2026-12-07-game-setup-layer-design.md}), saying each step and the verdict in the header.
     */
    private void setUp(ReferenceDevice recipe) {
        StudioServices services = window.services();
        String played = LaunchTargetValue.played(services);
        LaunchSpec target = played == null ? null : LaunchSpec.parse(played);
        if (target == null || target.kind() != LaunchKind.EMULATOR_APP) {
            window.say("Only an Android game gets a setup layer: the open bot's launch target is no such game.");
            return;
        }
        if (!SETTING_UP.add(recipe.avdName())) return;
        Thread thread = new Thread(() -> {
            try {
                SetupLayers.Verdict verdict = SetupLayers.rebuild(services, target, recipe,
                        step -> Platform.runLater(() -> window.say(recipe.displayName() + ": " + step)));
                Platform.runLater(() -> window.say(recipe.displayName() + ": " + verdict.words()));
            } catch (RuntimeException failed) {
                Platform.runLater(() -> window.say(recipe.displayName() + ": the game was not set up: "
                        + failed.getMessage()));
            } finally {
                SETTING_UP.remove(recipe.avdName());
                Platform.runLater(window::refresh);
            }
        }, "reference-setup");
        thread.setDaemon(true);
        thread.start();
        window.refresh();
    }

    /** Rebuilds {@code recipes} one after the other on a thread of their own, saying each step in the header. */
    private void rebuild(List<ReferenceDevice> recipes) {
        List<ReferenceDevice> fresh = recipes.stream().filter(recipe -> !SETTING_UP.contains(recipe.avdName()))
                .filter(recipe -> !KeptAccounts.making(recipe))
                .filter(recipe -> REBUILDING.add(recipe.avdName())).toList();
        if (fresh.isEmpty()) return;
        Thread thread = new Thread(() -> {
            for (ReferenceDevice recipe : fresh) {
                try {
                    boolean built = ReferenceBoot.rebuild(recipe,
                            step -> Platform.runLater(() -> window.say(recipe.displayName() + ": " + step)));
                    if (built) Platform.runLater(() -> window.say(recipe.displayName() + " is built."));
                } catch (InterruptedException stopped) {
                    Thread.currentThread().interrupt();
                    fresh.forEach(left -> REBUILDING.remove(left.avdName()));
                    return;
                } catch (RuntimeException failed) {
                    Platform.runLater(() -> window.say(recipe.displayName() + " was not built: "
                            + failed.getMessage()));
                } finally {
                    REBUILDING.remove(recipe.avdName());
                    Platform.runLater(window::refresh);
                }
            }
        }, "reference-rebuild");
        thread.setDaemon(true);
        thread.start();
        window.refresh();
    }
}
