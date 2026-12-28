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

package com.mrivanplays.annotationconfig.scenarios.migration;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategies;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationVersionRange;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@ConfigVersion` in every format: the version and its comments are written first, and a migrated
/// file is written again. `core.TestConfigMigration` covers how files are migrated.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestMigration extends Scenario {

    TestMigration(Format format) {
        super(format, "migration");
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
        // version 2 moved server.port to network.port; the key resolver is the format's
        strategies.registerStrategyFor(MovedSection.class, MigrationVersionRange.of(1, 2), (values, keyResolver) -> {
            values.renameDottedKey("server.port", "network.port", keyResolver);
            return values;
        });
        // version 2 replaced a fixed port with a range
        strategies.registerStrategyFor(PortRange.class, MigrationVersionRange.of(1, 2), (values, keyResolver) -> {
            values.removeDottedKey("server.port", keyResolver);
            return values;
        });
    }

    @AfterAll
    static void unregisterStrategies() {
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(Server.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(MovedSection.class);
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(PortRange.class);
    }

    /// The names of the files in `dir`, sorted.
    private static List<String> filesIn(Path dir) throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(path -> path.getFileName().toString()).sorted().toList();
        }
    }

    /// The comment lines right above the line that writes `key`, in a format with comments: the lines
    /// before it that start with the format's comment marker.
    private static List<String> commentsAbove(String written, String key) {
        List<String> lines = written.lines().toList();
        int at = -1;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.startsWith(key) || line.startsWith("\"" + key + "\"")) {
                at = i;
                break;
            }
        }
        Assertions.assertNotEquals(-1, at, () -> "no line for " + key + " in:\n" + written);
        List<String> comments = new ArrayList<>();
        for (int i = at - 1; i >= 0; i--) {
            String line = lines.get(i).strip();
            if (!line.startsWith("#") && !line.startsWith("//")) {
                break;
            }
            comments.addFirst(lines.get(i));
        }
        return comments;
    }

    /// The name of the config file: `config` with the format's extension.
    private String configFile() {
        return "config." + this.format.extension();
    }

    /// Writes the input `name` to the file `config` in `dir`.
    private Path write(Path dir, String name) throws IOException {
        return Files.writeString(dir.resolve(configFile()), text(name));
    }

    // <editor-fold desc="Writing">

    @Test
    void theVersionIsWrittenFirst() {
        String written = assertDump("dump", new Server());
        // read back without a migration, as it is of the current version
        Server read = loadText(new Server(), written);
        Assertions.assertEquals(8080, read.port);
        Assertions.assertEquals("30s", read.timeout);
    }

    @Test
    void aMigratedFileIsRewrittenAfterItIsCopied(@TempDir Path dir) throws IOException {
        Path file = write(dir, "v1");

        Server config = new Server();
        this.resolver.load(config, file);

        Assertions.assertEquals(25565, config.port);
        assertOutput("migrated", Files.readString(file));
        Assertions.assertEquals(text("v1"), Files.readString(dir.resolve(configFile() + ".v1.bak")));

        // the file is current now: loading it again neither changes it nor copies it
        this.resolver.load(new Server(), file);
        assertOutput("migrated", Files.readString(file));
        Assertions.assertEquals(List.of(configFile(), configFile() + ".v1.bak"), filesIn(dir));
    }

    @Test
    void aCurrentFileWithoutTheVersionGetsItAsANewOption(@TempDir Path dir) throws IOException {
        Path file = write(dir, "v1");

        FirstVersion config = new FirstVersion();
        this.resolver.load(config, file, generateNewOptions());

        Assertions.assertEquals("Hello", config.motd);
        assertOutput("version-added", Files.readString(file));
        // nothing was migrated, so nothing was copied
        Assertions.assertEquals(List.of(configFile()), filesIn(dir));
    }

    @Test
    void aFileWithAMovedOptionIsRewritten(@TempDir Path dir) throws IOException {
        Path file = write(dir, "nested-v1");

        MovedSection config = new MovedSection();
        this.resolver.load(config, file);

        Assertions.assertEquals(25565, config.port);
        assertOutput("nested-migrated", Files.readString(file));
        Assertions.assertEquals(text("nested-v1"), Files.readString(dir.resolve(configFile() + ".v1.bak")));
        // read back as it was written, without a migration
        MovedSection read = new MovedSection();
        this.resolver.load(read, file);
        Assertions.assertEquals("example.org", read.host);
        Assertions.assertEquals(25565, read.port);
    }

    @Test
    void aRemovedValueDoesNotBlockTheNewSection() {
        PortRange config = load(new PortRange(), "nested-v1");
        Assertions.assertEquals("example.org", config.host);
        Assertions.assertEquals(8000, config.min);
        Assertions.assertEquals(9000, config.max);
    }

    // </editor-fold>

    // <editor-fold desc="Comments of the version">

    @Test
    void theCommentsOfTheVersionAreWritten() {
        assertDump("commented-version", new CommentedVersion());
    }

    @Test
    void theVersionIsCommentedAsAFieldWithTheSameComments() {
        Assumptions.assumeTrue(this.format.has(Format.Feature.COMMENTS));
        String written = dump(new CommentedVersion());
        List<String> versionComments = commentsAbove(written, "config-version");
        Assertions.assertFalse(versionComments.isEmpty(), written);
        Assertions.assertEquals(commentsAbove(written, "motd"), versionComments, written);
    }

    @Test
    void aCommentedVersionIsReadBack() {
        // a version that wasn't found would be version 1, which has no migration to version 2
        CommentedVersion read = roundTrip(new CommentedVersion(), new CommentedVersion());
        Assertions.assertEquals("A server", read.motd);
    }

    // </editor-fold>

    // <editor-fold desc="subjects">

    @ConfigVersion(3)
    @SuppressWarnings("unused")
    static class Server {

        String motd = "A server";

        @Key("server-port")
        int port = 8080;

        String timeout = "30s";
    }

    @ConfigVersion(2)
    static class MovedSection {

        @Key("server.host")
        String host = "localhost";

        @Key("network.port")
        int port = 8080;
    }

    @ConfigVersion(2)
    static class PortRange {

        @Key("server.host")
        String host = "localhost";

        @Key("server.port.min")
        int min = 8000;

        @Key("server.port.max")
        int max = 9000;
    }

    @ConfigVersion(1)
    static class FirstVersion {

        String motd = "A server";
    }

    // the class comment is written above the version, the first option
    @Comment("The server's config")
    @ConfigVersion(
            value = 2,
            comments = {"Don't change this", "It is how old the file is,\nused to migrate it"})
    static class CommentedVersion {

        @Comment("Don't change this")
        @Comment("It is how old the file is,\nused to migrate it")
        String motd = "A server";
    }

    // </editor-fold>
}
