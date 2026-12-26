// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.slot.ValueContext;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.sdk.api.geometry.Size;
import com.botmaker.sdk.api.text.DigitSet;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.plugin.ObjectRow;
import com.botmaker.sdk.plugin.SpelledValues;
import org.junit.jupiter.api.Test;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The bot's screen size changed with what was cut at the one before, all of it or none. */
class ScreenSizeTest {

    private static final Size OLD = new Size(1280, 720);
    private static final Size NEW = new Size(1920, 1080);

    private final Host host = new Host();
    private final StudioServices services = host.history.services(host);

    @Test
    void whatWasCutAtTheOldSizeSaysSoInTheSameStep() {
        ScreenSize.Changed changed = ScreenSize.change(services, NEW);

        assertEquals(Optional.of(OLD), changed.before());
        assertEquals(List.of(), changed.unmarked());
        assertEquals(NEW, host.screen().value());
        assertEquals(OLD, host.picture("ORE").frame());
        assertEquals(OLD, host.picture("GOLD").frame());
        assertEquals(OLD, ((DigitSet) host.rows.get("digits.COINS").value()).frame());
        assertEquals(1, host.history.steps.size(), "one step to take back: " + host.history.steps);
    }

    @Test
    void aPictureTheHostRefusesLeavesTheSizeAndTheOtherPictures() {
        host.refused = "pictures.GOLD";

        IllegalStateException why = assertThrows(IllegalStateException.class, () -> ScreenSize.change(services, NEW));

        assertTrue(why.getMessage().contains("GOLD changed on disk."), why.getMessage());
        assertEquals(OLD, host.screen().value());
        assertEquals(null, host.picture("ORE").frame());
    }

    @Test
    void aDigitSetTheHostRefusesLeavesTheSizeToo() {
        host.refused = "digits.COINS";

        assertThrows(IllegalStateException.class, () -> ScreenSize.change(services, NEW));

        assertEquals(OLD, host.screen().value());
        assertEquals(null, host.picture("ORE").frame());
    }

    @Test
    void aPictureNamedAfterAnotherIsLeftAsWrittenAndNamed() {
        host.rows.put("pictures.GOLD", ObjectRow.row(ImageTemplate.class, "").withValue(new ImageTemplate("images/ore.png"))
                .withExpr(ObjectRow.read(ImageTemplate.class, "Pictures.ORE")));

        assertEquals(List.of("Pictures.GOLD"), ScreenSize.change(services, NEW).unmarked());

        assertEquals(OLD, host.picture("ORE").frame());
        assertEquals(NEW, host.screen().value());
    }

    @Test
    void aBotThatNamesNoSizeTakesTheNewOneAndMarksNothing() {
        host.rows.put("screen", ObjectRow.row(Size.class, "").withValue(new Size(0, 0)));

        assertEquals(Optional.empty(), ScreenSize.change(services, NEW).before());

        assertEquals(NEW, host.screen().value());
        assertEquals(null, host.picture("ORE").frame());
    }

    /** A bot's screen size, two pictures and a digit set, each a row by {@code set.MEMBER}. */
    private static final class Host extends SpelledValues {
        final Map<String, ObjectRow> rows = new LinkedHashMap<>();
        final QueuedHistory history = new QueuedHistory(this::held);
        /** The row whose write is refused. */
        String refused;

        Host() {
            rows.put("screen", ObjectRow.row(Size.class, "").withValue(OLD));
            rows.put("pictures.ORE", ObjectRow.row(ImageTemplate.class, "").withValue(new ImageTemplate("images/ore.png")));
            rows.put("pictures.GOLD", ObjectRow.row(ImageTemplate.class, "").withValue(new ImageTemplate("images/gold.png")));
            rows.put("digits.COINS", ObjectRow.row(DigitSet.class, "").withValue(new DigitSet("digits/coins")));
        }

        ObjectRow screen() {
            return rows.get("screen");
        }

        ImageTemplate picture(String constant) {
            return (ImageTemplate) rows.get("pictures." + constant).value();
        }

        private Runnable held() {
            Map<String, ObjectRow> was = new LinkedHashMap<>();
            rows.forEach((name, row) -> was.put(name, row.copy()));
            return () -> rows.putAll(was);
        }

        private static String set(String id) {
            return id.equals(SdkValues.PICTURES.id()) ? "pictures." : id.equals(SdkValues.DIGITS.id()) ? "digits." : "none.";
        }

        @Override public List<String> ids() { return List.of(); }

        @Override
        public List<String> members(String id) {
            String set = set(id);
            return rows.keySet().stream().filter(name -> name.startsWith(set)).map(name -> name.substring(set.length()))
                    .toList();
        }

        @Override
        public Optional<ValueContext> open(String id) {
            return id.equals(SdkValues.SCREEN.id()) ? row("screen") : Optional.empty();
        }

        @Override
        public Optional<ValueContext> open(String id, String member) {
            return row(set(id) + member);
        }

        /** The row {@code name}, whose writes go through the history as a host's do. */
        private Optional<ValueContext> row(String name) {
            if (!rows.containsKey(name)) return Optional.empty();
            return Optional.of((ValueContext) Proxy.newProxyInstance(getClass().getClassLoader(),
                    new Class<?>[]{ValueContext.class}, (proxy, method, args) -> {
                        if (method.getName().equals("set") && args.length == 1 && args[0] instanceof Expr<?> written) {
                            return history.made(() -> name.equals(refused)
                                    ? Optional.of(name.substring(name.indexOf('.') + 1) + " changed on disk.")
                                    : rows.get(name).set(written));
                        }
                        try {
                            return method.invoke(rows.get(name), args);
                        } catch (InvocationTargetException thrown) {
                            throw thrown.getCause();
                        }
                    }));
        }
    }
}
