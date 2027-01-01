/*
 * Copyright (c) 2020-2027 Ivan Pekov and Contributors
 *
 * This file is part of AnnotationConfig.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
 */

package com.mrivanplays.annotationconfig.core.annotations;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/// Restricts a `String` option to the values that match a regular expression. Loading a config
/// whose value doesn't match fails with an [IllegalArgumentException] that names the option, the
/// expression (or [#message()]) and the value.
///
/// ```java
/// @Matches(value = "#[0-9a-f]{6}", ignoreCase = true, message = "a colour such as #ff00aa")
/// private String color = "#ffffff";
/// ```
///
/// The whole value must match ([Matcher#matches()]): `[a-z]+` rejects `abc1`. The expression is a
/// [Pattern], compiled once on first use. The value is checked as the field receives it, after the
/// format's value was turned into a `String`: a number or boolean in the file, such as YAML's
/// `port: 80` or `debug: yes`, is matched as `"80"` or `"true"`. A key missing from the config is
/// not checked, and neither is the field's default value.
///
/// Like [OneOf] it can be put on the element types of a field's type, to restrict every element:
///
/// ```java
/// private List<@Matches("[a-z_]+") String> worlds = List.of("world");
/// private Map<@Matches("[a-z]+") String, Integer> weights = Map.of("a", 1);
/// private @Matches("[0-9]+") String[] ids = {"1"}; // restricts the elements
/// ```
///
/// The schema of a config ([ConfigResolver#schema(Object)]) describes it as a `pattern`, which
/// editors check with JavaScript's regular expressions; most expressions mean the same there, but
/// loading decides. With [#ignoreCase()] the schema has no `pattern`, as JavaScript's have no flag
/// for it inside the expression.
///
/// It may only be put on `String` types, with a valid expression; otherwise loading a value for the
/// field fails.
///
/// @author Ivan Pekov
/// @since 3.1.1
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.FIELD, ElementType.TYPE_USE})
public @interface Matches {

    /// The regular expression the whole value must match, in the syntax of [Pattern].
    ///
    /// @return the regular expression
    String value();

    /// Whether case is ignored when matching ([Pattern#CASE_INSENSITIVE], for any letters, not only
    /// ASCII). The field gets the value as it was written in the config.
    ///
    /// @return whether case is ignored
    boolean ignoreCase() default false;

    /// What a matching value looks like, said in words, such as `"a colour such as #ff00aa"`. An
    /// error names it instead of the expression, which is often hard to read. Empty by default: the
    /// error names the expression.
    ///
    /// @return the description of the values that match, or an empty string
    String message() default "";
}
