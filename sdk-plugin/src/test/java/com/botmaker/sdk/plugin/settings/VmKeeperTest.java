// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.settings;

import com.botmaker.shared.vm.GuestOs;
import com.botmaker.shared.vm.Hypervisor;
import com.botmaker.shared.vm.VmRecord;
import com.botmaker.shared.vm.VmSize;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What the keeper does with the watcher of a VM it finds stopped, or can't tell anything of. */
class VmKeeperTest {

    @Test
    void theWatcherOfAVmGoesOnceItStoppedAndStaysWhileNobodyCanTell(@TempDir Path folder) throws IOException {
        Path watch = Files.writeString(folder.resolve("studio-watch.properties"), "port=1");
        VmKeeper.keep(vm(folder, Hypervisor.UNKNOWN, 0));
        assertTrue(Files.exists(watch), "unknown is not stopped");
        int closed;
        try (ServerSocket s = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            closed = s.getLocalPort();
        }
        VmKeeper.keep(vm(folder, Hypervisor.QEMU, closed));
        assertFalse(Files.exists(watch));
    }

    private static VmRecord vm(Path folder, Hypervisor hypervisor, int qmpPort) {
        return new VmRecord(folder, "g", hypervisor, VmRecord.Stage.READY, new VmSize(2, 4096, 64), Path.of("win.iso"),
                "en-US", 5900, qmpPort, 40002, 40003, GuestOs.WINDOWS);
    }
}
