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
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@Matches` checks the values a format reads, in every format: each parser hands them on as a
/// type of its own. Its use on the element types of lists, maps and records is in
/// `bounds.TestMatchesElements`: `.properties` doesn't read a `List<String>`.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestMatches extends Scenario {

    TestMatches(Format format) {
        super(format, "validation");
    }

    private void assertRejected(Object config, String input, String... parts) {
        String message = rejected(config, input);
        for (String part : parts) {
            Assertions.assertTrue(message.contains(part), message);
        }
    }

    // <editor-fold desc="Values">

    @Test
    void aMatchingValueIsLoaded() {
        Assertions.assertEquals("ab-12", load(new Code(), "matches-code").code);
    }

    @Test
    void aValueThatDoesNotMatchIsRejectedWithTheExpression() {
        assertRejected(new Code(), "matches-code-other", "code", "'[a-z]+-[0-9]+'", "'12-ab'");
    }

    @Test
    void theWholeValueMustMatch() {
        // the expression is found in it, but doesn't match all of it
        assertRejected(new Code(), "matches-code-partial", "'ab-12x'");
    }

    @Test
    void ignoreCaseKeepsTheValueAsWritten() {
        Assertions.assertEquals("#FFAA00", load(new Color(), "matches-color").color);
    }

    @Test
    void theMessageReplacesTheExpression() {
        String message = rejected(new Color(), "matches-color-name");
        Assertions.assertTrue(message.contains("expected a colour such as #ff00aa"), message);
        Assertions.assertTrue(message.contains("'red'"), message);
        Assertions.assertFalse(message.contains("[0-9a-f]"), message);
    }

    @Test
    void numbersAreMatchedAsText() {
        // every format but .properties reads 12 as a number
        Assertions.assertEquals("12", load(new Version(), "matches-version").version);
    }

    // </editor-fold>

    // <editor-fold desc="Elements">

    @Test
    void theElementsOfAnArrayAreChecked() {
        Assertions.assertArrayEquals(new String[] {"1", "23"}, load(new Ids(), "matches-ids").ids);
        assertRejected(new Ids(), "matches-ids-other", "ids[1]", "'x'");
    }

    // </editor-fold>

    // <editor-fold desc="Invalid annotations">

    @Test
    void anAnnotationOnATypeOtherThanStringIsRejected() {
        assertRejected(new OnObject(), "matches-value", "@Matches", "invalid field type");
        assertRejected(new OnList(), "matches-values", "List<@Matches(...) String>");
    }

    @Test
    void anInvalidExpressionIsRejected() {
        assertRejected(new Invalid(), "matches-value", "invalid @Matches regular expression");
    }

    @Test
    void anInvalidAnnotationOnAFieldThatIsNotLoadedBreaksNothing() {
        Assertions.assertEquals("ab-12", load(new WithIgnored(), "matches-code").code);
    }

    // </editor-fold>

    // <editor-fold desc="Values: subjects">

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

    // </editor-fold>

    // <editor-fold desc="Elements: subjects">

    static class Ids {

        @Matches("[0-9]+")
        String[] ids = {"1"};
    }

    // </editor-fold>

    // <editor-fold desc="Invalid annotations: subjects">

    static class OnObject {

        @Matches("a")
        Object value = "a";
    }

    static class OnList {

        @Matches("a")
        List<String> values = List.of("a");
    }

    static class Invalid {

        @Matches("[")
        String value = "a";
    }

    static class WithIgnored {

        @Matches("[a-z]+-[0-9]+")
        String code = "a-1";

        @Ignore
        @Matches("[")
        int ignored = 1;
    }

    // </editor-fold>
}
