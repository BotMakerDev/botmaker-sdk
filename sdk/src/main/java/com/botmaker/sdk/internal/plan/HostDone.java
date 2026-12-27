// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.plan;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/**
 * What the runs of this PC did ({@code SdkRunValue.Id.DONE}): one row per action of a game, of the account the run
 * played as or else of the instance it played on. Rows of text, as the SDK's other values of this PC are, so one a newer
 * BotMaker wrote is kept by an older one as it is.
 */
public record HostDone(List<Row> list) {

    public HostDone {
        list = list == null ? List.of() : list.stream().filter(Objects::nonNull).toList();
    }

    public static HostDone of(Row... rows) {
        return new HostDone(rows == null ? List.of() : Arrays.asList(rows));
    }

    public static HostDone none() {
        return new HostDone(List.of());
    }

    /**
     * One action's last time.
     *
     * @param whose  whose it is: an account ({@link DoneKey#account}, 2026-12-27); for a run of none, as every row
     *               written before, the emulator instance it was done on, {@code ""} off an emulator
     * @param game   the game it was done in ({@link DoneKey#game})
     * @param action the action, {@code <Screen constant>.<field>}
     * @param at     when, as an ISO instant; {@code ""} for one its user said is not done ({@link #notDone})
     * @param held   whether its check held
     * @param fails  how many times in a row it has not, up to this one
     */
    public record Row(String whose, String game, String action, String at, boolean held, int fails) {
        public Row {
            whose = whose == null ? "" : whose.strip();
            game = game == null ? "" : game.strip();
            action = action == null ? "" : action.strip();
            at = at == null ? "" : at.strip();
        }

        /** {@code whose}'s row saying it never did {@code action}, whatever an instance's older row says. */
        static Row notDone(String whose, String game, String action) {
            return new Row(whose, game, action, "", false, 0);
        }

        /** Whether this row is of {@code whose}'s {@code game}. */
        public boolean of(String whose, String game) {
            return this.whose.equals(whose) && this.game.equals(game);
        }
    }
}
