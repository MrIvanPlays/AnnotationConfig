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

package com.mrivanplays.annotationconfig.toml;

import static com.mrivanplays.annotationconfig.toml.TomlTesting.RESOLVER;
import static com.mrivanplays.annotationconfig.toml.TomlTesting.dump;
import static com.mrivanplays.annotationconfig.toml.TomlTesting.load;
import static com.mrivanplays.annotationconfig.toml.TomlTesting.parse;
import static com.mrivanplays.annotationconfig.toml.TomlTesting.roundTrip;

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationStrategies;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationVersionRange;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/// TOML date-times: written natively when the settings hold `MAPPER_KEY`, as the TOML resolver
/// does, and as strings in the other formats.
///
/// A migration of a TOML file of 3.0.x, which wrote dotted keys as one quoted key. The migrations
/// of every format are the `migration` scenarios.
///
/// What only TOML has: table headers, its forms of dotted keys and no `null`. What TOML shares with
/// the other formats is in the scenarios.
class TestToml {

    // the subject is used only here, so no other class sees this strategy
    @BeforeAll
    static void registerStrategy() {
        // version 2 moved server.port to network.port
        MigrationStrategies.INSTANCE.registerStrategyFor(
                MovedSection.class, MigrationVersionRange.of(1, 2), (values, keyResolver) -> {
                    values.renameDottedKey("server.port", "network.port", keyResolver);
                    return values;
                });
    }

    @AfterAll
    static void unregisterStrategy() {
        MigrationStrategies.INSTANCE.unregisterStrategiesFor(MovedSection.class);
    }

    // <editor-fold desc="Dates">

    @Test
    void datesAreTomlDateTimes() {
        // seconds are always written: TOML requires them, though toString() leaves out ":00"
        String expected = """
            offsetDateTime = 2021-11-10T17:31:00+02:00

            localDateTime = 2021-11-10T17:31:48.5

            localDate = 2021-11-10

            localTime = 17:31:00

            dates = [2000-01-01]
            """;
        String toml = dump(new Dates());
        Assertions.assertEquals(expected, toml);
        Assertions.assertInstanceOf(OffsetDateTime.class, parse(toml).get("offsetDateTime"));
    }

    @Test
    void datesRoundTrip() {
        Dates loaded = roundTrip(new Dates(), new Dates());
        Assertions.assertEquals(OffsetDateTime.parse("2021-11-10T17:31:00+02:00"), loaded.offsetDateTime);
        Assertions.assertEquals(LocalDateTime.parse("2021-11-10T17:31:48.5"), loaded.localDateTime);
        Assertions.assertEquals(LocalDate.parse("2021-11-10"), loaded.localDate);
        Assertions.assertEquals(LocalTime.parse("17:31"), loaded.localTime);
        Assertions.assertEquals(List.of(LocalDate.parse("2000-01-01")), loaded.dates);
    }

    @Test
    void datesWrittenAsStringsStillLoad() {
        // files written before dates were written natively
        Dates loaded = load(new Dates(), """
            offsetDateTime = '2020-01-02T03:04:05Z'
            localDateTime = '2020-01-02T03:04'
            localDate = '2020-01-02'
            localTime = '03:04'
            """);
        Assertions.assertEquals(OffsetDateTime.parse("2020-01-02T03:04:05Z"), loaded.offsetDateTime);
        Assertions.assertEquals(LocalDateTime.parse("2020-01-02T03:04"), loaded.localDateTime);
        Assertions.assertEquals(LocalDate.parse("2020-01-02"), loaded.localDate);
        Assertions.assertEquals(LocalTime.parse("03:04"), loaded.localTime);
    }

    @Test
    @SuppressWarnings("unchecked")
    void otherFormatsStillGetDatesAsStrings() {
        // the serializers are shared by all formats; only the TOML resolver has MAPPER_KEY
        //noinspection ResultOfMethodCallIgnored
        TomlConfig.getConfigResolver(); // registers the date serializers
        FieldTypeSerializer<OffsetDateTime> serializer = (FieldTypeSerializer<OffsetDateTime>)
                SerializerRegistry.INSTANCE.getSerializer(OffsetDateTime.class).orElseThrow();
        OffsetDateTime value = OffsetDateTime.parse("2021-11-10T17:31:48+02:00");
        DataObject serialized = serializer.serialize(
                value,
                SerializationContext.of(
                        OffsetDateTime.class,
                        OffsetDateTime.class,
                        new Object(),
                        ACDefaultSettings.getDefault().copy()),
                AnnotationAccessor.EMPTY);
        Assertions.assertEquals("2021-11-10T17:31:48+02:00", serialized.getAsObject());
    }

    // </editor-fold>

    // <editor-fold desc="Dates: subjects">

    static class Dates {

        public OffsetDateTime offsetDateTime = OffsetDateTime.parse("2021-11-10T17:31:00+02:00");
        public LocalDateTime localDateTime = LocalDateTime.parse("2021-11-10T17:31:48.5");
        public LocalDate localDate = LocalDate.parse("2021-11-10");
        public LocalTime localTime = LocalTime.parse("17:31");
        public List<LocalDate> dates = List.of(LocalDate.parse("2000-01-01"));
    }

    // </editor-fold>

    // <editor-fold desc="Migration">

    @Test
    void aQuotedKeyOf30IsMoved() {
        // TOML's key resolver reads a dotted key as one quoted key first
        MovedSection config = new MovedSection();
        RESOLVER.loadFromString(config, "'server.host' = \"example.org\"\n'server.port' = 25565\n");
        Assertions.assertEquals("example.org", config.host);
        Assertions.assertEquals(25565, config.port);
    }

    // </editor-fold>

    // <editor-fold desc="Migration: subjects">

    @ConfigVersion(2)
    static class MovedSection {

        @Key("server.host")
        String host = "localhost";

        @Key("network.port")
        int port = 8080;
    }

    // </editor-fold>

    // <editor-fold desc="Tables">

    @Test
    void tablesWithOnlyTablesGetAHeaderOnlyForTheirComment() {
        // [plain] and [plain.inner] would be empty: [plain.inner.deeper] defines them already
        String expected = """
            # outer comment
            [outer]

            [outer.inner]
            value = 1

            [plain.inner.deeper]
            value = 2
            """;
        String toml = dump(new TablesOnly());
        Assertions.assertEquals(expected, toml);
        Assertions.assertEquals(
                Map.of(
                        "outer", Map.of("inner", Map.of("value", 1)),
                        "plain", Map.of("inner", Map.of("deeper", Map.of("value", 2)))),
                parse(toml));
    }

    @Test
    void tableHeadersQuoteTheirKeys() {
        String toml = dump(new QuotedTable());
        Assertions.assertEquals("['has space'.'dotted.key']\nx = 1\n", toml);
        Assertions.assertEquals(Map.of("has space", Map.of("dotted.key", Map.of("x", 1))), parse(toml));
    }

    @Test
    void nullValuesAreRejected() {
        IllegalArgumentException e =
                Assertions.assertThrows(IllegalArgumentException.class, () -> dump(new NullInMap()));
        Assertions.assertTrue(e.getMessage().contains("map.missing"), e.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Dotted keys">

    @Test
    void dottedKeysLoadFromEveryForm() {
        // a TOML dotted key is the same as a table
        DottedKeys config = load(new DottedKeys(), "server.ip = 'a'\nother.port = 1");
        Assertions.assertEquals("a", config.ip);
        Assertions.assertEquals(1, config.port);
    }

    @Test
    void quotedDottedKeysFromOlderVersionsStillLoad() {
        // before 3.1.0, @Key("server.ip") was written as one quoted key
        DottedKeys config = load(new DottedKeys(), """
            'server.ip' = 'b'
            'other.port' = 2
            server.players = 30
            """);
        Assertions.assertEquals("b", config.ip);
        Assertions.assertEquals(2, config.port);
        Assertions.assertEquals(30, config.server.players);
    }

    // </editor-fold>

    // <editor-fold desc="Tables: subjects">

    @SuppressWarnings("unused")
    static class TablesOnly {

        @Comment("outer comment")
        public Map<String, Object> outer = Map.of("inner", Map.of("value", 1));

        public Map<String, Object> plain = Map.of("inner", Map.of("deeper", Map.of("value", 2)));
    }

    static class QuotedTable {

        @Key("has space")
        public Map<String, Object> table = Map.of("dotted.key", Map.of("x", 1));
    }

    static class NullInMap {

        public Map<String, Object> map = new LinkedHashMap<>();

        NullInMap() {
            map.put("missing", null);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Dotted keys: subjects">

    public static class Limits {

        public int players = 20;
    }

    static class DottedKeys {

        @Key("server.ip")
        public String ip = "localhost";

        @ConfigObject
        public Limits server = new Limits();

        @Key("other.port")
        public int port = 25565;
    }

    // </editor-fold>
}
