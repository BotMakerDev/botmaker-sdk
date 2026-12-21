// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import com.botmaker.plugin.api.Showcase;
import com.botmaker.plugin.api.ShowcaseHolder;
import com.botmaker.plugin.api.StudioServices;
import com.botmaker.plugin.api.source.PluginValues.Member;
import com.botmaker.plugin.api.value.Expr;
import com.botmaker.plugin.api.value.Ref;
import com.botmaker.sdk.api.screens.Button;
import com.botmaker.sdk.api.screens.Setup;
import com.botmaker.sdk.api.vision.ImageTemplate;
import com.botmaker.sdk.internal.values.SdkValues;
import com.botmaker.sdk.internal.vision.TemplateNames;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * What the SDK's showcase bot holds, so the plugin window's pickers have something to list: three pictures (copied
 * from {@code showcase/images/} of this jar), a screen map of one start screen {@code HOME} with a button on each,
 * and {@code Button.of(Pictures.CAMP)} in the <i>Looks like</i> tab's slot of a {@link Button}.
 */
final class SdkShowcase implements ShowcaseHolder {

    /** The pictures, by base name: {@code camp} is {@code images/camp.png} and {@code Pictures.CAMP}. */
    static final List<String> PICTURES = List.of("camp", "claim", "back");
    static final String HOME = "HOME";

    private static final Ref.Of1<String, ImageTemplate> FILE = ImageTemplate::new;
    private static final Ref.Of1<ImageTemplate, Button> OF = Button::of;
    private static final Ref.Of1<String, Setup> NAMED = Setup::named;
    private static final Ref.Of1<Setup, Setup> START = Setup::start;

    @Override
    public Showcase showcase() {
        Showcase showcase = Showcase.of().resources("showcase");
        for (String picture : PICTURES) {
            showcase = showcase.constant(SdkValues.PICTURES, Member.of(picture.toUpperCase(Locale.ROOT)),
                    services -> Expr.call(FILE, Expr.of(TemplateNames.pathFor(picture))));
        }
        showcase = showcase.group(SdkValues.SCREEN_MAP, HOME,
                services -> Expr.call(NAMED, Expr.of("Home")).add(START));
        for (String picture : PICTURES) {
            showcase = showcase.constant(SdkValues.SCREEN_MAP, Member.of(HOME, picture),
                    services -> Expr.call(OF, picture(services, picture)));
        }
        return showcase.sample(Button.class, services -> Expr.call(OF, picture(services, PICTURES.getFirst())));
    }

    /** {@code Pictures.CAMP} as the showcase names it; the file's picture, {@code new ImageTemplate(…)}, without one. */
    private static Expr<ImageTemplate> picture(StudioServices services, String picture) {
        Optional<Expr<ImageTemplate>> named = services == null ? Optional.empty()
                : services.constant(ImageTemplate.class, SdkValues.PICTURES, Member.of(picture.toUpperCase(Locale.ROOT)));
        return named.orElseGet(() -> Expr.call(FILE, Expr.of(TemplateNames.pathFor(picture))));
    }
}
