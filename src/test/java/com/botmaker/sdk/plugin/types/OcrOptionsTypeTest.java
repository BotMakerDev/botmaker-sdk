// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.types;

import com.botmaker.bot.chains.Chains;
import com.botmaker.plugin.api.value.DeclaredCall;
import com.botmaker.sdk.api.text.OcrOptions;
import com.botmaker.sdk.api.text.Text;
import com.botmaker.sdk.api.text.TextResult;
import com.botmaker.sdk.plugin.SdkPlugin;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code OcrOptions} as a declared type: its constructor gives every part back, a fresh one has no part the
 * host cannot write, and the chain a person writes by hand is one call with a link per wither.
 */
class OcrOptionsTypeTest {

    @Test
    void theConstructorGivesEveryPartBack() {
        OcrOptions value = OcrOptions.defaults().languages("eng+jpn").upscale(3.0)
                .binarize(OcrOptions.BinarizeMode.ADAPTIVE).invert(true).charWhitelist("0123456789")
                .level(TextResult.Level.LINE);
        assertEquals(value, SdkTypes.OCR_OPTIONS.build(SdkTypes.OCR_OPTIONS.components(value)));
    }

    /** The host writes no {@code null} part, so a fresh value written through the constructor must have none. */
    @Test
    void aFreshOneIsWhatTextReadsWithAndHasNoNullPart() {
        OcrOptions fresh = SdkTypes.OCR_OPTIONS.fresh();
        assertEquals(Text.DEFAULT_OPTIONS.charWhitelist(""), fresh);
        for (Object part : SdkTypes.OCR_OPTIONS.components(fresh)) assertNotNull(part);
    }

    /**
     * {@code defaults()} and the links the woven build recorded: a value replayed from its calls is itself, however
     * many links it needs, and {@code defaults()} alone needs none.
     */
    @Test
    void theChainGivesEveryPartBack() {
        DeclaredCall<OcrOptions> chain = SdkTypes.OCR_CHAIN;
        assertEquals("defaults", chain.factory().getName());
        assertEquals(OcrOptions.defaults(), chain.build(chain.components(OcrOptions.defaults())));
        OcrOptions value = OcrOptions.defaults().languages("eng+kor").upscale(3.0)
                .level(TextResult.Level.LINE).charWhitelist("0123456789").invert(true);
        assertEquals(6, Chains.of(value).orElseThrow().size());
        assertEquals(value, Chains.replay(Chains.of(value).orElseThrow()).orElseThrow());
    }

    @Test
    void thePluginDeclaresTheTypeAndListsTheChain() {
        SdkPlugin plugin = new SdkPlugin();
        assertTrue(plugin.types().contains(SdkTypes.OCR_OPTIONS));
        assertTrue(plugin.componentTypes().contains(SdkTypes.OCR_CHAIN));
    }
}
