// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.launch;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.plugin.settings.LaunchTargetValue;
import com.botmaker.shared.launch.LaunchKind;
import com.botmaker.shared.launch.LaunchSpec;

import java.util.Optional;

/**
 * What the toolbar's game button says and shows: the name and cover of what this computer launches for the open
 * bot, or an invitation to pick one.
 *
 * <p>A toolbar label is a supplier with no arguments, called on the JavaFX thread at every refresh, so it may
 * only read a field. The open project's services are that field: {@code SdkPlugin} hands them over when a
 * project is bound and takes them back when it closes. The name and cover come from {@link RecentTargets},
 * which the game dialog writes with every pick, so nothing here scans a library. Links no JavaFX: a headless
 * host builds the toolbar list too.
 */
public final class GameButton {

    private static final String GLYPH = "🎮 ";

    /** The open project's services, or {@code null} between projects. */
    private static volatile StudioServices services;

    private GameButton() {}

    /** The project {@code bound} is open now. */
    public static void bind(StudioServices bound) {
        services = bound;
        // The games' names from the last scan, read before the label is, so the button names a game the dialog
        // never picked (2026-10-25).
        GameCatalog.loadNames();
    }

    /** No project is open. */
    public static void unbind() {
        services = null;
    }

    /** The button's text: {@code 🎮 Hades II}, or {@code 🎮 Choose game} when nothing is picked. */
    public static String label() {
        StudioServices open = services;
        String spec = LaunchTargetValue.current(open);
        return GLYPH + (spec == null ? "Choose game" : nameOf(open, spec));
    }

    /** The button's picture: the current target's cover as a {@code file:} URI, or {@code null}. */
    public static String icon() {
        StudioServices open = services;
        return RecentTargets.find(open, LaunchTargetValue.current(open))
                .map(RecentTargets.Recent::artwork)
                .map(art -> art.toUri().toString())
                .orElse(null);
    }

    /**
     * What {@code spec} is and where it launches from — {@code Hades II · Steam game 1145350} — so two games of one
     * name, or one game in two launchers, read apart; the description alone when the name is no more than it.
     */
    public static String caption(StudioServices services, String spec) {
        String name = nameOf(services, spec);
        String describe = LaunchSpec.describe(spec);
        return name.equals(describe) || describe.contains(name) ? describe : name + " · " + describe;
    }

    /**
     * What {@code spec} is called: the name it was picked under, else the name the last game scan found for it, else
     * the spec's short label. A command line typed in is kept under its own words, which name nothing: it is called by
     * the file it runs, {@code g.exe} for {@code wine g.exe}, else by its program.
     */
    public static String nameOf(StudioServices services, String spec) {
        return RecentTargets.find(services, spec).map(RecentTargets.Recent::name)
                .filter(name -> !name.equals(LaunchSpec.describe(spec)) || command(spec).isEmpty())
                .or(() -> GameCatalog.nameOf(spec))
                .orElseGet(() -> command(spec).map(GameButton::program).orElseGet(() -> LaunchSpec.shortLabel(spec, null)));
    }

    private static String program(LaunchSpec command) {
        String file = command.runningToken();
        return file != null ? file : command.fileName();
    }

    /** {@code spec} when it is a command line, whose words are too long to name it by. */
    public static Optional<LaunchSpec> command(String spec) {
        return Optional.ofNullable(LaunchSpec.parse(spec)).filter(parsed -> parsed.kind() == LaunchKind.CLI);
    }
}
