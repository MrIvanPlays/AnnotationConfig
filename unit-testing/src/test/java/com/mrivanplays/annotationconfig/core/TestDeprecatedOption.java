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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.DeprecationHandler;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// `@DeprecatedOption`: still read, not missing when absent, left out of dumps, kept by a load that
/// writes the file back when the file has it.
@SuppressWarnings("unused")
class TestDeprecatedOption extends YamlTesting {

    private static final String CURRENT = """
        port: 9090
        legacy:
          host: "example.org"
        limits:
          players: 20
        """;

    private static final String EVERY_OPTION = """
        port: 9090
        oldPort: 7070
        legacy:
          host: "example.org"
        limits:
          players: 20
          maxPlayers: 30
        """;

    /// Writes `text` to a file in `dir`.
    private static Path file(Path dir, String text) throws IOException {
        return Files.writeString(dir.resolve("config.yml"), text);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> property(Map<String, ?> schema, String key) {
        return (Map<String, Object>) ((Map<String, Object>) schema.get("properties")).get(key);
    }

    private static Settings handledBy(DeprecationHandler handler) {
        return new Settings().put(ACDefaultSettings.DEPRECATION_HANDLER, handler);
    }

    // <editor-fold desc="Deprecated options">

    @Test
    void aDeprecatedOptionIsStillRead() {
        Subject config = load(new Subject(), EVERY_OPTION);

        Assertions.assertEquals(9090, config.port);
        Assertions.assertEquals(7070, config.oldPort);
        Assertions.assertEquals("example.org", config.legacy.host);
        Assertions.assertEquals(20, config.limits.players);
        Assertions.assertEquals(30, config.limits.maxPlayers);
    }

    @Test
    void aDumpLeavesDeprecatedOptionsOut() {
        String written = assertDump("""
            # the port
            port: 8080

            limits:
              players: 10
            """, new Subject());

        Subject read = load(new Subject(), written);
        Assertions.assertEquals(8080, read.port);
        Assertions.assertEquals(10, read.limits.players);
    }

    @Test
    void aFileWithoutDeprecatedOptionsIsNotWrittenBack(@TempDir Path dir) throws IOException {
        // the deprecated section misses one of its options too
        Path file = file(dir, CURRENT);
        final String before = Files.readString(file);

        Subject config = new Subject();
        RESOLVER.load(config, file, generateNewOptions());

        Assertions.assertEquals(9090, config.port);
        Assertions.assertEquals("example.org", config.legacy.host);
        Assertions.assertEquals(before, Files.readString(file));
    }

    @Test
    void aFileWrittenBackKeepsTheDeprecatedOptionsItHas(@TempDir Path dir) throws IOException {
        // port is missing, so the file is written back: oldPort and legacy stay, with the message as a
        // comment, and limits.maxPlayers, which the file lacks, is not added
        Path file = file(dir, """
            oldPort: 7070
            legacy:
              host: "example.org"
            limits:
              players: 20
            """);

        RESOLVER.load(new Subject(), file, generateNewOptions());

        String written = Files.readString(file);
        Assertions.assertEquals("""
            # the port
            port: 8080

            # the old port
            # use port
            oldPort: 7070

            legacy:
              host: "example.org"
              timeout: 5

            limits:
              players: 20
            """, written);
        Subject read = load(new Subject(), written);
        Assertions.assertEquals(7070, read.oldPort);
        Assertions.assertEquals("example.org", read.legacy.host);
    }

    @Test
    void theSchemaMarksDeprecatedOptions() {
        Map<String, ?> schema = RESOLVER.schema(new Subject()).asMap();

        Assertions.assertEquals(true, property(schema, "oldPort").get("deprecated"));
        Assertions.assertEquals("use port", property(schema, "oldPort").get("deprecationMessage"));
        Assertions.assertEquals(true, property(schema, "legacy").get("deprecated"));
        Assertions.assertFalse(property(schema, "legacy").containsKey("deprecationMessage"));
        Assertions.assertFalse(property(schema, "port").containsKey("deprecated"));
        Assertions.assertEquals(
                true, property(property(schema, "limits"), "maxPlayers").get("deprecated"));
    }

    @Test
    void aDeprecatedComponentOfARecordSectionFailsOnDump() {
        var error = Assertions.assertThrows(IllegalArgumentException.class, () -> dump(new WithRecordSection()));
        Assertions.assertTrue(error.getMessage().contains("Field 'port' of "), error.getMessage());
        Assertions.assertTrue(error.getMessage().contains("@DeprecatedOption"), error.getMessage());
    }

    @Test
    void aDeprecatedComponentOfADeprecatedRecordSectionFails() {
        // the dump leaves the section out, but fails as loading it does
        var dumped =
                Assertions.assertThrows(IllegalArgumentException.class, () -> dump(new WithDeprecatedRecordSection()));
        Assertions.assertTrue(dumped.getMessage().contains("Field 'port' of "), dumped.getMessage());
        var described = Assertions.assertThrows(
                IllegalArgumentException.class, () -> RESOLVER.schema(new WithDeprecatedRecordSection()));
        Assertions.assertTrue(described.getMessage().contains("Field 'port' of "), described.getMessage());
    }

    @Test
    void aDeprecatedFieldOfADataTypeFails() {

        String message = rejected(new WithDataType(), """
            endpoint:
              host: "example.org"
              port: 8080
            """);

        Assertions.assertTrue(message.contains("Field 'port' of "), message);
        Assertions.assertTrue(message.contains("@DeprecatedOption is only for the options of a config"), message);
        Assertions.assertThrows(IllegalArgumentException.class, () -> dump(new WithDataType()));
    }

    // </editor-fold>

    // <editor-fold desc="Deprecation handler">

    @Test
    void theHandlerGetsEachDeprecatedOptionTheFileHas() {
        List<String> handled = new ArrayList<>();
        Settings settings = handledBy(
                (path, deprecation) -> handled.add(path + " | " + deprecation.since() + " | " + deprecation.message()));

        load(new Subject(), EVERY_OPTION, settings);

        Assertions.assertEquals(
                List.of("oldPort | 2.0 | use port", "legacy | 2.0 | ", "limits.maxPlayers | 1.5 | use players"),
                handled);

        handled.clear();
        load(new Subject(), CURRENT, settings);
        Assertions.assertEquals(List.of("legacy | 2.0 | "), handled);
    }

    @Test
    void whatTheHandlerThrowsStopsTheLoad() {
        IllegalStateException thrown = new IllegalStateException("deprecated");
        Settings settings = handledBy((path, deprecation) -> {
                    throw thrown;
                })
                .put(ACDefaultSettings.REPORT_ALL_ERRORS, true);

        Assertions.assertSame(
                thrown,
                Assertions.assertThrows(
                        IllegalStateException.class, () -> load(new Subject(), EVERY_OPTION, settings)));
    }

    @Test
    void theDefaultHandlerLogsAWarning() {
        List<String> logged = new ArrayList<>();
        // other classes run in parallel and log too: a record is published on the thread that loads
        Thread loading = Thread.currentThread();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                if (record.getLevel() == Level.WARNING && Thread.currentThread() == loading) {
                    logged.add(new SimpleFormatter().formatMessage(record));
                }
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        Logger logger = Logger.getLogger("com.mrivanplays.annotationconfig.deprecation");
        logger.addHandler(handler);
        try {
            load(new Subject(), EVERY_OPTION);
        } finally {
            logger.removeHandler(handler);
        }

        logged.sort(null);
        Assertions.assertEquals(
                List.of(
                        "The option 'legacy' is deprecated since 2.0",
                        "The option 'limits.maxPlayers' is deprecated since 1.5: use players",
                        "The option 'oldPort' is deprecated since 2.0: use port"),
                logged);
    }

    // </editor-fold>

    // <editor-fold desc="Deprecated options: subjects">

    static class Subject {

        @Comment("the port")
        public int port = 8080;

        @Comment("the old port")
        @DeprecatedOption(since = "2.0", message = "use port")
        public int oldPort = 0;

        @ConfigObject
        @DeprecatedOption(since = "2.0")
        public Legacy legacy = new Legacy();

        @ConfigObject
        public Limits limits = new Limits();

        public static class Legacy {

            public String host = "localhost";
            public int timeout = 5;
        }

        public static class Limits {

            public int players = 10;

            @DeprecatedOption(since = "1.5", message = "use players")
            public int maxPlayers = 0;
        }
    }

    static class WithRecordSection {

        @ConfigObject
        public Endpoint endpoint = new Endpoint("localhost", 80);

        record Endpoint(
                String host,
                @DeprecatedOption(since = "1.0") int port) {}
    }

    static class WithDeprecatedRecordSection {

        @ConfigObject
        @DeprecatedOption(since = "1.0")
        public WithRecordSection.Endpoint endpoint = new WithRecordSection.Endpoint("localhost", 80);
    }

    static class WithDataType {

        public Endpoint endpoint = new Endpoint();

        public static class Endpoint {

            public String host = "localhost";

            @DeprecatedOption(since = "1.0")
            public int port = 80;
        }
    }

    // </editor-fold>
}
