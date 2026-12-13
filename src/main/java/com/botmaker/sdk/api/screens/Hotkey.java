// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.sdk.api.input.Combo;
import com.botmaker.sdk.api.input.Key;
import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.function.BooleanSupplier;

/**
 * Keys a {@link Screen} answers — {@code Hotkey.of(Key.Q)}, or keys pressed together or held,
 * {@code Hotkey.of(Combo.of(Key.CTRL, Key.S))} (2026-10-22).
 *
 * @param combo  the keys pressed together, held as long as the combo says
 * @param traits what it says besides how it acts; {@link Traits#NONE} when null
 */
public record Hotkey(Combo combo, Traits traits) implements Input {

    public Hotkey {
        traits = traits == null ? Traits.NONE : traits;
    }

    /** {@code key} pressed. */
    public static Hotkey of(Key key) {
        return of(Combo.of(key));
    }

    /** {@code combo}'s keys pressed together, held as long as it says. */
    public static Hotkey of(Combo combo) {
        return new Hotkey(combo, Traits.NONE);
    }

    /** The one key it presses with no hold, as {@link #of(Key)} writes it; null for keys together or held. */
    public Key key() {
        return combo != null && combo.keys().size() == 1 && combo.hold().isZero() ? combo.keys().getFirst() : null;
    }

    /** Whether it presses {@code keys}' keys, in that order, held or not. */
    public boolean presses(Combo keys) {
        return combo != null && keys != null && combo.keys().equals(keys.keys());
    }

    /** This key, saying {@code traits} instead; how it acts stays. Private: a link is written as called. */
    private Hotkey with(Traits traits) {
        return new Hotkey(combo, traits);
    }

    @Override
    public Hotkey tried() {
        return new Hotkey(combo, traits.tried());
    }

    @Override
    public Hotkey untried() {
        return new Hotkey(combo, traits.untried());
    }

    @Override
    public Hotkey failed(String why) {
        return new Hotkey(combo, traits.failed(why));
    }

    @Override
    public Hotkey leaving() {
        return new Hotkey(combo, traits.leaving());
    }

    @Override
    public Hotkey info() {
        return new Hotkey(combo, traits.info());
    }

    @Override
    public Hotkey never(String why) {
        return new Hotkey(combo, traits.never(why));
    }

    @Override
    public Hotkey free() {
        return new Hotkey(combo, traits.free());
    }

    @Override
    public <G, T> Hotkey spends(Params.Of<G, T> fact) {
        return new Hotkey(combo, traits.spends(fact));
    }

    @Override
    public Hotkey verdict(Verdict verdict) {
        return new Hotkey(combo, traits.verdict(verdict));
    }

    @Override
    public Hotkey occasional() {
        return new Hotkey(combo, traits.occasional());
    }

    @Override
    public Hotkey locked(ImageTemplate proof) {
        return new Hotkey(combo, traits.locked(proof));
    }

    @Override
    public Hotkey when(BooleanSupplier condition) {
        return new Hotkey(combo, traits.when(condition));
    }

    /** This hotkey, pressing {@code combo} instead. */
    public Hotkey combo(Combo combo) {
        return new Hotkey(combo, traits);
    }

    @Override
    public String label() {
        return "key " + (combo == null ? "?" : combo.toString());
    }
}
