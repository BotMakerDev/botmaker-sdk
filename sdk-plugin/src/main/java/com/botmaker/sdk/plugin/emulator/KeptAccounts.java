// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.emulator;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.plugin.emulator.host.HostBook;
import com.botmaker.sdk.plugin.emulator.host.HostConfig;
import com.botmaker.sdk.plugin.pictures.ScreenSize;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.shared.emulator.config.AccountRecord;
import com.botmaker.shared.emulator.reference.KeptDevice;
import com.botmaker.shared.emulator.reference.KeptDevices;
import com.botmaker.shared.emulator.reference.KeptDevices.Made;
import com.botmaker.shared.emulator.reference.PcSettings;
import com.botmaker.shared.emulator.reference.ReferenceDevice;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * The accounts of kept devices (2026-12-08, spec {@code 2026-12-08-kept-devices-design.md} § Places, pools and the
 * account book): a guest save lives on one device, so a kept device made for a state-keeping bot with no account yet
 * gets a guest account of the bot's game, which plays there and signs in with nothing.
 */
public final class KeptAccounts {

    private KeptAccounts() {}

    /** The references a kept device is being made of, by AVD name: one make each, whoever asked (2026-12-08). */
    private static final Set<String> MAKING = ConcurrentHashMap.newKeySet();

    /**
     * The guest account of {@code game}, launched by {@code launchTarget}, on {@code device}:
     * {@code "Sword x Staff on kept 1 (android-34 v1 fast)"}, playing at the device. Each reference numbers its own
     * kept devices, so the name says which.
     */
    public static Account guestFor(KeptDevice device, String launchTarget, String game) {
        String of = device.recipe().map(ReferenceDevice::displayName).orElse(device.referenceAvd());
        return Account.of(launchTarget, game.strip() + " on " + device.shownName() + " (" + of + ")")
                .playsAt(Place.android(device.avd()));
    }

    /** Whether a kept device of {@code recipe} is being made now, from the tab or the setup tool. */
    public static boolean making(ReferenceDevice recipe) {
        return MAKING.contains(recipe.avdName());
    }

    /**
     * The open bot's guest to add on a kept device made of {@code recipe}: its Android game's launch target, naming no
     * instance, and its name; empty when the bot keeps no state on the device or plays on another reference.
     *
     * @param target the launch target, {@code emu-app:com.game}
     * @param game   the bot's name, its project folder's
     */
    public record Guest(String target, String game) {

        /** The open bot's guest on {@code recipe}; read on the thread that may read its values. */
        public static Optional<Guest> of(StudioServices services, ReferenceDevice recipe) {
            if (!SdkPools.keepsState(services) || !ScreenSize.playsOn(services).map(recipe::equals).orElse(false)) {
                return Optional.empty();
            }
            LaunchSpec spec = LaunchTargetValue.spec(services);
            if (spec == null || spec.kind() != LaunchKind.EMULATOR_APP) return Optional.empty();
            Path folder = services.projectDir().getFileName();
            return Optional.of(new Guest(spec.withoutInstance().spec(), folder == null ? "The bot" : folder.toString()));
        }

        /** This guest on {@code device}, as the account book keeps it. */
        AccountRecord on(KeptDevice device) {
            Account guest = guestFor(device, target, game);
            return AccountRecord.ofLaunchTarget(target, guest.login(), "")
                    .withPlaysAt(Place.android(device.avd()).toString());
        }
    }

    /**
     * Makes a kept device of {@code recipe} with this PC's settings, saying each step to {@code say}, and, when made,
     * adds {@code guest} to the account book playing on it. Refused while another make of {@code recipe} is under way.
     * It copies a device, so never on a UI thread.
     */
    public static Made make(StudioServices services, ReferenceDevice recipe, Optional<Guest> guest,
                            Consumer<String> say) {
        if (!MAKING.add(recipe.avdName())) {
            return new Made.Refused("A kept device of " + recipe.displayName() + " is being made already");
        }
        try {
            PcSettings pc = HostConfig.referencePc(services).orElse(PcSettings.defaults());
            Made made = KeptDevices.make(recipe, pc, say);
            if (made instanceof Made.Done done && guest.isPresent()) addGuest(services, guest.get(), done.device(), say);
            return made;
        } finally {
            MAKING.remove(recipe.avdName());
        }
    }

    private static void addGuest(StudioServices services, Guest guest, KeptDevice device, Consumer<String> say) {
        AccountRecord account = guest.on(device);
        try {
            HostBook book = HostConfig.accounts(services);
            if (book.kept().stream().anyMatch(kept -> kept.key().equals(account.key()))) {
                say.accept(account.name() + " was not added: the account book has an account of that name already");
                return;
            }
            book.add(account);
            say.accept("The account book has " + account.name() + ", a guest account that plays on "
                    + device.shownName());
        } catch (IOException failed) {
            say.accept(account.name() + " was not added to the account book: " + failed.getMessage());
        }
    }
}
