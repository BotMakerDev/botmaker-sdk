// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin;

import javafx.beans.value.ObservableValue;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.stage.Window;

/**
 * Whether a view can be seen: it is in a scene whose window shows. Studio hides the windows of a bot left for another
 * and shows them again later, their scene kept, so a view that listened to its scene alone went on reading meanwhile.
 */
public final class Showing {

    private Showing() {}

    /** True while {@code node} is in the scene of a window that shows. */
    public static ObservableValue<Boolean> of(Node node) {
        return node.sceneProperty().flatMap(Scene::windowProperty).flatMap(Window::showingProperty).orElse(false);
    }
}
