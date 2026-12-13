// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.bot.params.Params;
import com.botmaker.bot.secrets.Secret;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * A field the bot types into: found as a {@link Button} is, clicked, then its text typed (2026-11-30, the user's call:
 * typing leaves {@code Button}). Its text comes from one place, as {@link Typing} says: one of the bot's {@code Texts}
 * ({@code .types(Texts.GUILD)}), the text a body gives ({@link #typed()}), a parameter's value as this run reads it
 * ({@link #typesParameter}), or a {@link Secret} a parameter names, which BotMaker types and the run never holds
 * ({@link #typesSecret}). With no value dealt, such a field is not pressed.
 *
 * <p>It holds no value itself: a secret or a parameter is named by its method, never read here.
 *
 * @param by      how it is found, as a button's is
 * @param typing  what it types once clicked; never null
 * @param traits  what it says besides how it acts; {@link Traits#NONE} when null
 * @param repeats whether the screen shows it more than once
 * @param place   where it sits from something else the screen shows; null when anywhere
 */
public record TextField(Finder by, Typing typing, Traits traits, boolean repeats, Place place) implements Input {

    public TextField {
        if (by == null) throw new IllegalArgumentException("A text field needs the way it is found");
        typing = typing == null ? new Typing(null, false, false) : typing;
        traits = traits == null ? Traits.NONE : traits;
    }

    /** A field found by {@code picture}, typing what its body gives until told otherwise. */
    public static TextField of(ImageTemplate picture) {
        return of(new Finder.Picture(picture));
    }

    /** A field found by the words {@code caption} says. */
    public static TextField of(Caption caption) {
        if (caption == null) throw new IllegalArgumentException("A text field of words needs the caption");
        return of(new Finder.Words(caption));
    }

    /**
     * A field pressed beside {@code anchor}, a picture with no field of its own: {@code across} widths and {@code down}
     * heights from its centre, as {@link Button#beside} is.
     */
    public static TextField beside(ImageTemplate anchor, double across, double down) {
        return of(new Finder.Beside(new Finder.Picture(anchor), across, down));
    }

    /** A field found by {@code by}. */
    public static TextField of(Finder by) {
        return new TextField(by, null, Traits.NONE, false, null);
    }

    /** This field as the button its walk presses: the same finder, traits, copies and place, typing kept. */
    public Button button() {
        return new Button(by, traits, List.of(), repeats, false, null, null, typing, null, place, null, null, false,
                false, List.of());
    }

    /** The picture it is found by, or anchored on; null for words, a spot or an element with no shot. */
    public ImageTemplate picture() {
        return button().picture();
    }

    /** The words it is found by; null when it is found another way. */
    public Caption caption() {
        return by instanceof Finder.Words w ? w.caption() : null;
    }

    /** What it types, one of the bot's {@code Texts}; null when its body or a parameter gives the text. */
    public Words types() {
        return typing.text();
    }

    /** Whether only a body gives its text ({@link #typed()}): no walk goes through it. */
    public boolean isTyped() {
        return typing.text() == null && typing.parameter() == null;
    }

    /** The parameter whose value it types; null when it types none. */
    public Params.Of<?, ?> typedParameter() {
        return typing.parameter();
    }

    /** Whether its parameter is a {@link Secret} BotMaker types, never the run. */
    public boolean isSecret() {
        return typing.secret();
    }

    /** Whether Enter is pressed once its text is typed. */
    public boolean isSubmitting() {
        return typing.submits();
    }

    /** Whether the field is emptied before its text is typed. */
    public boolean isClearing() {
        return typing.clears();
    }

    /** This field, typing as {@code typing} says. */
    public TextField typing(Typing typing) {
        return new TextField(by, typing, traits, repeats, place);
    }

    /** This field, typing {@code text}, one of the bot's {@code Texts}. */
    public TextField types(Words text) {
        return typing(new Typing(text, isSubmitting(), isClearing()));
    }

    /**
     * This field, typing what the body gives: {@code Navigate.type(Screens.GUILD.search, name)}. A field is typed by
     * its body until it says otherwise, so this is no link: {@code TextField.of(…)} alone writes it.
     */
    public TextField typed() {
        return typing(new Typing(null, isSubmitting(), isClearing()));
    }

    /** This field, typing {@code parameter}'s value as this run reads it, {@code .typesParameter(Login::email)}. */
    public <G> TextField typesParameter(Params.Of<G, ?> parameter) {
        return typing(new Typing(null, parameter, false, isSubmitting(), isClearing()));
    }

    /** This field, typing the {@link Secret} {@code secret} names; BotMaker types it, the run never holds it. */
    public <G> TextField typesSecret(Params.Of<G, Secret> secret) {
        return typing(new Typing(null, secret, true, isSubmitting(), isClearing()));
    }

    /** This field, Enter pressed once its text is typed. */
    public TextField submitting() {
        return typing(typing.with(true, typing.clears()));
    }

    /** This field, emptied before its text is typed. */
    public TextField clearing() {
        return typing(typing.with(typing.submits(), true));
    }

    /** This field, shown more than once on its screen or not. */
    public TextField repeats(boolean repeats) {
        return new TextField(by, typing, traits, repeats, place);
    }

    /** This field, shown more than once on its screen. */
    public TextField repeated() {
        return repeats(true);
    }

    /** This field, only ever found where {@code place} says; null: anywhere. */
    public TextField place(Place place) {
        return new TextField(by, typing, traits, repeats, place);
    }

    /** This field, saying {@code traits} instead; how it acts stays. Private: a link is written as called. */
    private TextField with(Traits traits) {
        return new TextField(by, typing, traits, repeats, place);
    }

    @Override
    public TextField tried() {
        return with(traits.tried());
    }

    @Override
    public TextField untried() {
        return with(traits.untried());
    }

    @Override
    public TextField failed(String why) {
        return with(traits.failed(why));
    }

    @Override
    public TextField leaving() {
        return with(traits.leaving());
    }

    @Override
    public TextField info() {
        return with(traits.info());
    }

    @Override
    public TextField never(String why) {
        return with(traits.never(why));
    }

    @Override
    public TextField free() {
        return with(traits.free());
    }

    @Override
    public <G, T> TextField spends(Params.Of<G, T> fact) {
        return with(traits.spends(fact));
    }

    @Override
    public TextField verdict(Verdict verdict) {
        return with(traits.verdict(verdict));
    }

    @Override
    public TextField occasional() {
        return with(traits.occasional());
    }

    @Override
    public TextField locked(ImageTemplate proof) {
        return with(traits.locked(proof));
    }

    @Override
    public TextField when(BooleanSupplier condition) {
        return with(traits.when(condition));
    }

    @Override
    public String label() {
        return button().label();
    }
}
