// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.internal.params;

import com.botmaker.java.grammar.ParamsFitter;
import com.botmaker.bot.params.Params;
import com.botmaker.bot.params.ParamsMemory;
import com.botmaker.plugin.host.RunParams;
import com.botmaker.sdk.api.plan.Need;
import com.botmaker.sdk.api.screens.Answer;
import com.botmaker.sdk.api.screens.Condition;
import com.botmaker.sdk.internal.params.fixture.Screens;
import com.botmaker.sdk.internal.params.fixture.Shapes;
import com.botmaker.sdk.internal.params.fixture.params.bot.Wallet;
import com.botmaker.sdk.internal.screens.ScreenGraph;
import com.botmaker.sdk.internal.screens.ScreenMaps;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A readout that names a fact, {@code Readout.into(Wallet::coins)}, is read into it as the fact's type says. */
class ReadoutIntoTest {

    private static final String GROUP = "com/botmaker/sdk/internal/params/fixture/params/bot/Wallet.java";

    @TempDir
    Path bot;

    @BeforeEach
    void aBotWithItsFacts() throws IOException {
        String source = Files.readString(Path.of("src/test/java", GROUP));
        for (Path file : List.of(bot.resolve("src/main/java").resolve(GROUP),
                bot.resolve(ParamsFitter.STARTING).resolve("bot/Wallet.java"))) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, source);
        }
        RunParams.startOver(bot);
        ParamsMemory.clock(() -> Instant.parse("2026-11-06T10:00:00Z").toEpochMilli());
        ScreenMaps.use(ScreenGraph.ofScreens(Map.of("SHOP", new Screens.Shop())));
    }

    @AfterEach
    void noMapLeft() {
        RunFacts.use(List.of(), (constant, fields) -> Optional.empty());
        ScreenMaps.use(null);
        RunParams.startOver(bot);
    }

    @Test
    void readsTheFactByItsType() {
        RunFacts.use(List.of(Wallet.class), (constant, fields) -> Optional.of(Map.of("coins", List.of("1 234 gold"),
                "owner", List.of("  Ann "), "rank", List.of("Silver plus"), "recent", ROWS, "last", ROWS)));

        RunFacts.seen("SHOP");

        assertEquals(Optional.of(1234), Params.known(Wallet::coins), "an int takes the digits shown");
        assertEquals(Optional.of("Ann"), Params.known(Wallet::owner), "a String the text");
        assertEquals(Optional.of(Wallet.Rank.SILVER_PLUS), Params.known(Wallet::rank), "an enum the constant it names");
        assertEquals(Optional.of(false), Params.known(Wallet::sale), "a boolean whether anything shows");
        assertEquals(Optional.of(ROWS), Params.known(Wallet::recent), "a List of a shape every row, in order");
        assertEquals(Optional.of(ROWS.getFirst()), Params.known(Wallet::last), "a shape the first row");
    }

    @Test
    void aListOfShapesIsKeptInTheBotsPrivateParams() throws IOException {
        RunFacts.use(List.of(Wallet.class), (constant, fields) -> Optional.of(Map.of("recent", ROWS)));

        RunFacts.seen("SHOP");

        String kept = Files.readString(bot.resolve("src/main/java").resolve(GROUP));
        assertEquals(true, kept.contains("new Shapes.Visit(\"Sword x Staff\", \"Today\")")
                && kept.contains("new Shapes.Visit(\"Chrome\", \"\")"), kept);
    }

    @Test
    void noRowReadKeepsAnEmptyList() {
        RunFacts.use(List.of(Wallet.class), (constant, fields) -> Optional.of(Map.of("recent", List.of())));

        RunFacts.seen("SHOP");

        assertEquals(Optional.of(List.of()), Params.known(Wallet::recent), "its screen showed: none is listed");
    }

    /** A row test over a list fact: yes while a row holds the value, no once none does, unknown before a read. */
    @Test
    void aRowTestAnswersByTheRowsRead() {
        Condition visited = Need.when(Wallet::recent).has(Shapes.Visit::app, Wallet::owner);
        RunFacts.use(List.of(Wallet.class), (constant, fields) -> Optional.empty());
        assertEquals(Answer.UNKNOWN, visited.answer(), "nothing read yet");

        RunFacts.use(List.of(Wallet.class), (constant, fields) -> Optional.of(Map.of("recent", ROWS,
                "owner", List.of(" Chrome "))));
        RunFacts.seen("SHOP");
        assertEquals(Answer.YES, visited.answer(), "a row's app is the owner's text, stripped");

        RunParams.startOver(bot);
        RunFacts.use(List.of(Wallet.class), (constant, fields) -> Optional.of(Map.of("recent", List.of(),
                "owner", List.of("Chrome"))));
        RunFacts.seen("SHOP");
        assertEquals(Answer.NO, visited.answer(), "no row listed");
        assertEquals(Answer.YES, Condition.not(visited).answer());
    }

    private static final List<Shapes.Visit> ROWS = List.of(new Shapes.Visit("Sword x Staff", "Today"),
            new Shapes.Visit("Chrome", ""));
}
