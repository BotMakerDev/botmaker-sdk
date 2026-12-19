// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.api.signin;

import com.botmaker.plugin.api.palette.Palette;
import com.botmaker.sdk.internal.signin.SignInClient;

import java.util.Optional;

/**
 * A sign-in run's door to its host (spec {@code docs/superpowers/specs/2026-11-15-google-sign-in-bot-design.md}
 * §2): the run never holds an account, a password or a code. A screen map's {@code typesParameter},
 * {@code typesSecret}, {@code needsYou} and {@code refuses} type and tell through it (2026-11-17); the typing and
 * telling calls this class had were deleted after their deprecated release.
 *
 * <p>A run the host did not start as a sign-in has no {@link #request()}.
 */
@Palette(category = "signin", categoryLabel = "Sign-in", icon = "🔑")
public final class SignIn {

    private SignIn() {}

    /**
     * The sign-in this run was started for: an opaque id and the second-step method the account's owner chose.
     *
     * @param id     the host's id of this sign-in, which says nothing of the account
     * @param method how the account answers Google's second step
     */
    public record Request(String id, SecondStep method) {}

    /** This run's sign-in, or none when the host did not start the run as one. */
    public static Optional<Request> request() {
        return SignInClient.ofRun().flatMap(SignInClient::request);
    }
}
