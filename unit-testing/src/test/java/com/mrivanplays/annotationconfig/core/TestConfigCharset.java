/*
 * Copyright (c) Ivan Pekov 2026
 * Copyright (c) Contributors 2026
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in all
 * copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE SOFTWARE.
 */

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.ConfigCharset;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.charset.UnmappableCharacterException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// `CONFIG_CHARSET`: files and streams are read and written in the charset, and a strict one rejects
/// bytes that aren't valid in it instead of replacing them. The resolver decodes and encodes the text
/// before and after any format sees it, so one format is enough.
class TestConfigCharset {

    private static final Charset WINDOWS_1251 = Charset.forName("windows-1251");

    /// "hello" in Bulgarian (Cyrillic)
    private static final String CYRILLIC = "Здравей";

    /// Writes the text as it is: `PropertyConfig` escapes every character that isn't ASCII.
    private static final ConfigResolver RESOLVER = builder().build();

    private static ConfigResolver.Builder builder() {
        return ConfigResolver.newBuilder()
                .withValueReader(PropertyConfig.getConfigResolver().valueReader())
                .withValueWriter((values, _, writer, _) -> {
                    for (Map.Entry<String, Object> entry : values.entrySet()) {
                        writer.append(entry.getKey())
                                .append("=")
                                .append(String.valueOf(entry.getValue()))
                                .append("\n");
                    }
                })
                .withFileExtension(".properties");
    }

    private static Settings charset(Charset charset, boolean strict) {
        return new Settings().put(ACDefaultSettings.CONFIG_CHARSET, new ConfigCharset(charset, strict));
    }

    private static String text(String name) {
        return "name=" + name + "\n";
    }

    private static ByteArrayInputStream windows1251() {
        return new ByteArrayInputStream(text(CYRILLIC).getBytes(WINDOWS_1251));
    }

    // <editor-fold desc="Charset">

    @Test
    void missingOptionsAreAddedInTheCharset(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("config"), text(CYRILLIC), WINDOWS_1251);
        Updated config = new Updated();
        RESOLVER.load(config, file, charset(WINDOWS_1251, false));
        Assertions.assertEquals(CYRILLIC, config.name);
        Assertions.assertEquals("slots=20\n" + text(CYRILLIC), Files.readString(file, WINDOWS_1251));
    }

    @Test
    void streamsUseTheCharset() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        RESOLVER.dump(new Subject(CYRILLIC), out, charset(WINDOWS_1251, false));
        Assertions.assertEquals(text(CYRILLIC), out.toString(WINDOWS_1251));

        Subject read = new Subject("unchanged");
        RESOLVER.load(read, windows1251(), charset(WINDOWS_1251, false));
        Assertions.assertEquals(CYRILLIC, read.name);
    }

    @Test
    void writableObjectsUseTheCharset(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config");
        RESOLVER.dump(new Subject(CYRILLIC), WritableObject.createFromPath(file), charset(WINDOWS_1251, false));
        Assertions.assertEquals(text(CYRILLIC), Files.readString(file, WINDOWS_1251));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        RESOLVER.dump(new Subject(CYRILLIC), WritableObject.createFromOutputStream(out), charset(WINDOWS_1251, false));
        Assertions.assertEquals(text(CYRILLIC), out.toString(WINDOWS_1251));
    }

    @Test
    void resolveMultipleReadsTheDefaultsItWrote(@TempDir Path dir) {
        WritableObject defaults = WritableObject.createFromPath(dir.resolve("default.properties"));
        RESOLVER.resolveMultiple(dir, () -> new Subject(CYRILLIC), defaults, charset(WINDOWS_1251, false));
        Map<String, Subject> read =
                RESOLVER.resolveMultiple(dir, () -> new Subject("unchanged"), defaults, charset(WINDOWS_1251, false));
        Assertions.assertEquals(CYRILLIC, read.get("default.properties").name);
    }

    // </editor-fold>

    // <editor-fold desc="Text the charset can't hold">

    @Test
    void aFileIsKeptWhenTheCharsetCantHoldTheText(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("config"), "old");
        for (boolean strict : new boolean[] {false, true}) {
            UncheckedIOException e = Assertions.assertThrows(
                    UncheckedIOException.class,
                    () -> RESOLVER.dump(new Subject(CYRILLIC), file, charset(StandardCharsets.US_ASCII, strict)));
            Assertions.assertEquals(
                    "Failed to dump configuration to " + file
                            + ": its CONFIG_CHARSET, US-ASCII, can't hold all of its text",
                    e.getMessage());
            Assertions.assertInstanceOf(UnmappableCharacterException.class, e.getCause());
            Assertions.assertEquals("old", Files.readString(file));
        }
    }

    @Test
    void aStreamGetsReplacementsUnlessTheCharsetIsStrict() {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        RESOLVER.dump(new Subject(CYRILLIC), out, charset(StandardCharsets.US_ASCII, false));
        Assertions.assertEquals(text("???????"), out.toString(StandardCharsets.US_ASCII));

        Assertions.assertThrows(
                UncheckedIOException.class,
                () -> RESOLVER.dump(
                        new Subject(CYRILLIC), new ByteArrayOutputStream(), charset(StandardCharsets.US_ASCII, true)));
    }

    // </editor-fold>

    // <editor-fold desc="Malformed input">

    @Test
    void strictRejectsBeforeSettingFieldsAndRewritingTheFile(@TempDir Path dir) throws IOException {
        Path file = Files.writeString(dir.resolve("config"), text(CYRILLIC), WINDOWS_1251);
        Updated config = new Updated();
        UncheckedIOException e = Assertions.assertThrows(
                UncheckedIOException.class,
                () -> RESOLVER.loadOrDump(config, file, charset(StandardCharsets.UTF_8, true)));
        Assertions.assertInstanceOf(MalformedInputException.class, e.getCause());
        Assertions.assertEquals("unchanged", config.name);
        Assertions.assertEquals(text(CYRILLIC), Files.readString(file, WINDOWS_1251));
    }

    @Test
    void streamsUseTheResolversCharsetUnlessOverridden() {
        ConfigResolver strict = builder()
                .withSetting(ACDefaultSettings.CONFIG_CHARSET, new ConfigCharset(StandardCharsets.UTF_8, true))
                .build();
        Subject config = new Subject("unchanged");
        Assertions.assertThrows(UncheckedIOException.class, () -> strict.load(config, windows1251()));
        Assertions.assertThrows(UncheckedIOException.class, () -> strict.load(config, windows1251(), new Settings()));

        strict.load(config, windows1251(), charset(WINDOWS_1251, true));
        Assertions.assertEquals(CYRILLIC, config.name);
    }

    @Test
    void malformedBytesAreReplacedByDefault(@TempDir Path dir) throws IOException {
        // as in 3.1.2, which loaded such a file
        Path file = Files.writeString(dir.resolve("config"), text(CYRILLIC), WINDOWS_1251);
        Subject fromFile = new Subject("unchanged");
        RESOLVER.load(fromFile, file);
        Assertions.assertTrue(fromFile.name.contains("\uFFFD"), fromFile.name);

        Subject fromStream = new Subject("unchanged");
        RESOLVER.load(fromStream, windows1251());
        Assertions.assertEquals(fromFile.name, fromStream.name);
    }

    @Test
    void strictAcceptsAByteOrderMarkAndAReplacementCharacter() {
        String name = CYRILLIC + "\uFFFD";
        byte[] bytes = ("\uFEFF" + text(name)).getBytes(StandardCharsets.UTF_8);
        Subject config = new Subject("unchanged");
        RESOLVER.load(config, new ByteArrayInputStream(bytes), charset(StandardCharsets.UTF_8, true));
        Assertions.assertEquals(name, config.name);
    }

    // </editor-fold>

    // <editor-fold desc="Subjects" defaultstate="collapsed">

    static class Subject {

        String name;

        Subject(String name) {
            this.name = name;
        }
    }

    @SuppressWarnings("unused")
    static class Updated {

        String name = "unchanged";
        int slots = 20;
    }

    // </editor-fold>
}
