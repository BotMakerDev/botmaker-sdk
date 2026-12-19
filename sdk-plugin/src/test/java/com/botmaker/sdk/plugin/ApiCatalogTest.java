// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.catalog.FacadeEntry;
import com.botmaker.plugin.api.catalog.MemberEntry;
import com.botmaker.plugin.api.catalog.MemberId;
import com.botmaker.plugin.api.catalog.PaletteCatalog;
import com.botmaker.plugin.api.palette.PaletteSteps;
import com.botmaker.sdk.api.bot.Bot;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The catalog's build gate: <b>a broken entry fails the build, not a menu.</b>
 *
 * <p>The host builds the catalog from the plugin's palette steps ({@link SdkPalette}); classes are named by class
 * literal and members by method reference, so nothing in it can go stale against a rename.
 *
 * <p>What is still worth checking is everything the compiler cannot decide on its own: that every id names a
 * public member of its own facade, that nothing is offered twice, that no simple name is claimed twice (the
 * editor keys imports on it), that nothing outside {@code com.botmaker.sdk.api} — nothing a bot can write down
 * — reached the palette, that nothing hidden was offered anyway, and that offered means an {@code offer} step
 * while plumbing stays out of the catalogue.
 *
 * <p>And one that is load-bearing: {@link PaletteCatalog#problems()} must be <b>empty</b>. Load-time
 * validation degrades rather than throwing, because a malformed catalog must never be the reason a project will
 * not open, so in production a duplicated {@code byDefault} costs one entry and a logged sentence. Here it costs a
 * red build, which is where that mistake should actually be found.
 */
class ApiCatalogTest {

    private static final String API_PACKAGE = "com.botmaker.sdk.api.";

    private static final PaletteSteps PALETTE = new SdkPalette().palette();

    private static final PaletteCatalog CATALOG = new SdkPlugin().catalog();

    private static PaletteCatalog catalog() {
        return CATALOG;
    }

    @Test
    @DisplayName("the catalog builds and is not empty")
    void catalogBuilds() {
        assertFalse(catalog().isEmpty(), "the SDK's palette offers nothing");
    }

    @Test
    @DisplayName("the plugin's catalog is its palette's, the library's classes among them")
    void thePluginsCatalogIsItsPalette() {
        assertEquals(PaletteCatalog.of(PALETTE).facades().stream().map(FacadeEntry::qualifiedName).toList(),
                catalog().facades().stream().map(FacadeEntry::qualifiedName).toList());
        assertTrue(catalog().facade(Bot.class.getName()).isPresent(), "the library's Bot is offered");
    }

    @Test
    @DisplayName("nothing was reported as malformed")
    void noProblems() {
        assertTrue(catalog().problems().isEmpty(),
                "PaletteCatalog.scan reported: " + String.join("; ", catalog().problems()));
    }

    @Test
    @DisplayName("every entry resolves to a public member of its own facade")
    void everyEntryResolves() {
        for (FacadeEntry facade : catalog().facades()) {
            for (MemberEntry member : facade.members()) {
                MemberId id = member.id();
                assertSame(facade.type(), id.declaringClass(),
                        id + " is filed under " + facade.qualifiedName());
                Executable resolved = resolve(id);
                assertTrue(resolved != null, id + " names no member of " + facade.qualifiedName());
                assertTrue(Modifier.isPublic(resolved.getModifiers()), id + " is not public");
            }
        }
    }

    @Test
    @DisplayName("only types a bot can write down are catalogued")
    void everyFacadeIsPublicApi() {
        for (FacadeEntry facade : catalog().facades()) {
            assertTrue(Modifier.isPublic(facade.type().getModifiers()),
                    facade.qualifiedName() + " is not public");
            assertTrue(facade.qualifiedName().startsWith(API_PACKAGE),
                    facade.qualifiedName() + " is not under " + API_PACKAGE
                            + "; a bot cannot write that name down, so it cannot be offered");
        }
    }

    /**
     * An {@code offer} step is what offers a class and the rest of the catalogue is what offered calls reach: a
     * value type is catalogued because a call takes it, and plumbing no call hands over is not catalogued at all.
     */
    @Test
    @DisplayName("offered is an offer step; value types are reached, plumbing is not")
    void offeredIsPaletteAndTheRestIsReached() {
        Set<Class<?>> offers = new HashSet<>();
        for (PaletteSteps.Offer offer : PALETTE.offers()) offers.add(offer.owner());
        for (FacadeEntry facade : catalog().facades()) {
            assertEquals(offers.contains(facade.type()), facade.offered(),
                    facade.qualifiedName() + ": offered disagrees with the offer steps");
        }
        for (Class<?> value : new Class<?>[]{com.botmaker.sdk.api.geometry.Point.class,
                com.botmaker.sdk.api.vision.MatchResult.class, com.botmaker.sdk.api.vision.ImageTemplate.class,
                com.botmaker.sdk.api.input.Key.class, com.botmaker.sdk.api.capture.CaptureSource.class}) {
            assertTrue(catalog().offers(value), value.getSimpleName() + " is reached by an offered call");
        }
        for (Class<?> plumbing : new Class<?>[]{com.botmaker.sdk.api.console.Debug.class,
                com.botmaker.sdk.api.bot.PopupGuard.class}) {
            assertFalse(catalog().offers(plumbing), plumbing.getSimpleName() + " is plumbing no call hands over");
        }
    }

    @Test
    @DisplayName("nothing hidden reached the palette")
    void nothingHiddenIsOffered() {
        for (FacadeEntry facade : catalog().facades()) {
            for (MemberEntry member : facade.members()) {
                assertFalse(PALETTE.hidden(member.id().declaringClass(), member.id().name()),
                        member.id() + " is hidden and was offered anyway");
            }
        }
    }

    @Test
    @DisplayName("nothing is offered twice, and no simple name is claimed twice")
    void noDuplicates() {
        Set<String> simpleNames = new HashSet<>();
        for (FacadeEntry facade : catalog().facades()) {
            assertTrue(simpleNames.add(facade.simpleName()),
                    "two facades share the simple name " + facade.simpleName()
                            + "; the editor keys imports on it");
            Set<MemberId> seen = new HashSet<>();
            for (MemberEntry member : facade.members()) {
                assertTrue(seen.add(member.id()), member.id() + " is offered twice");
            }
        }
    }

    // ----------------------------------------------------------------------------------------- helpers

    /** The member {@code id} names, or {@code null}. Matches on the JVM descriptor, so overloads differ. */
    private static Executable resolve(MemberId id) {
        if (id.isConstructor()) {
            for (Constructor<?> candidate : id.declaringClass().getDeclaredConstructors()) {
                if (MemberId.of(candidate).descriptor().equals(id.descriptor())) return candidate;
            }
            return null;
        }
        for (Method candidate : id.declaringClass().getDeclaredMethods()) {
            if (candidate.getName().equals(id.name()) && MemberId.of(candidate).descriptor().equals(id.descriptor())) {
                return candidate;
            }
        }
        return null;
    }
}
