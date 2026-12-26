// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.map;

import com.botmaker.plugin.api.StudioServices;
import com.botmaker.sdk.internal.screens.Shown;
import com.botmaker.sdk.plugin.assist.BoardCuts;
import com.botmaker.sdk.plugin.assist.ScreenDesk;
import com.botmaker.sdk.plugin.assist.ScreenShots;
import com.botmaker.sdk.plugin.map.CutLayer.Drawn;
import com.botmaker.sdk.plugin.pictures.FrameWatch;
import com.botmaker.sdk.plugin.pictures.ScreenMapRead;
import com.botmaker.shared.emulator.tree.UiTree;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * What {@link LiveBoard} reads of the game and of the bot's shots; a test gives its own. All of it but {@link #shot} is
 * read off the FX thread, and may throw when the device fails.
 */
interface BoardReads {

    /** One frame of the game, as the look tools read it. */
    Optional<BufferedImage> look(PanelContext context);

    /** The app's tree; empty for a target that gives none, or when it was not read. */
    Optional<UiTree> tree(PanelContext context);

    /** Whether the target gives a tree at all. */
    boolean readsTree(PanelContext context);

    /** The screen of the map {@code frame} shows and the windows over it. */
    Shown shown(PanelContext context, BufferedImage frame);

    /** {@code cut}, drawn on {@code frame}, watched from the frames {@code kept}. Blocking for seconds. */
    BoardCuts.Watch watch(PanelContext context, Drawn cut, BufferedImage frame, List<BufferedImage> kept,
                          Consumer<FrameWatch.Progress> seen);

    /** The title {@code frame} shows, to offer as its screen's name; empty when none was read. Blocking: OCR. */
    Optional<String> title(BufferedImage frame);

    /** {@code constant}'s shot, lossless; empty when it has none. */
    Optional<BufferedImage> shot(String constant);

    /** The game and the shots of {@code services}' project. */
    static BoardReads of(StudioServices services) {
        return new BoardReads() {
            @Override
            public Optional<BufferedImage> look(PanelContext context) {
                return ScreenDesk.look(context);
            }

            @Override
            public Optional<UiTree> tree(PanelContext context) {
                return ScreenDesk.tree(context);
            }

            @Override
            public boolean readsTree(PanelContext context) {
                return ScreenDesk.readsTree(context);
            }

            @Override
            public Shown shown(PanelContext context, BufferedImage frame) {
                return ScreenDesk.shown(context, frame);
            }

            @Override
            public BoardCuts.Watch watch(PanelContext context, Drawn cut, BufferedImage frame,
                                         List<BufferedImage> kept, Consumer<FrameWatch.Progress> seen) {
                return BoardCuts.watch(context, cut.box(), cut.shape(), cut.points(), cut.ignore(), frame, kept, seen);
            }

            @Override
            public Optional<String> title(BufferedImage frame) {
                return FrameTitle.read(frame);
            }

            @Override
            public Optional<BufferedImage> shot(String constant) {
                Path file = ScreenShots.file(services.resourcesDir(), ScreenMapRead.shape(services), constant)
                        .orElse(null);
                try {
                    return file != null && Files.isRegularFile(file) ? Optional.ofNullable(ImageIO.read(file.toFile()))
                            : Optional.empty();
                } catch (IOException unreadable) {
                    return Optional.empty();
                }
            }
        };
    }
}
