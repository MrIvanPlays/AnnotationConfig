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

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholder;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationResult;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategies;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationVersionRange;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;
import java.util.stream.Stream;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.junit.jupiter.api.io.TempDir;

/// `@ConfigVersion`: older files are migrated step by step with the registered strategies, a migrated
/// file is copied before it is rewritten, and files that can't be migrated fail without being changed.
class TestConfigMigration extends YamlTesting {

    private static final String MIGRATED = """
        config-version: 3

        motd: "Hello"

        server-port: 25565

        timeout: "10s"
        """;

    private static final String V1 = """
        motd: Hello
        port: 25565
        timeout: 10
        """;

    private static final String V2 = """
        config-version: 2
        motd: Hello
        server-port: 25566
        timeout: 20
        """;

    private static final String V3 = """
        config-version: 3
        motd: Hello
        server-port: 25567
        timeout: 40s
        """;

    private static final String FILE = "config.yml";

    /// The names of the files in `dir`, sorted.
    private static List<String> filesIn(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    /// Writes `text` to the config file in `dir`.
    private static Path write(Path dir, String text) throws IOException {
        return Files.writeString(dir.resolve(FILE), text);
    }

    /// Asserts that no load or dump of `config` works, as the migration from version `missing` isn't
    /// registered.
    private static void assertRequires(Object config, int missing, Path dir) throws IOException {
        Path older = write(dir, V1);
        Path absent = dir.resolve("absent.yml");
        List<Executable> uses = List.of(
                () -> RESOLVER.load(config, older),
                // a file of the current version needs no migration, nor does one that doesn't exist
                () -> RESOLVER.loadFromString(config, V3),
                () -> RESOLVER.load(config, absent),
                () -> RESOLVER.loadOrDump(config, absent),
                () -> RESOLVER.dump(config, older),
                () -> RESOLVER.dumpToString(config));
        for (Executable use : uses) {
            IllegalStateException error = Assertions.assertThrows(IllegalStateException.class, use);
            Assertions.assertEquals(
                    "Cannot migrate older files from version 1 to version 3: no migration of "
                            + config.getClass().getName() + " from version " + missing
                            + " is registered, and its @ConfigVersion requires every migration",
                    error.getMessage());
        }
        Assertions.assertEquals(V1, Files.readString(older));
        Assertions.assertEquals(List.of(FILE), filesIn(dir));
    }

    // the subjects are used only here, so no other class sees these strategies
    @BeforeAll
    static void registerStrategies() {
        MigrationStrategies strategies = MigrationStrategies.INSTANCE;
        // version 2 renamed port to server-port
        strategies.registerStrategyFor(Server.class, MigrationVersionRange.of(1, 2), (values, _) -> {
            values.renameKey("port", "server-port");
            return values;
        });
        // version 3 made the timeout a duration, which was a number of seconds
        strategies.registerStrategyFor(Server.class, MigrationVersionRange.of(2, 3), (values, _) -> {
            DataObject timeout = values.get("timeout");
            if (timeout != null) {
                values.put("timeout", timeout.getAsLong() + "s");
            }
            return values;
        });
        // a chain with a gap: nothing migrates from version 1
        strategies.registerStrategyFor(MissingStep.class, MigrationVersionRange.of(2, 3), (values, _) -> values);
        // records which key resolver it got
        strategies.registerStrategyFor(SeesKeyResolver.class, MigrationVersionRange.of(1, 2), (values, keyResolver) -> {
            values.put("seen", keyResolver instanceof MarkedKeyResolver ? "passed" : "default");
            return values;
        });
        // changes the lists it was given, and a map in one, in place
        strategies.registerStrategyFor(ChangesLists.class, MigrationVersionRange.of(1, 2), (values, _) -> {
            List<@Nullable Object> names = values.get("names").getAsList();
            names.add("added");
            @SuppressWarnings("unchecked")
            Map<String, Object> first =
                    (Map<String, Object>) values.get("entries").getAsList().getFirst();
            first.put("n", 2);
            return values;
        });
        // version 3 requires every migration: one class lacks the last, the other has both
        strategies.registerStrategyFor(
                LacksRequiredMigration.class, MigrationVersionRange.of(1, 2), (values, _) -> values);
        strategies.registerStrategyFor(
                HasRequiredMigrations.class, MigrationVersionRange.of(1, 2), (values, _) -> values);
        strategies.registerStrategyFor(
                HasRequiredMigrations.class, MigrationVersionRange.of(2, 3), (values, _) -> values);
        strategies.registerStrategyFor(FailingMigration.class, MigrationVersionRange.of(1, 2), (_, _) -> {
            throw new IllegalArgumentException("the strategy failed");
        });
    }

    @AfterAll
    static void unregisterStrategies() {
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(Server.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(FailingMigration.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(SeesKeyResolver.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(MissingStep.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(ChangesLists.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(LacksRequiredMigration.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(HasRequiredMigrations.class);
    }

    // <editor-fold desc="Reading">

    @Test
    void aFileWithoutAVersionIsMigratedFromVersion1() {
        Server config = load(new Server(), V1);
        Assertions.assertEquals("Hello", config.motd);
        Assertions.assertEquals(25565, config.port);
        Assertions.assertEquals("10s", config.timeout);
    }

    @Test
    void aFileIsMigratedFromItsVersion() {
        Server config = load(new Server(), V2);
        Assertions.assertEquals(25566, config.port);
        Assertions.assertEquals("20s", config.timeout);
    }

    @Test
    void aFileOfTheCurrentVersionIsReadAsItIs() {
        Server config = load(new Server(), V3);
        Assertions.assertEquals(25567, config.port);
        Assertions.assertEquals("40s", config.timeout);
    }

    @Test
    void aSubclassIsMigratedWithTheStrategiesOfTheVersionedClass() {
        // the fields are Server's, which a subclass reads only with FIND_PARENT_FIELDS
        Server config = load(new Server() {}, V1, new Settings().put(ACDefaultSettings.FIND_PARENT_FIELDS, true));
        Assertions.assertEquals(25565, config.port);
        Assertions.assertEquals("10s", config.timeout);
    }

    @Test
    void valuesLoadedFromAMapAreMigrated() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("port", 1234);
        Server config = new Server();
        RESOLVER.load(config, values);
        Assertions.assertEquals(1234, config.port);
        // the map passed in is not changed
        Assertions.assertEquals(Map.of("port", 1234), values);
    }

    @Test
    void aStrategyChangesCopiesOfTheListsItIsGiven() {
        List<Object> names = new ArrayList<>(List.of("a"));
        Map<String, Object> entry = new LinkedHashMap<>(Map.of("n", 1));
        List<Object> entries = new ArrayList<>(List.of(entry));
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("names", names);
        values.put("entries", entries);

        ChangesLists config = new ChangesLists();
        RESOLVER.load(config, values);
        Assertions.assertEquals(List.of("a", "added"), config.names);
        Assertions.assertEquals(List.of(Map.of("n", 2)), config.entries);
        // the lists passed in, and the map in one, are not changed
        Assertions.assertEquals(List.of("a"), names);
        Assertions.assertEquals(Map.of("n", 1), entry);
        Assertions.assertSame(names, values.get("names"));
        Assertions.assertSame(entries, values.get("entries"));
    }

    @Test
    void aStrategyGetsTheKeyResolverOfTheSettingsPassed() {
        KeyResolver formats = RESOLVER.settings().getOrThrow(ACDefaultSettings.KEY_RESOLVER);
        Assertions.assertEquals("default", load(new SeesKeyResolver(), V1).seen);
        Settings settings = new Settings().put(ACDefaultSettings.KEY_RESOLVER, new MarkedKeyResolver(formats));
        Assertions.assertEquals("passed", load(new SeesKeyResolver(), V1, settings).seen);
    }

    @Test
    void aFileOfANewerVersionIsRejected() {
        String message = rejected(new Server(), """
            config-version: 4
            motd: Hello
            """);
        Assertions.assertTrue(
                message.contains("is of version 4, newer than version 3 of " + Server.class.getName()), message);
    }

    @Test
    void anInvalidVersionIsRejected() {
        String message = rejected(new Server(), """
            config-version: two
            motd: Hello
            """);
        Assertions.assertTrue(message.contains("Invalid version 'two' under the key 'config-version'"), message);
    }

    @Test
    void aMissingStepFailsBeforeAnyFieldIsSet() {
        // only 2 -> 3 is registered, so a file of version 1 can't be migrated
        MissingStep config = new MissingStep();
        IllegalStateException error =
                Assertions.assertThrows(IllegalStateException.class, () -> RESOLVER.loadFromString(config, V1));
        Assertions.assertTrue(
                error.getMessage()
                        .contains("no migration of " + MissingStep.class.getName() + " from version 1 is registered"),
                error.getMessage());
        Assertions.assertEquals("A server", config.motd);
    }

    @Test
    void withoutStrategiesAnOlderFileIsReadAsItIs(@TempDir Path dir) throws IOException {
        Path file = write(dir, V1);
        List<LogRecord> logged = new CopyOnWriteArrayList<>();
        Handler handler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                logged.add(record);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        Logger logger = Logger.getLogger("com.mrivanplays.annotationconfig.migration");
        logger.addHandler(handler);
        try {
            WithoutMigrations config = new WithoutMigrations();
            RESOLVER.load(config, file);
            Assertions.assertEquals("Hello", config.motd);
        } finally {
            logger.removeHandler(handler);
        }

        // neither copied nor rewritten
        Assertions.assertEquals(V1, Files.readString(file));
        Assertions.assertEquals(List.of(FILE), filesIn(dir));
        // other classes run in parallel and log too: this one's record names its file
        List<String> warnings = logged.stream()
                .filter(record -> record.getLevel() == Level.WARNING)
                .map(record -> new SimpleFormatter().formatMessage(record))
                .filter(message -> message.contains(file.toString()))
                .toList();
        Assertions.assertEquals(1, warnings.size(), () -> "logged: " + warnings);
        Assertions.assertTrue(
                warnings.getFirst().contains("is of version 1, older than version 2 of "), warnings.getFirst());
        Assertions.assertTrue(
                warnings.getFirst().contains("no migration of " + WithoutMigrations.class.getName()),
                warnings.getFirst());
    }

    @Test
    void everyLoadAndDumpFailsWithoutARequiredMigration(@TempDir Path dir) throws IOException {
        assertRequires(new WithoutRequiredMigrations(), 1, dir);
        assertRequires(new LacksRequiredMigration(), 2, dir);
    }

    @Test
    void withItsRequiredMigrationsAConfigIsLoadedAndDumped() {
        Assertions.assertEquals("Hello", load(new HasRequiredMigrations(), V1).motd);
        Assertions.assertEquals("A server", roundTrip(new HasRequiredMigrations(), new HasRequiredMigrations()).motd);
    }

    // </editor-fold>

    // <editor-fold desc="Reading: subjects">

    @ConfigVersion(3)
    static class Server {

        String motd = "A server";

        @Key("server-port")
        int port = 8080;

        String timeout = "30s";
    }

    @ConfigVersion(2)
    static class SeesKeyResolver {

        String seen = "none";
    }

    /// The key resolver it is made from, told apart by its class.
    @NullMarked
    record MarkedKeyResolver(KeyResolver delegate) implements KeyResolver {

        @Override
        public @Nullable Object unbox(String key, Map<String, @Nullable Object> values) {
            return this.delegate.unbox(key, values);
        }

        @Override
        public void boxTo(String key, @Nullable Object value, Map<String, @Nullable Object> values) {
            this.delegate.boxTo(key, value, values);
        }
    }

    @ConfigVersion(2)
    static class ChangesLists {

        List<String> names = List.of();

        List<Map<String, Object>> entries = List.of();
    }

    @ConfigVersion(2)
    static class WithoutMigrations {

        String motd = "A server";
    }

    @ConfigVersion(value = 3, requireMigration = true)
    static class WithoutRequiredMigrations {

        String motd = "A server";
    }

    @ConfigVersion(value = 3, requireMigration = true)
    static class LacksRequiredMigration {

        String motd = "A server";
    }

    @ConfigVersion(value = 3, requireMigration = true)
    static class HasRequiredMigrations {

        String motd = "A server";
    }

    @ConfigVersion(3)
    static class MissingStep {

        String motd = "A server";
    }

    // </editor-fold>

    // <editor-fold desc="Dry runs">

    @Test
    void aDryRunMigratesWithoutChangingAnything(@TempDir Path dir) throws IOException {
        Path file = write(dir, V2);
        Server config = new Server();

        MigrationResult result = RESOLVER.dryMigrate(config, file);

        Assertions.assertTrue(result.hasMigrated());
        Assertions.assertFalse(result.isConfigVersionMissing());
        Assertions.assertEquals(2, result.fromVersion());
        Assertions.assertEquals(3, result.toVersion());
        Assertions.assertEquals(Map.of("motd", "Hello", "server-port", 25566, "timeout", "20s"), result.values());
        Assertions.assertEquals(
                List.of(MigrationVersionRange.of(2, 3)),
                List.copyOf(result.steps().keySet()));

        Assertions.assertEquals("A server", config.motd);
        Assertions.assertEquals(V2, Files.readString(file));
        Assertions.assertEquals(List.of(FILE), filesIn(dir));
    }

    // </editor-fold>

    // <editor-fold desc="Writing">

    @Test
    void aDottedVersionKeyIsRejected() {
        IllegalArgumentException error =
                Assertions.assertThrows(IllegalArgumentException.class, () -> dump(new DottedVersionKey()));
        Assertions.assertTrue(error.getMessage().contains("'meta.version'"), error.getMessage());
    }

    @Test
    void anOlderCopyIsKept(@TempDir Path dir) throws IOException {
        Path file = write(dir, V2);
        Path older = Files.writeString(dir.resolve(FILE + ".v2.bak"), "older copy");

        RESOLVER.load(new Server(), file);

        Assertions.assertEquals("older copy", Files.readString(older));
        Assertions.assertEquals(V2, Files.readString(dir.resolve(FILE + ".v2.bak.2")));
    }

    @Test
    void aMigratedFileIsNotCopiedWithoutBackups(@TempDir Path dir) throws IOException {
        Path file = write(dir, V1);

        Server config = new Server();
        RESOLVER.load(config, file, new Settings().put(ACDefaultSettings.BACKUP_MIGRATED_FILES, false));

        Assertions.assertEquals(25565, config.port);
        Assertions.assertEquals(MIGRATED, Files.readString(file));
        Assertions.assertEquals(List.of(FILE), filesIn(dir));
    }

    @Test
    void loadOrDumpMigratesAnExistingFile(@TempDir Path dir) throws IOException {
        Path file = write(dir, V1);
        RESOLVER.loadOrDump(new Server(), file);
        Assertions.assertEquals(MIGRATED, Files.readString(file));
    }

    @Test
    void aFailingStepLeavesTheFileAsItWas(@TempDir Path dir) throws IOException {
        Path file = write(dir, V1);

        IllegalStateException error =
                Assertions.assertThrows(IllegalStateException.class, () -> RESOLVER.load(new FailingMigration(), file));

        Assertions.assertTrue(error.getMessage().contains("The migration 1 -> 2"), error.getMessage());
        Assertions.assertInstanceOf(IllegalArgumentException.class, error.getCause());
        Assertions.assertEquals(V1, Files.readString(file));
        Assertions.assertEquals(List.of(FILE), filesIn(dir));
    }

    @Test
    void theCommentsOfTheVersionGetThePlaceholders() {
        // a placeholder no other test class uses, as the registry is global
        CommentPlaceholder placeholder = CommentPlaceholder.simple("%migration-test-version%", "the version");
        CommentPlaceholderRegistry.INSTANCE.registerPlaceholder(placeholder);
        try {
            assertDump("""
                # Written by the version
                config-version: 1

                # Written by the version
                motd: "A server"
                """, new PlaceholderVersion());
        } finally {
            CommentPlaceholderRegistry.INSTANCE.unregisterPlaceholder(placeholder);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Writing: subjects">

    @ConfigVersion(2)
    static class FailingMigration {

        String motd = "A server";
    }

    @ConfigVersion(value = 1, comments = "Written by %migration-test-version%")
    static class PlaceholderVersion {

        @Comment("Written by %migration-test-version%")
        String motd = "A server";
    }

    @ConfigVersion(value = 1, key = "meta.version")
    static class DottedVersionKey {

        String motd = "A server";
    }

    // </editor-fold>
}
