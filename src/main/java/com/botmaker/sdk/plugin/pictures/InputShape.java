// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Area;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Custom;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Scrolling;
import com.botmaker.sdk.api.screens.Strip;
import com.botmaker.sdk.api.screens.TextField;
import com.botmaker.sdk.api.screens.Tree;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.screens.MapLaws;
import com.botmaker.sdk.internal.screens.PartTraits;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * What an input the bot wrote says of itself, read off its calls without evaluating it (plan {@code
 * 2026-12-14-tools-read-expr-parts.md} phase 2b): as {@link Input#traits()} answers when the bot runs, a call written
 * after {@code .untried()} or after another of its kind deciding. A condition ({@code .when(Bot::eventOn)}) is kept as
 * written, never asked.
 *
 * @param never      why it is never pressed; empty when it may be
 * @param locked     whether it is proved locked on this account
 * @param tried      whether Discovery tried it, opening no screen; custom code always counts tried
 * @param leaving    whether it goes to a screen mapped already that it is no way into
 * @param failed     why its last press did not take; empty when none did
 * @param spends     whether a press spends one of the bot's facts
 * @param judged     whether a verdict is written, never, free or spends: one with none takes its strip's
 * @param info       whether it only tells
 * @param occasional whether it shows only at times, as it does whenever a condition is given
 * @param when       the condition it shows while, as written; empty when none
 * @param picture    the picture it acts on: a button's or a field's, a strip's or a tree's first, an area's anchor;
 *                   empty for a key, custom code, words and an area of the frame
 */
public record InputShape(Optional<String> never, boolean locked, boolean tried, boolean leaving,
                         Optional<String> failed, boolean spends, boolean judged, boolean info, boolean occasional,
                         Optional<Expr<?>> when, Optional<String> picture) {

    private static final Ref.Of1<Input, Input> UNTRIED = Input::untried;
    /** A {@code .spends(…)} as written, its fact never asked: a verdict standing for any. */
    private static final Verdict SPENDS = new Verdict.None();

    /** {@code input}'s traits as written. */
    public static InputShape of(Expr<?> input) {
        Optional<Verdict> verdict = verdict(input);
        Optional<Expr<?>> when = lastArg(input, InputExprs.WHEN);
        return new InputShape(verdict.filter(Verdict.Never.class::isInstance).map(v -> ((Verdict.Never) v).why()),
                after(input, InputExprs.LOCKED, UNTRIED), input.is(Custom.class) || after(input, InputExprs.TRIED,
                UNTRIED), after(input, InputExprs.LEAVING, UNTRIED),
                after(input, InputExprs.FAILED, InputExprs.TRIED, UNTRIED)
                        ? lastArg(input, InputExprs.FAILED).flatMap(SdkExprs::value).map(String.class::cast)
                        : Optional.empty(),
                verdict.filter(v -> v == SPENDS || v instanceof Verdict.Spends).isPresent(), verdict.isPresent(),
                input.has(InputExprs.INFO), input.has(InputExprs.OCCASIONAL) || when.isPresent(), when,
                picture(input));
    }

    /** What the map's rules read of it ({@link MapLaws}): all but its condition. */
    public PartTraits traits() {
        return new PartTraits(never, locked, tried, leaving, failed, spends, judged, info, occasional, picture);
    }

    /** Whether {@code call} was written and none of {@code undoing} after it. */
    private static boolean after(Expr<?> input, Ref call, Ref... undoing) {
        List<Ref> calls = new ArrayList<>(List.of(undoing));
        calls.add(call);
        return input.last(calls).filter(call::equals).isPresent();
    }

    /** The argument of {@code call}'s last writing. */
    private static Optional<Expr<?>> lastArg(Expr<?> input, Ref call) {
        List<Expr<?>> args = input.allArgs(call);
        return args.isEmpty() ? Optional.empty() : Optional.of(args.getLast());
    }

    /**
     * The verdict the last of {@code .verdict}, {@code .never}, {@code .free} and {@code .spends} says; a never undone
     * by {@code .untried()} after it, or one with no reason, is none. A spends' fact is never asked.
     */
    private static Optional<Verdict> verdict(Expr<?> input) {
        Optional<Ref> last = input.last(List.of(InputExprs.VERDICT, InputExprs.NEVER, InputExprs.FREE,
                InputExprs.SPENDS));
        if (last.isEmpty()) return Optional.empty();
        Ref call = last.get();
        if (call.equals(InputExprs.FREE)) return Optional.of(Verdict.FREE);
        if (call.equals(InputExprs.SPENDS)) return Optional.of(SPENDS);
        Optional<Verdict> said = call.equals(InputExprs.NEVER)
                ? lastArg(input, InputExprs.NEVER).flatMap(SdkExprs::value).map(why -> Verdict.never((String) why))
                : lastArg(input, InputExprs.VERDICT).flatMap(SdkExprs::value).map(Verdict.class::cast);
        if (said.filter(Verdict.Never.class::isInstance).isPresent() && !after(input, call, UNTRIED)) {
            return Optional.empty();
        }
        return said.filter(v -> !(v instanceof Verdict.None) || v == SPENDS);
    }

    /**
     * {@code input}'s verdict in a row's words when it lets a run press it: {@code free}, or {@code spends:} and its
     * fact as written ({@code spends:Progress::gems}); empty for none and for never, which a row says otherwise.
     */
    public static Optional<String> pressWords(Expr<?> input) {
        return verdict(input).flatMap(verdict -> verdict instanceof Verdict.Free ? Optional.of("free")
                : verdict == SPENDS || verdict instanceof Verdict.Spends
                ? Optional.of("spends:" + lastArg(input, InputExprs.SPENDS)
                        .or(() -> lastArg(input, InputExprs.VERDICT).flatMap(v -> v.arg(InputExprs.SPENDS_MADE)))
                        .flatMap(Expr::label).orElse("?"))
                : Optional.empty());
    }

    private static Optional<String> picture(Expr<?> input) {
        if (input.is(Button.class) || input.is(TextField.class)) {
            return PartLooks.finder(input).flatMap(PartLooks::usual).map(ImageTemplate::id);
        }
        if (input.is(Strip.class) || input.is(Tree.class)) {
            return InputWords.held(input).flatMap(list -> MapShape.pictures(list).stream().findFirst())
                    .flatMap(MapShape::id);
        }
        if (input.is(Scrolling.class)) {
            return input.args(SetupExprs.SCROLLING_OF).stream().findFirst().flatMap(SdkExprs::value)
                    .map(Area.class::cast).filter(area -> !area.isOfFrame()).map(area -> area.anchor().id());
        }
        return Optional.empty();
    }
}
