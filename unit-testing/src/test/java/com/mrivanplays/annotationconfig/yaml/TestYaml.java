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

package com.mrivanplays.annotationconfig.yaml;

import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.NoOptionsException;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.json.JsonConfig;
import java.io.StringReader;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.DumperOptions.FlowStyle;
import org.yaml.snakeyaml.Yaml;

/// SnakeYAML reads every decimal as a `double`; the YAML resolver reads one that a double can't
/// hold exactly as a `BigDecimal`, so that it reads back what was written. That a `BigDecimal`
/// field reads back is in the `values` scenarios.
///
/// What only YAML reads differently for `@Polymorphic`; the rest is in `core.TestPolymorphic`.
///
/// The default instance reads a document from the parser's events (`YamlHandler.EventReader`)
/// instead of through SnakeYAML's composer and constructor. It has to give the same maps, lists,
/// keys, key order, value types and shared objects as [Yaml#loadAs], and leave what it doesn't
/// handle to it.
///
/// Numbers and booleans are built by hand for the default Yaml instance instead of through
/// SnakeYAML's representer, and its node tree goes to SnakeYAML's emitter without its serializer
/// (`YamlHandler.NodeEmitter`). The output has to be the same as a configured instance's, which
/// uses both.
@SuppressWarnings("unused")
class TestYaml {

    private static Map<String, Object> read(String text) {
        return YamlConfig.HANDLER.read(new StringReader(text), new Settings());
    }

    private static String outcome(Supplier<Object> read) {
        try {
            return describe(read.get());
        } catch (RuntimeException e) {
            return e.getClass().getName() + ": " + e.getMessage();
        }
    }

    /// The value with the type of each part, keys and their order included.
    private static String describe(Object value) {
        return describe(value, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    /// @param enclosing the lists and maps that hold the value, as SnakeYAML builds a list or map
    ///   that holds an alias of itself
    private static String describe(Object value, Set<Object> enclosing) {
        if (value == null) {
            return "null";
        }
        if ((value instanceof Map || value instanceof List) && !enclosing.add(value)) {
            return "<itself>";
        }
        return switch (value) {
            case Map<?, ?> map -> {
                String described = map.getClass().getSimpleName()
                        + map.entrySet().stream()
                                .map(entry -> describe(entry.getKey(), enclosing)
                                        + "="
                                        + describe(entry.getValue(), enclosing))
                                .collect(Collectors.joining(", ", "{", "}"));
                enclosing.remove(value);
                yield described;
            }
            case List<?> list -> {
                String described = list.getClass().getSimpleName()
                        + list.stream()
                                .map(element -> describe(element, enclosing))
                                .collect(Collectors.joining(", ", "[", "]"));
                enclosing.remove(value);
                yield described;
            }
            case byte[] bytes -> "byte[]" + Arrays.toString(bytes);
            default -> value.getClass().getSimpleName() + ":" + value;
        };
    }

    private static String dump(Settings settings) {
        return dump(new Scalars(), settings);
    }

    private static String dump(Object config, Settings settings) {
        return YamlConfig.getConfigResolver().dumpToString(config, settings);
    }

    /// A configured instance with the default options, which goes through the representer.
    private static Yaml representerInstance() {
        DumperOptions options = new DumperOptions();
        options.setProcessComments(true);
        options.setDefaultFlowStyle(FlowStyle.BLOCK);
        options.setIndent(2);
        options.setIndicatorIndent(2);
        options.setIndentWithIndicator(true);
        options.setSplitLines(false);
        return new Yaml(options);
    }

    // <editor-fold desc="Decimals">

    @Test
    void onlyDecimalsADoubleCantHoldAreBigDecimals() {
        DecimalSubject subject = new DecimalSubject();
        YamlConfig.getConfigResolver().loadFromString(subject, """
            values:
              plain: 2.5
              exact: 0.12345678901234567890
              underscored: 1_000.5
              exponent: 6.8523015e+5
              sexagesimal: 190:20:30.15
            """);
        // read as before
        Assertions.assertEquals(2.5, subject.values.get("plain"));
        Assertions.assertEquals(1000.5, subject.values.get("underscored"));
        Assertions.assertEquals(685230.15, subject.values.get("exponent"));
        // a YAML 1.1 form that BigDecimal doesn't read
        Assertions.assertEquals(685230.15, subject.values.get("sexagesimal"));
        // read as the double 0.12345678901234568 before
        Assertions.assertEquals(new BigDecimal("0.12345678901234567890"), subject.values.get("exact"));
    }

    // </editor-fold>

    // <editor-fold desc="Decimals: subjects">

    static class DecimalSubject {

        Map<String, Object> values = Map.of();
    }

    // </editor-fold>

    // <editor-fold desc="Dates">

    @Test
    void unquotedDatesAreRead() {
        // SnakeYAML reads them as a java.util.Date
        Dates config = new Dates();
        YamlConfig.getConfigResolver()
                .loadFromString(
                        config, "day: 2026-01-02\nlocal: 2026-01-02T03:04:05\noffset: 2026-01-02T03:04:05+02:00\n");
        Assertions.assertEquals(LocalDate.parse("2026-01-02"), config.day);
        Assertions.assertEquals(LocalDateTime.parse("2026-01-02T03:04:05"), config.local);
        // the same moment: the offset is lost
        Assertions.assertEquals(OffsetDateTime.parse("2026-01-02T01:04:05Z"), config.offset);
    }

    @Test
    void anUnquotedDateReadAsTextIsTheTextOfTheFile() {
        DateTexts config = new DateTexts();
        YamlConfig.getConfigResolver()
                .loadFromString(config, "day: 2026-01-02\ntexts:\n  2026-01-03: 2026-01-02 03:04:05 +2\n");
        Assertions.assertEquals("2026-01-02", config.day);
        Assertions.assertEquals(Map.of("2026-01-03", "2026-01-02 03:04:05 +2"), config.texts);
    }

    @Test
    void anUnquotedDateIsWrittenAsItsTextInJson() {
        AnyDates config = new AnyDates();
        YamlConfig.getConfigResolver().loadFromString(config, "values: {day: 2026-01-02, days: [2026-01-03]}\n");
        StringWriter json = new StringWriter();
        JsonConfig.getConfigResolver().dump(config, json);
        AnyDates read = new AnyDates();
        JsonConfig.getConfigResolver().loadFromString(read, json.toString());
        Assertions.assertEquals(Map.of("day", "2026-01-02", "days", List.of("2026-01-03")), read.values);
    }

    // </editor-fold>

    // <editor-fold desc="Dates: subjects">

    static class AnyDates {
        Map<String, Object> values = Map.of();
    }

    static class DateTexts {
        String day = "";
        Map<String, String> texts = Map.of();
    }

    static class Dates {
        LocalDate day = LocalDate.EPOCH;
        LocalDateTime local = LocalDateTime.MIN;
        OffsetDateTime offset = OffsetDateTime.MIN;
    }

    // </editor-fold>

    // <editor-fold desc="Discriminators">

    @Test
    void anUnquotedBooleanIsMatchedByItsText() {
        // YAML 1.1 reads an unquoted on as the boolean true
        String message = Assertions.assertThrows(
                        IllegalArgumentException.class,
                        () -> YamlConfig.getConfigResolver()
                                .loadFromString(new DiscriminatorSubject(), "value: {type: on}"))
                .getMessage();
        Assertions.assertTrue(message.contains("'true'"), message);
        Assertions.assertTrue(message.contains("quote it"), message);
    }

    // </editor-fold>

    // <editor-fold desc="Discriminators: subjects">

    interface Value {}

    static class DiscriminatorSubject {

        @Polymorphic({@Polymorphic.Subtype(name = "on", type = On.class)})
        Value value = new On();
    }

    static class On implements Value {}

    // </editor-fold>

    // <editor-fold desc="Event reader">

    @ParameterizedTest
    @ValueSource(
            strings = {
                "a: 1\nb: -2\nc: +3\nd: 0x1F\ne: 012\nf: 0b101\ng: 1_000\nh: 190:20:30\n",
                "big: 123456789012345678901234567890\nlong: 9223372036854775807\nmin: -2147483649\n",
                "a: 1.5\nb: -0.0\nc: 1.0e+3\nd: .inf\ne: -.Inf\nf: .NaN\ng: 1_000.5\nh: 190:20:30.15\n",
                "exact: 0.12345678901234567890\nshort: 3.11\n",
                "a: yes\nb: No\nc: on\nd: OFF\ne: true\nf: FALSE\ng: y\nh: n\n",
                "a: ~\nb: null\nc:\nd: Null\n",
                "a: '1'\nb: \"yes\"\nc: plain text\nd: |\n  line\n  two\ne: >\n  folded\n  text\n",
                "a: 2001-12-14t21:59:43.10-05:00\nb: 2002-12-14\n",
                "a:\n  b:\n    c: 1\n  d: [1, two, {e: 3}]\nf:\n  - x\n  - g: 1\n    h: [ ]\ni: {}\n",
                "1: a\n~: b\nyes: c\n2.5: d\n",
                "a: 1\nb: 2\na: 3\n",
                "---\na: 1\n...\n",
                "%YAML 1.1\n---\na: 1\n",
                "# comment\na: 1 # trailing\n",
                "a: \"\\u00e9 \\t escaped\"\nb: 'it''s'\n",
                // &, * and ! in text are not anchors, aliases or tags
                """
                msg: '&aHello & bye!'
                plain: people & mobs
                star: 5 * 3
                bang: Welcome!
                # a comment with & and *
                list: ['*bold*', "&c!"]
                """,
                // anchors and aliases
                "a: &x 1\nb: *x\n",
                "a: &x [1, 2]\nb: *x\nc: &x 3\nd: *x\n",
                "a: &x {b: &x 1}\nc: *x\n",
                "&k key: 1\n*k : 2\n",
                "&r\na: 1\n",
                // merge keys
                "base: &b {x: 1, y: 2}\nderived:\n  <<: *b\n  y: 3\n  z: 4\n",
                "a: &a {x: 1, y: 1}\nb: &b {y: 2, z: 2}\nc:\n  z: 0\n  <<: [*a, *b]\n  x: 9\n",
                "a: &a {x: 1}\nc:\n  x: 0\n  <<: *a\n  x: 2\n",
                "a: &a {x: 1}\nc:\n  <<: *a\n  <<: *a\n  y: 1\n",
                "a: &a {x: 1}\nb: &b\n  <<: *a\n  y: 2\nc:\n  <<: *b\n  z: 3\n",
                "'<<': 1\n",
                // standard tags
                """
                a: !!str 1
                b: !!int '7'
                c: !!binary aGk=
                d: !!float 1
                e: ! 12
                f: !!null ''
                g: !!bool yes
                h: !!timestamp 2002-12-14
                """,
                "a: ! [1]\nb: ! {c: 1}\n",
            })
    void readsAsSnakeYaml(String text) {
        Map<String, Object> events = YamlConfig.HANDLER.readEvents(text);
        Assertions.assertNotNull(events, "left to SnakeYAML");
        Assertions.assertEquals(describe(YamlConfig.HANDLER.readWithSnakeYaml(text)), describe(events), text);
        Assertions.assertEquals(describe(events), outcome(() -> read(text)));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "a: !!set {x, y}\n",
                "a: !!omap [x: 1]\n",
                "a: !foo bar\n",
                "a: !<tag:example.com,2000:x> 1\n",
                "a: &x [*x]\n",
                "a: *x\n",
                "x: &m <<\n",
                "a: <<\n",
                "a: &a [1]\nb:\n  <<: *a\n",
                "a: &a 1\nb:\n  <<: *a\n",
                "a: {x: 1}\nb:\n  <<: [{x: 2}]\n",
                "? [a, b]\n: c\n",
                "? {a: 1}\n: c\n",
                "",
                "~\n",
                "a: 1\n---\nb: 2\n",
                "a: [1, 2\n",
                "a: b: c\n",
                "<<: {a: 1}\n",
            })
    void leavesTheRestToSnakeYaml(String text) {
        Assertions.assertNull(YamlConfig.HANDLER.readEvents(text), text);
        Assertions.assertEquals(outcome(() -> YamlConfig.HANDLER.readWithSnakeYaml(text)), outcome(() -> read(text)));
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 1\n- 2\n", "hello\n"})
    void aDocumentWithoutOptionsSaysSo(String text) {
        // SnakeYAML's error is about a LinkedHashMap that can't be constructed
        String message = Assertions.assertThrows(IllegalArgumentException.class, () -> read(text))
                .getMessage();
        Assertions.assertTrue(message.contains("expected options (key: value), got "), message);
    }

    @ParameterizedTest
    @ValueSource(strings = {"- 1\n", "hello\n"})
    void aDocumentWithoutOptionsSaysSoWithAConfiguredInstanceToo(String text) {
        // SnakeYAML reads a list as an empty map, so the file was taken for an empty one
        Settings settings = new Settings().put(YamlConfig.YAML_INSTANCE, new Yaml());
        Assertions.assertThrows(
                NoOptionsException.class, () -> YamlConfig.HANDLER.read(new StringReader(text), settings));
        Assertions.assertEquals(Map.of(), YamlConfig.HANDLER.read(new StringReader("--- ~\n"), settings));
    }

    /// SnakeYAML rejects a document nested deeper than `LoaderOptions#getNestingDepthLimit()`.
    @ParameterizedTest
    @ValueSource(ints = {48, 49, 50, 51, 60})
    void deepNestingFailsAsInSnakeYaml(int depth) {
        String text = "a: " + "[".repeat(depth) + "]".repeat(depth) + "\n";
        String expected = outcome(() -> YamlConfig.HANDLER.readWithSnakeYaml(text));
        Assertions.assertEquals(expected, outcome(() -> read(text)));
    }

    /// SnakeYAML rejects more aliases of lists and maps than
    /// `LoaderOptions#getMaxAliasesForCollections()`.
    @ParameterizedTest
    @ValueSource(ints = {50, 51})
    void collectionAliasesAreLimitedAsInSnakeYaml(int aliases) {
        StringBuilder text = new StringBuilder("a: &a [1]\n");
        for (int i = 0; i < aliases; i++) {
            text.append('b').append(i).append(": *a\n");
        }
        String yaml = text.toString();
        Assertions.assertEquals(aliases <= 50, YamlConfig.HANDLER.readEvents(yaml) != null);
        Assertions.assertEquals(outcome(() -> YamlConfig.HANDLER.readWithSnakeYaml(yaml)), outcome(() -> read(yaml)));
    }

    @Test
    void anAliasIsTheSameObject() {
        String text = "a: &x [1]\nb: *x\nc: &t 2001-12-14\nd: *t\n";
        for (Map<String, Object> values : List.of(YamlConfig.HANDLER.readWithSnakeYaml(text), read(text))) {
            Assertions.assertSame(values.get("a"), values.get("b"));
            Assertions.assertSame(values.get("c"), values.get("d"));
        }
    }

    // </editor-fold>

    // <editor-fold desc="Keys">

    @Test
    void keysWithLineBreaksAreQuoted() {
        // a line break after a colon was written as a plain key over several lines, which failed to load
        Map<String, String> breaks =
                Map.of("\n", "\\n", "\r", "\\r", "\u0085", "\\N", "\u2028", "\\L", "\u2029", "\\P");
        breaks.forEach((lineBreak, escaped) -> {
            Keys config = new Keys();
            config.values = Map.of("a:" + lineBreak + "b", 1);
            String written = YamlConfig.getConfigResolver().dumpToString(config);
            Assertions.assertTrue(written.contains("\"a:" + escaped + "b\""), written);

            Keys read = new Keys();
            YamlConfig.getConfigResolver().loadFromString(read, written);
            Assertions.assertEquals(config.values, read.values);
        });
    }

    // </editor-fold>

    // <editor-fold desc="Keys: subjects">

    static class Keys {

        Map<String, Integer> values = Map.of();
    }

    // </editor-fold>

    // <editor-fold desc="Scalars">

    @Test
    void scalarsMatchSnakeYamlsRepresenter() {
        String fast = dump(new Settings());
        String represented = dump(new Settings().put(YamlConfig.YAML_INSTANCE, representerInstance()));
        Assertions.assertEquals(represented, fast);
    }

    /// Plain text that reads as another type is quoted, and a decimal whose text reads as an integer
    /// gets its tag, as SnakeYAML's serializer decides from the text.
    @Test
    void ambiguousTextMatchesSnakeYamlsSerializer() {
        String fast = dump(new Ambiguous(), new Settings());
        String serialized = dump(new Ambiguous(), new Settings().put(YamlConfig.YAML_INSTANCE, representerInstance()));
        Assertions.assertEquals(serialized, fast);
        Assertions.assertTrue(fast.contains("wholeDecimal: !!float '10'\n"), fast);
        Assertions.assertTrue(fast.contains("  'yes': 'on'\n"), fast);
        Assertions.assertTrue(fast.contains("  '123': plain\n"), fast);
    }

    // </editor-fold>

    // <editor-fold desc="Scalars: subjects">

    static class Scalars {

        public int integer = -42;
        public long longValue = Long.MAX_VALUE;
        public short shortValue = 7;
        public byte byteValue = -1;
        public BigInteger bigInteger = new BigInteger("123456789012345678901234567890");
        public double decimal = 2.5;
        public double exponent = 1e300;
        public float single = 3.11f;
        public BigDecimal bigDecimal = new BigDecimal("0.12345678901234567890");
        public double notANumber = Double.NaN;
        public double positiveInfinity = Double.POSITIVE_INFINITY;
        public double negativeInfinity = Double.NEGATIVE_INFINITY;
        public float floatNotANumber = Float.NaN;
        public float floatInfinity = Float.POSITIVE_INFINITY;
        public boolean yes = true;
        public boolean no = false;
        public int[] numbers = {1, -2, 3};
        public List<Double> doubles = List.of(0.5, Double.NaN);
        public List<Boolean> booleans = List.of(true, false);
        public List<Double> decimals = List.of(-0.0, -1.0E-5, 1.0E21, Double.MIN_VALUE, 123456.789);
        public List<Float> floats = List.of(1.0E10f, -3.4028235E38f);
        public List<BigDecimal> bigDecimals =
                List.of(new BigDecimal("1E+3"), new BigDecimal("-7"), new BigDecimal("1.50"));
    }

    enum Word {
        on,
        plain,
        NULL
    }

    static class Ambiguous {

        @Comment("a comment")
        @Comment("over two lines\nand a line break")
        public BigDecimal wholeDecimal = new BigDecimal("10");

        public BigDecimal exponentDecimal = new BigDecimal("1E+3");
        public Word word = Word.NULL;

        @Multiline('|')
        public String block = "first\nsecond";

        // Object: the default serializer writes the enum values of a Map<String, Word> as text
        public Map<String, Object> words = words();
        public Map<String, Object> keys = keys();
        public List<Word> wordList = List.of(Word.on, Word.NULL, Word.plain);
        public List<Object> withNull = Arrays.asList("a", null, 1);

        private static Map<String, Object> words() {
            Map<String, Object> words = new LinkedHashMap<>();
            words.put("yes", Word.on);
            words.put("123", Word.plain);
            words.put("plain", Word.plain);
            return words;
        }

        private static Map<String, Object> keys() {
            Map<String, Object> keys = new LinkedHashMap<>();
            keys.put("null", "~");
            keys.put("~", 1.5);
            keys.put("", "empty");
            keys.put("a: b", List.of(Map.of("1.5", true)));
            // around the longest key written on one line (128 characters, counting the tag's 5)
            for (int length = 121; length <= 129; length++) {
                keys.put("k".repeat(length), length);
            }
            return keys;
        }
    }

    // </editor-fold>
}
