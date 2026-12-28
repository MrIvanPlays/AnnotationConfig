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
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/// `REPORT_ALL_ERRORS` reads every option before it reports the ones that failed, and names those of
/// sections by their path.
class TestReportAllErrors extends YamlTesting {

    private static final String ERRORS_THREE = """
        port: 70000
        mode: hardcore
        level: impossible
        players: 20
        motd: welcome
        """;

    static Settings reportAll() {
        return new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true);
    }

    static List<String> keys(ConfigLoadException e) {
        return e.problems().stream().map(ConfigLoadException.Problem::key).toList();
    }

    private static List<String> keys(Object config, String input) {
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class, () -> load(config, input, TestReportAllErrors.reportAll()));
        return TestReportAllErrors.keys(e);
    }

    // <editor-fold desc="Reporting">

    @Test
    void everyOptionThatFailsIsReportedInTheOrderTheyAreRead() {
        ConfigLoadException e =
                Assertions.assertThrows(ConfigLoadException.class, () -> load(new Server(), ERRORS_THREE, reportAll()));

        List<String> expected = List.of("port", "mode", "level");
        Assertions.assertEquals(expected, keys(e));
        Assertions.assertEquals(3, e.getSuppressed().length);
        String message = e.getMessage();
        Assertions.assertTrue(message.startsWith("3 options of the configuration could not be read:\n- '"), message);
        for (String part : List.of("above the maximum", "'hardcore'", "'impossible'")) {
            Assertions.assertTrue(message.contains(part), message);
        }
    }

    @Test
    void eachProblemHasTheValueOfTheFile() {
        ConfigLoadException e =
                Assertions.assertThrows(ConfigLoadException.class, () -> load(new Server(), ERRORS_THREE, reportAll()));

        Map<String, Object> values = new HashMap<>();
        e.problems().forEach(problem -> values.put(problem.key(), problem.value()));
        // as YAML read it
        Assertions.assertEquals(70000, values.get("port"));
        Assertions.assertEquals("hardcore", values.get("mode"));
        Assertions.assertEquals("impossible", values.get("level"));
    }

    @Test
    void aDottedKeyBelowAValueIsReportedWithTheOthers() {
        // stopped the load with an error that listed every value of the file
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class, () -> load(new Dotted(), "server: secret\nplayers: many\n", reportAll()));
        Assertions.assertEquals(List.of("server.port", "players"), keys(e));
        Assertions.assertFalse(e.getMessage().contains("secret"), e.getMessage());

        // no value is a missing section
        Dotted config = load(new Dotted(), "server:\nplayers: 5\n");
        Assertions.assertEquals(8080, config.port);
        Assertions.assertEquals(5, config.players);
    }

    @Test
    void theOptionsThatCanBeReadAreRead() {
        Server config = new Server();
        Assertions.assertThrows(ConfigLoadException.class, () -> load(config, ERRORS_THREE, reportAll()));

        Assertions.assertEquals(20, config.players);
        Assertions.assertEquals("welcome", config.motd);
        // the options that failed keep their values
        Assertions.assertEquals(25565, config.port);
        Assertions.assertEquals("survival", config.mode);
        Assertions.assertEquals(Level.EASY, config.level);
    }

    @Test
    void withoutTheSettingLoadingStopsAtTheFirstFailure() {
        Server config = new Server();
        ConfigLoadException e = Assertions.assertThrows(ConfigLoadException.class, () -> load(config, ERRORS_THREE));

        Assertions.assertEquals(List.of("port"), keys(e));
        Assertions.assertEquals(10, config.players);
    }

    @Test
    void theOptionAndTheFileAreNamedWithoutTheSetting(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("config.yml");
        Files.writeString(file, "limits:\n  inner:\n    retries: oops\n");

        ConfigLoadException e =
                Assertions.assertThrows(ConfigLoadException.class, () -> RESOLVER.load(new Network(), file));

        Assertions.assertEquals(
                "1 option of the configuration " + file
                        + " could not be read:\n- 'limits.inner.retries': expected a whole number from -2147483648"
                        + " to 2147483647, got 'oops'",
                e.getMessage());
        Assertions.assertInstanceOf(
                NumberFormatException.class, e.problems().getFirst().cause());
    }

    @Test
    void aValueOfTheWrongTypeIsCollected() {
        Assertions.assertEquals(List.of("number", "port"), keys(new WrongType(), "number: 1\nport: oops\n"));
    }

    @Test
    void aFileWithFailuresIsNotWrittenAgain(@TempDir Path dir) throws IOException {
        // the file misses options, which GENERATE_NEW_OPTIONS would add
        Path file = dir.resolve("config.yml");
        Files.writeString(file, "port: 0\n");

        Settings settings = reportAll().put(ACDefaultSettings.GENERATE_NEW_OPTIONS, true);
        ConfigLoadException e =
                Assertions.assertThrows(ConfigLoadException.class, () -> RESOLVER.load(new Server(), file, settings));

        Assertions.assertEquals("port: 0\n", Files.readString(file));
        Assertions.assertTrue(
                e.getMessage().startsWith("1 option of the configuration " + file + " could not"), e.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Reporting: subjects">

    static class Dotted {

        @Key("server.port")
        int port = 8080;

        int players = 20;
    }

    static class WrongType {

        @Serializer(TextSerializer.class)
        int number = 1;

        int port = 1;
    }

    /// Reads text, whatever the type of the field.
    static class TextSerializer implements FieldTypeSerializer<Object> {

        @Override
        public Object deserialize(
                DataObject data, SerializationContext<Object> context, AnnotationAccessor annotations) {
            return "text";
        }

        @Override
        public DataObject serialize(
                Object value, SerializationContext<Object> context, AnnotationAccessor annotations) {
            return new DataObject(value);
        }
    }

    enum Level {
        EASY,
        HARD
    }

    static class Server {

        @Min(minInt = 1)
        @Max(maxInt = 65535)
        int port = 25565;

        @OneOf({"survival", "creative"})
        String mode = "survival";

        Level level = Level.EASY;

        int players = 10;

        String motd = "hi";
    }

    // </editor-fold>

    // <editor-fold desc="Sections">

    @Test
    void theOptionsOfSectionsAreReportedByTheirPath() {
        Network config = new Network();

        Assertions.assertEquals(List.of("limits.players", "limits.inner.level", "shape", "name"), keys(config, """
            limits:
              players: 11
              inner:
                level: nope
                retries: 3
            shape:
              type: square
            name: c
            """));
        // read although an option before it failed
        Assertions.assertEquals(3, config.limits.inner.retries);
    }

    @Test
    void theOptionsOfAPolymorphicSectionAreReportedOneByOne() {
        Assertions.assertEquals(List.of("shape.radius", "shape.label"), keys(new Network(), """
            shape:
              type: circle
              radius: 0
              label: square
            """));
    }

    // </editor-fold>

    // <editor-fold desc="Sections: subjects">

    interface Shape {}

    static class Network {

        @ConfigObject
        Limits limits = new Limits();

        @Polymorphic(@Polymorphic.Subtype(name = "circle", type = Circle.class))
        Shape shape = new Circle();

        @OneOf({"a", "b"})
        String name = "a";
    }

    static class Limits {

        @Max(maxInt = 10)
        int players = 5;

        @ConfigObject
        Inner inner = new Inner();
    }

    static class Inner {

        TestReportAllErrors.Level level = TestReportAllErrors.Level.EASY;

        int retries = 1;
    }

    static class Circle implements Shape {

        @Min(minInt = 1)
        int radius = 1;

        @OneOf({"round", "flat"})
        String label = "round";
    }

    // </editor-fold>
}
