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

import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.DumperOptions.FlowStyle;
import org.yaml.snakeyaml.Yaml;

/// Numbers and booleans are built by hand for the default Yaml instance instead of through
/// SnakeYAML's representer, and its node tree goes to SnakeYAML's emitter without its serializer
/// (`YamlHandler.NodeEmitter`). The output has to be the same as a configured instance's, which
/// uses both.
class TestYamlScalars {

    private static String dump(Settings settings) {
        return dump(new Scalars(), settings);
    }

    private static String dump(Object config, Settings settings) {
        return YamlConfig.getConfigResolver().dumpToString(config, settings);
    }

    /// A configured instance with the default options, which goes through the representer.
    private static Yaml representerInstance() {
        DumperOptions options = new DumperOptions();
        options.setProcessComments(true);
        options.setDefaultFlowStyle(FlowStyle.BLOCK);
        options.setIndent(2);
        options.setIndicatorIndent(2);
        options.setIndentWithIndicator(true);
        options.setSplitLines(false);
        return new Yaml(options);
    }

    @Test
    void scalarsMatchSnakeYamlsRepresenter() {
        String fast = dump(new Settings());
        String represented = dump(new Settings().put(YamlConfig.YAML_INSTANCE, representerInstance()));
        Assertions.assertEquals(represented, fast);
    }

    /// Plain text that reads as another type is quoted, and a decimal whose text reads as an integer
    /// gets its tag, as SnakeYAML's serializer decides from the text.
    @Test
    void ambiguousTextMatchesSnakeYamlsSerializer() {
        String fast = dump(new Ambiguous(), new Settings());
        String serialized = dump(new Ambiguous(), new Settings().put(YamlConfig.YAML_INSTANCE, representerInstance()));
        Assertions.assertEquals(serialized, fast);
        Assertions.assertTrue(fast.contains("wholeDecimal: !!float '10'\n"), fast);
        Assertions.assertTrue(fast.contains("  'yes': 'on'\n"), fast);
        Assertions.assertTrue(fast.contains("  '123': plain\n"), fast);
    }

    @Test
    void specialFloatValues() {
        String yaml = dump(new Settings());
        Assertions.assertTrue(yaml.contains("notANumber: .NaN\n"), yaml);
        Assertions.assertTrue(yaml.contains("positiveInfinity: .inf\n"), yaml);
        Assertions.assertTrue(yaml.contains("negativeInfinity: -.inf\n"), yaml);
        Assertions.assertTrue(yaml.contains("bigDecimal: 0.12345678901234567890\n"), yaml);
        Assertions.assertTrue(yaml.contains("numbers: [1, -2, 3]\n"), yaml);
    }

    static class Scalars {

        public int integer = -42;
        public long longValue = Long.MAX_VALUE;
        public short shortValue = 7;
        public byte byteValue = -1;
        public BigInteger bigInteger = new BigInteger("123456789012345678901234567890");
        public double decimal = 2.5;
        public double exponent = 1e300;
        public float single = 3.11f;
        public BigDecimal bigDecimal = new BigDecimal("0.12345678901234567890");
        public double notANumber = Double.NaN;
        public double positiveInfinity = Double.POSITIVE_INFINITY;
        public double negativeInfinity = Double.NEGATIVE_INFINITY;
        public float floatNotANumber = Float.NaN;
        public float floatInfinity = Float.POSITIVE_INFINITY;
        public boolean yes = true;
        public boolean no = false;
        public int[] numbers = {1, -2, 3};
        public List<Double> doubles = List.of(0.5, Double.NaN);
        public List<Boolean> booleans = List.of(true, false);
        public List<Double> decimals = List.of(-0.0, -1.0E-5, 1.0E21, Double.MIN_VALUE, 123456.789);
        public List<Float> floats = List.of(1.0E10f, -3.4028235E38f);
        public List<BigDecimal> bigDecimals =
                List.of(new BigDecimal("1E+3"), new BigDecimal("-7"), new BigDecimal("1.50"));
    }

    enum Word {
        on,
        plain,
        NULL
    }

    static class Ambiguous {

        @Comment("a comment")
        @Comment("over two lines\nand a line break")
        public BigDecimal wholeDecimal = new BigDecimal("10");

        public BigDecimal exponentDecimal = new BigDecimal("1E+3");
        public Word word = Word.NULL;

        @Multiline('|')
        public String block = "first\nsecond";

        public Map<String, Word> words = words();
        public Map<String, Object> keys = keys();
        public List<Word> wordList = List.of(Word.on, Word.NULL, Word.plain);
        public List<Object> withNull = Arrays.asList("a", null, 1);

        private static Map<String, Word> words() {
            Map<String, Word> words = new LinkedHashMap<>();
            words.put("yes", Word.on);
            words.put("123", Word.plain);
            words.put("plain", Word.plain);
            return words;
        }

        private static Map<String, Object> keys() {
            Map<String, Object> keys = new LinkedHashMap<>();
            keys.put("null", "~");
            keys.put("~", 1.5);
            keys.put("", "empty");
            keys.put("a: b", List.of(Map.of("1.5", true)));
            // around the longest key written on one line (128 characters, counting the tag's 5)
            for (int length = 121; length <= 129; length++) {
                keys.put("k".repeat(length), length);
            }
            return keys;
        }
    }
}
