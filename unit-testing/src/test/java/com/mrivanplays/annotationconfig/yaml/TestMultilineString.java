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

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// The YAML block style that `@Multiline('|')` chooses, and YAML's folded double-quoted strings.
/// What multiline strings share with the other formats is in the scenarios.
class TestMultilineString {

    @Test
    void testDump() {
        Subject config = new Subject();
        String written = YamlConfig.getConfigResolver().dumpToString(config);

        String expectedMultiline = """
              Look at ma!
              I am a multiline string!
            """;

        String expected = "control-field: -1\n\nmultiline: |\n" + expectedMultiline;

        Assertions.assertEquals(expected, written);
    }

    @Test
    void testLoad() {
        Subject config = new Subject();
        String yaml = """
            multiline: "
            Hello! \\n
            My name is Ivan! \\n
            I like to code! \\n
            "

            control-field: -2
            """;
        YamlConfig.getConfigResolver().loadFromString(config, yaml);

        // every line starts and ends with a space, and the last one is only a space
        String expected = """
             Hello!\s
             My name is Ivan!\s
             I like to code!\s
             \
            """;

        Assertions.assertEquals(expected, config.multiline);
        Assertions.assertEquals(-2, config.controlField);
    }

    static class Subject {

        @Key("control-field")
        public int controlField = -1;

        @Multiline('|')
        public String multiline = """
            Look at ma!
            I am a multiline string!
            """;
    }
}
