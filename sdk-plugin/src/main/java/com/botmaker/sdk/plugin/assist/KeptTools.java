// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.assist.AgentContext;
import com.botmaker.plugin.api.assist.AgentReply;
import com.botmaker.sdk.plugin.emulator.KeptAccounts;
import com.botmaker.sdk.plugin.emulator.KeptRow;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.shared.emulator.reference.KeptDevices.Made;
import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.ReferenceBoot;
import com.botmaker.shared.emulator.reference.ReferenceBuild;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.emulator.reference.ReferenceDevice.Gpu;
import com.botmaker.shared.emulator.reference.ReferenceDevices;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.ToIntFunction;

/**
 * Setup's {@code kept_devices} and {@code new_kept_device} (2026-12-08, spec {@code 2026-12-08-kept-devices-design.md}
 * § MCP): the kept devices of this PC listed as the Reference devices tab shows them, and one made in the background.
 * Deleting one stays the user's click.
 */
final class KeptTools {

    /** The make under way, and its last step: one at a time from the setup tool. */
    private static final AtomicReference<String> MAKING = new AtomicReference<>();
    /** How the last make from the setup tool ended, when it made nothing. */
    private static final AtomicReference<String> LAST = new AtomicReference<>();

    private KeptTools() {}

    /** The {@code kept_devices} answer. */
    static AgentReply list(AgentContext context) {
        String making = MAKING.get();
        String last = LAST.get();
        return AgentReply.text(listed(KeptRow.read(context.services()))
                + (making == null ? "" : "\nBeing made: " + making)
                + (making != null || last == null ? "" : "\nThe last make: " + last));
    }

    /** Each reference device with kept devices, its rows under it; no address unmasked. */
    static String listed(Map<ReferenceDevice, List<KeptRow>> rows) {
        if (rows.isEmpty()) {
            return "No kept device on this PC. new_kept_device makes one of a built reference device.";
        }
        List<String> out = new ArrayList<>();
        rows.forEach((recipe, kept) -> {
            out.add(recipe.displayName() + " (" + recipe.avdName() + "):");
            for (KeptRow row : kept) {
                out.add("  " + row.name() + " (" + row.device().avd() + ") — Google " + row.googleSaid() + "; games "
                        + (row.games().isEmpty() ? "—" : String.join(", ", row.games())) + "; " + row.disk() + "; "
                        + row.state());
            }
        });
        return String.join("\n", out);
    }

    /** The {@code new_kept_device} answer: refused with why, else the make started in the background. */
    static AgentReply make(String reference, AgentContext context) {
        StudioServices services = context.services();
        return make(reference, ReferenceBuild::isBuilt, ReferenceBoot::running, recipe -> {
            Optional<KeptAccounts.Guest> guest;
            try {
                guest = KeptAccounts.Guest.of(services, recipe);
            } catch (RuntimeException unread) {
                guest = Optional.empty();
            }
            Optional<KeptAccounts.Guest> forBot = guest;
            return say -> KeptAccounts.make(services, recipe, forBot, say);
        });
    }

    /** A make of a recipe, given what to say each step to. */
    interface Maker {
        Made make(Consumer<String> say);
    }

    static AgentReply make(String reference, Predicate<ReferenceDevice> built, ToIntFunction<ReferenceDevice> running,
                           Function<ReferenceDevice, Maker> maker) {
        Optional<ReferenceDevice> named = named(reference);
        if (named.isEmpty()) {
            return AgentReply.refused("No reference device \"" + reference + "\": one of " + String.join(", ",
                    all().stream().map(ReferenceDevice::displayName).toList()) + ".");
        }
        ReferenceDevice recipe = named.get();
        if (!built.test(recipe)) {
            return AgentReply.refused(recipe.displayName() + " is not built on this PC: a kept device is a copy of the"
                    + " built device. A bot's first run on it builds it, or the Reference devices tab's Build….");
        }
        if (running.applyAsInt(recipe) > 0) {
            return AgentReply.refused("Copies of " + recipe.displayName() + " run: its disks must be at rest while it"
                    + " is copied. Try again once no run plays on it.");
        }
        if (!MAKING.compareAndSet(null, recipe.displayName() + ": starting")) {
            return AgentReply.refused("A kept device is being made already (" + MAKING.get() + "); kept_devices"
                    + " shows it once made.");
        }
        Maker make = maker.apply(recipe);
        Thread thread = new Thread(() -> {
            try {
                LAST.set(null);
                Made made = make.make(step -> MAKING.set(recipe.displayName() + ": " + step));
                if (made instanceof Made.Refused refused) {
                    LAST.set("no kept device of " + recipe.displayName() + " was made: " + refused.why());
                }
            } catch (RuntimeException failed) {
                LAST.set("no kept device of " + recipe.displayName() + " was made: " + failed.getMessage());
            } finally {
                MAKING.set(null);
            }
        }, "kept-make-mcp");
        thread.setDaemon(true);
        thread.start();
        return AgentReply.text("Making a kept device of " + recipe.displayName() + " in the background; kept_devices"
                + " says how it goes and lists it once made.");
    }

    /**
     * Setup's {@code reference_copies} (2026-12-15): how many read-only copies of each reference device may run at
     * once, as the Reference devices tab's Copies at once keeps it; {@code copies} null only says the count.
     */
    static AgentReply copies(Integer copies, AgentContext context) {
        StudioServices services = context.services();
        return copies(copies, () -> HostConfig.referencePc(services),
                settings -> HostConfig.changeReferencePc(services, "Copies at once", settings));
    }

    static AgentReply copies(Integer copies, Supplier<Optional<PcSettings>> read,
                             Function<PcSettings, Optional<String>> write) {
        Optional<PcSettings> kept = read.get();
        if (kept.isEmpty()) return AgentReply.refused("This PC's reference device settings could not be read.");
        PcSettings now = kept.get();
        if (copies == null) {
            return AgentReply.text(now.copies() + " cop" + (now.copies() == 1 ? "y" : "ies") + " of each reference"
                    + " device may run at once, the device itself and \"(2)\" up to \"(" + now.copies() + ")\"; at"
                    + " most " + PcSettings.MAX_COPIES + ".");
        }
        if (copies < 1 || copies > PcSettings.MAX_COPIES) {
            return AgentReply.refused("Copies at once is 1 to " + PcSettings.MAX_COPIES + ", not " + copies + ".");
        }
        if (copies == now.copies()) return AgentReply.text("Copies at once is " + copies + " already.");
        Optional<String> refused = write.apply(new PcSettings(now.ramMb(), now.cores(), now.scale(), now.sound(),
                copies));
        return refused.map(why -> AgentReply.refused("Copies at once was not kept: " + why))
                .orElseGet(() -> AgentReply.text("Copies at once is " + copies + " now (was " + now.copies()
                        + "): runs at once are dealt up to " + copies + " places of each reference device."));
    }

    /** The recipe a person or an agent typed: its shown name ({@code android-34 v1 fast}) or its AVD's. */
    static Optional<ReferenceDevice> named(String typed) {
        if (typed == null || typed.isBlank()) return Optional.empty();
        String plain = typed.strip().toLowerCase(Locale.ROOT);
        return all().stream().filter(recipe -> recipe.displayName().toLowerCase(Locale.ROOT).equals(plain)
                || recipe.avdName().toLowerCase(Locale.ROOT).equals(plain)).findFirst();
    }

    private static List<ReferenceDevice> all() {
        List<ReferenceDevice> out = new ArrayList<>();
        for (ReferenceDevices version : ReferenceDevices.values()) {
            if (version == ReferenceDevices.UNKNOWN) continue;
            for (Gpu gpu : List.of(Gpu.SOFTWARE, Gpu.HOST)) out.add(version.recipe().drawnBy(gpu));
        }
        return out;
    }
}
