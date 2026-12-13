// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.bot.params.Params;
import com.botmaker.sdk.api.vision.ImageTemplate;

import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * Buttons of a {@link Screen} that scroll in a list, or shift in a column as icons come and go — {@code
 * Strip.of(Scroll.wheel(-5), List.of(Pictures.TAVERN_HOME, Pictures.ARENA_HOME))}. A panel of text that scrolls is a
 * strip of one member, the picture it is scrolled over.
 *
 * <p>Each member is the picture of one of the screen's {@link Button buttons}, a field of its own, so a body and a
 * way name it as any other ({@code HOME.tavern}); the strip says where it is looked for and how it is scrolled to
 * (the user's call, 2026-10-16). A member is looked for anywhere along the strip: the band its members' places span.
 * One not showing is scrolled to by the strip's {@link #scroll}, over a member that shows; a scroll after which no
 * member moved a quarter of its step met the strip's end, and the scroll turns the other way once. No number places
 * the strip: its pictures do. How fast it scrolls and settles is its scroll's, which Discovery measures.
 *
 * <p>Its traits are its members' defaults: a strip that {@link #occasional is occasional} is one whose members each
 * may be absent. Its {@link #isTried} is the strip's own, scrolled when Discovery tried it.
 *
 * @param scroll  how it is scrolled
 * @param members the pictures of its buttons, in the strip's order
 * @param traits  what it says besides how it acts, for its members; {@link Traits#NONE} when null
 * @deprecated since 2026-11-28: a {@link Scrolling} area {@link Scrolling#holding holding} the members, which a run
 *     scrolls to the same way and survey_area places in its content; Studio's upgrade rewrites a strip by the SDK's
 *     {@code @Migrate} rules; the next release deletes it.
 */
@Deprecated(forRemoval = true)
public record Strip(Scroll scroll, List<ImageTemplate> members, Traits traits) implements Input {

    public Strip {
        members = members == null ? List.of() : List.copyOf(members);
        traits = traits == null ? Traits.NONE : traits;
    }

    /** The buttons {@code members}, by their pictures, scrolled by {@code scroll}. */
    public static Strip of(Scroll scroll, List<ImageTemplate> members) {
        return new Strip(scroll, members, Traits.NONE);
    }

    /** This strip, saying {@code traits} instead; how it acts stays. Private: a link is written as called. */
    private Strip with(Traits traits) {
        return new Strip(scroll, members, traits);
    }

    @Override
    public Strip tried() {
        return new Strip(scroll, members, traits.tried());
    }

    @Override
    public Strip untried() {
        return new Strip(scroll, members, traits.untried());
    }

    @Override
    public Strip failed(String why) {
        return new Strip(scroll, members, traits.failed(why));
    }

    @Override
    public Strip leaving() {
        return new Strip(scroll, members, traits.leaving());
    }

    @Override
    public Strip info() {
        return new Strip(scroll, members, traits.info());
    }

    @Override
    public Strip never(String why) {
        return new Strip(scroll, members, traits.never(why));
    }

    @Override
    public Strip free() {
        return new Strip(scroll, members, traits.free());
    }

    @Override
    public <G, T> Strip spends(Params.Of<G, T> fact) {
        return new Strip(scroll, members, traits.spends(fact));
    }

    @Override
    public Strip verdict(Verdict verdict) {
        return new Strip(scroll, members, traits.verdict(verdict));
    }

    @Override
    public Strip occasional() {
        return new Strip(scroll, members, traits.occasional());
    }

    @Override
    public Strip locked(ImageTemplate proof) {
        return new Strip(scroll, members, traits.locked(proof));
    }

    @Override
    public Strip when(BooleanSupplier condition) {
        return new Strip(scroll, members, traits.when(condition));
    }

    /** This strip, its members {@code members}. */
    public Strip members(List<ImageTemplate> members) {
        return new Strip(scroll, members, traits);
    }

    /** This strip, scrolled by {@code scroll}. */
    public Strip scroll(Scroll scroll) {
        return new Strip(scroll, members, traits);
    }

    /** Whether {@code picture} is one of its members, by its id. */
    public boolean has(ImageTemplate picture) {
        return picture != null && members.stream().anyMatch(m -> m.id().equals(picture.id()));
    }

    @Override
    public String label() {
        return "scroll " + (members.isEmpty() ? "?" : members.getFirst().id());
    }
}
