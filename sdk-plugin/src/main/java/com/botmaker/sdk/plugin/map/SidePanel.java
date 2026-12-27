// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import javafx.scene.Node;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * What stands beside the map, one tab at a time: the screen picked, the run, or the goals. The tab behind is out of the
 * scene, so it reads nothing there, and comes back as it was left. FX thread only.
 */
final class SidePanel {

    /** The tabs, left to right. */
    enum Tab {
        SCREEN("Screen", "The screen picked on the map: what it is, its inputs and what they do"),
        RUN("Run", "The game live, who works on what and why, and what the run did"),
        GOALS("Goals", "What the bot must make true, plan by plan, and the buttons that do it: a press on one shows its"
                + " way on the map");

        private final String displayName;
        private final String tooltip;

        Tab(String displayName, String tooltip) {
            this.displayName = displayName;
            this.tooltip = tooltip;
        }

        String displayName() {
            return displayName;
        }
    }

    /** The usual width, and what is left of the map beside a wide panel. */
    private static final double WIDTH = 440;
    private static final double STRIP = 220;

    private final BorderPane root = new BorderPane();
    private final Map<Tab, Node> nodes = new EnumMap<>(Tab.class);
    private final Map<Tab, ToggleButton> heads = new EnumMap<>(Tab.class);
    private Tab showing;
    private Consumer<Tab> onShown = tab -> {};
    /** Whether the screen picked has most of the window, and how wide the map and this are together. */
    private boolean wide;
    private double room;
    /** The screen picked, by its constant; null for none. */
    private String picked;

    SidePanel(Node screen, Node run, Node goals) {
        nodes.put(Tab.SCREEN, screen);
        nodes.put(Tab.RUN, run);
        nodes.put(Tab.GOALS, goals);
        ToggleGroup group = new ToggleGroup();
        HBox bar = new HBox();
        bar.getStyleClass().add("side-tabs");
        for (Tab tab : Tab.values()) {
            ToggleButton head = new ToggleButton(tab.displayName);
            // A constant keeps its _.
            head.setMnemonicParsing(false);
            head.getStyleClass().add("side-tab");
            head.setTooltip(new Tooltip(tab.tooltip));
            head.setToggleGroup(group);
            head.setUserData(tab);
            heads.put(tab, head);
            bar.getChildren().add(head);
        }
        group.selectedToggleProperty().addListener((o, was, is) -> {
            // A press on the tab shown leaves it shown: one is always.
            if (is == null) {
                if (was != null) group.selectToggle(was);
                return;
            }
            show((Tab) is.getUserData());
        });
        root.setTop(bar);
        root.setPrefWidth(WIDTH);
        root.setMinWidth(260);
        show(Tab.SCREEN);
    }

    Node node() {
        return root;
    }

    Tab showing() {
        return showing;
    }

    void show(Tab tab) {
        if (tab == showing) return;
        showing = tab;
        heads.get(tab).setSelected(true);
        root.setCenter(nodes.get(tab));
        size();
        onShown.accept(tab);
    }

    /** {@code told} each tab that comes to the front from now on. */
    void onShown(Consumer<Tab> told) {
        onShown = told;
    }

    /** Whether the Screen tab takes most of the window, the map a strip beside it; the other tabs never do. */
    void wide(boolean wide) {
        this.wide = wide;
        size();
    }

    /** The map and this are {@code width} wide together. */
    void room(double width) {
        room = width;
        size();
    }

    private void size() {
        root.setPrefWidth(wide && showing == Tab.SCREEN ? Math.max(WIDTH, room - STRIP) : WIDTH);
    }

    /**
     * {@code constant} is the screen picked, null for none: its tab is named after it, and comes to the front when the
     * pick is a new one. The same pick told again, as each redraw of the map does, moves nothing.
     */
    void screen(String constant) {
        boolean other = !Objects.equals(constant, picked);
        picked = constant;
        // An unknown screen has no name to give the tab.
        heads.get(Tab.SCREEN).setText(constant == null || ScreenCanvas.isUnmapped(constant) ? Tab.SCREEN.displayName
                : constant);
        if (other && constant != null) show(Tab.SCREEN);
    }
}
