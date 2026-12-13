// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.function.BooleanSupplier;

/**
 * What every {@link Input} says besides how it acts: whether Discovery tried it, where it leads, whether a run
 * exploring on its own may press it, when it is there. One record, held by each kind, so a trait is written once and
 * a kind's chain methods copy one component, not eight (2026-11-30).
 *
 * @param isTried      whether Discovery tried it and it opened no screen
 * @param isLeaving    whether it goes to a screen mapped already that it is no way into
 * @param isInfo       whether it only tells
 * @param verdict      whether a run exploring on its own may press it; {@link Verdict#NONE} when null
 * @param isOccasional whether it shows only at times; true whenever {@code when} is given
 * @param locked       the picture proving it locked on this account; null when it is not
 * @param when         when it is there, for one that comes and goes; null when not known
 * @param failed       why its last press did not take; null when none did
 */
public record Traits(boolean isTried, boolean isLeaving, boolean isInfo, Verdict verdict, boolean isOccasional,
                     ImageTemplate locked, BooleanSupplier when, String failed) {

    /** No trait said yet: what every input is when written. */
    public static final Traits NONE = new Traits(false, false, false, null, false, null, null, null);

    public Traits {
        verdict = verdict == null ? Verdict.NONE : verdict;
        isOccasional = isOccasional || when != null;
    }

    /**
     * As it was cut, untried: tried, leaving, failed, never and locked gone; free or spends stay, which say what it
     * costs, and so do info and when it is there.
     */
    public Traits untried() {
        return new Traits(false, false, isInfo, verdict instanceof Verdict.Never ? Verdict.NONE : verdict,
                isOccasional, null, when, null);
    }

    /** Tried, opening no screen: its press took, so a failure said before is gone. */
    public Traits tried() {
        return new Traits(true, isLeaving, isInfo, verdict, isOccasional, locked, when, null);
    }

    /** Its last press not taking because {@code why}. */
    public Traits failed(String why) {
        return new Traits(isTried, isLeaving, isInfo, verdict, isOccasional, locked, when, why);
    }

    /** Going to a screen mapped already that it is no way into. */
    public Traits leaving() {
        return new Traits(isTried, true, isInfo, verdict, isOccasional, locked, when, failed);
    }

    /** Only telling. */
    public Traits info() {
        return new Traits(isTried, isLeaving, true, verdict, isOccasional, locked, when, failed);
    }

    /** Judged {@code verdict}. */
    public Traits verdict(Verdict verdict) {
        return new Traits(isTried, isLeaving, isInfo, verdict, isOccasional, locked, when, failed);
    }

    /** Never done because {@code why}; none when {@code why} is blank. */
    public Traits never(String why) {
        return verdict(Verdict.never(why));
    }

    /** Costing nothing the bot counts. */
    public Traits free() {
        return verdict(Verdict.FREE);
    }

    /** Spending {@code fact}, a method of a {@code @Facts} group. */
    public <G, T> Traits spends(Params.Of<G, T> fact) {
        return verdict(new Verdict.Spends(fact));
    }

    /** Showing only at times. */
    public Traits occasional() {
        return new Traits(isTried, isLeaving, isInfo, verdict, true, locked, when, failed);
    }

    /** Proved locked on this account by {@code proof}. */
    public Traits locked(ImageTemplate proof) {
        return new Traits(isTried, isLeaving, isInfo, verdict, isOccasional, proof, when, failed);
    }

    /** Occasional, there while {@code condition} answers true. */
    public Traits when(BooleanSupplier condition) {
        return new Traits(isTried, isLeaving, isInfo, verdict, isOccasional, locked, condition, failed);
    }
}
