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

import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.StringReader;
import java.util.Arrays;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// The default instance reads a document from the parser's events (`YamlHandler.EventReader`)
/// instead of through SnakeYAML's composer and constructor. It has to give the same maps, lists,
/// keys, key order, value types and shared objects as [org.yaml.snakeyaml.Yaml#loadAs], and leave
/// what it doesn't handle to it.
class TestYamlEventReader {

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
                "- 1\n- 2\n",
                "hello\n",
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
}
