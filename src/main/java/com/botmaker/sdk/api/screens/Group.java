// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

/**
 * A piece many screens show, a class nested in the bot's {@code Screens} with one constant, beside the screens: a nav
 * bar, a popup's frame and its close, a confirm dialog. Its fields are {@code public final} screen parts
 * ({@link Input}, {@link Mark}, {@link Readout}), one expression each, as a screen's are; a screen that shows it says
 * so in its setup, {@code .has(List.of(NAV_BAR))}.
 *
 * <pre>{@code
 * public static final class NavBar extends Group {
 *     public final Button home = Button.of(Pictures.NAV_HOME)
 *             .looks(List.of(Look.of(Pictures.NAV_HOME_SELECTED, State.SELECTED)));
 *     public final Button character = Button.of(Pictures.NAV_CHARACTER);
 *
 *     @Override
 *     public GroupSetup setup() {
 *         return GroupSetup.named("Nav bar");
 *     }
 * }
 *
 * public static final NavBar NAV_BAR = new NavBar();
 * }</pre>
 *
 * <p>Each screen that has it holds its parts too, under {@code NAV_BAR.character}; a body names them through the
 * constant, {@code Screens.NAV_BAR.character} (2026-12-07, spec {@code 2026-12-07-screen-groups-design.md}).
 */
public abstract class Group {

    protected Group() {}

    /** Everything about the group but its parts: {@code GroupSetup.named("Nav bar")…}. */
    public abstract GroupSetup setup();

    /** The group's class name, {@code NavBar}, as a run's trace line shows it. */
    @Override
    public String toString() {
        return getClass().getSimpleName();
    }
}
