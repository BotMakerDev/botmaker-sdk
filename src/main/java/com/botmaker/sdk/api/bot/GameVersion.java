// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.bot;

import com.botmaker.plugin.api.value.Link;

import java.util.Locale;
import java.util.Objects;

/**
 * The version of one Android game the bot's map was made on, {@code Sdk.mappedOn()} (2026-12-06): its package, the
 * {@code versionCode} Android compares and the {@code versionName} people read. BotMaker writes it as pictures are cut on
 * a reference device; a run whose game has another {@code versionCode} warns and goes on.
 *
 * <p>The author may widen it to a range, {@code .upTo(code).upToName(name)}, once the map held on a newer version: a run on a
 * version within it warns nothing. A run on a newer one that flagged no screen says so, so the author widens it; a
 * picture cut outside it resets it to the version it was cut on.
 */
public final class GameVersion {

    private final String packageName;
    private final long code;
    private final String name;
    private final long upToCode;
    private final String upToName;
    private final String signer;

    private GameVersion(String packageName, long code, String name, long upToCode, String upToName, String signer) {
        this.packageName = packageName == null ? "" : packageName.strip();
        this.code = Math.max(0, code);
        this.name = name == null ? "" : name.strip();
        boolean single = upToCode <= this.code;
        this.upToCode = single ? this.code : upToCode;
        this.upToName = single ? this.name : upToName == null ? "" : upToName.strip();
        this.signer = signer == null ? "" : signer.strip().toLowerCase(Locale.ROOT);
    }

    /** {@code packageName} at {@code code}, read {@code name}; {@code ""} when the app gives no name. */
    public static GameVersion of(String packageName, long code, String name) {
        return new GameVersion(packageName, code, name, code, name, "");
    }

    /**
     * This version up to {@code upToCode}: the map holds on every version between them. One not above {@link #code()}
     * is no range.
     */
    @Link
    public GameVersion upTo(long upToCode) {
        return new GameVersion(packageName, code, name, upToCode, upToCode == this.upToCode ? upToName : "", signer);
    }

    /** The range's newest version read {@code upToName}; written after {@link #upTo(long)}, ignored on no range. */
    @Link
    public GameVersion upToName(String upToName) {
        return new GameVersion(packageName, code, name, upToCode, upToName, signer);
    }

    /**
     * This version signed by the key whose certificate's SHA-256 is {@code sha256} (2026-12-11): BotMaker installs
     * only a game signed by that key, or by one rotated from it, and a run stops on one installed otherwise.
     */
    @Link
    public GameVersion signedBy(String sha256) {
        return new GameVersion(packageName, code, name, upToCode, upToName, sha256);
    }

    /** The SHA-256 of the signing certificate the map was made on, lowercase hex; {@code ""} when none was read. */
    public String signedBy() {
        return signer;
    }

    /** The app's package, {@code com.example.game}. */
    public String packageName() {
        return packageName;
    }

    /** The {@code versionCode}: a higher one is a newer version. */
    public long code() {
        return code;
    }

    /** The {@code versionName}, {@code ""} for none. */
    public String name() {
        return name;
    }

    /** The newest {@code versionCode} the map holds on; {@link #code()} when this is no range. */
    public long upTo() {
        return upToCode;
    }

    /** The newest version's {@code versionName}; {@link #name()} when this is no range. */
    public String upToName() {
        return upToName;
    }

    /** Whether this is a range, {@code .upTo(…)}. */
    public boolean isRange() {
        return upToCode > code;
    }

    /** Whether the map holds on the version {@code installedCode}: from {@link #code()} to {@link #upTo()}. */
    public boolean holds(long installedCode) {
        return installedCode >= code && installedCode <= upToCode;
    }

    /** {@code v1.4.2}, or {@code v41} by its code when it has no name; {@code v1.4.2 to v1.5.0} for a range. */
    public String shown() {
        String from = shown(code, name);
        return isRange() ? from + " to " + shown(upToCode, upToName) : from;
    }

    private static String shown(long code, String name) {
        return "v" + (name.isEmpty() ? Long.toString(code) : name);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof GameVersion that && packageName.equals(that.packageName) && code == that.code
                && name.equals(that.name) && upToCode == that.upToCode && upToName.equals(that.upToName)
                && signer.equals(that.signer);
    }

    @Override
    public int hashCode() {
        return Objects.hash(packageName, code, name, upToCode, upToName, signer);
    }

    @Override
    public String toString() {
        return packageName + " " + shown() + " (" + code + (isRange() ? "-" + upToCode : "") + ")";
    }
}
