// SPDX-FileCopyrightText: 2026 LiQiyeDev
// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0

package com.botmaker.sdk.plugin.pictures;

import com.botmaker.sdk.internal.vision.TemplateNames;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Import/export of image templates on their own — a {@code .bmtemplates} zip — so a set of templates can move
 * between projects without carrying a whole bot with it.
 *
 * <p>Smaller than a published project: the PNGs, and {@value #FRAMES_FILE} saying how many frames each moving one
 * holds, which the import writes back as {@code .frames(n)}. Where a picture was cut and the tags it is filed under are
 * its constant's ({@code .at}, {@code .in}, {@code .tags}), which stays in the bot it came from: an imported
 * picture is declared plain, untagged, and is matched at the bot's screen size. An archive written before
 * 2026-10-14 also holds a {@code templates.json}, which an import skips.
 *
 * <p>Layout inside the zip mirrors the images root, one level down, so the file is legible in any zip tool:
 * <pre>
 *   images/accept.png
 * </pre>
 *
 * <p>Import never overwrites: a name already taken in the destination is imported under a suffixed name and
 * reported. A bot names a template through its {@code Pictures} constant, so silently replacing one would
 * change what an existing bot matches against — the safe failure is a duplicate the user can delete, not a
 * substitution they never see.
 *
 * <p><b>Unless the two are the same picture</b>, in which case the import is skipped entirely. Renaming
 * around a name collision is the right answer when the pixels differ and wrong when they don't: exporting a
 * library and importing it back into the same project is a normal thing to do, and without this every
 * round-trip left a full second copy of every template behind.
 */
public final class TemplateArchive {

    private TemplateArchive() {}

    /** The extension of a template-only archive, used by both file choosers. */
    public static final String EXTENSION = ".bmtemplates";

    private static final String IMAGES_PREFIX = "images/";

    /** The bytes one picture of an archive may hold, unpacked: 20 MB. */
    private static final long MOST_ENTRY = 20L << 20;
    /** The bytes a whole archive may hold, unpacked: 200 MB. */
    private static final long MOST_ARCHIVE = 200L << 20;
    /** The pixels one picture may have, whatever its file weighs: decoded, each takes 4 bytes. */
    private static final long MOST_PIXELS = 64_000_000;

    /**
     * What an import did.
     *
     * <p>Five outcomes, because they need five different reactions from the user: {@code imported} arrived
     * under its own name, {@code renamed} arrived beside a different template of the same name (and is the
     * one thing here worth looking at afterwards), {@code unchanged} was already in the project pixel for
     * pixel, {@code skipped} could not be given a usable name at all, and {@code unreadable} is no picture, or too
     * large a one. {@code frames} says, by the name each arrived under, how many frames each moving one holds, for its
     * constant's {@code .frames(n)}; {@code framesUnread} that the archive says so in a file that does not read, so
     * every picture arrived still.
     */
    public record ImportResult(List<String> imported, Map<String, String> renamed,
                               List<String> unchanged, List<String> skipped, Map<String, Integer> frames,
                               List<String> unreadable, boolean framesUnread) {

        /** How many frames {@code name}, as it arrived, holds; 1 for a still picture. */
        public int framesOf(String name) {
            return frames.getOrDefault(name, 1);
        }

        public int count() {
            return imported.size();
        }

        /** The one-line version, for the status bar. */
        public String summary() {
            StringBuilder sb = new StringBuilder("Imported " + imported.size() + " template(s)");
            if (!renamed.isEmpty()) sb.append("; ").append(renamed.size()).append(" renamed");
            if (!unchanged.isEmpty()) sb.append("; ").append(unchanged.size()).append(" already here");
            int left = skipped.size() + unreadable.size();
            if (left > 0) sb.append("; left out ").append(left);
            return sb.toString();
        }

        /** The paragraph version, for the dialog shown once the import is done. Empty when nothing happened. */
        public String details() {
            StringBuilder sb = new StringBuilder();
            if (!renamed.isEmpty()) {
                sb.append("A template of the same name was already here, holding a different picture, so these "
                        + "came in beside it:\n");
                renamed.forEach((from, to) -> sb.append("    ").append(from).append("  →  ").append(to).append('\n'));
            }
            if (!unchanged.isEmpty()) {
                if (!sb.isEmpty()) sb.append('\n');
                sb.append("Already in this project, pixel for pixel — nothing to add:\n    ")
                        .append(String.join(", ", unchanged)).append('\n');
            }
            if (!skipped.isEmpty()) {
                if (!sb.isEmpty()) sb.append('\n');
                sb.append("Could not be named, and were left out:\n    ")
                        .append(String.join(", ", skipped)).append('\n');
            }
            if (!unreadable.isEmpty()) {
                if (!sb.isEmpty()) sb.append('\n');
                sb.append("No picture that can be read, or too large a one, and left out:\n    ")
                        .append(String.join(", ", unreadable)).append('\n');
            }
            if (framesUnread) {
                if (!sb.isEmpty()) sb.append('\n');
                sb.append("How many frames each moving picture holds could not be read, so a moving one came in as one "
                        + "wide still picture.\n");
            }
            return sb.toString().stripTrailing();
        }
    }

    /**
     * Writes {@code templates} (PNG paths from the project's images root) to {@code destination}, and {@value #FRAMES_FILE} saying how many frames each moving
     * one holds ({@code frames}, by picture name; a name not in it is still): a strip's count is its constant's, which
     * stays behind, and without it the import would read the strip as one wide picture.
     */
    public static void export(Collection<Path> templates, Map<String, Integer> frames, Path destination)
            throws IOException {
        Properties counts = new Properties();
        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(destination))) {
            for (Path png : templates) {
                writeEntry(zip, IMAGES_PREFIX + png.getFileName(), Files.readAllBytes(png));
                Integer count = frames.get(TemplateLibrary.baseName(png));
                if (count != null && count > 1) counts.setProperty(TemplateLibrary.baseName(png), count.toString());
            }
            if (!counts.isEmpty()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                counts.store(bytes, "frames each moving picture holds side by side");
                writeEntry(zip, FRAMES_FILE, bytes.toByteArray());
            }
        }
    }

    /** How many frames each moving picture in an archive holds, by name: {@code plant=4}. */
    static final String FRAMES_FILE = "frames.properties";

    /**
     * The width of the picture {@code file} holds, once all of it is read; empty when it is no picture, or one of more
     * than {@link #MOST_PIXELS}, which its header says before it is decoded.
     */
    private static OptionalInt width(byte[] file) {
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(file))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(in);
            if (!readers.hasNext()) return OptionalInt.empty();
            ImageReader reader = readers.next();
            try {
                reader.setInput(in);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MOST_PIXELS) return OptionalInt.empty();
                return OptionalInt.of(reader.read(0).getWidth());
            } finally {
                reader.dispose();
            }
        } catch (IOException | RuntimeException unreadable) {
            return OptionalInt.empty();   // the caller names it among those left out
        }
    }

    /**
     * {@code entries}' frame counts, by picture name, a count that is no number left out; none for an archive without
     * them, and empty when their file does not read.
     */
    private static Optional<Map<String, Integer>> frameCounts(Map<String, byte[]> entries) {
        if (!entries.containsKey(FRAMES_FILE)) return Optional.of(Map.of());
        byte[] file = entries.get(FRAMES_FILE);
        if (file == null) return Optional.empty();
        Properties counts = new Properties();
        try {
            counts.load(new ByteArrayInputStream(file));
        } catch (IOException | IllegalArgumentException unreadable) {
            return Optional.empty();
        }
        Map<String, Integer> frames = new HashMap<>();
        for (String name : counts.stringPropertyNames()) {
            try {
                int count = Integer.parseInt(counts.getProperty(name).trim());
                if (count > 1 && count <= FrameStrip.MOST) frames.put(name, count);
            } catch (NumberFormatException unreadable) {
                // imported still: the user sees a wide picture and can recut it
            }
        }
        return Optional.of(frames);
    }

    /** Unpacks {@code archive}'s pictures into the project's images root, renaming around existing names. */
    public static ImportResult importInto(Path resourcesDir, Path archive) throws IOException {
        return importInto(resourcesDir, archive, MOST_ENTRY, MOST_ARCHIVE);
    }

    /** As {@link #importInto(Path, Path)}, an entry holding {@code mostEntry} bytes at most and the whole {@code most}. */
    static ImportResult importInto(Path resourcesDir, Path archive, long mostEntry, long most) throws IOException {
        Map<String, byte[]> entries = readEntries(archive, mostEntry, most);
        Optional<Map<String, Integer>> read = frameCounts(entries);
        Map<String, Integer> counts = read.orElse(Map.of());
        Map<String, Integer> frames = new LinkedHashMap<>();

        Path imagesRoot = resourcesDir.resolve("images");
        Files.createDirectories(imagesRoot);
        List<String> imported = new ArrayList<>();
        Map<String, String> renamed = new LinkedHashMap<>();
        List<String> unchanged = new ArrayList<>();
        List<String> skipped = new ArrayList<>();
        List<String> unreadable = new ArrayList<>();

        for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
            String fileName = entry.getKey();
            if (!isPicture(fileName)) continue;
            String source = fileName.substring(0, fileName.length() - ".png".length());
            String sanitized = TemplateLibrary.sanitizeName(source);
            if (TemplateNames.constantFor(sanitized) == null) {
                skipped.add(source);
                continue;
            }
            OptionalInt width = entry.getValue() == null ? OptionalInt.empty() : width(entry.getValue());
            if (width.isEmpty()) {
                unreadable.add(source);
                continue;
            }
            // Same name, same picture: the project already has this template.
            if (TemplateLibrary.exists(resourcesDir, sanitized)
                    && TemplateLibrary.sameContent(imagesRoot.resolve(sanitized + ".png"), entry.getValue())) {
                unchanged.add(sanitized);
                continue;
            }
            String target = freeName(resourcesDir, sanitized);
            if (target == null) {
                skipped.add(source);
                continue;
            }
            Files.write(imagesRoot.resolve(target + ".png"), entry.getValue());
            imported.add(target);
            if (!target.equals(sanitized)) renamed.put(sanitized, target);
            Integer count = counts.get(source);
            // A count that does not fit its file (a picture recut after the count was written) imports it still, never
            // as a strip a run cannot cut.
            if (count != null && width.getAsInt() % count == 0) frames.put(target, count);
        }
        return new ImportResult(imported, renamed, unchanged, skipped, frames, unreadable, read.isEmpty());
    }

    /**
     * {@code sanitized} if free, else {@code sanitized_2}, {@code sanitized_3}… The bound exists because the
     * alternative to giving up is an unbounded loop on a pathological project; 99 collisions on one name is a
     * user problem, not a case to keep spinning on.
     */
    private static String freeName(Path resourcesDir, String sanitized) {
        if (!TemplateLibrary.exists(resourcesDir, sanitized)) return sanitized;
        for (int i = 2; i <= 99; i++) {
            String candidate = sanitized + "_" + i;
            if (!TemplateLibrary.exists(resourcesDir, candidate)) return candidate;
        }
        return null;
    }

    private static boolean isPicture(String fileName) {
        return fileName.toLowerCase(Locale.ROOT).endsWith(".png");
    }

    /**
     * The pictures of {@code archive} and its frame counts, keyed by file name with the {@code images/} prefix
     * stripped; one of more than {@code mostEntry} bytes has none, {@code null}.
     *
     * @throws IOException when it does not read, or when all it holds, entries passed over included, is more than
     *                     {@code most} bytes
     */
    private static Map<String, byte[]> readEntries(Path archive, long mostEntry, long most) throws IOException {
        Map<String, byte[]> entries = new LinkedHashMap<>();
        byte[] buffer = new byte[8192];
        long whole = 0;
        try (ZipInputStream zis = new ZipInputStream(new BufferedInputStream(Files.newInputStream(archive)))) {
            ZipEntry entry;
            while ((entry = zis.getNextEntry()) != null) {
                ByteArrayOutputStream kept = new ByteArrayOutputStream();
                long size = 0;
                for (int read; (read = zis.read(buffer)) != -1; ) {
                    size += read;
                    whole += read;
                    if (whole > most) throw new IOException("the archive holds more than " + (most >> 20) + " MB.");
                    if (size <= mostEntry) kept.write(buffer, 0, read);
                }
                if (entry.isDirectory()) continue;
                String name = entry.getName().replace('\\', '/');
                if (name.startsWith(IMAGES_PREFIX)) name = name.substring(IMAGES_PREFIX.length());
                // Only a bare file name is ever honoured — an entry naming a directory (or "..") is how a
                // zip writes outside the root it is unpacked into, and nothing this archive contains needs one.
                if (name.isEmpty() || name.contains("/")) continue;
                if (!isPicture(name) && !name.equals(FRAMES_FILE)) continue;
                entries.put(name, size <= mostEntry ? kept.toByteArray() : null);
            }
        }
        return entries;
    }

    private static void writeEntry(ZipOutputStream zip, String name, byte[] bytes) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(bytes);
        zip.closeEntry();
    }
}
