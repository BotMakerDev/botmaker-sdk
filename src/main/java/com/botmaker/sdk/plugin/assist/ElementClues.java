// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.assist;

import com.botmaker.bot.chains.Call;
import com.botmaker.bot.chains.Chains;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.toolkit.ManagedSet;
import com.botmaker.sdk.api.screens.Element;
import com.botmaker.sdk.api.screens.Role;
import com.botmaker.sdk.api.text.Words;
import com.botmaker.sdk.internal.bot.SdkValues;
import com.botmaker.sdk.internal.screens.LinkEdits;

import java.util.List;
import java.util.Optional;

/**
 * An element of the bot's {@code Elements} found again by words it contains (edit_map set_clue, 2026-11-27): <i>See
 * all 29 apps</i>, whose count is the user's, found by {@code containing("See all")}. Its other clues stay; its words
 * (label, text, holding, containing) give way to the new ones, kept as a {@code Texts} constant.
 */
final class ElementClues {

    private static final ManagedSet<Element> ELEMENTS = ManagedSet.of(SdkValues.ELEMENTS);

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
        Optional<Element> held = ELEMENTS.read(values, member);
        if (held.isEmpty()) return ScreenEdits.NOT_WRITTEN + "The bot has no Elements." + name + ".";
        Words words = Words.of(containing.strip());
        Element now = withContaining(held.get(), words);
        // One step: its words and the element, or neither.
        Optional<String> failed = ScreenBook.step(services, "Find Elements." + name + " by its words",
                () -> ScreenEdits.keptText(services, words)
                        .or(() -> ELEMENTS.open(values, member).map(ctx -> ctx.write(now))
                                .orElse(Optional.of("Elements." + name + " could not be rewritten."))));
        return failed.map(why -> ScreenEdits.NOT_WRITTEN + why)
                .orElse("Elements." + name + " is found by words containing \"" + words.text() + "\" now.");
    }

    /**
     * {@code element} with {@code words} its only words clue, its other clues kept. Its label goes too: containing
     * reads the label as well as the text, and a label holding the user's count is what this leaves out.
     */
    static Element withContaining(Element element, Words words) {
        if (Chains.of(element).map(List::getFirst).orElse(null) instanceof Call.Invoked factory) {
            // A factory by words gives way to byContaining; byRole keeps its role; any other stays, then containing.
            Element start = switch (factory.method().getName()) {
                case "byLabel", "byText", "byHolding", "byContaining" -> Element.byContaining(words);
                case "byRole" -> Element.ofRole((Role) factory.args().getFirst()).containing(words);
                default -> ((Element) Chains.replay(List.of(factory)).orElseThrow()).containing(words);
            };
            return LinkEdits.onto(start, element, LinkEdits.named("label", "text", "holding", "containing").negate());
        }
        return new Element(element.id(), null, null, null, words, element.isField(), element.isPassword(),
                element.inside(), element.below(), element.index(), element.shot(), element.role(), element.after(),
                element.before(), element.having());
    }
}
