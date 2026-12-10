// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import java.util.Arrays;
import java.util.Locale;

/**
 * The reference device a bot's map was made on, {@code Sdk.referenceDevice()} (2026-12-06): an Android emulator that
 * BotMaker builds on each PC from a recipe of the SDK, every setting that changes how an app draws pinned, so the
 * bot's pictures and words hold on every PC. A run of a bot naming one plays on a copy of it, and is refused anywhere
 * else. {@link #NONE} is a bot of a PC game, or one not mapped on a reference yet.
 */
public enum ReferenceVersion {
    /** No reference: the bot plays where it is placed, with the device's own settings. */
    NONE("none", "No reference device"),
    /** Android 14 with Google Play, 1080×1920 at 420 dpi, light theme, English, UTC, animations off. */
    ANDROID_34_V1("android-34-v1", "Android 14 reference, v1"),
    /** v1 with a 512 GB data disk, which the host fills only as Android writes: a game's update never runs out. */
    ANDROID_34_V2("android-34-v2", "Android 14 reference, v2"),
    /** A version this SDK does not know: a bot made with a newer one. */
    UNKNOWN("unknown", "Unknown reference device");

    private final String id;
    private final String displayName;

    ReferenceVersion(String id, String displayName) {
        this.id = id;
        this.displayName = displayName;
    }

    /** What the SDK's recipe of this version is named by, {@code android-34-v1}. */
    public String id() {
        return id;
    }

    public String displayName() {
        return displayName;
    }

    /** The version named {@code id}; {@link #UNKNOWN} for any other. */
    public static ReferenceVersion fromId(String id) {
        String wanted = id == null ? "" : id.strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values()).filter(version -> version.id.equals(wanted)).findFirst().orElse(UNKNOWN);
    }
}
