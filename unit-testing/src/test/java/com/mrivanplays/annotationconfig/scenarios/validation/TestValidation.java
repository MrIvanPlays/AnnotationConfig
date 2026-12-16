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

package com.mrivanplays.annotationconfig.scenarios.validation;

import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// The built-in validation annotations, `@OneOf`, `@Matches`, `@Min` and `@Max`, on the values a
/// format reads and on the element types of arrays, lists, maps and records, in every format: each
/// parser hands values on as a type of its own. `.properties` has no sections, so it skips the
/// checks of maps and records ([#assumeMaps()]), and it can't hold nested lists
/// ([#assumeNestedLists()]). The comparison rules of `@Min` and `@Max` are covered by
/// `core.internal.TestMinMaxValidator`.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestValidation extends Scenario {

    /// Loads `input` into `config`, which must fail with a message that holds every one of `parts`.
    private void assertRejected(Object config, String input, String... parts) {
        String message = rejected(config, input);
        for (String part : parts) {
            Assertions.assertTrue(message.contains(part), message);
        }
    }

    /// Skips the test in a format without sections, which can't hold a map: maps, records and config
    /// objects are read from one.
    private void assumeMaps() {
        Assumptions.assumeTrue(this.format.has(Format.Feature.SECTIONS));
    }

    /// Skips the test in a format that can't hold a list of lists: `.properties` reads a list in
    /// brackets as a flat list of strings.
    private void assumeNestedLists() {
        Assumptions.assumeTrue(this.format.has(Format.Feature.SECTIONS));
    }

    TestValidation(Format format) {
        super(format, "validation");
    }

    // <editor-fold desc="Min and Max">

    @Test
    void numbersInRangeAreLoaded() {
        Assertions.assertEquals(-33.9, load(new NumberSubject(), "double-at-min").doubleValue);
        Assertions.assertEquals(44.4, load(new NumberSubject(), "double-at-max").doubleValue);
    }

    @Test
    void numbersOutOfRangeAreRejected() {
        rejected(new NumberSubject(), "double-below-min");
        rejected(new NumberSubject(), "double-above-max");
    }

    @Test
    void stringsAreCheckedByLength() {
        Assertions.assertEquals("abc", load(new StringSubject(), "string-in-range").value);
        rejected(new StringSubject(), "string-too-short");
        rejected(new StringSubject(), "string-too-long");
        // in characters, as JSON Schema counts them: seven emoji are seven, not the 14 UTF-16 units
        // String#length() counts, which was over the maximum
        String astral = load(new StringSubject(), "string-astral").value;
        Assertions.assertEquals(7, astral.codePointCount(0, astral.length()));
    }

    @Test
    void anAnnotationOnATypeWithoutBoundsIsRejected() {
        rejected(new MisplacedSubject(), "misplaced");
    }

    @Test
    void theFieldOfAOneFieldDataTypeIsChecked() {
        Assertions.assertEquals(5, load(new WithLimit(), "limit-in-range").limit.value);
        rejected(new WithLimit(), "limit-above-max");
    }

    @Test
    void theElementsOfAnArrayAreChecked() {
        Weights read = load(new Weights(), "weights-in-range");
        Assertions.assertArrayEquals(new int[] {1, 10}, read.weights);
        // an @Max on an array field failed with "annotation placed on invalid field type" before
        String message = rejected(new Weights(), "weights-above-max");
        Assertions.assertTrue(message.contains("weights[1]"), message);
    }

    @Test
    void collectionsAndArraysAreCheckedBySize() {
        Sized read = load(new Sized(), "sizes-in-range");
        Assertions.assertEquals(List.of("a", "b"), read.names);
        Assertions.assertArrayEquals(new int[] {1, 2}, read.slots);
        // an @Min or @Max on a list failed as placed on an invalid field type until 3.1.2
        Assertions.assertTrue(rejected(new Sized(), "names-empty").contains("under the minimum"));
        Assertions.assertTrue(rejected(new Sized(), "names-too-many").contains("above the maximum"));
        Assertions.assertTrue(rejected(new Sized(), "slots-too-long").contains("Array's length"));
    }

    @Test
    void mapsAreCheckedBySize() {
        Assumptions.assumeTrue(this.format.has(Format.Feature.SECTIONS), "a map needs sections");
        Assertions.assertEquals(Map.of("a", 1), load(new SizedMap(), "ranks-in-range").ranks);
        Assertions.assertTrue(rejected(new SizedMap(), "ranks-too-many").contains("Map's size"));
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
        Assertions.assertEquals("creative", load(new Mode(), "oneof-listed").mode);
    }

    @Test
    void oneOfRejectsAnUnlistedValueWithTheAllowedValues() {
        assertRejected(new Mode(), "oneof-unlisted", "mode", "[survival, creative]", "'hardcore'");
    }

    @Test
    void oneOfComparesWithCase() {
        assertRejected(new Mode(), "oneof-wrong-case", "'Creative'");
    }

    @Test
    void oneOfIgnoreCaseKeepsTheValueAsWritten() {
        Assertions.assertEquals("HARD", load(new Difficulty(), "oneof-ignore-case").difficulty);
    }

    @Test
    void oneOfComparesNumbersAndBooleansAsText() {
        // YAML reads "yes" as true, every format but .properties reads 2 as a number
        Typed read = load(new Typed(), "oneof-typed");
        Assertions.assertEquals("2", read.version);
        Assertions.assertEquals("true", read.enabled);
    }

    @Test
    void oneOfChecksTheElementsOfAnArray() {
        Assertions.assertArrayEquals(new String[] {"a", "b"}, load(new Letters(), "oneof-letters-listed").letters);
        assertRejected(new Letters(), "oneof-letters-unlisted", "letters[1]", "'c'");
    }

    @Test
    void oneOfChecksTheElementsOfAList() {
        Assertions.assertEquals(
                List.of("read", "write"), load(new Permissions(), "oneof-permissions-listed").permissions);
        assertRejected(new Permissions(), "oneof-permissions-unlisted", "permissions[1]", "'delete'");
    }

    @Test
    void oneOfChecksTheElementsOfNestedLists() {
        assumeNestedLists();
        Assertions.assertEquals(
                List.of(List.of("a"), List.of("a", "b")), load(new OneOfGrid(), "oneof-grid-listed").grid);
        assertRejected(new OneOfGrid(), "oneof-grid-unlisted", "grid[1][1]");
    }

    @Test
    void oneOfLoadsListedMapEntriesAndRecordComponents() {
        assumeMaps();
        OneOfSections subject = load(new OneOfSections(), "oneof-in");
        Assertions.assertEquals(Map.of("eu", "small", "us", "large"), subject.servers);
        Assertions.assertEquals(new OneOfRegion(List.of("eu")), subject.region);
    }

    @Test
    void oneOfRejectsAnUnlistedMapEntryOrRecordComponentWithItsPosition() {
        assumeMaps();
        assertRejected(new OneOfSections(), "oneof-key-unlisted", "servers key 'asia'");
        assertRejected(new OneOfSections(), "oneof-value-unlisted", "servers.eu");
        assertRejected(new OneOfSections(), "oneof-record-unlisted", "zones[1]");
    }

    @Test
    void oneOfOnATypeOtherThanStringIsRejected() {
        // Object could hold a String; it was accepted before
        assertRejected(new OneOfOnObject(), "oneof-value", "invalid field type");
        assertRejected(new OneOfOnList(), "oneof-values", "List<@OneOf(...) String>");
    }

    @Test
    void oneOfWithoutValuesIsRejected() {
        assertRejected(new EmptyOneOf(), "oneof-value", "at least one value");
    }

    @Test
    void anInvalidOneOfOnAFieldThatIsNotLoadedBreaksNothing() {
        // it failed every load and dump of the class when it was checked as the class was read
        Assertions.assertEquals("creative", load(new OneOfWithIgnored(), "oneof-listed").mode);
    }

    // </editor-fold>

    // <editor-fold desc="Matches">

    @Test
    void matchesLoadsAMatchingValue() {
        Assertions.assertEquals("ab-12", load(new Code(), "matches-code").code);
    }

    @Test
    void matchesRejectsAValueThatDoesNotMatchWithTheExpression() {
        assertRejected(new Code(), "matches-code-other", "code", "'[a-z]+-[0-9]+'", "'12-ab'");
    }

    @Test
    void matchesNeedsTheWholeValueToMatch() {
        // the expression is found in it, but doesn't match all of it
        assertRejected(new Code(), "matches-code-partial", "'ab-12x'");
    }

    @Test
    void matchesIgnoreCaseKeepsTheValueAsWritten() {
        Assertions.assertEquals("#FFAA00", load(new Color(), "matches-color").color);
    }

    @Test
    void matchesMessageReplacesTheExpression() {
        String message = rejected(new Color(), "matches-color-name");
        Assertions.assertTrue(message.contains("expected a colour such as #ff00aa"), message);
        Assertions.assertTrue(message.contains("'red'"), message);
        Assertions.assertFalse(message.contains("[0-9a-f]"), message);
    }

    @Test
    void matchesMatchesNumbersAsText() {
        // every format but .properties reads 12 as a number
        Assertions.assertEquals("12", load(new Version(), "matches-version").version);
    }

    @Test
    void matchesChecksTheElementsOfAnArray() {
        Assertions.assertArrayEquals(new String[] {"1", "23"}, load(new Ids(), "matches-ids").ids);
        assertRejected(new Ids(), "matches-ids-other", "ids[1]", "'x'");
    }

    @Test
    void matchesChecksTheElementsOfAList() {
        Assertions.assertEquals(List.of("world", "the_end"), load(new Worlds(), "matches-worlds").worlds);
        assertRejected(new Worlds(), "matches-worlds-other", "worlds[1]");
    }

    @Test
    void matchesChecksTheElementsOfNestedLists() {
        assumeNestedLists();
        Assertions.assertEquals(List.of(List.of("a"), List.of("a", "b")), load(new MatchesGrid(), "matches-grid").grid);
        assertRejected(new MatchesGrid(), "matches-grid-other", "grid[1][1]");
    }

    @Test
    void matchesLoadsMatchingMapEntriesAndRecordComponents() {
        assumeMaps();
        MatchesSections subject = load(new MatchesSections(), "matches-in");
        Assertions.assertEquals(Map.of("eu", "x1", "us", "x2"), subject.servers);
        Assertions.assertEquals(new MatchesRegion(List.of("eu")), subject.region);
    }

    @Test
    void matchesRejectsAMapEntryOrRecordComponentThatDoesNotMatchWithItsPosition() {
        assumeMaps();
        assertRejected(new MatchesSections(), "matches-key-other", "servers key 'EU'");
        assertRejected(new MatchesSections(), "matches-value-other", "servers.eu");
        assertRejected(new MatchesSections(), "matches-record-other", "zones[1]");
    }

    @Test
    void matchesOnATypeOtherThanStringIsRejected() {
        assertRejected(new MatchesOnObject(), "matches-value", "@Matches", "invalid field type");
        assertRejected(new MatchesOnList(), "matches-values", "List<@Matches(...) String>");
    }

    @Test
    void anInvalidExpressionIsRejected() {
        assertRejected(new InvalidMatches(), "matches-value", "invalid @Matches regular expression");
    }

    @Test
    void anInvalidMatchesOnAFieldThatIsNotLoadedBreaksNothing() {
        Assertions.assertEquals("ab-12", load(new MatchesWithIgnored(), "matches-code").code);
    }

    // </editor-fold>

    // <editor-fold desc="Min and Max on elements">

    @Test
    void boundsCheckTheElementsOfLists() {
        BoundedLists subject = load(new BoundedLists(), "lists-in-bounds");
        Assertions.assertEquals(List.of(25565, 25566), subject.ports);
        Assertions.assertEquals(List.of(5), subject.weights);
        assertRejected(new BoundedLists(), "port-out-of-bounds", "ports[1]");
        // the bound of a wildcard
        assertRejected(new BoundedLists(), "weight-out-of-bounds", "weights[0]");
    }

    @Test
    void boundsCheckTheElementsOfNestedLists() {
        assumeNestedLists();
        Assertions.assertEquals(List.of(List.of(1, 2), List.of(3)), load(new BoundedGrid(), "grid-in-bounds").grid);
        assertRejected(new BoundedGrid(), "grid-out-of-bounds", "grid[1][1]");
    }

    @Test
    void boundsCheckMapValuesAndRecordComponents() {
        assumeMaps();
        BoundedSections subject = load(new BoundedSections(), "in-bounds");
        Assertions.assertEquals(Map.of("admin", "Ivan"), subject.names);
        Assertions.assertEquals(new Server(List.of(80)), subject.server);
        // a map value: its key in the message; strings by length
        assertRejected(new BoundedSections(), "name-too-short", "names.admin");
        // a list in a record component
        assertRejected(new BoundedSections(), "record-port-out-of-bounds", "ports[0]");
    }

    @Test
    void boundsCheckMapKeys() {
        assumeMaps();
        Assertions.assertEquals(Map.of("ab", 1), load(new BoundedKeys(), "key-in-bounds").values);
        Assertions.assertThrows(IllegalArgumentException.class, () -> load(new BoundedKeys(), "key-out-of-bounds"));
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
