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

package com.mrivanplays.annotationconfig.scenarios.resolver;

import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `dumpToString` and `loadFromString`, in every format. The other scenarios dump and load with
/// them too (see [Scenario]); these check that they do what a file and a writer get.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestStrings extends Scenario {

    TestStrings(Format format) {
        super(format, "resolver");
    }

    private static Server changed() {
        Server server = new Server();
        server.port = 8080;
        server.motd = "welcome";
        server.ports = List.of(1, 2);
        return server;
    }

    // <editor-fold desc="Dumping">

    @Test
    void theTextIsWhatAFileGets(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config." + this.format.extension());
        this.resolver.dump(changed(), file);

        Assertions.assertEquals(Files.readString(file), this.resolver.dumpToString(changed()));
    }

    @Test
    void theTextIsWhatAWriterGets() {
        StringWriter writer = new StringWriter();
        this.resolver.dump(changed(), writer);

        Assertions.assertEquals(writer.toString(), this.resolver.dumpToString(changed()));
    }

    /// Settings that write the fields in the other order than the format does by default.
    private Settings otherFieldOrder() {
        boolean declarationOrder = this.resolver
                .settings()
                .get(ACDefaultSettings.SHOULD_REVERSE_FIELDS)
                .orElse(false);
        return new Settings().put(ACDefaultSettings.SHOULD_REVERSE_FIELDS, !declarationOrder);
    }

    @Test
    void theSettingsPassedAreUsed(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config." + this.format.extension());
        this.resolver.dump(changed(), file, otherFieldOrder());

        String text = this.resolver.dumpToString(changed(), otherFieldOrder());
        Assertions.assertEquals(Files.readString(file), text);
        Assertions.assertNotEquals(this.resolver.dumpToString(changed()), text);
    }

    // </editor-fold>

    // <editor-fold desc="Loading">

    @Test
    void theTextIsReadBack() {
        Server read = new Server();
        this.resolver.loadFromString(read, this.resolver.dumpToString(changed()));

        Assertions.assertEquals(8080, read.port);
        Assertions.assertEquals("welcome", read.motd);
        Assertions.assertEquals(List.of(1, 2), read.ports);
    }

    @Test
    void theSettingsPassedAreUsedForLoading() {
        String text = this.resolver.dumpToString(new Unbounded());

        // with REPORT_ALL_ERRORS the failure is a ConfigLoadException
        Assertions.assertThrowsExactly(
                IllegalArgumentException.class, () -> this.resolver.loadFromString(new Server(), text));
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class,
                () -> this.resolver.loadFromString(
                        new Server(), text, new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true)));
        Assertions.assertEquals("port", e.problems().getFirst().key());
    }

    @Test
    void anEmptyTextKeepsTheDefaults() {
        Server read = new Server();
        this.resolver.loadFromString(read, "");

        Assertions.assertEquals(25565, read.port);
        Assertions.assertEquals("hi", read.motd);
    }

    @Test
    void aNullTextIsRejectedWithItsName() {
        NullPointerException e = Assertions.assertThrows(
                NullPointerException.class, () -> this.resolver.loadFromString(new Server(), null));
        Assertions.assertEquals("text", e.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Subjects">

    static class Server {

        @Comment("The port to listen on")
        @Max(maxInt = 65535)
        int port = 25565;

        String motd = "hi";

        List<Integer> ports = List.of(25565);
    }

    // Server without the bound, to write a port Server rejects
    static class Unbounded {

        int port = 70000;

        String motd = "hi";

        List<Integer> ports = List.of(25565);
    }

    // </editor-fold>
}
