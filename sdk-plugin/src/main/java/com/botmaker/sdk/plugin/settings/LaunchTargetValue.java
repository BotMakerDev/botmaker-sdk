// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.settings;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.run.RunProperty;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.toolkit.ManagedHandle;
import com.botmaker.sdk.api.bot.ReferenceVersion;
import com.botmaker.sdk.internal.emulator.BotReference;
import com.botmaker.shared.emulator.EmulatorInstance;
import com.botmaker.shared.emulator.EmulatorInstances;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.config.InstalledGame;
import com.botmaker.sdk.plugin.params.LaunchTargets;
import com.botmaker.sdk.plugin.params.ParamSlot;
import com.botmaker.sdk.plugin.screen.CaptureValue;
import com.botmaker.sdk.plugin.exprs.ValueExprs;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The games the bot supports — its {@code launchTargets} parameter ({@link SdkValues#LAUNCH_TARGETS}) in
 * {@code Sdk.java}, preferred first, which its author lists — and the one this computer launches: the runner's pick
 * ({@link SdkValues#LAUNCH_TARGET}) when it is one of them, else the first its system can launch.
 *
 * <p>The bot's Java, not this computer's: a game is the same game whichever system runs it, and its author lists
 * every launcher it works from (Steam, Heroic, an emulator app). Which of them a computer can use is deduced from its
 * system ({@code LaunchSpec.runsOn}), so nothing about a platform is written. A {@code -Dbotmaker.launch.target}
 * given to a bot started by hand still wins at run time — and so does the run property a computer kept before
 * (until 2026-10-12), which Studio passes as that {@code -D}: {@link #current} says so, and the first write clears it.
 *
 * <p>The list never holds one launcher twice, however it was spelled: every write collapses copies (2026-10-19,
 * a list that had grown a copy per pick).
 *
 * <p>Beside {@link SettingsValue} rather than in {@code launch}: the emulator picker writes it and the
 * launch button reads it, and neither package may name the other.
 */
public final class LaunchTargetValue {

    /** What a computer launched before the bot's Java said it: passed to every run as -D, so it still wins. */
    private static final RunProperty<String> OLD_RUN_PROPERTY = LaunchTargets.oldRunProperty();

    private LaunchTargetValue() {}

    /** {@link LaunchTargets#all}. */
    public static List<String> all(StudioServices services) {
        return LaunchTargets.all(services);
    }

    /** {@link LaunchTargets#chosen}. */
    public static String chosen(StudioServices services) {
        return LaunchTargets.chosen(services);
    }

    /** {@link LaunchTargets#current}. */
    public static String current(StudioServices services) {
        return LaunchTargets.current(services);
    }

    /** {@link LaunchTargets#played}. */
    public static String played(StudioServices services) {
        return LaunchTargets.played(services);
    }

    /** {@link LaunchTargets#spec}. */
    public static LaunchSpec spec(StudioServices services) {
        return LaunchTargets.spec(services);
    }

    /**
     * The author's pick: makes {@code spec} the bot's preferred launcher — first in its list, held once — or, for
     * {@code null}, takes the one this computer launches out of the list. A runner's pick of another launcher is
     * dropped, so this computer launches what was just picked. A bot lacking the parameter has it written first.
     * Either way the run property a computer kept before is cleared. An emulator or phone app is written naming no
     * instance (2026-11-27): the instance it was picked on becomes the bot's {@code place()} on this computer, where a
     * run alone plays, and capture follows its device ({@link CaptureValue#follow}).
     *
     * @return empty when written, else why nothing was
     */
    public static Optional<String> set(StudioServices services, String spec) {
        if (spec == null || spec.isBlank()) return remove(services, current(services));
        LaunchSpec parsed = LaunchSpec.parse(spec);
        String instance = parsed == null || parsed.kind() != LaunchKind.EMULATOR_APP ? null : parsed.emulatorInstance();
        // The place first: refused, the list keeps the target as it was, instance and all.
        Optional<String> refused = instance == null ? Optional.empty() : placeOn(services, instance);
        if (refused.isEmpty()) refused = write(services, bare(spec), true);
        // An Android app is mapped on a reference device: a bot naming none yet names the newest (2026-12-06). One picked
        // on a phone is mapped there, at the phone's own size.
        if (refused.isEmpty() && parsed != null && parsed.kind() == LaunchKind.EMULATOR_APP && !onPhone(instance)) {
            refused = seedReference(services);
        }
        if (refused.isEmpty()) CaptureValue.follow(services, played(services));
        return refused;
    }

    private static boolean onPhone(String instance) {
        return instance != null && EmulatorInstances.forApp(instance).filter(EmulatorInstance::phone).isPresent();
    }

    /**
     * Names the newest version offered ({@link BotReference#newest}, never a deprecated one) in
     * {@code Sdk.referenceDevice()} when the bot names none yet: an Android launch target was given it (2026-12-06). A
     * bot naming one, or whose method is written by hand, keeps it; with no version offered, nothing is written.
     *
     * @return the host's sentence when it was not written
     */
    static Optional<String> seedReference(StudioServices services) {
        ManagedHandle<ReferenceVersion> reference = ManagedHandle.of(SdkValues.REFERENCE_DEVICE);
        if (reference.read(services).filter(named -> named != ReferenceVersion.NONE).isPresent()) return Optional.empty();
        if (reference.open(services).filter(ctx -> !reference.readable(ctx)).isPresent()) return Optional.empty();
        ReferenceVersion newest = BotReference.newest();
        if (newest == ReferenceVersion.UNKNOWN) return Optional.empty();
        return reference.write(services, newest);
    }

    /** Makes {@code instance} the bot's {@code place()}, written first when the bot lacks it; kept when it is already. */
    public static Optional<String> placeOn(StudioServices services, String instance) {
        Place place = Place.android(instance);
        if (LaunchTargets.placeInstance(services).filter(instance::equals).isPresent()) return Optional.empty();
        ParamSlot.Opened opened = ParamSlot.openOrCreate(services, SdkValues.PLACE, "Sdk.place");
        return opened.ctx().isEmpty() ? Optional.of(opened.refused())
                : opened.ctx().get().set(ValueExprs.place(place));
    }

    /**
     * The author's removal: takes every copy of {@code spec} out of the bot's list, and the runner's pick when it
     * named it. Nothing to remove writes nothing, and a bot lacking the list is not given one.
     *
     * @return empty when written or nothing was there, else why nothing was
     */
    public static Optional<String> remove(StudioServices services, String spec) {
        if (spec == null || spec.isBlank()) return Optional.empty();
        return write(services, InstalledGame.canonical(spec), false);
    }

    /**
     * The bot's list with {@code spec} first ({@code adding}) or gone, written collapsed when that changes it; then the
     * runner's pick is cleared when it names another launcher than the one just added, or the one just removed.
     */
    private static Optional<String> write(StudioServices services, String spec, boolean adding) {
        // A removal from a bot that lists nothing writes no list: there is nothing to take out.
        Optional<ValueContext> list;
        if (adding) {
            ParamSlot.Opened opened = ParamSlot.openOrCreate(services, SdkValues.LAUNCH_TARGETS, "Sdk.launchTargets");
            if (opened.ctx().isEmpty()) return Optional.of(opened.refused());
            list = opened.ctx();
        } else {
            list = ParamSlot.open(services, SdkValues.LAUNCH_TARGETS);
        }
        if (services.runs().get(OLD_RUN_PROPERTY).isPresent()) services.runs().set(OLD_RUN_PROPERTY, null);
        List<String> was = all(services);
        List<String> next = next(was, spec, adding);
        if (list.isPresent() && !next.equals(was)) {
            Optional<String> refused = list.get().set(ValueExprs.launchers(next));
            if (refused.isPresent()) return refused;
        }
        if (!staleChoice(chosen(services), spec, adding)) return Optional.empty();
        return ParamSlot.open(services, SdkValues.LAUNCH_TARGET)
                .flatMap(choice -> choice.set(ValueExprs.launchChoice("")));
    }

    /**
     * Each launcher spelled again by {@code respell}, in its place, and the runner's pick with it: an emulator instance
     * renamed. A bot whose list and pick do not change is not written.
     *
     * @return empty when written or nothing changed, else why nothing was
     */
    public static Optional<String> respell(StudioServices services, UnaryOperator<String> respell) {
        List<String> was = all(services);
        List<String> next = collapsed(was.stream().map(respell).toList());
        if (!next.equals(was)) {
            Optional<ValueContext> list = ParamSlot.open(services, SdkValues.LAUNCH_TARGETS);
            if (list.isEmpty()) return Optional.of("Its launch targets could not be opened.");
            Optional<String> refused = list.get().set(ValueExprs.launchers(next));
            if (refused.isPresent()) return refused;
        }
        String chosen = chosen(services);
        String now = chosen.isEmpty() ? chosen : InstalledGame.canonical(respell.apply(chosen));
        if (now.equals(InstalledGame.canonical(chosen))) return Optional.empty();
        return ParamSlot.open(services, SdkValues.LAUNCH_TARGET)
                .flatMap(choice -> choice.set(ValueExprs.launchChoice(now)));
    }

    /** The bot's list {@code was} with canonical {@code spec} first ({@code adding}) or gone, collapsed. Pure. */
    static List<String> next(List<String> was, String spec, boolean adding) {
        List<String> next = new ArrayList<>(was);
        // An emulator app an older bot wrote on an instance is the same launcher as the app naming none.
        next.removeIf(each -> bare(each).equals(bare(spec)));
        if (adding) next.addFirst(spec);
        return collapsed(next);
    }

    /**
     * Whether the runner's pick {@code chosen} goes once canonical {@code spec} is added — it names another, which
     * would hide what the author just picked — or removed — it names {@code spec}. Pure.
     */
    static boolean staleChoice(String chosen, String spec, boolean adding) {
        String picked = bare(chosen);
        return adding ? !picked.isEmpty() && !picked.equals(bare(spec)) : picked.equals(bare(spec));
    }

    /** {@code spec} as {@link InstalledGame#canonical} writes it, an emulator app naming no instance. Pure. */
    static String bare(String spec) {
        LaunchSpec parsed = spec == null ? null : LaunchSpec.parse(spec);
        return parsed == null ? InstalledGame.canonical(spec) : parsed.withoutInstance().spec();
    }

    /** {@code specs} with every launcher once, in its first place, as {@link InstalledGame#canonical} writes it. */
    static List<String> collapsed(List<String> specs) {
        Set<String> seen = new LinkedHashSet<>();
        for (String each : specs) {
            String one = InstalledGame.canonical(each);
            if (!one.isEmpty()) seen.add(one);
        }
        return List.copyOf(seen);
    }
}
