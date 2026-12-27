// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import com.botmaker.bot.keys.RunIdentity;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.internal.emulator.EmulatorSource;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.util.Optional;

/**
 * Whose records a run keeps ({@link DoneRecords}): the account it plays as and the game it launches, so two accounts,
 * on one instance or two, never read each other's dailies, and an account's follow it to another instance (2026-12-27,
 * the user's call). A run that is told no account keeps them for the emulator instance it plays on (2026-11-15). One
 * reading, the run's and the Goals tab's, so both find the same rows.
 *
 * @param account  whose they are, as {@link #account} writes it; {@code ""} for a run told no account
 * @param instance the emulator instance played on; {@code ""} off an emulator
 * @param game     the game ({@link #game})
 */
public record DoneKey(String account, String instance, String game) {

    /** What an account's rows start with: no instance's name does, a host's name and an engine's index. */
    private static final String ACCOUNT = "account:";

    public DoneKey {
        account = account == null ? "" : account.strip();
        instance = instance == null ? "" : instance.strip();
        game = game == null ? "" : game.strip();
    }

    /** The account whose host code is {@code code} (bot-api {@code RunIdentity}); {@code ""} for none. */
    public static String account(Optional<String> code) {
        return code.map(ACCOUNT::concat).orElse("");
    }

    /** Whose rows these are: the account's, else the instance's. */
    String whose() {
        return account.isEmpty() ? instance : account;
    }

    /** The instance {@code capture} reads, by name; {@code ""} when it reads no emulator. */
    public static String instance(CaptureSource capture) {
        if (capture == null || !(capture.base() instanceof EmulatorSource emulator)) return "";
        return emulator.instanceName() == null ? "" : emulator.instanceName().strip();
    }

    /**
     * The game {@code spec} launches: an emulator app's package, whichever instance and page it names, else the spec as one
     * launcher is written ({@link InstalledGame#canonical}); {@code ""} for none.
     */
    public static String game(String spec) {
        if (spec == null || spec.isBlank()) return "";
        LaunchSpec parsed = LaunchSpec.parse(spec);
        if (parsed != null && parsed.kind() == LaunchKind.EMULATOR_APP && parsed.emulatorPackage() != null) {
            return LaunchKind.EMULATOR_APP.id() + ":" + parsed.emulatorPackage();
        }
        return InstalledGame.canonical(spec);
    }

    /** The running bot's: who it plays as, where it reads now, what it launches. */
    static DoneKey run() {
        return new DoneKey(account(RunIdentity.code()), instance(Source.current()), game(InstalledGame.launchTarget()));
    }
}
