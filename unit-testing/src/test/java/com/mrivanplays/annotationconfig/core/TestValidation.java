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

import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// The built-in validation annotations, `@OneOf`, `@Matches`, `@Min` and `@Max`, on fields and on the
/// element types of arrays, lists, maps and records. The comparison rules of `@Min` and `@Max` are
/// covered by `core.internal.TestMinMaxValidator`.
@SuppressWarnings({"unused", "FieldMayBeFinal"})
class TestValidation extends YamlTesting {

    // <editor-fold desc="Min and Max">

    @Test
    void numbersInRangeAreLoaded() {
        Assertions.assertEquals(-33.9, load(new NumberSubject(), "doubleValue: -33.9\n").doubleValue);
        Assertions.assertEquals(44.4, load(new NumberSubject(), "doubleValue: 44.4\n").doubleValue);
    }

    @Test
    void numbersOutOfRangeAreRejected() {
        rejected(new NumberSubject(), "doubleValue: -34.6\n");
        rejected(new NumberSubject(), "doubleValue: 45.2\n");
    }

    @Test
    void stringsAreCheckedByLength() {
        Assertions.assertEquals("abc", load(new StringSubject(), "value: \"abc\"\n").value);
        rejected(new StringSubject(), "value: \"a\"\n");
        rejected(new StringSubject(), "value: \"This exceeds the max limit set\"\n");
        // in characters, as JSON Schema counts them: seven emoji are seven, not the 14 UTF-16 units
        // String#length() counts, which was over the maximum
        String astral = load(
                        new StringSubject(),
                        "value: \"\\U0001F600\\U0001F600\\U0001F600\\U0001F600\\U0001F600\\U0001F600\\U0001F600\"\n")
                .value;
        Assertions.assertEquals(7, astral.codePointCount(0, astral.length()));
    }

    @Test
    void anAnnotationOnATypeWithoutBoundsIsRejected() {
        rejected(new MisplacedSubject(), "value: false\n");
    }

    @Test
    void theFieldOfAOneFieldDataTypeIsChecked() {
        Assertions.assertEquals(5, load(new WithLimit(), "limit: 5\n").limit.value);
        rejected(new WithLimit(), "limit: 50\n");
    }

    @Test
    void theElementsOfAnArrayAreChecked() {
        Weights read = load(new Weights(), "weights: [1, 10]\n");
        Assertions.assertArrayEquals(new int[] {1, 10}, read.weights);
        // a @Max on an array field failed with "annotation placed on invalid field type" before
        String message = rejected(new Weights(), "weights: [1, 11]\n");
        Assertions.assertTrue(message.contains("weights[1]"), message);
    }

    @Test
    void collectionsAndArraysAreCheckedBySize() {
        Sized read = load(new Sized(), """
            names: [a, b]
            slots: [1, 2]
            """);
        Assertions.assertEquals(List.of("a", "b"), read.names);
        Assertions.assertArrayEquals(new int[] {1, 2}, read.slots);
        // a @Min or @Max on a list failed as placed on an invalid field type until 3.1.2
        Assertions.assertTrue(rejected(new Sized(), "names: []\n").contains("under the minimum"));
        Assertions.assertTrue(rejected(new Sized(), "names: [a, b, c]\n").contains("above the maximum"));
        Assertions.assertTrue(rejected(new Sized(), "slots: [1, 2, 3]\n").contains("Array's length"));
    }

    @Test
    void mapsAreCheckedBySize() {
        Assertions.assertEquals(Map.of("a", 1), load(new SizedMap(), """
            ranks:
              a: 1
            """).ranks);
        Assertions.assertTrue(rejected(new SizedMap(), """
            ranks:
              a: 1
              b: 2
            """).contains("Map's size"));
    }

    // </editor-fold>

    // <editor-fold desc="Min and Max: subjects">

    static class NumberSubject {

        @Min(minDouble = -33.9)
        @Max(maxDouble = 44.4)
        private double doubleValue = 33.5;
    }

    static class StringSubject {

        @Min(minInt = 3)
        @Max(maxInt = 7)
        private String value = "Hello";
    }

    static class MisplacedSubject {

        @Min(minInt = 1)
        private boolean value = false;
    }

    static class WithLimit {

        Limit limit = new Limit();
    }

    static class Limit {

        @Max(maxInt = 10)
        int value = 1;
    }

    static class Weights {

        @Max(maxInt = 10)
        int[] weights = {1};
    }

    static class Sized {

        @Min(minInt = 1)
        @Max(maxInt = 2)
        List<String> names = List.of("a");

        int @Max(maxInt = 2) [] slots = {1};
    }

    static class SizedMap {

        @Max(maxInt = 1)
        Map<String, Integer> ranks = Map.of("b", 2);
    }

    // </editor-fold>

    // <editor-fold desc="OneOf">

    @Test
    void oneOfLoadsAListedValue() {
        Assertions.assertEquals("creative", load(new Mode(), "mode: creative\n").mode);
    }

    @Test
    void oneOfRejectsAnUnlistedValueWithTheAllowedValues() {
        assertRejected(new Mode(), "mode: hardcore\n", "mode", "[survival, creative]", "'hardcore'");
    }

    @Test
    void oneOfComparesWithCase() {
        assertRejected(new Mode(), "mode: Creative\n", "'Creative'");
    }

    @Test
    void oneOfIgnoreCaseKeepsTheValueAsWritten() {
        Assertions.assertEquals("HARD", load(new Difficulty(), "difficulty: HARD\n").difficulty);
    }

    @Test
    void oneOfComparesNumbersAndBooleansAsText() {
        // YAML reads "yes" as true and 2 as a number
        Typed read = load(new Typed(), """
            version: 2
            enabled: yes
            """);
        Assertions.assertEquals("2", read.version);
        Assertions.assertEquals("true", read.enabled);
    }

    @Test
    void oneOfChecksTheElementsOfAnArray() {
        Assertions.assertArrayEquals(new String[] {"a", "b"}, load(new Letters(), "letters: [a, b]\n").letters);
        assertRejected(new Letters(), "letters: [a, c]\n", "letters[1]", "'c'");
    }

    @Test
    void oneOfChecksTheElementsOfAList() {
        Assertions.assertEquals(
                List.of("read", "write"), load(new Permissions(), "permissions: [read, write]\n").permissions);
        assertRejected(new Permissions(), "permissions: [read, delete]\n", "permissions[1]", "'delete'");
    }

    @Test
    void oneOfChecksTheElementsOfNestedLists() {
        Assertions.assertEquals(
                List.of(List.of("a"), List.of("a", "b")), load(new OneOfGrid(), "grid: [[a], [a, b]]\n").grid);
        assertRejected(new OneOfGrid(), "grid: [[a], [a, c]]\n", "grid[1][1]");
    }

    @Test
    void oneOfLoadsListedMapEntriesAndRecordComponents() {
        OneOfSections subject = load(new OneOfSections(), """
            servers: {eu: small, us: large}
            region: {zones: [eu]}
            """);
        Assertions.assertEquals(Map.of("eu", "small", "us", "large"), subject.servers);
        Assertions.assertEquals(new OneOfRegion(List.of("eu")), subject.region);
    }

    @Test
    void oneOfRejectsAnUnlistedMapEntryOrRecordComponentWithItsPosition() {
        assertRejected(new OneOfSections(), "servers: {asia: small}\n", "servers key 'asia'");
        assertRejected(new OneOfSections(), "servers: {eu: medium}\n", "servers.eu");
        assertRejected(new OneOfSections(), "region: {zones: [eu, mars]}\n", "zones[1]");
    }

    @Test
    void oneOfOnATypeOtherThanStringIsRejected() {
        // Object could hold a String; it was accepted before
        assertRejected(new OneOfOnObject(), "value: a\n", "invalid field type");
        assertRejected(new OneOfOnList(), "values: [a]\n", "List<@OneOf(...) String>");
    }

    @Test
    void oneOfWithoutValuesIsRejected() {
        assertRejected(new EmptyOneOf(), "value: a\n", "at least one value");
    }

    @Test
    void anInvalidOneOfOnAFieldThatIsNotLoadedBreaksNothing() {
        // it failed every load and dump of the class when it was checked as the class was read
        Assertions.assertEquals("creative", load(new OneOfWithIgnored(), "mode: creative\n").mode);
    }

    // </editor-fold>

    // <editor-fold desc="Matches">

    @Test
    void matchesLoadsAMatchingValue() {
        Assertions.assertEquals("ab-12", load(new Code(), "code: ab-12\n").code);
    }

    @Test
    void matchesRejectsAValueThatDoesNotMatchWithTheExpression() {
        assertRejected(new Code(), "code: 12-ab\n", "code", "'[a-z]+-[0-9]+'", "'12-ab'");
    }

    @Test
    void matchesNeedsTheWholeValueToMatch() {
        // the expression is found in it, but doesn't match all of it
        assertRejected(new Code(), "code: ab-12x\n", "'ab-12x'");
    }

    @Test
    void matchesIgnoreCaseKeepsTheValueAsWritten() {
        Assertions.assertEquals("#FFAA00", load(new Color(), "color: '#FFAA00'\n").color);
    }

    @Test
    void matchesMessageReplacesTheExpression() {
        String message = rejected(new Color(), "color: red\n");
        Assertions.assertTrue(message.contains("expected a colour such as #ff00aa"), message);
        Assertions.assertTrue(message.contains("'red'"), message);
        Assertions.assertFalse(message.contains("[0-9a-f]"), message);
    }

    @Test
    void matchesMatchesNumbersAsText() {
        // YAML reads 12 as a number
        Assertions.assertEquals("12", load(new Version(), "version: 12\n").version);
    }

    @Test
    void matchesChecksTheElementsOfAnArray() {
        Assertions.assertArrayEquals(new String[] {"1", "23"}, load(new Ids(), "ids: ['1', '23']\n").ids);
        assertRejected(new Ids(), "ids: ['1', x]\n", "ids[1]", "'x'");
    }

    @Test
    void matchesChecksTheElementsOfAList() {
        Assertions.assertEquals(List.of("world", "the_end"), load(new Worlds(), "worlds: [world, the_end]\n").worlds);
        assertRejected(new Worlds(), "worlds: [world, The-End]\n", "worlds[1]");
    }

    @Test
    void matchesChecksTheElementsOfNestedLists() {
        Assertions.assertEquals(
                List.of(List.of("a"), List.of("a", "b")), load(new MatchesGrid(), "grid: [[a], [a, b]]\n").grid);
        assertRejected(new MatchesGrid(), "grid: [[a], [a, B]]\n", "grid[1][1]");
    }

    @Test
    void matchesLoadsMatchingMapEntriesAndRecordComponents() {
        MatchesSections subject = load(new MatchesSections(), """
            servers: {eu: x1, us: x2}
            region: {zones: [eu]}
            """);
        Assertions.assertEquals(Map.of("eu", "x1", "us", "x2"), subject.servers);
        Assertions.assertEquals(new MatchesRegion(List.of("eu")), subject.region);
    }

    @Test
    void matchesRejectsAMapEntryOrRecordComponentThatDoesNotMatchWithItsPosition() {
        assertRejected(new MatchesSections(), "servers: {EU: x1}\n", "servers key 'EU'");
        assertRejected(new MatchesSections(), "servers: {eu: y1}\n", "servers.eu");
        assertRejected(new MatchesSections(), "region: {zones: [eu, mars]}\n", "zones[1]");
    }

    @Test
    void matchesOnATypeOtherThanStringIsRejected() {
        assertRejected(new MatchesOnObject(), "value: a\n", "@Matches", "invalid field type");
        assertRejected(new MatchesOnList(), "values: [a]\n", "List<@Matches(...) String>");
    }

    @Test
    void anInvalidExpressionIsRejected() {
        assertRejected(new InvalidMatches(), "value: a\n", "invalid @Matches regular expression");
    }

    @Test
    void anInvalidMatchesOnAFieldThatIsNotLoadedBreaksNothing() {
        Assertions.assertEquals("ab-12", load(new MatchesWithIgnored(), "code: ab-12\n").code);
    }

    // </editor-fold>

    // <editor-fold desc="Min and Max on elements">

    @Test
    void boundsCheckTheElementsOfLists() {
        BoundedLists subject = load(new BoundedLists(), """
            ports: [25565, 25566]
            weights: [5]
            """);
        Assertions.assertEquals(List.of(25565, 25566), subject.ports);
        Assertions.assertEquals(List.of(5), subject.weights);
        assertRejected(new BoundedLists(), "ports: [1, 70000]\n", "ports[1]");
        // the bound of a wildcard
        assertRejected(new BoundedLists(), "weights: [11]\n", "weights[0]");
    }

    @Test
    void boundsCheckTheElementsOfNestedLists() {
        Assertions.assertEquals(
                List.of(List.of(1, 2), List.of(3)), load(new BoundedGrid(), "grid: [[1, 2], [3]]\n").grid);
        assertRejected(new BoundedGrid(), "grid: [[1], [2, 11]]\n", "grid[1][1]");
    }

    @Test
    void boundsCheckMapValuesAndRecordComponents() {
        BoundedSections subject = load(new BoundedSections(), """
            names: {admin: Ivan}
            server: {ports: [80]}
            """);
        Assertions.assertEquals(Map.of("admin", "Ivan"), subject.names);
        Assertions.assertEquals(new Server(List.of(80)), subject.server);
        // a map value: its key in the message; strings by length
        assertRejected(new BoundedSections(), "names: {admin: Iv}\n", "names.admin");
        // a list in a record component
        assertRejected(new BoundedSections(), "server: {ports: [0]}\n", "ports[0]");
    }

    @Test
    void boundsCheckMapKeys() {
        Assertions.assertEquals(Map.of("ab", 1), load(new BoundedKeys(), "values: {ab: 1}\n").values);
        Assertions.assertThrows(IllegalArgumentException.class, () -> load(new BoundedKeys(), "values: {abcdef: 1}\n"));
    }

    // </editor-fold>

    // <editor-fold desc="OneOf: subjects">

    static class Mode {

        @OneOf({"survival", "creative"})
        String mode = "survival";
    }

    static class Difficulty {

        @OneOf(
                value = {"easy", "hard"},
                ignoreCase = true)
        String difficulty = "easy";
    }

    static class Typed {

        @OneOf({"1", "2"})
        String version = "1";

        @OneOf({"true", "false", "auto"})
        String enabled = "auto";
    }

    static class Letters {

        @OneOf({"a", "b"})
        String[] letters = {"a"};
    }

    static class Permissions {

        List<@OneOf({"read", "write"}) String> permissions = List.of("read");
    }

    static class OneOfGrid {

        List<List<@OneOf({"a", "b"}) String>> grid = List.of(List.of("a"));
    }

    static class OneOfSections {

        Map<@OneOf({"eu", "us"}) String, @OneOf({"small", "large"}) String> servers = Map.of("eu", "small");
        OneOfRegion region = new OneOfRegion(List.of("eu"));
    }

    record OneOfRegion(List<@OneOf({"eu", "us"}) String> zones) {}

    static class OneOfOnObject {

        @OneOf("a")
        Object value = "a";
    }

    static class OneOfOnList {

        @OneOf("a")
        List<String> values = List.of("a");
    }

    static class EmptyOneOf {

        @OneOf({})
        String value = "a";
    }

    static class OneOfWithIgnored {

        @OneOf({"survival", "creative"})
        String mode = "survival";

        @Ignore
        @OneOf("a")
        int ignored = 1;
    }

    // </editor-fold>

    // <editor-fold desc="Matches: subjects">

    static class Code {

        @Matches("[a-z]+-[0-9]+")
        String code = "a-1";
    }

    static class Color {

        @Matches(value = "#[0-9a-f]{6}", ignoreCase = true, message = "a colour such as #ff00aa")
        String color = "#ffffff";
    }

    static class Version {

        @Matches("[0-9]+")
        String version = "1";
    }

    static class Ids {

        @Matches("[0-9]+")
        String[] ids = {"1"};
    }

    static class Worlds {

        List<@Matches("[a-z_]+") String> worlds = List.of("world");
    }

    static class MatchesGrid {

        List<List<@Matches("[a-z]") String>> grid = List.of(List.of("a"));
    }

    static class MatchesSections {

        Map<@Matches("[a-z]{2}") String, @Matches("x[0-9]") String> servers = Map.of("eu", "x1");
        MatchesRegion region = new MatchesRegion(List.of("eu"));
    }

    record MatchesRegion(List<@Matches("[a-z]{2}") String> zones) {}

    static class MatchesOnObject {

        @Matches("a")
        Object value = "a";
    }

    static class MatchesOnList {

        @Matches("a")
        List<String> values = List.of("a");
    }

    static class InvalidMatches {

        @Matches("[")
        String value = "a";
    }

    static class MatchesWithIgnored {

        @Matches("[a-z]+-[0-9]+")
        String code = "a-1";

        @Ignore
        @Matches("[")
        int ignored = 1;
    }

    // </editor-fold>

    // <editor-fold desc="Min and Max on elements: subjects">

    static class BoundedLists {

        List<@Max(maxInt = 65535) Integer> ports = List.of(25565);
        List<? extends @Max(maxInt = 10) Integer> weights = List.of(1);
    }

    static class BoundedGrid {

        List<List<@Max(maxInt = 10) Integer>> grid = List.of(List.of(1));
    }

    static class BoundedSections {

        Map<String, @Min(minInt = 3) String> names = Map.of("admin", "Ivan");
        Server server = new Server(List.of(80));
    }

    static class BoundedKeys {

        Map<@Max(maxInt = 4) String, Integer> values = Map.of("ab", 1);
    }

    record Server(List<@Min(minInt = 1) Integer> ports) {}

    // </editor-fold>
}
