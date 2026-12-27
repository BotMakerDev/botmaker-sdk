// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.ask.Ask;
import com.botmaker.bot.params.Params;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.plugin.api.meta.Migrate;
import com.botmaker.sdk.api.capture.Instance;
import com.botmaker.sdk.api.capture.Place;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Kind;
import com.botmaker.sdk.api.screens.Screen;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.text.Words;

import java.util.List;

/**
 * The SDK's own migration rules: one {@code @Migrate} method per {@code api} element this release keeps as
 * {@code @Deprecated(forRemoval = true)} and whose own body does not say what replaces it (an element whose body does,
 * such as {@code Scrolling.holding}, has no rule here, 2026-12-16), written the way a bot's author writes one (the method's name is the old
 * member's, its parameter types pick the overload, {@code @Migrate.Self} marks the receiver, the owner named by
 * {@code value}, never {@code name}). Studio reads them from the SDK's sources jar and rewrites a bot's uses; a
 * bot's own rule for the same element wins.
 *
 * <p>Removing or reshaping an {@code api} element takes two releases: the first deprecates it and adds its rule
 * here, which this build compiles against the element still present; the next deletes both together. An element
 * nothing replaces carries {@code @Migrate.Dropped} instead and has no rule here ({@code Setup}'s old marker
 * withers, {@code SignIn}'s). A method an input record overrides takes a rule of its own beside {@code Input}'s: a
 * call binds to the record's.
 *
 * <p>2026-11-22: the rules of 2026-11-01 (an input's traits named as their readers are, {@code OcrOptions}'
 * {@code withX(…)}), 2026-11-02 (a press's {@code LOCKED}, {@code FINISHED} and {@code BUSY}) and 2026-11-06
 * ({@code @GameState}) were deleted with their elements, two releases on.
 * 2026-12-27: the rules of 2026-11-28 (a strip, a tree and its nodes made a scrolling area) went with those types.
 */
final class Migrations {

    private Migrations() {}

    /** 2026-11-26: an instance a run played on is the Android place of that name ({@code Instance.named(x)}). */
    @SuppressWarnings("removal")
    @Migrate(value = Instance.class, kind = Migrate.Kind.TYPE)
    static Place instance(String name) {
        return Place.android(name);
    }

    /**
     * 2026-12-26: a popup is an overlay; {@code Setup}'s own words, {@code popup()} and the like, say so
     * themselves.
     */
    @SuppressWarnings("removal")
    @Migrate(value = Kind.Popup.class, kind = Migrate.Kind.TYPE)
    static Kind.Overlay popup() {
        return new Kind.Overlay();
    }

    /** 2026-12-26: a panel is an overlay, opened by its way in. */
    @SuppressWarnings("removal")
    @Migrate(value = Setup.class)
    static Setup panelOf(@Migrate.Self Setup self, Screen screen) {
        return self.overlay();
    }

    // 2026-11-30: typing left Button: a button that types is a text field, which reads the same chain.

    /** A button that types one of the bot's texts: the text field. */
    @SuppressWarnings("removal")
    @Migrate(value = Button.class)
    static TextField types(@Migrate.Self Button self, Words text) {
        return self.types(text);
    }

    /** A button typing what the body gives: the text field. */
    @SuppressWarnings("removal")
    @Migrate(value = Button.class)
    static TextField typed(@Migrate.Self Button self) {
        return self.typed();
    }

    /** A button typing a parameter's value: the text field. */
    @SuppressWarnings("removal")
    @Migrate(value = Button.class)
    static <G> TextField typesParameter(@Migrate.Self Button self, Params.Of<G, ?> parameter) {
        return self.typesParameter(parameter);
    }

    /** A button typing a secret: the text field. */
    @SuppressWarnings("removal")
    @Migrate(value = Button.class)
    static <G> TextField typesSecret(@Migrate.Self Button self, Params.Of<G, Secret> secret) {
        return self.typesSecret(secret);
    }

    /** A button pressing Enter after its text: the text field. */
    @SuppressWarnings("removal")
    @Migrate(value = Button.class)
    static TextField submitting(@Migrate.Self Button self) {
        return self.submitting();
    }

    /** A button emptied before its text: the text field. */
    @SuppressWarnings("removal")
    @Migrate(value = Button.class)
    static TextField clearing(@Migrate.Self Button self) {
        return self.clearing();
    }

    // 2026-12-18: asking the person running the bot is the plugin contract's, which plugins extend (spec
    // 2026-12-12-ask-once-choices-design.md): a value of its type, or one of its choices.

    /** A line of text: a {@code String} asked. */
    @SuppressWarnings("removal")
    @Migrate(value = com.botmaker.sdk.api.ask.Ask.class)
    static String text(String prompt) {
        return Ask.value(prompt, String.class);
    }

    /** A number: a {@code double} asked. */
    @SuppressWarnings("removal")
    @Migrate(value = com.botmaker.sdk.api.ask.Ask.class)
    static double number(String prompt) {
        return Ask.value(prompt, double.class);
    }

    /** A whole number: an {@code int} asked. */
    @SuppressWarnings("removal")
    @Migrate(value = com.botmaker.sdk.api.ask.Ask.class)
    static int whole(String prompt) {
        return Ask.value(prompt, int.class);
    }

    /** Yes or no: a {@code boolean} asked. */
    @SuppressWarnings("removal")
    @Migrate(value = com.botmaker.sdk.api.ask.Ask.class)
    static boolean yesNo(String prompt) {
        return Ask.value(prompt, boolean.class);
    }

    /** One of the options: one of the list's. */
    @SuppressWarnings("removal")
    @Migrate(value = com.botmaker.sdk.api.ask.Ask.class)
    static String choice(String prompt, String... options) {
        return Ask.one(prompt, List.of(options));
    }
}
