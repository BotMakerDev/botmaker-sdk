// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.screens;

import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.internal.bot.BotConstants;

import java.util.Objects;
import java.util.Optional;

/**
 * Which part of a screen something is: a field of its own ({@code Screens.HOME.shop}), or a field of one of the groups
 * it has ({@code Groups.NAV_BAR.home}), which every screen with the group shows. Typed, so nothing ever reads a key's
 * text back (2026-12-07, the user's call).
 */
public sealed interface PartKey {

    /** The field's name in the class declaring it: the screen's, or the group's. */
    String field();

    /** The group constant the part is of; empty for a screen's own. */
    Optional<String> group();

    /**
     * The part as an editor names it from the screen {@code screen}: {@code BotConstants.input("HOME", "shop")} for its
     * own, {@code BotConstants.input("NAV_BAR", "home")} for a group's, whatever screen shows it.
     */
    Button reference(String screen);

    /** A field {@code field} of the screen's own. */
    static Own own(String field) {
        return new Own(field);
    }

    /** The field {@code field} of the group {@code group}. */
    static OfGroup of(String group, String field) {
        return new OfGroup(group, field);
    }

    /** A screen's own field. */
    record Own(String field) implements PartKey {
        public Own {
            Objects.requireNonNull(field, "field");
        }

        @Override
        public Optional<String> group() {
            return Optional.empty();
        }

        @Override
        public Button reference(String screen) {
            return BotConstants.input(screen, field);
        }

        @Override
        public String toString() {
            return field;
        }
    }

    /** The field {@code field} of the group {@code constant}, as a screen with that group shows it. */
    record OfGroup(String constant, String field) implements PartKey {
        public OfGroup {
            Objects.requireNonNull(constant, "constant");
            Objects.requireNonNull(field, "field");
        }

        @Override
        public Optional<String> group() {
            return Optional.of(constant);
        }

        @Override
        public Button reference(String screen) {
            return BotConstants.input(constant, field);
        }

        /** The name it has in the bot's Java and in what the tools say: {@code NAV_BAR.home}. */
        @Override
        public String toString() {
            return constant + "." + field;
        }
    }
}
