// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Role;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.pictures.SdkExprs;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * An element of the bot's {@code Elements} found again by words it contains (edit_map set_clue, 2026-11-27): <i>See
 * all 29 apps</i>, whose count is the user's, found by {@code containing("See all")}. Its other clues stay; its words
 * (label, text, holding, containing) give way to the new ones, kept as a {@code Texts} constant.
 */
final class ElementClues {

    private static final ManagedSet<Element> ELEMENTS = ManagedSet.of(SdkValues.ELEMENTS);

    // Typed constants: a factory is asked about only so, and a list takes no inline reference.
    private static final Ref.Of1<Words, Element> BY_LABEL = Element::byLabel;
    private static final Ref.Of1<Words, Element> BY_TEXT = Element::byText;
    private static final Ref.Of1<Words, Element> BY_HOLDING = Element::byHolding;
    private static final Ref.Of1<Words, Element> BY_CONTAINING = Element::byContaining;
    private static final Ref.Of2<Role, Words, Element> BY_ROLE = Element::byRole;
    private static final Ref.Of2<Element, Words, Element> LABEL = Element::label;
    private static final Ref.Of2<Element, Words, Element> TEXT = Element::text;
    private static final Ref.Of2<Element, Words, Element> HOLDING = Element::holding;
    private static final Ref.Of2<Element, Words, Element> CONTAINING = Element::containing;

    private ElementClues() {}

    /** {@code element}, {@code Elements.SEE_ALL} or {@code SEE_ALL}, found by {@code containing}. On the FX thread. */
    static String containing(StudioServices services, String element, String containing) {
        PluginValues values = services.pluginValues();
        if (values == null) return ScreenEdits.NOT_WRITTEN + "Studio has no project open.";
        if (element == null || element.isBlank()) return ScreenEdits.NOT_WRITTEN + "Give element: Elements.SEE_ALL.";
        if (containing == null || containing.isBlank()) {
            return ScreenEdits.NOT_WRITTEN + "Give text, the words it always contains: See all.";
        }
        String name = element.strip().startsWith("Elements.") ? element.strip().substring("Elements.".length())
                : element.strip();
        Member member = Member.of(name);
        if (ELEMENTS.read(values, member).isEmpty()) return ScreenEdits.NOT_WRITTEN + "The bot has no Elements." + name + ".";
        Words words = Words.of(containing.strip());
        // One step: its words and the element, or neither; the words named by the Texts constant kept first.
        Optional<String> failed = ScreenBook.step(services, "Find Elements." + name + " by its words",
                () -> ScreenEdits.keptText(services, words)
                        .or(() -> ELEMENTS.open(values, member).map(ctx -> {
                            try {
                                return ctx.set(withContaining(ctx.expression(Element.class),
                                        SdkExprs.text(services, words)));
                            } catch (Expr.Refused | IllegalArgumentException refused) {
                                return Optional.of("Elements." + name + " " + refused.getMessage());
                            } catch (RuntimeException unread) {
                                return Optional.of("Elements." + name + " could not be read as written.");
                            }
                        }).orElse(Optional.of("Elements." + name + " could not be rewritten."))));
        return failed.map(why -> ScreenEdits.NOT_WRITTEN + why)
                .orElse("Elements." + name + " is found by words containing \"" + words.text() + "\" now.");
    }

    /**
     * {@code element} as the bot wrote it, with {@code words} its only words clue, its other calls kept. Its label goes
     * too: containing reads the label as well as the text, and a label holding the user's count is what this leaves
     * out. A factory by words gives way to {@code byContaining}, {@code byRole} to {@code ofRole}; any other stays.
     *
     * @throws Expr.Refused when the element is written so that no such edit makes it {@link #withContaining(Element,
     *                      Words)}
     */
    static Expr<Element> withContaining(Expr<Element> element, Expr<Words> words) {
        return element.rewritten(e -> withContaining(e, words.value()), x -> {
            Expr<Element> bare = x.removeAll(List.of(LABEL, TEXT, HOLDING, CONTAINING));
            if (Stream.of(BY_LABEL, BY_TEXT, BY_HOLDING, BY_CONTAINING).anyMatch(x::has)) {
                return bare.made(BY_CONTAINING, words);
            }
            if (x.has(BY_ROLE)) bare = bare.made(Element::ofRole, x.args(BY_ROLE).getFirst().as(Role.class));
            return bare.add(Element::containing, words);
        });
    }

    /** {@code element}'s value with {@code words} its only words clue, every other clue kept. */
    static Element withContaining(Element element, Words words) {
        return new Element(element.id(), null, null, null, words, element.isField(), element.isPassword(),
                element.inside(), element.below(), element.index(), element.shot(), element.role(), element.after(),
                element.before(), element.having());
    }
}
