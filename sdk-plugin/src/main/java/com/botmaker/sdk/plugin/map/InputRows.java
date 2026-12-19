// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.ButtonState;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Look;
import com.botmaker.sdk.api.screens.ScreenVariant;
import com.botmaker.sdk.api.screens.Way;
import com.botmaker.sdk.internal.bot.BotConstants.InputName;
import com.botmaker.sdk.internal.screens.InputAt;
import com.botmaker.sdk.internal.screens.MapForm.Kind;
import com.botmaker.sdk.internal.screens.MapForm.PartForm;
import com.botmaker.sdk.internal.screens.MapLaws;
import com.botmaker.sdk.internal.screens.MapLaws.Lead;
import com.botmaker.sdk.internal.screens.PartKey;
import com.botmaker.sdk.internal.screens.PartTraits;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.plugin.map.ScreenCards.ButtonLook;
import com.botmaker.sdk.plugin.map.ScreenCards.Row;
import com.botmaker.sdk.plugin.map.ScreenCards.RowState;
import com.botmaker.sdk.plugin.pictures.ConditionWords;
import com.botmaker.sdk.plugin.pictures.InputShape;
import com.botmaker.sdk.plugin.pictures.InputTraits;
import com.botmaker.sdk.plugin.pictures.MapRules;
import com.botmaker.sdk.plugin.pictures.MapShape.ScreenLook;
import com.botmaker.sdk.plugin.pictures.MapShape.WayIn;
import com.botmaker.sdk.plugin.pictures.PartLooks;
import com.botmaker.sdk.plugin.types.ScreenTypes;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * The side panel's rows ({@link Row}), written once over a map however it was read (2026-12-16, plan {@code
 * 2026-12-16-map-laws-split.md} phase 3): how an input stands is {@link MapLaws}'s, its words what the map's
 * {@link Reader} says of it, evaluated or as the bot wrote it.
 *
 * @param <P> how a part is held
 * @param <W> how a way in is held
 */
final class InputRows<P, W> {

    /** What a map's reader says of an input and of a way that no rule needs. */
    private interface Reader<P, W> {

        /** The name the game shows {@code constant} by. */
        String shown(String constant);

        /** Every look {@code button} may be seen in, its usual one first. */
        List<Look> looks(P button);

        /** How {@code input} acts, in a row's words. */
        String traits(P input);

        /** The condition {@code input} itself shows while, in words, {@code ""} for one it cannot say; empty for none. */
        Optional<String> when(P input);

        /** The look of {@code constant} that alone shows its own field {@code field}; {@code ""} for one on every look. */
        String look(String constant, String field);

        /** The look its button must have for {@code way} to lead; empty for any. */
        Optional<ButtonState> state(W way);

        /** What {@code way} needs to lead, in words; {@code ""} for nothing. */
        String condition(W way);
    }

    private final MapLaws<P, W> laws;
    private final Reader<P, W> reader;

    private InputRows(MapLaws<P, W> laws, Reader<P, W> reader) {
        this.laws = laws;
        this.reader = reader;
    }

    /** The rows of an evaluated map. */
    static InputRows<Input, Way> of(ScreenGraph graph) {
        return new InputRows<>(graph.laws(), new Evaluated(graph));
    }

    /** The rows of a map as the bot wrote it, no input evaluated. */
    static InputRows<Expr<?>, WayIn> of(MapRules rules) {
        return new InputRows<>(rules.laws(), new Written(rules));
    }

    /** {@code constant}'s own inputs, in the order its class declares them. */
    List<Row> rows(String constant) {
        return laws.fields(constant).stream().map(field -> row(constant, PartKey.own(field), field)).toList();
    }

    /**
     * The row of the input {@code key} of {@code constant}, its own field or a group's, labelled {@code label}; its
     * field the key's name ({@code NAV_BAR.home} for a group's).
     */
    Row row(String constant, PartKey key, String label) {
        PartForm<P> part = laws.part(constant, key).orElseThrow();
        PartTraits it = laws.input(constant, key).orElseThrow();
        List<Lead<W>> leads = laws.leads(constant, key);
        RowState state;
        String result;
        if (it.never().isPresent()) {
            state = RowState.NEVER;
            result = "never: " + it.never().get();
        } else if (it.locked()) {
            state = RowState.LOCKED;
            result = "locked";
        } else if (laws.tried(constant, key)) {
            // As the rules count a tried input, so the card's ring and the rows never disagree.
            state = RowState.TRIED;
            result = !leads.isEmpty() ? "→ " + leadsTo(leads, true) : laws.isBack(constant, key) ? "way back"
                    : it.leaving() ? "leaves" : part.kind() == Kind.CUSTOM ? "code" : "tried";
        } else if (it.occasional()) {
            state = RowState.UNSEEN;
            result = "not seen yet";
        } else {
            state = RowState.UNTRIED;
            result = "untried";
        }
        String kind = it.info() ? "info" : it.occasional() ? "comes and goes" : "";
        // A look holds the screen's own inputs only: a group's part shows on every look.
        String look = key instanceof PartKey.Own own ? reader.look(constant, own.field()) : "";
        List<ButtonLook> looks = part.kind() != Kind.BUTTON ? List.of() : reader.looks(part.held()).stream()
                .map(v -> new ButtonLook(v.picture().id(), v.state(), leadsTo(leads.stream()
                        .filter(l -> reader.state(l.way().held()).filter(s -> !s.equals(v.state())).isEmpty())
                        .toList(), false))).toList();
        // A member with no condition of its own shows while its strip's or its tree's holds.
        String when = reader.when(part.held()).or(() -> laws.holder(constant, key)
                .flatMap(holder -> reader.when(holder.held()))).orElse("");
        return new Row(key.toString(), part.kind(), label, it.picture().orElse(null), state, result, kind, look, when,
                looks, reader.traits(part.held()), key);
    }

    /** The screens {@code leads} open, each with what its way needs, its button's look said when {@code looks}. */
    private String leadsTo(List<Lead<W>> leads, boolean looks) {
        return String.join(" / ", leads.stream().map(lead -> {
            List<String> needs = new ArrayList<>();
            W way = lead.way().held();
            if (looks) reader.state(way).ifPresent(s -> needs.add(s.displayName().toLowerCase(Locale.ROOT)));
            String condition = reader.condition(way);
            if (!condition.isEmpty()) needs.add("while " + condition);
            return reader.shown(lead.to()) + (needs.isEmpty() ? "" : " (" + String.join(", ", needs) + ")");
        }).distinct().toList());
    }

    private record Evaluated(ScreenGraph graph) implements Reader<Input, Way> {

        @Override
        public String shown(String constant) {
            return graph.shown(constant);
        }

        @Override
        public List<Look> looks(Input button) {
            return ((Button) button).allLooks();
        }

        @Override
        public String traits(Input input) {
            return ScreenCards.traits(input);
        }

        @Override
        public Optional<String> when(Input input) {
            return Optional.ofNullable(input.when()).map(ScreenTypes::sourceOf);
        }

        @Override
        public String look(String constant, String field) {
            InputName self = new InputName(constant, field);
            return graph.screens().get(constant).variants().stream()
                    .filter(v -> v.inputs().stream().anyMatch(i -> graph.nameOf(i).filter(self::equals).isPresent()))
                    .map(ScreenVariant::name).findFirst().orElse("");
        }

        @Override
        public Optional<ButtonState> state(Way way) {
            return Optional.ofNullable(way.state());
        }

        @Override
        public String condition(Way way) {
            return ScreenTypes.sourceOf(way.when());
        }
    }

    private record Written(MapRules rules) implements Reader<Expr<?>, WayIn> {

        @Override
        public String shown(String constant) {
            return rules.map().shown(constant);
        }

        @Override
        public List<Look> looks(Expr<?> button) {
            return PartLooks.all(button.as(Button.class));
        }

        @Override
        public String traits(Expr<?> input) {
            return InputTraits.of(input);
        }

        @Override
        public Optional<String> when(Expr<?> input) {
            return InputShape.of(input).when().map(ConditionWords::of);
        }

        @Override
        public String look(String constant, String field) {
            InputAt self = InputAt.of(constant, field);
            return rules.map().screen(constant).orElseThrow().looks().stream()
                    .filter(look -> look.inputs().contains(self)).map(ScreenLook::name).findFirst().orElse("");
        }

        @Override
        public Optional<ButtonState> state(WayIn way) {
            return way.looks();
        }

        @Override
        public String condition(WayIn way) {
            return ConditionWords.of(way.when());
        }
    }
}
