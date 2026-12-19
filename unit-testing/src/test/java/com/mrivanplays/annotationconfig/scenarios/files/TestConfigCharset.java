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

package com.mrivanplays.annotationconfig.scenarios.files;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.ConfigCharset;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.Charset;
import java.nio.charset.MalformedInputException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `CONFIG_CHARSET` in every format: files and streams are read and written in the charset, and a
/// strict one rejects bytes that aren't valid in it instead of replacing them.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestConfigCharset extends Scenario {

    private static final Charset WINDOWS_1251 = Charset.forName("windows-1251");

    /// "Zdravei" ("hello" in Bulgarian) in Cyrillic.
    private static final String CYRILLIC = "\u0417\u0434\u0440\u0430\u0432\u0435\u0439";

    TestConfigCharset(Format format) {
        super(format, "files");
    }

    private static Settings charset(Charset charset, boolean strict) {
        return generateNewOptions().put(ACDefaultSettings.CONFIG_CHARSET, new ConfigCharset(charset, strict));
    }

    /// A config in the format whose option name is Cyrillic text, in windows-1251: valid syntax, but
    /// not valid UTF-8.
    private byte[] windows1251() {
        return dump(new Original()).replace("Zed", CYRILLIC).getBytes(WINDOWS_1251);
    }

    /// `.properties` writes other characters than ASCII as Unicode escapes, which every charset holds.
    private void assumeWritesUnescaped(Original config) {
        Assumptions.assumeTrue(dump(config).contains(config.name), "the format escapes the text");
    }

    // <editor-fold desc="Charset">

    @Test
    void missingOptionsAreAddedInTheCharset(@TempDir Path dir) throws IOException {
        for (boolean strict : new boolean[] {false, true}) {
            Path file = Files.write(dir.resolve("config-" + strict), windows1251());
            Updated config = new Updated();
            this.resolver.load(config, file, charset(WINDOWS_1251, strict));
            Assertions.assertEquals(CYRILLIC, config.name);

            String rewritten = Files.readString(file, WINDOWS_1251);
            Assertions.assertTrue(rewritten.contains("slots"), rewritten);
            Updated reread = new Updated();
            this.resolver.load(reread, file, charset(WINDOWS_1251, strict));
            Assertions.assertEquals(CYRILLIC, reread.name);
        }
    }

    @Test
    void streamsUseTheCharset() {
        Original config = new Original();
        config.name = CYRILLIC;
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        this.resolver.dump(config, out, charset(WINDOWS_1251, true));
        Assertions.assertEquals(dump(config), out.toString(WINDOWS_1251));

        Updated read = new Updated();
        this.resolver.load(read, new ByteArrayInputStream(out.toByteArray()), charset(WINDOWS_1251, true));
        Assertions.assertEquals(CYRILLIC, read.name);
    }

    @Test
    void writableObjectsUseTheCharset(@TempDir Path dir) throws IOException {
        Original config = new Original();
        config.name = CYRILLIC;
        Path file = dir.resolve("config");
        this.resolver.dump(config, WritableObject.createFromPath(file), charset(WINDOWS_1251, false));
        Assertions.assertEquals(dump(config), Files.readString(file, WINDOWS_1251));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        this.resolver.dump(config, WritableObject.createFromOutputStream(out), charset(WINDOWS_1251, false));
        Assertions.assertEquals(dump(config), out.toString(WINDOWS_1251));
    }

    @Test
    void resolveMultipleReadsTheDefaultsItWrote(@TempDir Path dir) {
        String name = "default." + this.format.extension();
        WritableObject defaults = WritableObject.createFromPath(dir.resolve(name));
        Assertions.assertTrue(this.resolver
                .resolveMultiple(dir, Cyrillic::new, defaults, charset(WINDOWS_1251, false))
                .isEmpty());
        Map<String, Original> read =
                this.resolver.resolveMultiple(dir, Original::new, defaults, charset(WINDOWS_1251, false));
        Assertions.assertEquals(CYRILLIC, read.get(name).name);
    }

    @Test
    void aCharsetIsRequired() {
        Assertions.assertThrows(NullPointerException.class, () -> new ConfigCharset(null, false));
    }

    // </editor-fold>

    // <editor-fold desc="Text the charset can't hold">

    @Test
    void aFileIsKeptWhenTheCharsetCantHoldTheText(@TempDir Path dir) throws IOException {
        Original config = new Original();
        config.name = CYRILLIC;
        assumeWritesUnescaped(config);
        for (boolean strict : new boolean[] {false, true}) {
            Path file = Files.writeString(dir.resolve("config-" + strict), "old");
            Assertions.assertThrows(
                    UncheckedIOException.class,
                    () -> this.resolver.dump(config, file, charset(StandardCharsets.US_ASCII, strict)));
            Assertions.assertEquals("old", Files.readString(file));
        }
    }

    @Test
    void aStreamGetsReplacementsUnlessTheCharsetIsStrict() {
        Original config = new Original();
        config.name = CYRILLIC;
        assumeWritesUnescaped(config);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        this.resolver.dump(config, out, charset(StandardCharsets.US_ASCII, false));
        Assertions.assertEquals(
                dump(config).replace(CYRILLIC, "?".repeat(CYRILLIC.length())), out.toString(StandardCharsets.US_ASCII));

        Assertions.assertThrows(
                UncheckedIOException.class,
                () -> this.resolver.dump(
                        config, new ByteArrayOutputStream(), charset(StandardCharsets.US_ASCII, true)));
    }

    // </editor-fold>

    // <editor-fold desc="Malformed input">

    @Test
    void strictRejectsBeforeSettingFieldsAndRewritingTheFile(@TempDir Path dir) throws IOException {
        byte[] bytes = windows1251();
        Path file = Files.write(dir.resolve("config"), bytes);
        Updated config = new Updated();
        Throwable failure = Assertions.assertThrows(
                RuntimeException.class,
                () -> this.resolver.loadOrDump(config, file, charset(StandardCharsets.UTF_8, true)));
        while (failure.getCause() != null) {
            failure = failure.getCause();
        }
        Assertions.assertInstanceOf(MalformedInputException.class, failure);
        Assertions.assertEquals("unchanged", config.name);
        Assertions.assertArrayEquals(bytes, Files.readAllBytes(file));
    }

    @Test
    void streamsUseTheResolversCharsetUnlessOverridden() {
        ConfigResolver strict = ConfigResolver.newBuilder()
                .withValueReader(this.resolver.valueReader())
                .withValueWriter(this.resolver.valueWriter())
                .withFileExtension(this.format.extension())
                .withSetting(ACDefaultSettings.CONFIG_CHARSET, new ConfigCharset(StandardCharsets.UTF_8, true))
                .build();
        byte[] bytes = windows1251();
        Updated config = new Updated();
        Assertions.assertThrows(RuntimeException.class, () -> strict.load(config, new ByteArrayInputStream(bytes)));
        Assertions.assertThrows(
                RuntimeException.class, () -> strict.load(config, new ByteArrayInputStream(bytes), new Settings()));
        Assertions.assertEquals("unchanged", config.name);

        strict.load(config, new ByteArrayInputStream(bytes), charset(WINDOWS_1251, true));
        Assertions.assertEquals(CYRILLIC, config.name);
    }

    @Test
    void malformedBytesAreReplacedByDefault(@TempDir Path dir) throws IOException {
        // as in 3.1.2, which loaded such a file
        Path file = Files.write(dir.resolve("config"), windows1251());
        Updated fromFile = new Updated();
        this.resolver.load(fromFile, file);
        Assertions.assertTrue(fromFile.name.contains("\uFFFD"), fromFile.name);

        Updated fromStream = new Updated();
        this.resolver.load(fromStream, new ByteArrayInputStream(windows1251()));
        Assertions.assertEquals(fromFile.name, fromStream.name);
    }

    @Test
    void strictAcceptsAByteOrderMarkAndAReplacementCharacter() {
        String text = "\uFEFF" + dump(new Original()).replace("Zed", CYRILLIC + "\uFFFD");
        Updated config = new Updated();
        this.resolver.load(
                config,
                new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)),
                charset(StandardCharsets.UTF_8, true));
        Assertions.assertEquals(CYRILLIC + "\uFFFD", config.name);
    }

    // </editor-fold>

    // <editor-fold desc="Subjects" defaultstate="collapsed">

    static class Original {
        String name = "Zed";
    }

    static class Cyrillic {
        String name = CYRILLIC;
    }

    static class Updated {
        String name = "unchanged";
        int slots = 20;
    }

    // </editor-fold>
}
