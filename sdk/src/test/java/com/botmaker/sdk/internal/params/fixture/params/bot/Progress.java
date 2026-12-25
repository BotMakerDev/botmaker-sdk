// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params.fixture.params.bot;

import com.botmaker.bot.params.Param;
import com.botmaker.sdk.api.capture.CaptureSource;

import java.time.Duration;
import java.util.List;

/** A bot's parameter group, for {@code ParamsTest}. */
@Param
public class Progress {

    /** A closed set of values, for writing an enum. */
    public enum Rank { LOW, HIGH }

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public int level() { return 1; }

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public Rank rank() { return Rank.LOW; }

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public Duration rest() { return Duration.ofMinutes(1); }

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public boolean open() { return false; }

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public Object unspellable() { return null; }

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public List<CaptureSource> sources() { return List.of(); }

    /** A row of the bot's own, so of its own classes. */
    public record Row(String name) {}

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public List<Row> rows() { return List.of(); }

    @Param.Shown(changes = Param.Changes.DURING_RUN)
    public List<String> names() { return List.of(); }

    public int tries() { return 10; }
}
