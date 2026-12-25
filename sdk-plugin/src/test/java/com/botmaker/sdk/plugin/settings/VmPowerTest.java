// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.settings;

import com.botmaker.shared.vm.GuestOs;
import com.botmaker.shared.vm.Hypervisor;
import com.botmaker.shared.vm.VmAutoStop;
import com.botmaker.shared.vm.VmRecord;
import com.botmaker.shared.vm.VmSize;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Spinner;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.framework.junit5.ApplicationTest;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A game VM's shutdown settings in the {@code vm()} editor: saved as they are chosen, and only then. */
class VmPowerTest extends ApplicationTest {

    static {
        // Read when the toolkit starts, so before ApplicationTest starts it: no display needed.
        System.setProperty("testfx.robot", "glass");
        System.setProperty("testfx.headless", "true");
        System.setProperty("glass.platform", "Monocle");
        System.setProperty("monocle.platform", "Headless");
        System.setProperty("prism.order", "sw");
        System.setProperty("prism.text", "t2k");
        System.setProperty("java.awt.headless", "true");
    }

    private Button elsewhere;
    private VmPower power;

    @TempDir
    Path folders;

    @Override
    public void start(Stage stage) {
        elsewhere = new Button("elsewhere");
        power = new VmPower(null);
        stage.setScene(new Scene(new VBox(elsewhere, power.node())));
        stage.show();
    }

    @Test
    void aTickedBoxIsSavedAtOnce() throws IOException {
        VmRecord vm = vm("a", Hypervisor.QEMU);
        interact(() -> {
            power.show(vm);
            withStudio().setSelected(true);
        });
        assertEquals(new VmAutoStop(true, 0), VmAutoStop.load(vm));
        interact(() -> whenIdle().setSelected(true));
        assertEquals(new VmAutoStop(true, 30), VmAutoStop.load(vm));
        interact(() -> {
            withStudio().setSelected(false);
            whenIdle().setSelected(false);
        });
        assertEquals(VmAutoStop.OFF, VmAutoStop.load(vm));
    }

    @Test
    void theMinutesAreSavedWhenStepped() throws IOException {
        VmRecord vm = vm("a", Hypervisor.QEMU);
        new VmAutoStop(false, 30).save(vm);
        interact(() -> {
            power.show(vm);
            minutes().increment();
        });
        assertEquals(new VmAutoStop(false, 35), VmAutoStop.load(vm));
    }

    @Test
    void theMinutesTypedAreSavedOnceLeft() throws IOException {
        VmRecord vm = vm("a", Hypervisor.QEMU);
        new VmAutoStop(false, 30).save(vm);
        interact(() -> {
            power.show(vm);
            minutes().requestFocus();
            minutes().getEditor().setText("45");
        });
        assertEquals(new VmAutoStop(false, 30), VmAutoStop.load(vm), "still being typed");
        interact(elsewhere::requestFocus);
        assertEquals(new VmAutoStop(false, 45), VmAutoStop.load(vm));
    }

    @Test
    void minutesEmptiedAreTheLastOnesAgain() throws IOException {
        VmRecord vm = vm("a", Hypervisor.QEMU);
        new VmAutoStop(false, 45).save(vm);
        interact(() -> {
            power.show(vm);
            minutes().requestFocus();
            minutes().getEditor().setText("");
        });
        interact(elsewhere::requestFocus);
        assertEquals(45, minutes().getValue());
        assertEquals("45", minutes().getEditor().getText());
        interact(() -> withStudio().setSelected(true));
        assertEquals(new VmAutoStop(true, 45), VmAutoStop.load(vm));
    }

    @Test
    void showingAVmWritesNothing() throws IOException {
        VmRecord none = vm("none", Hypervisor.QEMU);
        VmRecord set = vm("set", Hypervisor.QEMU);
        new VmAutoStop(true, 45).save(set);
        // Its minutes cannot be set in this editor, which shows the box off.
        VmRecord vmware = vm("vmware", Hypervisor.VMWARE);
        new VmAutoStop(true, 20).save(vmware);
        interact(() -> {
            for (VmRecord each : Arrays.asList(set, none, vmware, set, null, none)) power.show(each);
            assertFalse(whenIdle().isSelected());
            power.show(set);
            assertTrue(withStudio().isSelected());
            assertEquals(45, minutes().getValue());
        });
        try (Stream<Path> files = Files.list(none.folder())) {
            assertEquals(0, files.count());
        }
        assertEquals(new VmAutoStop(true, 45), VmAutoStop.load(set));
        assertEquals(new VmAutoStop(true, 20), VmAutoStop.load(vmware));
    }

    private VmRecord vm(String name, Hypervisor hypervisor) throws IOException {
        return new VmRecord(Files.createDirectories(folders.resolve(name)), name, hypervisor, VmRecord.Stage.READY,
                new VmSize(2, 4096, 64), Path.of("win.iso"), "en-US", 5900, 40001, 40002, 40003, GuestOs.WINDOWS);
    }

    private CheckBox withStudio() {
        return (CheckBox) power.node().getChildren().get(1);
    }

    private CheckBox whenIdle() {
        return (CheckBox) idleRow().getFirst();
    }

    @SuppressWarnings("unchecked")
    private Spinner<Integer> minutes() {
        return (Spinner<Integer>) idleRow().get(1);
    }

    private List<Node> idleRow() {
        return ((Parent) power.node().getChildren().get(2)).getChildrenUnmodifiable();
    }
}
