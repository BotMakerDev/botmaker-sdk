// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.explore;

import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Input;
import com.botmaker.sdk.api.screens.Verdict;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.shared.emulator.tree.Trait;
import com.botmaker.shared.emulator.tree.UiNode;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Whether a run exploring on its own may press an input now (spec §4, 2026-11-09). The guards are general, not a
 * game's (the user's call): what is in front (another app, a system dialog), the field under the press (a password,
 * a card), the input's verdict, and the text around it (a currency sign, one of the author's words). Pure over what
 * it is given: the caller reads the screen.
 */
public final class Guards {

    /** Why a press is refused, or {@link #NONE}. */
    public enum Kind { NONE, FOREIGN_WINDOW, SYSTEM_DIALOG, SENSITIVE_FIELD, NO_VERDICT, NEVER, TEXT }

    /** A guard's answer: {@code kind}, and one line saying what it saw. */
    public record Refusal(Kind kind, String why) {
        public Refusal {
            Objects.requireNonNull(kind, "kind");
            why = why == null ? "" : why;
        }

        public boolean refused() {
            return kind != Kind.NONE;
        }
    }

    /** Pressed: nothing in the way. */
    public static final Refusal PRESS = new Refusal(Kind.NONE, "");

    /**
     * What is around a press now.
     *
     * @param text       the text read near the input ({@link #near})
     * @param foreground what is in front and what should be
     * @param at         the screen tree's nodes under the press point, smallest first; empty without a tree
     * @param unread     whether the text could not be read: {@code text} is then empty, and says nothing
     * @param beside     the picture the text was read in; empty when the press has no place of its own
     * @param closer     what a closer read of the input's place found near it, over and above {@code text}
     */
    public record Around(List<TextResult> text, Foreground foreground, List<UiNode> at, boolean unread,
                         Optional<Beside> beside, List<TextResult> closer) {
        public Around {
            closer = closer == null ? List.of() : List.copyOf(closer);
            text = text == null ? List.of() : List.copyOf(text);
            foreground = foreground == null ? Foreground.UNKNOWN : foreground;
            at = at == null ? List.of() : List.copyOf(at);
            beside = beside == null ? Optional.empty() : beside;
        }

        /** What is around a press whose text was read. */
        public Around(List<TextResult> text, Foreground foreground, List<UiNode> at) {
            this(text, foreground, at, Optional.empty());
        }

        /** What is around a press whose text was read in {@code beside}. */
        public Around(List<TextResult> text, Foreground foreground, List<UiNode> at, Optional<Beside> beside) {
            this(text, List.of(), foreground, at, beside);
        }

        /** The same, {@code closer} read too. */
        public Around(List<TextResult> text, List<TextResult> closer, Foreground foreground, List<UiNode> at,
                      Optional<Beside> beside) {
            this(text, foreground, at, false, beside, closer);
        }

        /** Every line read, by either read. */
        List<TextResult> lines() {
            return Stream.concat(text.stream(), closer.stream()).distinct().toList();
        }

        /** What is around a press whose text could not be read: a free press is refused. */
        public static Around unread(Foreground foreground, List<UiNode> at) {
            return new Around(List.of(), foreground, at, true, Optional.empty(), List.of());
        }
    }

    /**
     * Android's own packages, which show a dialog or sheet over an app: permissions, installs, the store and its
     * billing, Google accounts, the share chooser, the system UI.
     */
    static final Set<String> SYSTEM_PACKAGES = Set.of("android", "com.android.systemui",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.packageinstaller", "com.google.android.packageinstaller", "com.android.vending",
            "com.google.android.gms", "com.android.intentresolver", "com.android.settings");

    /** A field's id, label or text naming payment details; read on fields only, so a game's cards are not one. */
    private static final Pattern PAYMENT = Pattern.compile(
            "card|\\bcc.?(num|no)|cvv|cvc|security.?code|iban|expir|mm\\s*/\\s*yy", Pattern.CASE_INSENSITIVE);

    /** One of the author's words, and what finds it whole. */
    private record Word(String said, Pattern whole) {}

    private final List<Word> words;

    private Guards(List<Word> words) {
        this.words = words;
    }

    /** Guards matching the author's {@code words} too ({@code GUARD_WORDS}), case-blind and whole. */
    public static Guards with(List<String> words) {
        return new Guards(words == null ? List.of() : words.stream()
                .filter(word -> word != null && !word.isBlank())
                .map(String::strip)
                .map(word -> new Word(word, Pattern.compile("(?<![\\p{L}\\p{N}])" + Pattern.quote(word)
                        + "(?![\\p{L}\\p{N}])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)))
                .toList());
    }

    /**
     * Whether anything may be pressed with {@code around}'s foreground: a press with no input of its own (a way back
     * by the map's close button) is guarded by this alone.
     */
    public Refusal front(Around around) {
        Foreground front = around.foreground();
        if (!front.dialog().isEmpty()) {
            return new Refusal(Kind.SYSTEM_DIALOG, "A system dialog is in front: " + front.dialog() + ".");
        }
        if (front.foreign()) {
            String now = front.inFront().isEmpty() ? "nothing readable" : front.inFront();
            return SYSTEM_PACKAGES.contains(front.inFront())
                    ? new Refusal(Kind.SYSTEM_DIALOG, "A system dialog is in front (" + now + "), not " + front.target() + ".")
                    : new Refusal(Kind.FOREIGN_WINDOW, now + " is in front, not " + front.target() + ".");
        }
        return PRESS;
    }

    /** As {@link #check(Input, Verdict, Around)}, by {@code input}'s own verdict. */
    public Refusal check(Input input, Around around) {
        return check(input, input.verdict(), around);
    }

    /**
     * Whether {@code input}, of {@code verdict} on the map the run walks ({@link ScreenGraph#verdict}), may be pressed
     * with {@code around} as it is, else the first guard in the way.
     */
    public Refusal check(Input input, Verdict verdict, Around around) {
        Refusal front = front(around);
        if (front.refused()) return front;
        Refusal field = field(input, around);
        if (field.refused()) return field;
        switch (verdict) {
            case Verdict.None ignored -> {
                return new Refusal(Kind.NO_VERDICT, "It has no verdict: say free, spends or never.");
            }
            case Verdict.Never(String why) -> {
                return new Refusal(Kind.NEVER, "It is never pressed: " + why.strip().replaceAll("\\.+$", "") + ".");
            }
            case Verdict.Spends ignored -> {
                return PRESS;
            }
            case Verdict.Free ignored -> {}
        }
        return text(around);
    }

    /**
     * Whether the game's usual close button {@code close} may be pressed: it closes, whatever it is on, so it needs no
     * verdict, but the text beside it is read as a free press's is. A verdict it has holds.
     */
    public Refusal closes(Input close, Around around) {
        if (!(close.verdict() instanceof Verdict.None)) return check(close, around);
        Refusal front = front(around);
        if (front.refused()) return front;
        Refusal field = field(close, around);
        return field.refused() ? field : text(around);
    }

    /** Refuses a press of {@code input} on a field nothing presses ({@link #sensitive}). */
    private static Refusal field(Input input, Around around) {
        // A field typing a secret is BotMaker's to fill, the run never holding it: the one press a password field takes.
        // A payment field refuses it still.
        boolean typesSecret = Input.buttonOf(input) instanceof Button button && button.isSecret();
        return around.at().stream().filter(node -> !(typesSecret && node.has(Trait.PASSWORD)))
                .map(Guards::sensitive).flatMap(Optional::stream).findFirst()
                .map(why -> new Refusal(Kind.SENSITIVE_FIELD, why)).orElse(PRESS);
    }

    /**
     * {@code refusal}, or the refusal of a press the map calls {@code label} when that name holds one of the author's
     * words ({@code bigBangButton} for <em>big bang</em>): a picture of a word is often one no read finds a word in.
     * An input of verdict {@code spends} is the author's to press, as beside a text.
     */
    public Refusal named(String label, Verdict verdict, Refusal refusal) {
        if (refusal.refused() || label == null || verdict instanceof Verdict.Spends) return refusal;
        String said = label.replaceAll("(?<=\\p{Ll})(?=\\p{Lu})|(?<=\\p{L})(?=\\p{N})", " ").replace('_', ' ');
        return words.stream().filter(word -> word.whole().matcher(said).find()).findFirst()
                .map(word -> new Refusal(Kind.TEXT, "Its name has the word \"" + word.said()
                        + "\"; it may spend: say spends or never.")).orElse(refusal);
    }

    /** Refuses a press beside a text that says it may spend, or beside one that could not be read. */
    private Refusal text(Around around) {
        if (around.unread()) {
            return new Refusal(Kind.TEXT, "The text beside it could not be read; it may spend: say spends or never.");
        }
        for (TextResult read : around.lines()) {
            String text = read.text() == null ? "" : read.text();
            Optional<String> hit = around.text().contains(read) ? hit(text) : hitCloser(text);
            if (hit.isPresent()) {
                return new Refusal(Kind.TEXT, "\"" + text.strip() + "\" beside it has " + hit.get()
                        + "; it may spend: say spends or never.");
            }
        }
        return PRESS;
    }

    /**
     * An amount with cents ({@code 8.99}, {@code 4,99}): a price whose currency sign was read as something else, as a
     * euro sign is ({@code «8.99}). Not a factor, a share or a short count: {@code x1.25}, {@code 1.25x}, {@code 12.50%},
     * {@code 3.25M}.
     */
    private static final Pattern CENTS = Pattern.compile(
            "(?<![\\p{N}.,xX×])\\p{N}{1,4}[.,]\\p{N}{2}(?![\\p{N}%xX×kKmMbB]|[.,]\\p{N})");

    /**
     * A text that is a price alone, its sign or some digits read as letters ({@code SO.99} for $0.99, {@code S9II.I9}):
     * S, O, l and I stand for $, 0 and 1. The whole text, so a word that ends a sentence is none.
     */
    private static final Pattern MISREAD = Pattern.compile(
            "[^\\p{L}\\p{N}]*[\\p{N}SOolI|]{1,5}[.,](?=.?\\p{N})[\\p{N}OolI|]{2}[^\\p{L}\\p{N}%]*");
    /** A plain number: {@link #CENTS} alone says which of those is a price. */
    private static final Pattern PLAIN = Pattern.compile("[^SOolI|]*");

    /** What in {@code text} refuses a free press: a currency sign, an amount with cents, or one of the author's words. */
    Optional<String> hit(String text) {
        for (int at = 0; at < text.length(); ) {
            int c = text.codePointAt(at);
            if (Character.getType(c) == Character.CURRENCY_SYMBOL) return Optional.of("the currency sign " + Character.toString(c));
            at += Character.charCount(c);
        }
        Matcher cents = CENTS.matcher(text);
        if (cents.find()) return Optional.of("the amount " + cents.group());
        if (MISREAD.matcher(text).matches() && !PLAIN.matcher(text).matches()) {
            return Optional.of("what looks like a price");
        }
        return words.stream().filter(word -> word.whole().matcher(text).find())
                .map(word -> "the word \"" + word.said() + "\"")
                .findFirst();
    }

    /** A digit, or a word all of letters that {@link #MISREAD} takes for some ({@code SOO}). */
    private static final Pattern DIGITS = Pattern.compile("\\p{N}|(?<!\\p{L})[SOolI]+(?!\\p{L})");

    /**
     * As {@link #hit}, for a text only the closer read found. That read takes a coin or an arrow for a lone sign
     * ({@code ¢}), so a sign with no digit beside it says nothing here. A price whose every digit is misread
     * ({@code $ SHY}) passes by this.
     */
    Optional<String> hitCloser(String text) {
        return hit(DIGITS.matcher(text).find() ? text : text.replaceAll("\\p{Sc}", " "));
    }

    /** Whether {@code node} is an app's text field: one a tap only focuses, filled by what is typed after it. */
    public static boolean textField(UiNode node) {
        String type = node.className();
        return type.endsWith("EditText") || type.endsWith("TextField") || type.endsWith("AutoCompleteTextView");
    }

    /** Why {@code node} is a field nothing presses — a password, or payment details — or empty. */
    static Optional<String> sensitive(UiNode node) {
        if (node.has(Trait.PASSWORD)) return Optional.of("It is a password field.");
        boolean field = textField(node);
        String said = (node.id() + " " + node.label() + " " + node.text()).toLowerCase(Locale.ROOT);
        return field && PAYMENT.matcher(said).find()
                ? Optional.of("It is a payment field (" + node.shortId() + ").") : Optional.empty();
    }

    /**
     * The text of {@code read} near {@code box}: inside the box grown by half its width each side and half its height
     * above and below. A box of no size is not known: then none, since all of {@code read} refused a page's every
     * link for a price elsewhere on it (2026-11-20).
     */
    public static List<TextResult> near(Rect box, List<TextResult> read) {
        if (box == null || box.width() <= 0 || box.height() <= 0) return List.of();
        Rect grown = grown(box);
        return read.stream().filter(text -> text.bounds() != null && grown.overlaps(text.bounds())).toList();
    }

    /** {@code box} grown by half its width each side and half its height above and below: what is beside it. */
    static Rect grown(Rect box) {
        return new Rect(box.x() - box.width() / 2, box.y() - box.height() / 2, box.width() * 2, box.height() * 2);
    }
}
