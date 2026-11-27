// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.screens;

import com.botmaker.plugin.api.value.Link;
import com.botmaker.sdk.api.text.Words;

/**
 * An input of an app found in the screen's tree, not by its picture — {@code Element.byId("title").text(Texts.BATTERY)}:
 * a constant of the bot's {@code Elements}, as a picture is one of {@code Pictures} (2026-10-31).
 *
 * <p>An element says how it is found, and what kind of input it is only where Android states it reliably: a text
 * field or a password's ({@link #field}, {@link #password}), never a button, as a view's class cannot be trusted there
 * (a Compose screen's tabs are plain views). It is found by clues, every one it names holding of the same thing on
 * screen: its {@link #id}, its {@link #label} (what a screen reader says), its own {@link #text}, the text it is
 * {@link #holding}, the words it is {@link #containing}, whether it is a field, the element it is {@link #inside}, the
 * one it is right {@link #below}, the section it is in ({@link #after}, {@link #before}), what its row is
 * {@link #having}, and last its {@link #index} among what the other clues find. 🗺 Screens names a picked input with
 * the fewest clues that find only it.
 *
 * <p>The rows of a list that are the user's own, recent apps or friends, are found by where they sit and what they
 * hold, never by their words: {@code Element.byId("title").after(Elements.RECENTLY_OPENED_APPS)
 * .before(Elements.GENERAL).having(Element.byId("summary"))}, each node found a copy of a repeated button
 * (2026-11-27, spec {@code 2026-11-27-user-data-rows-design.md}).
 *
 * <p>A website's page states what each of its parts is, reliably: its {@link #role}, the clue a website's element is
 * found by first, with its label, the name a screen reader says ({@link #byRole}, 2026-11-18). There an element's id is
 * its {@code data-testid}, else its DOM id.
 *
 * <p>Words are the bot's {@code Texts}, matched whatever their case and the spaces or marks at their ends, as a
 * {@link Caption}'s are, but letter for letter: the tree states its text, nothing is misread. {@link #containing} is
 * the one clue that matches part of a text, for a page whose sentences change around the words that tell it. Where it
 * is on screen and what its view is are never saved: they change with the device.
 *
 * <p>An element found more than once where its input is not {@code repeated} stops the run: it never takes the
 * first one.
 *
 * @param id         its resource id, without the app's own package ({@code "title"} for {@code android:id/title}); the
 *                   full id ({@code "com.lib:id/chip"}) for one of another package; on a website its test id, else its
 *                   DOM id; null when not a clue
 * @param label      what a screen reader says for it, an icon's description; null when not a clue
 * @param text       its own text; null when not a clue
 * @param holding    a text one of its descendants shows: the row that holds the word; null when not a clue
 * @param containing words its own text or label holds, case, spaces and apostrophes aside: the words' node, or the
 *                   tappable row just around them; null when not a clue
 * @param isField    whether it is a text field Android does not mark a password's
 * @param isPassword whether it is a field Android marks a password's
 * @param inside     the element it sits in, declared above it in {@code Elements}; null when anywhere
 * @param below      the element it is the nearest one under, overlapping it across; null when anywhere
 * @param index      which of what the other clues find, in the tree's order, from 0; null when it is the one found
 * @param shot       a small picture of it, cut when it was picked, that Studio shows; a run never matches it; null for
 *                   none
 * @param role       what a website's element is; null when not a clue, and for every element of an app
 * @param after      the element it sits anywhere under, a section's heading; null when anywhere
 * @param before     the element it sits anywhere above, the next section's heading; null when anywhere
 * @param having     an element its row holds, the row being its nearest holder that holds no other node it finds;
 *                   null when not a clue
 */
public record Element(String id, Words label, Words text, Words holding, Words containing, boolean isField,
                      boolean isPassword, Element inside, Element below, Integer index, String shot, Role role,
                      Element after, Element before, Element having) {

    public Element {
        if (id != null && id.isBlank()) id = null;
        if (role == Role.UNKNOWN) role = null;
        if (id == null && label == null && text == null && holding == null && containing == null && !isField
                && !isPassword && role == null) {
            throw new IllegalArgumentException("An element needs an id, a label, words, a role or a field to be found by");
        }
        if (isField && isPassword) {
            throw new IllegalArgumentException("An element is a text field or a password's, not both");
        }
        if (index != null && index < 0) throw new IllegalArgumentException("An element's index starts at 0");
    }

    /** An element found by the clues it names, in no section and by no row. */
    public Element(String id, Words label, Words text, Words holding, Words containing, boolean isField,
                   boolean isPassword, Element inside, Element below, Integer index, String shot, Role role) {
        this(id, label, text, holding, containing, isField, isPassword, inside, below, index, shot, role, null, null,
                null);
    }

    /** An element of an app, found by the clues it names: no role, which only a website states. */
    public Element(String id, Words label, Words text, Words holding, Words containing, boolean isField,
                   boolean isPassword, Element inside, Element below, Integer index, String shot) {
        this(id, label, text, holding, containing, isField, isPassword, inside, below, index, shot, null);
    }

    /** The element whose resource id is {@code id}. */
    public static Element byId(String id) {
        return new Element(requiredId(id), null, null, null, null, false, false, null, null, null, null);
    }

    /** The element a screen reader calls {@code label}: an icon with no text. */
    public static Element byLabel(Words label) {
        return new Element(null, required(label, "label"), null, null, null, false, false, null, null, null, null);
    }

    /**
     * A website's element of the role {@code role} that a screen reader calls {@code label}: {@code Element.byRole(
     * Role.LINK, Texts.CASE_STUDIES)}, how a page's part is found first.
     */
    public static Element byRole(Role role, Words label) {
        return new Element(null, required(label, "label"), null, null, null, false, false, null, null, null, null,
                required(role, "role"));
    }

    /**
     * A website's element of the role {@code role} that nothing names: an icon link, a field with no label, told
     * apart by its {@link #index}: {@code Element.ofRole(Role.LINK).index(24)}.
     */
    public static Element ofRole(Role role) {
        return new Element(null, null, null, null, null, false, false, null, null, null, null, required(role, "role"));
    }

    /** The element whose own text is {@code text}. */
    public static Element byText(Words text) {
        return new Element(null, null, required(text, "text"), null, null, false, false, null, null, null, null);
    }

    /** The element holding {@code holding} in one of its descendants: a row, by the words in it. */
    public static Element byHolding(Words holding) {
        return new Element(null, null, null, required(holding, "holding"), null, false, false, null, null, null, null);
    }

    /** The element whose own text or label holds {@code containing}, or the tappable row just around it. */
    public static Element byContaining(Words containing) {
        return new Element(null, null, null, null, required(containing, "containing"), false, false, null, null, null,
                null);
    }

    /** A text field Android does not mark a password's: the screen's one, or told by the other clues. */
    public static Element textField() {
        return new Element(null, null, null, null, null, true, false, null, null, null, null);
    }

    /** A field Android marks a password's. */
    public static Element passwordField() {
        return new Element(null, null, null, null, null, false, true, null, null, null, null);
    }

    /** This element, with the resource id {@code id} too. */
    @Link
    public Element id(String id) {
        return new Element(requiredId(id), label, text, holding, containing, isField, isPassword, inside, below,
                index, shot, role, after, before, having);
    }

    /** This element, called {@code label} too. */
    @Link
    public Element label(Words label) {
        return new Element(id, required(label, "label"), text, holding, containing, isField, isPassword, inside,
                below, index, shot, role, after, before, having);
    }

    /** This element, showing {@code text} too. */
    @Link
    public Element text(Words text) {
        return new Element(id, label, required(text, "text"), holding, containing, isField, isPassword, inside,
                below, index, shot, role, after, before, having);
    }

    /** This element, holding {@code holding} too. */
    @Link
    public Element holding(Words holding) {
        return new Element(id, label, text, required(holding, "holding"), containing, isField, isPassword, inside,
                below, index, shot, role, after, before, having);
    }

    /** This element, its own text or label holding {@code containing} too. */
    @Link
    public Element containing(Words containing) {
        return new Element(id, label, text, holding, required(containing, "containing"), isField, isPassword,
                inside, below, index, shot, role, after, before, having);
    }

    /** This element, a text field Android does not mark a password's. */
    @Link
    public Element field() {
        return new Element(id, label, text, holding, containing, true, false, inside, below, index, shot, role,
                after, before, having);
    }

    /** This element, a field Android marks a password's. */
    @Link
    public Element password() {
        return new Element(id, label, text, holding, containing, false, true, inside, below, index, shot, role,
                after, before, having);
    }

    /**
     * This element, inside {@code container}: the "Network &amp; internet" of the list, not of the page beside it.
     * {@code container} is declared above this one: one declared below is still null here.
     */
    @Link
    public Element inside(Element container) {
        return new Element(id, label, text, holding, containing, isField, isPassword, required(container, "inside"),
                below, index, shot, role, after, before, having);
    }

    /** This element, the nearest one under {@code neighbour}, declared above this one. */
    @Link
    public Element below(Element neighbour) {
        return new Element(id, label, text, holding, containing, isField, isPassword, inside,
                required(neighbour, "below"), index, shot, role, after, before, having);
    }

    /**
     * This element, anywhere under {@code heading}: a section's rows, every one, where {@link #below} is the nearest
     * one. {@code heading} not on screen, none is. Declared above this one.
     */
    @Link
    public Element after(Element heading) {
        return new Element(id, label, text, holding, containing, isField, isPassword, inside, below, index, shot, role,
                required(heading, "after"), before, having);
    }

    /**
     * This element, anywhere above {@code heading}: a section ends at the next one's heading. {@code heading} not on
     * screen, the section runs to the list's end. Declared above this one.
     */
    @Link
    public Element before(Element heading) {
        return new Element(id, label, text, holding, containing, isField, isPassword, inside, below, index, shot, role,
                after, required(heading, "before"), having);
    }

    /**
     * This element, whose row holds what {@code part} finds: a recent app's title, whose row has a summary, not
     * <i>See all</i>'s, which has none. Its row is its nearest holder that holds no other node this element finds.
     * Declared above this one.
     */
    @Link
    public Element having(Element part) {
        return new Element(id, label, text, holding, containing, isField, isPassword, inside, below, index, shot, role,
                after, before, required(part, "having"));
    }

    /** This element, the {@code index}-th, from 0, of what its other clues find: it breaks when the list changes. */
    @Link
    public Element index(int index) {
        return new Element(id, label, text, holding, containing, isField, isPassword, inside, below, index, shot,
                role, after, before, having);
    }

    /** This element, shown in Studio as the picture at {@code path}. */
    @Link
    public Element shot(String path) {
        return new Element(id, label, text, holding, containing, isField, isPassword, inside, below, index, path,
                role, after, before, having);
    }

    /** This element, a website's of the role {@code role} too. */
    @Link
    public Element role(Role role) {
        return new Element(id, label, text, holding, containing, isField, isPassword, inside, below, index, shot,
                required(role, "role"), after, before, having);
    }

    /**
     * What a window or a tool calls it: its role, then its words in quotes ({@code … "x" …} when it contains them),
     * else its id; the field it is; then where it is. Two elements that find differently are shown differently.
     */
    public String shown() {
        Words words = words();
        String kind = isPassword ? "password field" : isField ? "text field" : null;
        boolean contained = text == null && label == null && holding == null;
        String said = words != null ? (contained ? "… \"" + words.text() + "\" …" : "\"" + words.text() + "\"")
                : id;
        String shown = said == null ? kind == null ? "element" : kind : kind == null ? said : said + " " + kind;
        if (role != null) shown = role.id() + " " + shown;
        if (inside != null) shown += " inside " + inside.shown();
        if (below != null) shown += " below " + below.shown();
        if (after != null) shown += " after " + after.shown();
        if (before != null) shown += " before " + before.shown();
        if (having != null) shown += " having " + having.shown();
        return index == null ? shown : shown + " #" + index;
    }

    /**
     * The words that tell this element, its first words' clue: its text, else its label, what it holds, then what it
     * contains; null when none.
     */
    public Words words() {
        return text != null ? text : label != null ? label : holding != null ? holding : containing;
    }

    private static String requiredId(String id) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("An element's id is blank");
        return id;
    }

    private static <T> T required(T clue, String name) {
        if (clue == null) {
            throw new IllegalArgumentException("An element's " + name + " is null: an element it names is declared"
                    + " below it, or a text is missing");
        }
        return clue;
    }
}
