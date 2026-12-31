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

import static com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption.USE_DEFAULT_VALUE;

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.IOException;
import java.io.StringReader;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// The `.properties` format: lists in brackets, and keys and values escaped so that
/// java.util.Properties reads back exactly what was written.
@SuppressWarnings("unused")
class TestProperties {

    private final ConfigResolver resolver = PropertyConfig.getConfigResolver();

    private void assertTextReadBack(String text, String expected) {
        String written = resolver.dumpToString(new WithText(text));
        Assertions.assertEquals(expected, written);
        WithText read = new WithText("x");
        resolver.loadFromString(read, written);
        Assertions.assertEquals(text, read.text);
    }

    private static String dump() {
        return PropertyConfig.getConfigResolver().dumpToString(new Subject());
    }

    @Test
    void aBackslashThatIsNoEscapeIsExplained() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> resolver.loadFromString(new WithText("x"), "text=C:\\users\n"));
        Assertions.assertTrue(e.getMessage().startsWith("Could not read the configuration: "), e.getMessage());
        Assertions.assertTrue(e.getMessage().contains("write \\\\ for a backslash"), e.getMessage());
    }

    @Test
    void aRepeatedKeyIsRejectedWhenSet() {
        String text = "text=a\ntext=b\n";
        WithText read = new WithText("x");
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class,
                () -> resolver.loadFromString(
                        read, text, new Settings().put(PropertyConfig.REJECT_DUPLICATE_KEYS, true)));
        Assertions.assertEquals("Could not read the configuration: Duplicate key 'text'", e.getMessage());
        Assertions.assertEquals("x", read.text);
        resolver.loadFromString(read, text);
        Assertions.assertEquals("b", read.text);
    }

    @Test
    void spacesAtTheEndOfALineAreNoPartOfAValueThatIsNoText() {
        Spaced read = new Spaced();
        resolver.loadFromString(read, "on=true \nport=80 \nunit=days \nday=2026-01-02 \ntext=a \n");
        Assertions.assertTrue(read.on);
        Assertions.assertEquals(80, read.port);
        Assertions.assertEquals(TimeUnit.DAYS, read.unit);
        Assertions.assertEquals(LocalDate.of(2026, 1, 2), read.day);
        Assertions.assertEquals("a ", read.text);
        // no value, as an empty number is
        resolver.loadFromString(
                read, "unit=\nday=\n", new Settings().put(ACDefaultSettings.NULL_READ_HANDLER, USE_DEFAULT_VALUE));
        Assertions.assertEquals(TimeUnit.DAYS, read.unit);
        Assertions.assertEquals(LocalDate.of(2026, 1, 2), read.day);
    }

    static class Spaced {
        boolean on;
        int port;
        TimeUnit unit = TimeUnit.HOURS;
        LocalDate day = LocalDate.EPOCH;
        String text = "";
    }

    // <editor-fold desc="Lists">

    @Test
    void aListIsWrittenAndReadInBrackets() {
        String written = resolver.dumpToString(new WithList(List.of("a", "b")));
        Assertions.assertEquals("allowed-users=[a, b]\n", written);
        WithList read = new WithList();
        resolver.loadFromString(read, written);
        Assertions.assertEquals(List.of("a", "b"), read.users);
    }

    @Test
    void aValueWithoutBracketsIsOneElement() {
        // 3.1.x wrote lists without brackets and split every value at its commas; since 3.2.0 only
        // a value in brackets is a list
        WithList read = new WithList();
        resolver.loadFromString(read, "allowed-users=a, b\n");
        Assertions.assertEquals(List.of("a, b"), read.users);
    }

    @Test
    void elementsAreEscaped() {
        // a comma, a closing bracket, a backslash and whitespace at either end are kept; until 3.2.0
        // an element with a comma was read as two, and elements were trimmed
        List<String> users = List.of("a,b", "c]", "back\\slash", " padded ", "", "x");
        String written = resolver.dumpToString(new WithList(users));
        // a backslash in the file is written as two, as .properties itself escapes it
        Assertions.assertEquals("allowed-users=[a\\\\,b, c\\\\], back\\\\\\\\slash, \\\\ padded\\\\ , , x]\n", written);
        WithList read = new WithList();
        resolver.loadFromString(read, written);
        Assertions.assertEquals(users, read.users);
    }

    @Test
    void whitespaceAroundElementsIsIgnored() {
        WithList read = new WithList();
        resolver.loadFromString(read, "allowed-users=[ a ,b,  c d  ]  \n");
        Assertions.assertEquals(List.of("a", "b", "c d"), read.users);
        resolver.loadFromString(read, "allowed-users=[ ]\n");
        Assertions.assertEquals(List.of(), read.users);
    }

    @Test
    void textWithACommaIsReadBack() {
        // it was read as a list, which a text field got as "[Ljava.lang.Object;@..."
        String written = resolver.dumpToString(new WithText("Hello, world"));
        Assertions.assertEquals("text=Hello, world\n", written);
        WithText read = new WithText("x");
        resolver.loadFromString(read, written);
        Assertions.assertEquals("Hello, world", read.text);
    }

    @Test
    void textThatStartsWithABracketIsEscaped() {
        assertTextReadBack("[not a list]", "text=\\\\[not a list]\n");
        // backslashes before the bracket get one more, which reading drops
        assertTextReadBack("\\[x]", "text=\\\\\\\\[x]\n");
        // other backslashes are left as they are
        assertTextReadBack("\\x[]", "text=\\\\x[]\n");
    }

    @Test
    void aListReadIntoTextIsItsText() {
        // as a file written by 3.1.x can hold text in brackets
        WithText read = new WithText("x");
        resolver.loadFromString(read, "text=[a, b]\n");
        Assertions.assertEquals("[a, b]", read.text);
    }

    @Test
    void anEmptyValueIsNoElements() {
        // as an empty list, set or array is written, and as every format reads ''; here also into arrays
        // of primitives and enums
        EmptyValues read = new EmptyValues();
        resolver.loadFromString(read, "ports=\nunits=\nunitArray=\nnumbers=\n");
        Assertions.assertEquals(List.of(), read.ports);
        Assertions.assertEquals(Set.of(), read.units);
        Assertions.assertArrayEquals(new TimeUnit[0], read.unitArray);
        Assertions.assertArrayEquals(new int[0], read.numbers);
    }

    @Test
    void anEmptyValueIsStillAnEmptyString() {
        EmptyStrings read = new EmptyStrings();
        resolver.loadFromString(read, "text=\nany=\n");
        Assertions.assertEquals("", read.text);
        Assertions.assertEquals("", read.any);
    }

    @Test
    void aNestedListFailsToDump() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> resolver.dumpToString(new WithNestedList()));
        Assertions.assertEquals("'groups': .properties does not support nested arrays, maps or lists", e.getMessage());
    }

    @Test
    void aNullElementFailsToDump() {
        // it was written as the text "null", which read back as the string "null"
        Assertions.assertEquals(
                "'allowed-users': .properties does not support null elements",
                Assertions.assertThrows(
                                IllegalArgumentException.class,
                                () -> resolver.dumpToString(new WithList(Arrays.asList("a", null))))
                        .getMessage());
        Assertions.assertEquals(
                "'names': .properties does not support null elements",
                Assertions.assertThrows(
                                IllegalArgumentException.class, () -> resolver.dumpToString(new WithNullArrayElement()))
                        .getMessage());
    }

    @Test
    void anEmptyMapIsLeftOut() {
        // .properties has no maps: an empty one is left out as before, other formats write it
        Assertions.assertEquals("count=1\n", resolver.dumpToString(new WithEmptyMap()));
    }

    @Test
    void aTypeWithOnlyAnEmptyMapIsLeftOut() {
        Assertions.assertEquals("count=1\n", resolver.dumpToString(new WithNestedEmptyMap()));
    }

    // </editor-fold>

    // <editor-fold desc="Lists: subjects">

    static class WithList {

        @Key("allowed-users")
        List<String> users;

        WithList() {
            this(List.of("x"));
        }

        WithList(List<String> users) {
            this.users = users;
        }
    }

    static class WithText {

        String text;

        WithText(String text) {
            this.text = text;
        }
    }

    static class EmptyValues {

        List<Integer> ports = List.of(1);
        Set<TimeUnit> units = EnumSet.of(TimeUnit.SECONDS);
        TimeUnit[] unitArray = {TimeUnit.SECONDS};
        int[] numbers = {1};
    }

    static class EmptyStrings {

        String text = "x";
        Object any = "x";
    }

    static class WithNestedList {

        List<List<Integer>> groups = List.of(List.of(1, 2), List.of(3));
    }

    static class WithNullArrayElement {

        String[] names = {"a", null};
    }

    record Counts(Map<String, Integer> counts) {}

    static class WithNestedEmptyMap {

        int count = 1;
        Counts counts = new Counts(Map.of());
    }

    static class WithEmptyMap {

        Map<String, Integer> map = Map.of();
        int count = 1;
    }

    // </editor-fold>

    // <editor-fold desc="Escaping">

    @Test
    void escapedOutput() {
        // the properties resolver writes the fields in reverse order
        String expected = String.join(
                "\n",
                "multiline=a\\n\\",
                "b",
                "",
                "newline=line1\\nline2",
                "",
                "control=bell\\u0007",
                "",
                "tab=a\\tb",
                "",
                "unicode=caf\\u00E9 \\u2603",
                "",
                "backslash=C:\\\\dir",
                "",
                "leading=\\ \\ indented",
                "",
                "sep\\=\\:\\#\\!=b",
                "",
                "spaced\\ key=a",
                "",
                "# first line",
                "# second line",
                "plain=nothing to escape = : # !",
                "");
        Assertions.assertEquals(expected, dump());
    }

    @Test
    void javaPropertiesReadsTheValuesBack() throws IOException {
        Properties properties = new Properties();
        properties.load(new StringReader(dump()));
        Subject expected = new Subject();
        Assertions.assertEquals(expected.plain, properties.getProperty("plain"));
        Assertions.assertEquals(expected.spacedKey, properties.getProperty("spaced key"));
        Assertions.assertEquals(expected.separators, properties.getProperty("sep=:#!"));
        Assertions.assertEquals(expected.leading, properties.getProperty("leading"));
        Assertions.assertEquals(expected.backslash, properties.getProperty("backslash"));
        Assertions.assertEquals(expected.unicode, properties.getProperty("unicode"));
        Assertions.assertEquals(expected.tab, properties.getProperty("tab"));
        Assertions.assertEquals(expected.control, properties.getProperty("control"));
        Assertions.assertEquals(expected.newline, properties.getProperty("newline"));
        Assertions.assertEquals(expected.multiline, properties.getProperty("multiline"));
    }

    // </editor-fold>

    // <editor-fold desc="Escaping: subjects">

    static class Subject {

        @Comment("first line\nsecond line")
        public String plain = "nothing to escape = : # !";

        @Key("spaced key")
        public String spacedKey = "a";

        @Key("sep=:#!")
        public String separators = "b";

        public String leading = "  indented";
        public String backslash = "C:\\dir";
        public String unicode = "café ☃";
        public String tab = "a\tb";
        public String control = "bell\u0007";
        public String newline = "line1\nline2";

        @Multiline
        public String multiline = "a\nb";
    }

    // </editor-fold>
}
