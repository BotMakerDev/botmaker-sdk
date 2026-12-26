// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.text;
import com.botmaker.sdk.api.bot.BotSettings;
import com.botmaker.sdk.api.bot.PopupGuard;
import com.botmaker.sdk.api.console.Debug;

import com.botmaker.sdk.api.geometry.Point;
import com.botmaker.sdk.api.geometry.Rect;
import com.botmaker.sdk.api.capture.CaptureSource;
import com.botmaker.sdk.api.capture.Source;
import com.botmaker.sdk.internal.ocr.LineMatch;
import com.botmaker.sdk.internal.ocr.OcrEngine;
import com.botmaker.sdk.internal.trace.MissFrames;
import com.botmaker.sdk.internal.vision.DigitReader;

import java.awt.image.BufferedImage;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * On-screen text recognition (OCR): read text from a capture source and locate where given text appears.
 *
 * <p>The text counterpart to {@code ImageFinder} (templates) and {@code Pixel} (colour), and it follows the
 * same conventions: every call takes a {@link CaptureSource} (a window, a monitor, or the desktop); a search
 * <em>region</em> is expressed as a {@link CaptureSource#region(Rect) region of a source}; results come back
 * in <b>absolute screen coordinates</b>; the full result is parked in {@link #lastMatch()} so the
 * boolean-returning calls stay readable; and no-source overloads use {@link Source#current()}.
 *
 * <p>The heavy lifting lives in {@link OcrEngine} (OpenCV preprocessing + Tesseract). Tune recognition —
 * languages, page-segmentation mode, upscale, binarize, char whitelist — with an {@link OcrOptions}
 * overload; the default reads whole {@link TextResult.Level#LINE lines} of English so multi-word phrases
 * match.
 *
 * <pre>{@code
 * // Wait for a "Play" button's label, then click it.
 * CaptureSource game = CaptureSource.window("mygame.exe", "");
 * if (Text.waitFor("Play", game, Duration.ofSeconds(5))) {
 *     Mouse.click(Text.lastMatch().center());
 * }
 *
 * // Read a numeric HUD counter tuned for digits only.
 * CaptureSource gold = game.region(new Rect(1700, 30, 120, 40));
 * OcrOptions digits = OcrOptions.defaults().charWhitelist("0123456789").upscale(3.0);
 * String amount = Text.read(gold, digits);
 * }</pre>
 *
 * <p><b>Nothing here is hidden from the palette, and that is new in 1.2.0.</b> The paragraph that stood here
 * explained why none of the {@link OcrOptions} overloads were offered: {@code OcrOptions} lived in
 * {@code botmaker-shared} rather than in {@code api}, so Studio had no picker, no import and no declarable
 * type for it, and an offered {@code read(source, opts)} would have handed the user a block whose second
 * argument they could not fill. It was recorded as a known leak — an unversioned type reachable from a
 * versioned facade — rather than a design.
 *
 * <p>Two things closed it. {@code OcrOptions}, {@link OcrLanguage} and {@link TextResult} moved into
 * {@code api} under the SDK's own contract ({@code api.text} since 2026-10-01). And the palette's
 * unit of curation became the member <em>name</em> rather than the overload, so {@code read} is one menu
 * entry whose other shapes sit behind it — there was no longer a way to hide nine overloads without hiding
 * the nine operations they belong to. The second change is what made the first urgent.
 */
public final class Text {

    /**
     * Default OCR options for the facade: {@link OcrOptions#defaults()} at {@link TextResult.Level#LINE},
     * so a whole line is one match and multi-word phrases like {@code "Game Over"} match via substring.
     */
    public static final OcrOptions DEFAULT_OPTIONS = OcrOptions.defaults().level(TextResult.Level.LINE);

    // Text results are tracked in their own slot, separate from Vision's template and colour ones: a bot
    // commonly interleaves all three (find a button by template, check its colour, read its label), and
    // sharing a slot would let each clobber the others. They lived on Vision until 2026-10-01.
    private static final ThreadLocal<TextMatch> lastMatch = new ThreadLocal<>();
    private static final ThreadLocal<List<TextMatch>> lastMatchList = new ThreadLocal<>();

    private Text() {}

    // ---------------------------------------------------------------------
    // the last search — what the boolean-returning calls found
    // ---------------------------------------------------------------------

    /**
     * Returns the most recent text match for the current thread, or a not-found match if no {@code Text}
     * search has run yet on this thread.
     *
     * @return the last text match, never null
     */
    public static TextMatch lastMatch() {
        TextMatch result = lastMatch.get();
        return result != null ? result : TextMatch.notFound();
    }

    /**
     * Returns the most recent list of text matches for the current thread (from {@link #findAll}), or an
     * empty list if none has been performed yet.
     *
     * @return the last text match list, never null
     */
    public static List<TextMatch> lastMatchList() {
        List<TextMatch> result = lastMatchList.get();
        return result != null ? result : new ArrayList<>();
    }

    /** Whether the last text search for the current thread found something. */
    public static boolean lastMatchFound() {
        return lastMatch().isFound();
    }

    /** Clears the last text match and text match list for the current thread. */
    public static void clearLastMatch() {
        lastMatch.remove();
        lastMatchList.remove();
    }

    /**
     * Invokes {@code action} with the last text match if one was found. Does nothing otherwise.
     *
     * @return true if a match existed and the action was invoked
     */
    public static boolean ifLastMatch(java.util.function.Consumer<TextMatch> action) {
        TextMatch result = lastMatch();
        if (result.isFound()) {
            action.accept(result);
            return true;
        }
        return false;
    }

    private static void setLastMatch(TextMatch result) {
        lastMatch.set(result);
        lastMatchList.remove();
    }

    private static void setLastMatchList(List<TextMatch> results) {
        lastMatchList.set(results);
        lastMatch.set(results.isEmpty() ? TextMatch.notFound() : results.get(0));
    }

    // ---------------------------------------------------------------------
    // read — pull all text out of a source
    // ---------------------------------------------------------------------

    /** All recognized text within {@code source}, as one string. Empty string if nothing is read. */
    public static String read(CaptureSource source) {
        return read(source, DEFAULT_OPTIONS);
    }

    /** {@link #read(CaptureSource)} against the current source. */
    public static String read() {
        return read(Source.current(), DEFAULT_OPTIONS);
    }

    /**
     * All recognized text within {@code source} using {@code opts}, as one string. {@code null} options are
     * {@link #DEFAULT_OPTIONS}, here and in every {@code OcrOptions} overload.
     */
    public static String read(CaptureSource source, OcrOptions opts) {
        BufferedImage img = source.capture();
        if (img == null) return "";
        return OcrEngine.text(img, orDefault(opts));
    }

    /**
     * {@code opts}, or {@link #DEFAULT_OPTIONS} for {@code null}. Until the SDK plugin declared
     * {@code OcrOptions} (2026-09-29), Studio seeded a dropped block's options with {@code null}; that threw from
     * {@link #read} and, in every search, was caught as "no text". A bot written then still passes it.
     */
    static OcrOptions orDefault(OcrOptions opts) {
        return opts == null ? DEFAULT_OPTIONS : opts;
    }

    // ---------------------------------------------------------------------
    // readDigits — a number in the game's own font, by its digit pictures
    // ---------------------------------------------------------------------

    /**
     * The number shown within {@code source}, read with {@code digits}' pictures rather than OCR — for a game font
     * OCR misreads: {@code Text.readDigits(game.region(new Rect(40, 12, 90, 24)), Digits.GOLD).orElse(0)}. Empty when no digit is
     * there, or when a gap as wide as a digit the set does not hold sits between two digits; a narrower separator
     * the set does not hold is passed over. A set that holds the marks reads them (2026-11-09): {@code 37.1K} is
     * 37100, {@code 2M} 2000000, and {@code 350/500} 350, the number before the {@code /}; without the {@code /}'s
     * picture it reads {@code 350500}, so cut a number that shows it.
     */
    public static OptionalLong readDigits(CaptureSource source, DigitSet digits) {
        try {
            return DigitReader.read(source, digits, BotSettings.current().confidence());
        } catch (RuntimeException | LinkageError e) {
            Debug.error("readDigits failed: " + e.getMessage(), e);
            return OptionalLong.empty();
        }
    }

    /** {@link #readDigits(CaptureSource, DigitSet)} against the current source. */
    public static OptionalLong readDigits(DigitSet digits) {
        return readDigits(Source.current(), digits);
    }

    // ---------------------------------------------------------------------
    // find — does this text appear? (substring, case-insensitive)
    // ---------------------------------------------------------------------

    /**
     * Whether {@code needle} appears within {@code source} (case-insensitive substring of a recognized
     * line). The matching line is stored in {@link #lastMatch()}.
     */
    public static boolean find(String needle, CaptureSource source) {
        return find(needle, source, DEFAULT_OPTIONS);
    }

    /** {@link #find(String, CaptureSource)} against the current source. */
    public static boolean find(String needle) {
        return find(needle, Source.current(), DEFAULT_OPTIONS);
    }

    /** {@link #find(String, CaptureSource)} using {@code opts}. */
    public static boolean find(String needle, CaptureSource source, OcrOptions opts) {
        TextMatch hit = firstMatching(recognize(source, opts), m -> containsIgnoreCase(m.text(), needle));
        setLastMatch(hit);
        return hit.isFound();
    }

    /**
     * Whether some recognized text within {@code source} <em>exactly</em> equals {@code target}
     * (case-insensitive, trimmed) — stricter than {@link #find}. The hit is stored in
     * {@link #lastMatch()}.
     */
    public static boolean findExact(String target, CaptureSource source) {
        return findExact(target, source, DEFAULT_OPTIONS);
    }

    /** {@link #findExact(String, CaptureSource)} using {@code opts}. */
    public static boolean findExact(String target, CaptureSource source, OcrOptions opts) {
        TextMatch hit = firstMatching(recognize(source, opts),
                m -> m.text() != null && m.text().trim().equalsIgnoreCase(target.trim()));
        setLastMatch(hit);
        return hit.isFound();
    }

    /**
     * Whether some recognized text within {@code source} matches the regular expression {@code regex}
     * (via {@link java.util.regex.Matcher#find}). The hit is stored in
     * {@link #lastMatch()}.
     */
    public static boolean findMatching(String regex, CaptureSource source) {
        return findMatching(regex, source, DEFAULT_OPTIONS);
    }

    /** {@link #findMatching(String, CaptureSource)} using {@code opts}. */
    public static boolean findMatching(String regex, CaptureSource source, OcrOptions opts) {
        Pattern pattern = Pattern.compile(regex);
        TextMatch hit = firstMatching(recognize(source, opts),
                m -> m.text() != null && pattern.matcher(m.text()).find());
        setLastMatch(hit);
        return hit.isFound();
    }

    // ---------------------------------------------------------------------
    // findFuzzy — approximate match, tolerant of OCR noise (edit distance)
    // ---------------------------------------------------------------------

    /** Default edit-distance tolerance for {@link #findFuzzy}: 2 characters (e.g. {@code "P1ay"} ≈ {@code "Play"}). */
    public static final int DEFAULT_FUZZY_DISTANCE = 2;

    /**
     * Whether {@code needle} appears within {@code source} <em>approximately</em> — case-insensitive, tolerating
     * up to {@link #DEFAULT_FUZZY_DISTANCE} character edits (insertions/deletions/substitutions). Forgives the
     * usual OCR misreads ({@code l↔1}, {@code O↔0}, a dropped letter) that make {@link #find}'s exact substring
     * miss. The matching line is stored in {@link #lastMatch()}.
     */
    public static boolean findFuzzy(String needle, CaptureSource source) {
        return findFuzzy(needle, DEFAULT_FUZZY_DISTANCE, source, DEFAULT_OPTIONS);
    }

    /** {@link #findFuzzy(String, CaptureSource)} against the current source. */
    public static boolean findFuzzy(String needle) {
        return findFuzzy(needle, DEFAULT_FUZZY_DISTANCE, Source.current(), DEFAULT_OPTIONS);
    }

    /** {@link #findFuzzy(String, CaptureSource)} with an explicit {@code maxDistance} edit tolerance. */
    public static boolean findFuzzy(String needle, int maxDistance, CaptureSource source) {
        return findFuzzy(needle, maxDistance, source, DEFAULT_OPTIONS);
    }

    /** {@link #findFuzzy(String, int, CaptureSource)} using {@code opts}. */
    public static boolean findFuzzy(String needle, int maxDistance, CaptureSource source, OcrOptions opts) {
        TextMatch hit = firstMatching(recognize(source, opts), m -> fuzzyContains(m.text(), needle, maxDistance));
        setLastMatch(hit);
        return hit.isFound();
    }

    // ---------------------------------------------------------------------
    // findAll — every place this text appears
    // ---------------------------------------------------------------------

    /**
     * Every recognized text within {@code source} containing {@code needle} (case-insensitive). The list
     * is stored in {@link #lastMatchList()}.
     *
     * @return how many matched
     */
    public static int findAll(String needle, CaptureSource source) {
        return findAll(needle, source, DEFAULT_OPTIONS);
    }

    /** {@link #findAll(String, CaptureSource)} using {@code opts}. */
    public static int findAll(String needle, CaptureSource source, OcrOptions opts) {
        List<TextMatch> hits = new ArrayList<>();
        for (TextMatch m : recognize(source, opts)) {
            if (containsIgnoreCase(m.text(), needle)) hits.add(m);
        }
        setLastMatchList(hits);
        return hits.size();
    }

    /**
     * Every piece of recognized text within {@code source}, whatever it says — a general "read everything,
     * with positions" call. The list is stored in {@link #lastMatchList()}.
     *
     * @return how many pieces of text were recognized
     */
    public static int readAll(CaptureSource source, OcrOptions opts) {
        List<TextMatch> all = recognize(source, opts);
        setLastMatchList(all);
        return all.size();
    }

    /** {@link #readAll(CaptureSource, OcrOptions)} at the default options. */
    public static int readAll(CaptureSource source) {
        return readAll(source, DEFAULT_OPTIONS);
    }

    // ---------------------------------------------------------------------
    // waitFor — poll until the text shows up / goes away
    // ---------------------------------------------------------------------

    /**
     * Polls until {@code needle} appears in {@code source} or {@code timeout} elapses. A timeout is a
     * {@link Duration}; the {@code long} milliseconds spellings were deleted on 2026-10-01.
     *
     * @return true if it appeared; the match is in {@link #lastMatch()}
     */
    public static boolean waitFor(String needle, CaptureSource source, Duration timeout) {
        return waitFor(needle, source, DEFAULT_OPTIONS, timeout);
    }

    /** {@link #waitFor(String, CaptureSource, Duration)} using {@code opts}. */
    public static boolean waitFor(String needle, CaptureSource source, OcrOptions opts, Duration timeout) {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        while (System.currentTimeMillis() < deadline) {
            if (find(needle, source, opts)) return true;
            if (sleep()) return false;
        }
        MissFrames.missed("timed out waiting for text \"" + needle + "\"", source, null);
        PopupGuard.uncover();    // as ImageWaiter's timeout: an overlay the map lacks may be what hid it
        return false;
    }

    /**
     * Polls until {@code needle} is <em>gone</em> from {@code source}, or {@code timeout} elapses. Only a frame
     * without it says it is gone: while the source gives none, or it cannot be read, the wait goes on.
     */
    public static boolean waitForGone(String needle, CaptureSource source, Duration timeout) {
        return waitForGone(needle, source, DEFAULT_OPTIONS, timeout);
    }

    /** {@link #waitForGone(String, CaptureSource, Duration)} using {@code opts}. */
    public static boolean waitForGone(String needle, CaptureSource source, OcrOptions opts, Duration timeout) {
        long deadline = System.currentTimeMillis() + timeout.toMillis();
        boolean unread = false;
        while (System.currentTimeMillis() < deadline) {
            Optional<List<TextMatch>> seen = look(source, opts);
            TextMatch hit = firstMatching(seen.orElseGet(List::of), m -> containsIgnoreCase(m.text(), needle));
            setLastMatch(hit);
            unread = seen.isEmpty();
            if (!unread && !hit.isFound()) return true;
            if (sleep()) return false;
        }
        MissFrames.missed("timed out: text \"" + needle + "\""
                + (unread ? " not seen gone, the screen could not be read" : " still showing"), source, null);
        return false;
    }

    // ---------------------------------------------------------------------
    // internals
    // ---------------------------------------------------------------------

    /** {@link #look}, no frame read as no text. */
    private static List<TextMatch> recognize(CaptureSource source, OcrOptions opts) {
        return look(source, opts).orElseGet(ArrayList::new);
    }

    /**
     * Recognizes {@code source} and maps every {@link TextResult} (source-local coords) onto a
     * {@link TextMatch} (absolute screen coords) via the source origin — the OCR analogue of
     * {@code Pixel.map(...)}; empty when no frame could be read. A genuine native-load failure surfaces as an
     * {@link Error} and is intentionally not caught, so it cannot masquerade as "no text".
     */
    private static Optional<List<TextMatch>> look(CaptureSource source, OcrOptions opts) {
        try {
            BufferedImage img = source.capture();
            if (img == null) return Optional.empty();
            List<TextResult> raw = OcrEngine.recognize(img, orDefault(opts));
            Point origin = source.origin();
            List<TextMatch> out = new ArrayList<>(raw.size());
            for (TextResult r : raw) {
                Rect b = r.bounds();
                Rect abs = new Rect(b.x() + origin.x(), b.y() + origin.y(), b.width(), b.height());
                out.add(new TextMatch(r.text(), abs, r.confidence()));
            }
            return Optional.of(out);
        } catch (Exception e) {
            Debug.error("error reading text: " + e.getMessage(), e);
            return Optional.empty();
        }
    }

    private static TextMatch firstMatching(List<TextMatch> matches, java.util.function.Predicate<TextMatch> pred) {
        for (TextMatch m : matches) {
            if (pred.test(m)) return m;
        }
        return TextMatch.notFound();
    }

    static boolean containsIgnoreCase(String haystack, String needle) {
        if (haystack == null || needle == null) return false;
        return haystack.toLowerCase(Locale.ROOT).contains(needle.toLowerCase(Locale.ROOT));
    }

    /**
     * Whether {@code line} approximately contains {@code needle} within {@code maxDistance} edits
     * (case-insensitive). Exact substring is an early yes (distance 0); otherwise the needle is slid across the
     * line one window at a time (window = the needle's length ± {@code maxDistance}) and the best
     * {@link LineMatch#distance} is compared to the budget — so a short needle can match inside a longer
     * noisy line without the line's extra length counting against it.
     */
    static boolean fuzzyContains(String line, String needle, int maxDistance) {
        if (line == null || needle == null) return false;
        if (maxDistance < 0) maxDistance = 0;
        String hay = line.toLowerCase(Locale.ROOT);
        String pat = needle.toLowerCase(Locale.ROOT);
        if (pat.isEmpty()) return true;
        if (hay.contains(pat)) return true;                       // distance 0 fast path
        if (hay.length() < pat.length() - maxDistance) return false;
        int min = Math.max(1, pat.length() - maxDistance);
        int max = pat.length() + maxDistance;
        for (int start = 0; start < hay.length(); start++) {
            int limit = Math.min(hay.length(), start + max);
            for (int end = start + min; end <= limit; end++) {
                if (LineMatch.distance(hay.substring(start, end), pat) <= maxDistance) return true;
            }
        }
        return false;
    }

    /** Sleeps the poll interval; returns true if interrupted (caller should abort the wait). */
    private static boolean sleep() {
        try {
            Thread.sleep(100);
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return true;
        }
    }
}
