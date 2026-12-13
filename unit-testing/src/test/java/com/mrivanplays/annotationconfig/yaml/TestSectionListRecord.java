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
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.TypeToken;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class TestSectionListRecord {

    private static final List<Type> LIST_TYPES = List.of(
            new TypeToken<SectionObjectList<TestObj>>() {}.getType(),
            new TypeToken<SectionObjectList<TestObj2>>() {}.getType(),
            new TypeToken<SectionObjectList<TestObj3>>() {}.getType());

    @BeforeAll
    static void registerSerializers() {
        for (Type type : LIST_TYPES) {
            SerializerRegistry.INSTANCE.registerSerializer(type, new SectionObjectListSerializer<>());
        }
    }

    @AfterAll
    static void unregisterSerializers() {
        for (Type type : LIST_TYPES) {
            SerializerRegistry.INSTANCE.unregisterSerializer(type);
        }
    }

    @Test
    void testDump() {
        Subj s = new Subj();
        String written = YamlConfig.getConfigResolver().dumpToString(s);
        String expected = """
            list:
              foo:
                key: "bar"
                value: "baz"
              bar:
                key: "lorem"
                value: "ipsum"
            """;

        Assertions.assertEquals(expected, written);
    }

    @Test
    void testLoad() {
        String payload = """
            list:
              foo:
                key: "foo"
                value: "bar"
              bar:
                key: "dolor"
                value: "sit"
            """;
        Subj s = new Subj();
        YamlConfig.getConfigResolver().loadFromString(s, payload);

        Map<String, TestObj> map = s.list.getAsMap();

        Assertions.assertEquals("foo", map.get("foo").key());
        Assertions.assertEquals("bar", map.get("foo").value());
        Assertions.assertEquals("dolor", map.get("bar").key());
        Assertions.assertEquals("sit", map.get("bar").value());
    }

    @Test
    void testLoadDifferentCtor() {
        String payload = """
            list:
              aaa:
                key: "bbb"
                value: 5
              ccc:
                key: "ddd"
                value: 6
            """;

        Subj2 s = new Subj2();
        YamlConfig.getConfigResolver().loadFromString(s, payload);

        Map<String, TestObj2> map = s.list.getAsMap();

        Assertions.assertEquals("bbb", map.get("aaa").key());
        Assertions.assertEquals(5, map.get("aaa").value());
        Assertions.assertEquals("ddd", map.get("ccc").key());
        Assertions.assertEquals(6, map.get("ccc").value());
    }

    @Test
    void testEvenDifferentCtorDump() {
        Subj3 s = new Subj3();
        String written = YamlConfig.getConfigResolver().dumpToString(s);

        String expected = """
            list:
              pump:
                super-cool-key: "JAVA"
                num: 25
                persist: true
              llll:
                super-cool-key: "wh"
                num: 34
                persist: false
            """;

        Assertions.assertEquals(expected, written);
    }

    @Test
    void testEvenDifferentCtorLoad() {
        String payload = """
            list:
              foo:
                super-cool-key: "Lepa"
                num: -5
                persist: false

            """;

        Subj3 s = new Subj3();
        YamlConfig.getConfigResolver().loadFromString(s, payload);

        Map<String, TestObj3> map = s.list.getAsMap();

        Assertions.assertEquals("Lepa", map.get("foo").key());
        Assertions.assertEquals(-5, map.get("foo").num());
        Assertions.assertFalse(map.get("foo").persist());
    }

    @Test
    void testNullReadKey() {
        String payload = """
            list:
              foo:
                num: -5
                persist: false

            """;

        Subj3 s = new Subj3();
        YamlConfig.getConfigResolver().loadFromString(s, payload);

        Map<String, TestObj3> map = s.list.getAsMap();

        Assertions.assertNull(map.get("foo").key());
        Assertions.assertEquals(-5, map.get("foo").num());
        Assertions.assertFalse(map.get("foo").persist());
    }

    @Test
    void testNullReadPersistsValue() {
        String payload = """
            list:
              pump:
                num: -5
                persist: false

            """;

        Subj3 s = new Subj3();
        YamlConfig.getConfigResolver()
                .loadFromString(
                        s,
                        payload,
                        ACDefaultSettings.getDefault()
                                .copy()
                                .put(ACDefaultSettings.NULL_READ_HANDLER, NullReadHandleOption.USE_DEFAULT_VALUE));

        TestObj3 pump = s.list.get("pump");
        Assertions.assertNotNull(pump);
        Assertions.assertNotNull(pump.key());
        Assertions.assertEquals(-5, pump.num());
        Assertions.assertFalse(pump.persist());
    }

    record TestObj(String key, String value) {}

    record TestObj2(String key, int value) {

        TestObj2(String key) {
            this(key, -1);
        }
    }

    record TestObj3(@Key("super-cool-key") String key, int num, boolean persist) {

        TestObj3(String key) {
            this(key, -1, false);
        }
    }

    static class Subj {

        public SectionObjectList<TestObj> list = SectionObjectList.newBuilderForType(TestObj.class)
                .defaultValue("foo", new TestObj("bar", "baz"))
                .defaultValue("bar", new TestObj("lorem", "ipsum"))
                .build();
    }

    static class Subj2 {

        public SectionObjectList<TestObj2> list = SectionObjectList.newBuilderForType(TestObj2.class)
                .defaultValue("ipsum", new TestObj2("dolor", 1))
                .defaultValue("sit", new TestObj2("amet", 2))
                .build();
    }

    static class Subj3 {

        public SectionObjectList<TestObj3> list = SectionObjectList.newBuilderForType(TestObj3.class)
                .defaultValue("pump", new TestObj3("JAVA", 25, true))
                .defaultValue("llll", new TestObj3("wh", 34, false))
                .build();
    }
}
