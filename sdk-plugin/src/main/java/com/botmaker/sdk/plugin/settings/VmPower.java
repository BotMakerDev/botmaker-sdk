// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.settings;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.toolkit.Async;
import com.botmaker.plugin.toolkit.Styles;
import com.botmaker.shared.launch.RunState;
import com.botmaker.shared.vm.Hypervisor;
import com.botmaker.shared.vm.VmAutoStop;
import com.botmaker.shared.vm.VmInventory;
import com.botmaker.shared.vm.VmRecord;
import com.botmaker.shared.vm.VmSetup;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.Spinner;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

import java.io.IOException;
import java.util.function.Consumer;

/**
 * A game VM's power in the {@code vm()} editor ({@link VmEditors}): whether it runs, a Shut down button, and when BotMaker shuts it down by
 * itself ({@link VmAutoStop}: with Studio, or once unused). A started VM otherwise runs until its Windows shuts
 * down, so the next run doesn't wait for it to start.
 */
final class VmPower {

    private static final int DEFAULT_IDLE_MINUTES = 30;

    private final StudioServices services;
    private final Label state = new Label();
    private final Button shutDown = new Button("Shut down VM");
    private final CheckBox withStudio = new CheckBox("Shut it down when Studio closes");
    private final CheckBox whenIdle = new CheckBox("Shut it down when nothing has used it for");
    private final Spinner<Integer> minutes = new Spinner<>(5, 24 * 60, DEFAULT_IDLE_MINUTES, 5);
    private final Label idleNote = new Label();
    private final VBox node;
    private VmRecord vm;
    /** Whether {@link #show} is setting the controls, whose changes are then not the user's to save. */
    private boolean showing;

    VmPower(StudioServices services) {
        this.services = services;
        minutes.setEditable(true);
        minutes.setPrefWidth(90);
        minutes.disableProperty().bind(whenIdle.selectedProperty().not().or(whenIdle.disabledProperty()));
        Styles.on(idleNote, Styles.DIALOG_HINT);
        idleNote.setWrapText(true);
        shutDown.setOnAction(e -> {
            VmRecord target = vm;
            if (target == null) return;
            shutDown.setDisable(true);
            state.setText("Shutting down…");
            shutDown(services, target, done -> {
                if (target == vm) state.setText(done);
            }, failed -> {
                if (target != vm) return;
                state.setText(failed);
                shutDown.setDisable(false);
            });
        });
        withStudio.selectedProperty().addListener((o, was, now) -> save());
        whenIdle.selectedProperty().addListener((o, was, now) -> save());
        minutes.valueProperty().addListener((o, was, now) -> {
            if (now == null) minutes.getValueFactory().setValue(was); // the field was emptied: the last one stands
            else save();
        });
        minutes.focusedProperty().addListener((o, was, now) -> {
            if (!now) takeTyped();
        });
        HBox power = new HBox(8, state, shutDown);
        power.setAlignment(Pos.CENTER_LEFT);
        HBox idle = new HBox(8, whenIdle, minutes, new Label("minutes"));
        idle.setAlignment(Pos.CENTER_LEFT);
        node = new VBox(6, power, withStudio, idle, idleNote);
    }

    VBox node() {
        return node;
    }

    /** Shows {@code next}'s state and settings, writing nothing; nothing to show for none, or one not set up yet. */
    void show(VmRecord next) {
        showing = true;
        try {
            fill(next);
        } finally {
            showing = false;
        }
    }

    private void fill(VmRecord next) {
        vm = next;
        boolean ready = next != null && next.stage() == VmRecord.Stage.READY;
        node.setVisible(ready);
        node.setManaged(ready);
        if (!ready) return;
        VmAutoStop settings = VmAutoStop.load(next);
        withStudio.setSelected(settings.withStudio());
        whenIdle.setSelected(settings.idleMinutes() > 0);
        minutes.getValueFactory().setValue(settings.idleMinutes() > 0 ? settings.idleMinutes() : DEFAULT_IDLE_MINUTES);
        boolean counts = next.hypervisor() == Hypervisor.QEMU;
        boolean tart = next.hypervisor() == Hypervisor.TART;
        whenIdle.setDisable(!counts);
        withStudio.setDisable(tart);
        idleNote.setText(tart ? "On a Mac the VM runs until you shut it down here, or from its own system."
                : counts ? "Used means a bot running in it, or its screen open in Studio."
                : "VMware doesn't say whether anything uses the VM, so it isn't shut down when unused.");
        look(next);
    }

    /** Writes what the user just changed for the VM shown, and has the keeper apply it now. */
    private void save() {
        if (showing || vm == null || vm.stage() != VmRecord.Stage.READY) return;
        VmAutoStop chosen = new VmAutoStop(withStudio.isSelected(),
                whenIdle.isSelected() && !whenIdle.isDisabled() ? minutes.getValue() : 0);
        if (chosen.equals(VmAutoStop.load(vm))) return;
        try {
            chosen.save(vm);
            VmKeeper.checkNow();
        } catch (IOException failed) {
            services.status("The game VM " + vm.name() + "'s shutdown settings weren't saved: " + failed.getMessage());
        }
    }

    /** The minutes as typed become the spinner's value, which saves them. */
    private void takeTyped() {
        try {
            minutes.getValueFactory().setValue(
                    minutes.getValueFactory().getConverter().fromString(minutes.getEditor().getText()));
        } catch (RuntimeException e) {
            minutes.getEditor().setText(Integer.toString(minutes.getValue())); // not a number: the last one stands
        }
    }

    /** Whether {@code target} runs, off the JavaFX thread. */
    private void look(VmRecord target) {
        state.setText("…");
        shutDown.setDisable(true);
        Async.load("vm-power-" + target.name(), () -> VmInventory.running(target), running -> {
            if (target != vm) return;
            state.setText(switch (running) {
                case RUNNING -> "Running.";
                case STOPPED -> "Shut down.";
                case UNKNOWN -> "Couldn't tell whether it is running.";
            });
            shutDown.setDisable(running == RunState.STOPPED);
        });
    }

    /**
     * Shuts {@code vm} down off the JavaFX thread, then tells {@code done} or {@code failed} one sentence, which
     * also goes to the status bar. A bot running in it ends.
     */
    static void shutDown(StudioServices services, VmRecord vm, Consumer<String> done, Consumer<String> failed) {
        services.status("Shutting the game VM " + vm.name() + " down…");
        Async.load("vm-shut-down-" + vm.name(), () -> GuestCalls.unchecked(() -> VmSetup.shutDown(vm)), clean -> {
            String sentence = clean ? "Shut down." : "Shut down: Windows didn't finish in time, so it was powered off.";
            services.status("The game VM " + vm.name() + ": " + sentence);
            done.accept(sentence);
        }, why -> {
            String sentence = "Didn't shut down: " + why;
            services.status("The game VM " + vm.name() + ": " + sentence);
            failed.accept(sentence);
        });
    }
}
