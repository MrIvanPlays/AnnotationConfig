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

package com.mrivanplays.annotationconfig.scenarios.roundtrip;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Format.Feature;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.IntStream;
import net.jqwik.api.Arbitraries;
import net.jqwik.api.Arbitrary;
import net.jqwik.api.Assume;
import net.jqwik.api.Combinators;
import net.jqwik.api.ForAll;
import net.jqwik.api.Property;
import net.jqwik.api.Provide;
import net.jqwik.api.Tuple;
import org.junit.jupiter.api.Assertions;

/// Round trips with generated values, in every format that can hold them: a value dumped and loaded
/// back into a new config is equal to it, and dumping that config again writes the same text.
///
/// These are jqwik properties, not a `@ParameterizedClass`: the format is one of the generated
/// values (`@ForAll`), and the providers below pick the formats a property needs. A failure prints
/// the format, the smallest failing value and the seed; jqwik reruns a failed seed first. The
/// values favour what writers get wrong: words YAML 1.1 reads as other types, comment and key
/// characters, escapes, control characters, characters beyond the BMP, the extremes of each number
/// type, NaN, the infinities and `-0.0`. What a format can't hold by design is left out with
/// [Assume], each with the reason.
class TestRoundTrip {

    /// Text that writers have to quote or escape.
    private static final List<String> TRICKY_TEXT = List.of(
            "",
            " ",
            "  ",
            "yes",
            "No",
            "ON",
            "off",
            "y",
            "n",
            "true",
            "False",
            "null",
            "Null",
            "~",
            "NaN",
            ".nan",
            "Infinity",
            "-.inf",
            "0",
            "01",
            "-0",
            "0x1F",
            "0o17",
            "1e3",
            "+1",
            "1_000",
            "1.5",
            ".5",
            "5.",
            "2026-12-06",
            "2026-12-06T10:15:30Z",
            "12:30:00",
            "1:30",
            "#",
            " #",
            "a #b",
            "//",
            "/*",
            ":",
            ": ",
            "a: b",
            "-",
            "- a",
            "?",
            "!",
            "&a",
            "*a",
            "|",
            ">",
            "%",
            "@",
            "`",
            "{",
            "}",
            "[",
            "]",
            "'",
            "\"",
            "''",
            "\\",
            "\\n",
            "=",
            "a = b",
            "\t",
            "\n",
            "\r",
            "\r\n");

    /// Characters that writers have to escape or that readers treat specially: NUL, BEL, ESC, DEL,
    /// NEL (a YAML 1.1 line break), no-break space, the line and paragraph separators, the byte order
    /// mark, Cyrillic and an emoji beyond the BMP. Code points, as the sources are ASCII.
    private static final List<String> TRICKY_CHARACTERS = IntStream.of(
                    0x0, 0x7, 0x1b, 0x7f, 0x85, 0xa0, 0x2028, 0x2029, 0xfeff, 0x434, 0x1f600)
            .mapToObj(Character::toString)
            .toList();

    // <editor-fold desc="Scalars">

    @Property
    void textIsReadBack(@ForAll Format format, @ForAll("text") String value) {
        assumeNoComma(format, value);
        assertRoundTrip(format, value, Text::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void charactersAreReadBack(@ForAll Format format, @ForAll("characters") char value) {
        assumeNoComma(format, String.valueOf(value));
        assertRoundTrip(format, value, CharValue::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void intsAreReadBack(@ForAll Format format, @ForAll int value) {
        assertRoundTrip(format, value, IntValue::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void longsAreReadBack(@ForAll Format format, @ForAll long value) {
        assertRoundTrip(format, value, LongValue::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void bigIntegersAreReadBack(@ForAll Format format, @ForAll("bigIntegers") BigInteger value) {
        assertRoundTrip(format, value, BigInt::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void doublesAreReadBack(@ForAll Format format, @ForAll("doubles") double value) {
        assumeFinite(format, Double.isFinite(value));
        assumeNoNegativeZero(format, value);
        assertRoundTrip(format, value, DoubleValue::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void floatsAreReadBack(@ForAll Format format, @ForAll("floats") float value) {
        assumeFinite(format, Float.isFinite(value));
        assumeNoNegativeZero(format, value);
        assertRoundTrip(format, value, FloatValue::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void bigDecimalsAreReadBack(@ForAll Format format, @ForAll("bigDecimals") BigDecimal value) {
        // the value, not the scale: parsers read 1.50 as 1.5, so the text of a second dump differs
        assertRoundTrip(
                format,
                value,
                Decimal::new,
                (config, v) -> config.value = v,
                c -> c.value,
                (a, b) -> b != null && a.compareTo(b) == 0,
                false);
    }

    // </editor-fold>

    // <editor-fold desc="Collections">

    @Property
    void textListsAreReadBack(@ForAll Format format, @ForAll("textLists") List<String> value) {
        assumeListOfText(format, value);
        assertRoundTrip(format, value, TextList::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void textSetsAreReadBack(@ForAll Format format, @ForAll("textSets") Set<String> value) {
        assumeListOfText(format, value);
        assertRoundTrip(format, value, TextSet::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void longListsAreReadBack(@ForAll Format format, @ForAll List<Long> value) {
        assertRoundTrip(format, value, LongList::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void intArraysAreReadBack(@ForAll Format format, @ForAll int[] value) {
        assertRoundTrip(
                format, value, IntArray::new, (config, v) -> config.value = v, c -> c.value, Arrays::equals, true);
    }

    @Property
    void textListsWithNullsAreReadBack(
            @ForAll("withNulls") Format format, @ForAll("textListsWithNulls") List<String> value) {
        assertRoundTrip(format, value, TextList::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void nestedListsAreReadBack(@ForAll("withSections") Format format, @ForAll List<List<Integer>> value) {
        assertRoundTrip(format, value, NestedList::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void mapsAreReadBack(@ForAll("withSections") Format format, @ForAll("maps") Map<String, String> value) {
        assumeNoNextLineInKeys(format, value);
        assertRoundTrip(format, value, TextMap::new, (config, v) -> config.value = v, c -> c.value);
    }

    // </editor-fold>

    // <editor-fold desc="Objects">

    @Property
    void recordsAreReadBack(@ForAll("withSections") Format format, @ForAll("entries") List<Entry> value) {
        assertRoundTrip(format, value, Entries::new, (config, v) -> config.value = v, c -> c.value);
    }

    @Property
    void objectsAreReadBack(@ForAll("withSections") Format format, @ForAll("items") Item value) {
        assumeFinite(format, Double.isFinite(value.weight));
        assumeNoNegativeZero(format, value.weight);
        assertRoundTrip(format, value, Items::new, (config, v) -> config.value = v, c -> c.value);
    }

    // </editor-fold>

    // <editor-fold desc="Format limits">

    /// `.properties` splits every value with a comma into a list when reading (kept on purpose).
    private static void assumeNoComma(Format format, String value) {
        Assume.that(format != Format.PROPERTIES || value.indexOf(',') < 0);
    }

    /// JSON has no NaN and infinities.
    private static void assumeFinite(Format format, boolean finite) {
        Assume.that(finite || format.has(Feature.SPECIAL_FLOATS));
    }

    /// `.properties` joins elements with `, `, splits them at commas and trims them, and reads an
    /// empty value as no elements (all on purpose): its elements hold no comma, start and end with no
    /// whitespace or control character, and a list of one empty element is no list.
    private static void assumeListOfText(Format format, Collection<String> value) {
        if (format == Format.PROPERTIES) {
            Assume.that(value.stream().noneMatch(s -> s.indexOf(',') >= 0));
            Assume.that(value.stream().allMatch(s -> s.trim().equals(s)));
            Assume.that(!value.equals(List.of("")) && !value.equals(Set.of("")));
        }
    }

    /// JSON, JSON5 and TOML read `-0.0` as `0.0`: their parsers read decimals as `BigDecimal`, which
    /// has no negative zero. Not a bug: zero is neither positive nor negative.
    private static void assumeNoNegativeZero(Format format, double value) {
        boolean negativeZero = value == 0 && Double.doubleToRawLongBits(value) != 0;
        Assume.that(!negativeZero || format == Format.YAML || format == Format.PROPERTIES);
    }

    /// SnakeYAML reads NEL (U+0085, a YAML 1.1 line break) in a map key back as a space (written
    /// single-quoted) or `\n` (as plain SnakeYAML writes it, a block scalar). Left to SnakeYAML: a
    /// workaround in the writer isn't wanted.
    private static void assumeNoNextLineInKeys(Format format, Map<String, String> value) {
        Assume.that(format != Format.YAML || value.keySet().stream().noneMatch(k -> k.indexOf(0x85) >= 0));
    }

    // </editor-fold>

    // <editor-fold desc="Checks">

    private static <T, C> void assertRoundTrip(
            Format format, T value, Supplier<C> config, Setter<C, T> set, Function<C, T> get) {
        assertRoundTrip(format, value, config, set, get, Objects::equals, true);
    }

    /// Dumps a config holding `value` and loads the text into a new config, whose value must be
    /// `equal` to it; with `sameText`, dumping that config again must write the same text.
    private static <T, C> void assertRoundTrip(
            Format format,
            T value,
            Supplier<C> config,
            Setter<C, T> set,
            Function<C, T> get,
            BiPredicate<T, T> equal,
            boolean sameText) {
        ConfigResolver resolver = format.resolver();
        C written = config.get();
        set.set(written, value);
        String text = resolver.dumpToString(written);
        C read = config.get();
        resolver.loadFromString(read, text);
        T readValue = get.apply(read);
        Assertions.assertTrue(
                equal.test(value, readValue),
                () -> format + ": " + show(value) + " was read back as " + show(readValue) + " from:\n" + text);
        if (sameText) {
            Assertions.assertEquals(text, resolver.dumpToString(read), () -> format + ": dumped again");
        }
    }

    /// `value` with every character that isn't printable ASCII escaped, for messages.
    private static String show(Object value) {
        String text = value instanceof int[] array
                ? Arrays.toString(array)
                : value instanceof String s ? '"' + s + '"' : String.valueOf(value);
        StringBuilder shown = new StringBuilder();
        text.chars().forEach(c -> {
            if (c >= 0x20 && c < 0x7f) {
                shown.append((char) c);
            } else {
                shown.append(String.format("\\u%04x", c));
            }
        });
        return shown.toString();
    }

    @FunctionalInterface
    private interface Setter<C, T> {
        void set(C config, T value);
    }

    // </editor-fold>

    // <editor-fold desc="Generated values">

    @Provide
    Arbitrary<Format> withSections() {
        return Arbitraries.of(Format.withSections().toList());
    }

    @Provide
    Arbitrary<Format> withNulls() {
        return Arbitraries.of(Format.withNulls().toList());
    }

    /// Text of tricky words, ASCII, other characters of the BMP and characters beyond it, joined.
    @Provide
    static Arbitrary<String> text() {
        Arbitrary<String> fragment = Arbitraries.frequencyOf(
                Tuple.of(4, Arbitraries.of(TRICKY_TEXT)),
                Tuple.of(2, Arbitraries.of(TRICKY_CHARACTERS)),
                Tuple.of(4, Arbitraries.strings().ascii().ofMaxLength(6)),
                Tuple.of(1, characters().map(String::valueOf)),
                Tuple.of(
                        1,
                        Arbitraries.integers()
                                .between(Character.MIN_SUPPLEMENTARY_CODE_POINT, Character.MAX_CODE_POINT)
                                .map(Character::toString)));
        return fragment.list().ofMaxSize(4).map(parts -> String.join("", parts));
    }

    /// Every character but surrogates, which are no text on their own.
    @Provide
    static Arbitrary<Character> characters() {
        return Arbitraries.chars()
                .range((char) 0, (char) (Character.MIN_SURROGATE - 1))
                .range((char) (Character.MAX_SURROGATE + 1), (char) 0xffff);
    }

    @Provide
    Arbitrary<BigInteger> bigIntegers() {
        BigInteger bound = BigInteger.TWO.pow(200);
        return Arbitraries.bigIntegers().between(bound.negate(), bound);
    }

    /// Every bit pattern (subnormals, NaN, the infinities, `-0.0`) and decimals.
    @Provide
    Arbitrary<Double> doubles() {
        return Arbitraries.oneOf(
                Arbitraries.longs().map(Double::longBitsToDouble),
                Arbitraries.doubles(),
                Arbitraries.of(-0.0, Double.MIN_VALUE, Double.MAX_VALUE, 0.1, 1e7));
    }

    /// Every bit pattern (subnormals, NaN, the infinities, `-0.0`) and decimals.
    @Provide
    Arbitrary<Float> floats() {
        return Arbitraries.oneOf(
                Arbitraries.integers().map(Float::intBitsToFloat),
                Arbitraries.floats(),
                Arbitraries.of(-0.0f, Float.MIN_VALUE, Float.MAX_VALUE, 0.1f, 3.11f));
    }

    /// Up to 40 digits with a scale from -20 to 40, also negative (`1E+5`).
    @Provide
    Arbitrary<BigDecimal> bigDecimals() {
        BigInteger bound = BigInteger.TEN.pow(40);
        return Combinators.combine(
                        Arbitraries.bigIntegers().between(bound.negate(), bound),
                        Arbitraries.integers().between(-20, 40))
                .as(BigDecimal::new);
    }

    @Provide
    Arbitrary<List<String>> textLists() {
        return text().list().ofMaxSize(5);
    }

    @Provide
    Arbitrary<Set<String>> textSets() {
        return text().set().ofMaxSize(5).map(LinkedHashSet::new);
    }

    @Provide
    Arbitrary<List<String>> textListsWithNulls() {
        return text().injectNull(0.3).list().ofMaxSize(5).map(ArrayList::new);
    }

    @Provide
    Arbitrary<Map<String, String>> maps() {
        return Arbitraries.maps(text(), text()).ofMaxSize(5).map(LinkedHashMap::new);
    }

    @Provide
    Arbitrary<List<Entry>> entries() {
        return Combinators.combine(text(), Arbitraries.longs(), textLists())
                .as(Entry::new)
                .list()
                .ofMaxSize(4);
    }

    @Provide
    Arbitrary<Item> items() {
        return Combinators.combine(text(), Arbitraries.integers(), doubles()).as((name, count, weight) -> {
            Item item = new Item();
            item.name = name;
            item.count = count;
            item.weight = weight;
            return item;
        });
    }

    // </editor-fold>

    // <editor-fold desc="Subjects">

    static class Text {
        String value = "default";
    }

    static class CharValue {
        char value = 'd';
    }

    static class IntValue {
        int value = 7;
    }

    static class LongValue {
        long value = 7;
    }

    static class BigInt {
        BigInteger value = BigInteger.ONE;
    }

    static class DoubleValue {
        double value = 7.5;
    }

    static class FloatValue {
        float value = 7.5f;
    }

    static class Decimal {
        BigDecimal value = BigDecimal.ONE;
    }

    static class TextList {
        List<String> value = List.of("default");
    }

    static class TextSet {
        Set<String> value = Set.of("default");
    }

    static class LongList {
        List<Long> value = List.of(7L);
    }

    static class IntArray {
        int[] value = {7};
    }

    static class NestedList {
        List<List<Integer>> value = List.of(List.of(7));
    }

    static class TextMap {
        Map<String, String> value = Map.of("default", "default");
    }

    record Entry(String name, long amount, List<String> tags) {}

    static class Entries {
        List<Entry> value = List.of(new Entry("default", 7, List.of()));
    }

    /// A custom data type.
    static class Item {
        String name = "default";
        int count = 7;
        double weight = 7.5;

        @Override
        public boolean equals(Object other) {
            return other instanceof Item item
                    && this.name.equals(item.name)
                    && this.count == item.count
                    && Double.compare(this.weight, item.weight) == 0;
        }

        @Override
        public int hashCode() {
            return Objects.hash(this.name, this.count, this.weight);
        }

        @Override
        public String toString() {
            return "Item[name=" + this.name + ", count=" + this.count + ", weight=" + this.weight + "]";
        }
    }

    static class Items {
        Item value = new Item();
    }

    // </editor-fold>
}
