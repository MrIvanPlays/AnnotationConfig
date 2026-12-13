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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.Matches;
import java.lang.reflect.Type;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Validates a deserialized value against the [Matches] annotation of its field, and of the element
/// types of the field's type, as [OneOfValidator] does for `@OneOf`. On an array field,
/// `@Matches(...) String[]` restricts the elements.
///
/// The annotation is checked here, when a value is validated, and not when the field is read: an
/// invalid one on a field that is never loaded breaks nothing.
///
/// @hidden
@NullMarked
final class MatchesValidator {

    // compiled once per expression and flag: element type annotations are new instances on every
    // walk, so they can't be the key
    private static final Map<String, Pattern> PATTERNS = new ConcurrentHashMap<>();

    private MatchesValidator() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Validates `value`, the deserialized value of `field` read from `key`, and, for a field with
    /// `@Matches` on its element types, the elements of the value.
    ///
    /// @throws IllegalArgumentException if a value doesn't match, or an annotation is invalid
    static void validate(FieldInfo field, String key, @Nullable Object value) {
        if (value == null) {
            return;
        }
        Object where = field.genericType().getTypeName() + " " + key;
        Matches matches = field.matches();
        // On an array field the annotation is the elements' too, and checked with them.
        boolean forElements = field.elementMatches() && field.type().isArray();
        if (matches != null && !forElements) {
            check(field.validationType(), matches, field.type(), where, value);
        }
        if (field.elementMatches()) {
            ElementTypes.forEachAnnotated(
                    field.validationType(),
                    value,
                    where,
                    MatchesValidator::hasMatches,
                    (type, element, elementWhere) ->
                            check(type, type.matches, type.type.getType(), elementWhere, element));
        }
    }

    /// Whether `type` has `@Matches` on an element type, at any depth.
    static boolean hasElementMatches(ElementTypes.Node type) {
        return ElementTypes.hasAnnotatedElement(type, MatchesValidator::hasMatches);
    }

    private static boolean hasMatches(ElementTypes.Node type) {
        return type.matches != null;
    }

    /// The compiled expression of `matches`.
    ///
    /// @throws PatternSyntaxException if the expression is invalid
    static Pattern pattern(Matches matches) {
        String regex = matches.value();
        boolean ignoreCase = matches.ignoreCase();
        return PATTERNS.computeIfAbsent(
                (ignoreCase ? "i:" : "c:") + regex,
                _ -> ignoreCase
                        ? Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE)
                        : Pattern.compile(regex));
    }

    /// Checks one value of the declared type `type`; `where` names it.
    private static void check(ElementTypes.Node node, Matches matches, Type type, Object where, Object value) {
        OneOfValidator.requireString("Matches", type, where, value);
        Pattern pattern;
        try {
            pattern = node.pattern;
            if (pattern == null) {
                pattern = pattern(matches);
                node.pattern = pattern;
            }
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException(where + " ; invalid @Matches regular expression: " + e.getMessage(), e);
        }
        if (!(value instanceof String string)) {
            // only possible from a broken custom serializer; setting it on the String field fails
            return;
        }
        if (pattern.matcher(string).matches()) {
            return;
        }
        String expected = matches.message().isEmpty()
                ? "does not match the regular expression '"
                        + matches.value()
                        + "'"
                        + (matches.ignoreCase() ? " (ignoring case)" : "")
                : "does not match, expected " + matches.message();
        throw new IllegalArgumentException(where + " ; deserialized value " + expected + " ; got: '" + string + "'");
    }
}
