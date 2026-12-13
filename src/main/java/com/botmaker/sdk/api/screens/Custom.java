// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.function.BooleanSupplier;

/**
 * The bot's own Java as an input of a {@link Screen}, for what is no press: a puzzle solved, a swipe computed from what
 * the screen shows. {@code Custom.of(Puzzles::solve)}, a field of its screen as a button is; a run does it by running
 * the method on the run's own thread, whatever the method throws ending the run as any of the bot's code does.
 *
 * <p>Discovery never tries one, since it cannot know what the method spends: it is {@link #isTried tried} from the moment
 * it is written, and says nothing of its screen's shape. What it opens is said by the screen it opens ({@link Setup#from}).
 *
 * @param method what its press runs
 * @param traits what it says besides how it acts; {@link Traits#NONE} when null. Its tried and failed are not kept: it
 *               is always tried and never fails
 */
public record Custom(Runnable method, Traits traits) implements Input {

    public Custom {
        traits = traits == null ? Traits.NONE : traits;
    }

    /** {@code method} run as its press: {@code Puzzles::solve}. */
    public static Custom of(Runnable method) {
        return new Custom(method, Traits.NONE);
    }

    /** Always: no one but the bot's author knows what it does, so it is never Discovery's to try. */
    @Override
    public boolean isTried() {
        return true;
    }

    @Override
    public Custom tried() {
        return this;
    }

    /** The bot's own code is never Discovery's to try: it stays tried. */
    @Override
    public Custom untried() {
        return this;
    }

    /** None: Discovery never runs it, so no press of it fails. */
    @Override
    public String failed() {
        return null;
    }

    @Override
    public Custom failed(String why) {
        return this;
    }

    /** This input, saying {@code traits} instead; how it acts stays. Private: a link is written as called. */
    private Custom with(Traits traits) {
        return new Custom(method, traits);
    }

    @Override
    public Custom leaving() {
        return new Custom(method, traits.leaving());
    }

    @Override
    public Custom info() {
        return new Custom(method, traits.info());
    }

    @Override
    public Custom never(String why) {
        return new Custom(method, traits.never(why));
    }

    @Override
    public Custom free() {
        return new Custom(method, traits.free());
    }

    @Override
    public <G, T> Custom spends(Params.Of<G, T> fact) {
        return new Custom(method, traits.spends(fact));
    }

    @Override
    public Custom verdict(Verdict verdict) {
        return new Custom(method, traits.verdict(verdict));
    }

    @Override
    public Custom occasional() {
        return new Custom(method, traits.occasional());
    }

    @Override
    public Custom locked(ImageTemplate proof) {
        return new Custom(method, traits.locked(proof));
    }

    @Override
    public Custom when(BooleanSupplier condition) {
        return new Custom(method, traits.when(condition));
    }

    @Override
    public String label() {
        return "custom code";
    }
}
