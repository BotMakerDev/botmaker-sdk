// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.editors;

import com.botmaker.plugin.api.slot.ValueContext;
import javafx.collections.FXCollections;
import javafx.collections.transformation.FilteredList;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;
import javafx.scene.layout.VBox;

import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * The editor of a time zone, {@code gameZone()} (2026-11-30, the user's call): a search box over every zone the JDK
 * knows, about six hundred, and the zones it matches below; a click or Enter picks one. A {@link ZoneId} is not an
 * enum: the JDK reads its zones from the time-zone database at run time, so the list is asked of it, never written.
 */
public final class ZoneEditors {

    private ZoneEditors() {}

    public static Node zone(ValueContext ctx) {
        String held = ctx.value(ZoneId.class).map(ZoneId::getId).orElse("");
        TextField search = new TextField();
        search.setPromptText("Search a zone: a city, a region, UTC…");
        Label picked = new Label(held.isEmpty() ? "No zone" : held);
        picked.setStyle("-fx-font-weight: bold;");
        FilteredList<String> shown = new FilteredList<>(FXCollections.observableArrayList(zones()));
        ListView<String> list = new ListView<>(shown);
        list.setPrefHeight(180);
        search.textProperty().addListener((o, was, now) -> {
            String query = now == null ? "" : now.strip().toLowerCase(Locale.ROOT).replace(' ', '_');
            shown.setPredicate(zone -> query.isEmpty() || zone.toLowerCase(Locale.ROOT).contains(query));
        });
        Runnable choose = () -> {
            String zone = list.getSelectionModel().getSelectedItem();
            if (zone == null && shown.size() == 1) zone = shown.getFirst();
            if (zone == null) return;
            Optional<String> refused = ctx.write(ZoneId.of(zone));
            if (refused.isPresent()) {
                if (ctx.services() != null) ctx.services().status(refused.get());
                return;
            }
            picked.setText(zone);
        };
        list.setOnMouseClicked(e -> choose.run());
        list.setOnKeyPressed(e -> {
            if (e.getCode() == KeyCode.ENTER) choose.run();
        });
        search.setOnAction(e -> choose.run());
        if (!held.isEmpty()) list.getSelectionModel().select(held);
        list.scrollTo(Math.max(0, list.getSelectionModel().getSelectedIndex()));
        return new VBox(6, picked, search, list);
    }

    /** The zone as the card says it, {@code Europe/Warsaw}, rather than its Java. */
    public static Node preview(ValueContext ctx) {
        return ctx.value(ZoneId.class).map(zone -> (Node) new Label(zone.getId())).orElse(null);
    }

    /** Every zone id the JDK knows, sorted, {@code UTC} first: what a game server most often names. */
    static List<String> zones() {
        return Stream.concat(Stream.of("UTC"),
                ZoneId.getAvailableZoneIds().stream().filter(zone -> !zone.equals("UTC")).sorted()).toList();
    }
}
