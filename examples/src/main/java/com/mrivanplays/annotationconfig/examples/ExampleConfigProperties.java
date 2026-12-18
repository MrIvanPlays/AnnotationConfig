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

package com.mrivanplays.annotationconfig.examples;

import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import java.util.List;
import org.jspecify.annotations.NullMarked;

/// An example config, written to `examples/application-config.properties`. It has the options of
/// [ExampleConfig] that `.properties` supports: the format is flat, so there are no sections, maps,
/// records or other objects, and a list is one line of values separated by commas. `.properties`
/// writes the options in reverse declaration order.
@SuppressWarnings({"FieldMayBeFinal", "unused"})
@Comment("Generated using AnnotationConfig v%version%")
@NullMarked
public class ExampleConfigProperties {

    @Comment("A boolean value, whether to allow stuff")
    private boolean allowOption = true;

    @Comment("This value can only be between {min} and {max} ({min} and {max} included)")
    @Min(minInt = 1)
    @Max(maxInt = 3)
    private int foo = 2;

    @Comment("This string cannot be longer than {max} characters (spaces are included)")
    @Max(maxInt = 20)
    private String bar = "This is some string";

    @Comment("This can only be one of: {one_of}")
    @Comment("An enum field works too; @OneOf keeps the option a plain String")
    @OneOf({"survival", "creative", "adventure"})
    private String gamemode = "survival";

    @Comment("@OneOf on an element type restricts every element of a list or array")
    private List<@OneOf({"read", "write", "execute"}) String> permissions = List.of("read", "write");

    @Comment("@Matches checks the whole value against a regular expression: {matches}")
    @Matches(value = "#[0-9a-f]{6}", message = "a colour such as #ff00aa")
    private String color = "#ffaa00";

    @Ignore
    private String importantClass = "com.mrivanplays.something.Important"; // this is ignored

    @Comment("This cannot have a negative value")
    @Min(minDouble = 0)
    @Key("barxtwo") // you can also apply @Key to regular fields, not just in config objects
    private double baz = 0.2;

    @Comment("AnnotationConfig can also read & write lists")
    @Comment("A list is written in brackets; a backslash keeps a comma in an element")
    @Comment("(two in the file, as .properties itself escapes a backslash)")
    @Key("foo-list")
    private List<String> fooList = List.of("This is", "a lore, with a comma", "as an example", "for list");

    @Comment("Lists can be of all primitive types")
    @Key("bar-list")
    private List<Integer> barList = List.of(1, 2, 3, 4);

    @Comment("A dotted key stays one key in .properties; other formats make sections of it")
    @Key("inside.section.foo")
    private String fooInsideSection = "foo";

    @Comment("A multiline string is written on several lines, each continuing the one before")
    @Multiline
    private String motd = "Welcome to the server!\nHave fun.";

    // getters would go here
}
