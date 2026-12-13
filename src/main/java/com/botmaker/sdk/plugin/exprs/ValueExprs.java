// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.exprs;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.bot.GameVersion;
import com.botmaker.sdk.api.bot.GameVm;
import com.botmaker.sdk.api.bot.LaunchChoice;
import com.botmaker.sdk.api.bot.Launcher;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.signin.Account;
import com.botmaker.sdk.api.signin.GoogleAccount;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.PictureTag;
import com.botmaker.sdk.internal.capture.AutomaticSource;
import com.botmaker.sdk.internal.capture.Desktop;
import com.botmaker.sdk.internal.capture.Monitor;
import com.botmaker.sdk.internal.capture.NamedWindow;
import com.botmaker.sdk.internal.capture.RegionSource;
import com.botmaker.sdk.internal.emulator.EmulatorSource;

import java.util.List;

/**
 * A value an editor or a tool picks whole, as the factory calls that build it: what it writes through {@code
 * ValueContext.set(Expr)}, since the host writes no object of a type built by calls (plan {@code
 * 2026-12-13-plugin-expressions.md} phase 8, the user's call: each value's calls said here, not guessed by the host).
 */
public final class ValueExprs {

    /** {@code source.region(x, y, w, h)}: the one {@code region} a reference names, the others being ambiguous. */
    private static final Ref.Of5<CaptureSource, Integer, Integer, Integer, Integer, CaptureSource> REGION =
            CaptureSource::region;

    private ValueExprs() {}

    /**
     * {@code GameVersion.of("com.game", 12, "1.2")}, then {@code .upTo(…)} and {@code .upToName(…)} for a range and
     * {@code .signedBy(…)} for a pinned signer.
     */
    public static Expr<GameVersion> gameVersion(GameVersion version) {
        Expr<GameVersion> made = Expr.call(GameVersion::of, Expr.of(version.packageName()), Expr.of(version.code()),
                Expr.of(version.name()));
        if (version.isRange()) {
            made = made.add(GameVersion::upTo, Expr.of(version.upTo()));
            if (!version.upToName().isEmpty()) made = made.add(GameVersion::upToName, Expr.of(version.upToName()));
        }
        if (!version.signedBy().isEmpty()) made = made.add(GameVersion::signedBy, Expr.of(version.signedBy()));
        return made;
    }

    /** {@code new DigitSet("digits/gold")}, then {@code .in(new Size(…))} when cut from another frame. */
    public static Expr<DigitSet> digitSet(DigitSet set) {
        Expr<DigitSet> made = Expr.call(DigitSet::new, Expr.of(set.folder()));
        if (set.frame() == null) return made;
        Size frame = set.frame();
        return made.add(DigitSet::in, Expr.call(Size::new, Expr.of(frame.width()), Expr.of(frame.height())));
    }

    /** {@link #gameVersion} of each, as a list. */
    public static Expr<List<GameVersion>> gameVersions(List<GameVersion> versions) {
        return Expr.list(versions.stream().map(ValueExprs::gameVersion).toList());
    }

    /** {@code Place.android("Pixel")}, {@code Place.desktop()}, {@code Place.privateDisplay(2)} or {@code Place.vm(…)}. */
    public static Expr<Place> place(Place place) {
        return switch (place.kind()) {
            case DESKTOP -> Expr.call(Place::desktop);
            case PRIVATE_DISPLAY -> Expr.call(Place::privateDisplay, Expr.of(place.display()));
            case VM -> Expr.call(Place::vm, Expr.of(place.name()));
            case ANDROID, UNKNOWN -> Expr.call(Place::android, Expr.of(place.name()));
        };
    }

    /**
     * {@code Account.of("emu-app:com.game", "main")}, or {@code Account.google(…)}, {@code .facebook(…)}, {@code
     * .mail(…)}; then {@code .signsInWith(…)}, {@code .playsAt(…)} and {@code .note(…)} when it has them.
     */
    public static Expr<Account> account(Account account) {
        Expr<Account> made = switch (account.kind()) {
            case GOOGLE -> Expr.call(Account::google, Expr.of(account.login()));
            case FACEBOOK -> Expr.call(Account::facebook, Expr.of(account.login()));
            case MAIL -> Expr.call(Account::mail, Expr.of(account.login()));
            case LAUNCH_TARGET, UNKNOWN -> account.isNone() ? Expr.call(Account::none)
                    : Expr.call(Account::of, Expr.of(account.target()), Expr.of(account.login()));
        };
        if (account.signsInWith().isPresent()) {
            made = made.add(Account::signsInWith, account(account.signsInWith().get()));
        }
        if (account.playsAt().isPresent()) made = made.add(Account::playsAt, place(account.playsAt().get()));
        return account.note().isEmpty() ? made : made.add(Account::note, Expr.of(account.note()));
    }

    /** {@code GoogleAccount.of("a@gmail.com")}, or {@code GoogleAccount.none()}. */
    public static Expr<GoogleAccount> googleAccount(GoogleAccount account) {
        return account.isNone() ? Expr.call(GoogleAccount::none)
                : Expr.call(GoogleAccount::of, Expr.of(account.login()));
    }

    /** {@code Launcher.of("steam:570")}. */
    public static Expr<Launcher> launcher(String spec) {
        return Expr.call(Launcher::of, Expr.of(spec));
    }

    /** {@code List.of(Launcher.of(…), …)}, in order. */
    public static Expr<List<Launcher>> launchers(List<String> specs) {
        return Expr.list(specs.stream().map(ValueExprs::launcher).toList());
    }

    /** {@code LaunchChoice.of("steam:570")}; {@code ""} picks none. */
    public static Expr<LaunchChoice> launchChoice(String spec) {
        return Expr.call(LaunchChoice::of, Expr.of(spec));
    }

    /** {@code GameVm.of("win11")}; {@code ""} names none. */
    public static Expr<GameVm> gameVm(String name) {
        return Expr.call(GameVm::of, Expr.of(name));
    }

    /** {@code Words.of("Play")}. */
    public static Expr<Words> words(String text) {
        return Expr.call(Words::of, Expr.of(text));
    }

    /** {@code PictureTag.named("menu")}. */
    public static Expr<PictureTag> pictureTag(String name) {
        return Expr.call(PictureTag::named, Expr.of(name));
    }

    /**
     * {@code CaptureSource.emulator("Pixel")}, {@code .window(class, title)}, {@code .monitor(1)}, {@code .desktop()},
     * {@code .automatic()}, a region of one {@code source.region(x, y, w, h)}.
     *
     * @throws IllegalArgumentException for a source no factory builds (the run's current one)
     */
    public static Expr<CaptureSource> captureSource(CaptureSource source) {
        return switch (source) {
            case EmulatorSource emulator -> Expr.call(CaptureSource::emulator, Expr.of(emulator.instanceName()));
            case NamedWindow window -> Expr.call(CaptureSource::window, Expr.of(window.windowClass()),
                    Expr.of(window.title()));
            case Monitor monitor -> Expr.call(CaptureSource::monitor, Expr.of(monitor.index()));
            case Desktop ignored -> Expr.call(CaptureSource::desktop);
            case AutomaticSource ignored -> Expr.call(CaptureSource::automatic);
            case RegionSource region -> captureSource(region.parent()).add(REGION, Expr.of(region.sub().x()),
                    Expr.of(region.sub().y()), Expr.of(region.sub().width()), Expr.of(region.sub().height()));
            default -> throw new IllegalArgumentException("No factory builds the capture source " + source + ".");
        };
    }
}
