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

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.ConfigSchema;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// What the schema of a config says about its options, sections, collections and objects. What
/// serializers add is in `TestConfigSchema`.
@SuppressWarnings("unused")
class TestSchemaGenerator extends YamlTesting {

    /// Asserts that the JSON of `schema` reads back as [ConfigSchema#asMap()].
    private static void assertReadsBack(ConfigSchema schema) {
        Gson gson = new GsonBuilder()
                .setObjectToNumberStrategy(ToNumberPolicy.BIG_DECIMAL)
                .create();
        Map<?, ?> read = gson.fromJson(schema.toJson(), Map.class);
        Assertions.assertEquals(exactNumbers(schema.asMap()), read);
    }

    /// `value` with every number as the [BigDecimal] Gson reads its JSON as.
    private static Object exactNumbers(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> converted = new LinkedHashMap<>();
            map.forEach((key, entry) -> converted.put(key, exactNumbers(entry)));
            return converted;
        }
        if (value instanceof List<?> list) {
            return list.stream().map(TestSchemaGenerator::exactNumbers).toList();
        }
        if (value instanceof Float f) {
            return new BigDecimal(Float.toString(f));
        }
        return value instanceof Number number ? new BigDecimal(number.toString()) : value;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> properties(Map<String, Object> schema) {
        return (Map<String, Object>) schema.get("properties");
    }

    /// Asserts that the JSON of the schema of `config` is `expected`.
    private static void assertSchema(String expected, Object config) {
        ConfigSchema schema = RESOLVER.schema(config);
        Assertions.assertEquals(expected, schema.toJson());
        assertReadsBack(schema);
    }

    private static Settings reference(String schema) {
        return new Settings().put(ACDefaultSettings.SCHEMA_REFERENCE, schema);
    }

    // <editor-fold desc="Values">

    @Test
    void optionsAreDescribedWithTheirAnnotations() {
        ConfigSchema schema = RESOLVER.schema(new Server());

        Assertions.assertEquals("""
            {
              "$schema": "http://json-schema.org/draft-07/schema#",
              "description": "The server's settings",
              "type": "object",
              "properties": {
                "config-version": {
                  "description": "Don't change this",
                  "type": "integer",
                  "default": 2
                },
                "port": {
                  "description": "The port to listen on\\nbetween 1 and 65535",
                  "type": "integer",
                  "minimum": 1,
                  "maximum": 65535,
                  "default": 25565
                },
                "mode": {
                  "type": "string",
                  "default": "survival",
                  "enum": [
                    "survival",
                    "creative"
                  ]
                },
                "difficulty": {
                  "type": "string",
                  "default": "easy",
                  "examples": [
                    "easy",
                    "hard"
                  ]
                },
                "name": {
                  "description": "Quotes \\"and\\" a back\\\\slash",
                  "type": "string",
                  "default": "server",
                  "minLength": 3,
                  "maxLength": 16
                },
                "level": {
                  "type": "string",
                  "enum": [
                    "easy",
                    "hard"
                  ],
                  "default": "hard"
                },
                "whitelist": {
                  "type": "boolean",
                  "default": true
                },
                "ratio": {
                  "type": "number",
                  "default": 1.5,
                  "minimum": 0.5
                },
                "speed": {
                  "type": "number",
                  "default": 0.25,
                  "maximum": 0.9
                },
                "seed": {
                  "type": "integer",
                  "minimum": -9223372036854775808,
                  "maximum": 9223372036854775807,
                  "default": 42
                },
                "big": {
                  "type": "integer",
                  "default": 7
                },
                "marker": {
                  "type": "string",
                  "default": "#"
                },
                "levels": {
                  "type": "array",
                  "items": {
                    "type": "integer",
                    "minimum": -2147483648,
                    "maximum": 5
                  },
                  "default": [
                    1,
                    2
                  ]
                },
                "dotted": {
                  "type": "object",
                  "properties": {
                    "key": {
                      "type": "string",
                      "default": "value"
                    }
                  }
                }
              }
            }
            """, schema.toJson());
        assertReadsBack(schema);
    }

    @Test
    void theSettingsPassedAreUsed() {
        // in reverse declaration order, as .properties writes them
        Settings settings = new Settings().put(ACDefaultSettings.SHOULD_REVERSE_FIELDS, false);
        Map<String, Object> properties =
                properties(RESOLVER.schema(new Network(), settings).asMap());

        Assertions.assertEquals(List.of("port", "host"), List.copyOf(properties.keySet()));
    }

    @Test
    void matchesBecomesAnAnchoredPattern() {
        ConfigSchema schema = RESOLVER.schema(new Patterned());
        Map<String, Object> properties = properties(schema.asMap());

        // JSON Schema's pattern matches anywhere in the value, @Matches the whole value
        Assertions.assertEquals("^(?:[a-z]+)$", ((Map<?, ?>) properties.get("name")).get("pattern"));
        Map<?, ?> ids = (Map<?, ?>) properties.get("ids");
        Assertions.assertEquals("^(?:[0-9]+)$", ((Map<?, ?>) ids.get("items")).get("pattern"));
        // JavaScript's expressions can't ignore case inside them; an invalid one fails loading
        Assertions.assertFalse(((Map<?, ?>) properties.get("loose")).containsKey("pattern"));
        Assertions.assertFalse(((Map<?, ?>) properties.get("invalid")).containsKey("pattern"));
        assertReadsBack(schema);
    }

    // </editor-fold>

    // <editor-fold desc="Values: subjects">

    enum Level {
        EASY,
        HARD
    }

    @Comment("The server's settings")
    @ConfigVersion(value = 2, comments = "Don't change this")
    static class Server {

        @Comment("The port to listen on")
        @Comment("between 1 and 65535")
        @Min(minInt = 1)
        @Max(maxInt = 65535)
        int port = 25565;

        @OneOf({"survival", "creative"})
        String mode = "survival";

        @OneOf(
                value = {"easy", "hard"},
                ignoreCase = true)
        String difficulty = "easy";

        @Comment("Quotes \"and\" a back\\slash")
        @Min(minInt = 3)
        @Max(maxInt = 16)
        String name = "server";

        Level level = Level.HARD;

        boolean whitelist = true;

        @Min(minDouble = 0.5)
        double ratio = 1.5;

        @Max(maxFloat = 0.9f)
        float speed = 0.25f;

        long seed = 42;

        BigInteger big = BigInteger.valueOf(7);

        char marker = '#';

        @Max(maxInt = 5)
        int[] levels = {1, 2};

        @Key("dotted.key")
        String dotted = "value";

        @Ignore
        int ignored = 1;

        @RawConfig
        DataObject raw;
    }

    static class Patterned {

        @Matches("[a-z]+")
        String name = "a";

        List<@Matches("[0-9]+") String> ids = List.of("1");

        @Matches(value = "[a-z]+", ignoreCase = true)
        String loose = "a";

        @Matches("[")
        String invalid = "a";
    }

    @Comment("The network's settings")
    static class Network {

        String host = "localhost";

        @Min(minInt = 1)
        int port = 80;
    }

    // </editor-fold>

    // <editor-fold desc="Sections">

    @Test
    void sectionsAndDottedKeysAreNested() {
        assertSchema("""
            {
              "$schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "network": {
                  "description": "Where to connect",
                  "type": "object",
                  "properties": {
                    "host": {
                      "type": "string",
                      "default": "localhost"
                    },
                    "port": {
                      "type": "integer",
                      "minimum": 1,
                      "maximum": 2147483647,
                      "default": 80
                    }
                  }
                },
                "limits": {
                  "type": "object",
                  "properties": {
                    "rate": {
                      "type": "integer",
                      "minimum": -2147483648,
                      "maximum": 2147483647,
                      "default": 5
                    },
                    "players": {
                      "type": "integer",
                      "minimum": -2147483648,
                      "maximum": 100,
                      "default": 20
                    }
                  }
                },
                "a": {
                  "type": "object",
                  "properties": {
                    "b": {
                      "type": "object",
                      "properties": {
                        "c": {
                          "type": "string",
                          "default": "deep"
                        }
                      }
                    }
                  }
                }
              }
            }
            """, new Sections());
    }

    @Test
    void dottedNamesAreNestedLikeDottedKeys() {
        assertSchema("""
            {
              "$schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "server": {
                  "type": "object",
                  "properties": {
                    "max": {
                      "type": "object",
                      "properties": {
                        "players": {
                          "type": "integer",
                          "minimum": -2147483648,
                          "maximum": 100,
                          "default": 20
                        }
                      }
                    }
                  }
                },
                "chat": {
                  "type": "object",
                  "properties": {
                    "limits": {
                      "type": "object",
                      "properties": {
                        "rate": {
                          "type": "integer",
                          "minimum": -2147483648,
                          "maximum": 2147483647,
                          "default": 5
                        }
                      }
                    }
                  }
                },
                "spawn": {
                  "type": "object",
                  "properties": {
                    "point": {
                      "type": "object",
                      "properties": {
                        "x": {
                          "type": "integer",
                          "minimum": -2147483648,
                          "maximum": 2147483647,
                          "default": 1
                        },
                        "y": {
                          "type": "integer",
                          "minimum": -2147483648,
                          "maximum": 255,
                          "default": 2
                        }
                      }
                    }
                  }
                }
              }
            }
            """, new DottedNames());
    }

    @Test
    void collectionsAreDescribedDownToTheirElements() {
        assertSchema("""
            {
              "$schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "scores": {
                  "type": "array",
                  "items": {
                    "type": "integer",
                    "minimum": -2147483648,
                    "maximum": 100
                  },
                  "default": [
                    1,
                    2
                  ]
                },
                "teams": {
                  "type": "object",
                  "propertyNames": {
                    "type": "string",
                    "enum": [
                      "red",
                      "blue"
                    ]
                  },
                  "additionalProperties": {
                    "type": "integer",
                    "minimum": -2147483648,
                    "maximum": 2147483647
                  },
                  "default": {
                    "red": 1
                  }
                },
                "groups": {
                  "type": "object",
                  "additionalProperties": {
                    "type": "array",
                    "items": {
                      "type": "string"
                    }
                  },
                  "default": {
                    "admins": [
                      "ivan"
                    ]
                  }
                },
                "wildcard": {
                  "type": "array",
                  "items": {
                    "type": "integer",
                    "minimum": 0,
                    "maximum": 9223372036854775807
                  },
                  "default": [
                    3
                  ]
                },
                "tags": {
                  "type": "array",
                  "items": {
                    "type": "string"
                  },
                  "uniqueItems": true,
                  "default": [
                    "a",
                    "b"
                  ]
                },
                "grid": {
                  "type": "array",
                  "items": {
                    "type": "array",
                    "items": {
                      "type": "string"
                    }
                  },
                  "default": [
                    [
                      "a",
                      "b"
                    ]
                  ]
                },
                "anything": {
                  "default": "text"
                }
              }
            }
            """, new Containers());
    }

    @Test
    void sizeBoundsBecomeItemAndPropertyCounts() {
        ConfigSchema schema = RESOLVER.schema(new Sized());
        Map<String, Object> properties = properties(schema.asMap());

        Map<?, ?> names = (Map<?, ?>) properties.get("names");
        Assertions.assertEquals(1L, names.get("minItems"));
        Assertions.assertEquals(3L, names.get("maxItems"));
        Assertions.assertEquals(2L, ((Map<?, ?>) properties.get("slots")).get("maxItems"));
        Map<?, ?> ranks = (Map<?, ?>) properties.get("ranks");
        Assertions.assertEquals(1L, ranks.get("minProperties"));
        Assertions.assertEquals(5L, ranks.get("maxProperties"));
        // an annotation before an array bounds its elements, not its length
        Map<?, ?> weights = (Map<?, ?>) properties.get("weights");
        Assertions.assertFalse(weights.containsKey("maxItems"));
        Assertions.assertEquals(10, ((Map<?, ?>) weights.get("items")).get("maximum"));
        assertReadsBack(schema);
    }

    @Test
    void recordsAndCustomDataTypesAreDescribedAsTheyAreWritten() {
        assertSchema("""
            {
              "$schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "spawn": {
                  "type": "object",
                  "properties": {
                    "x": {
                      "type": "integer",
                      "minimum": -2147483648,
                      "maximum": 2147483647,
                      "default": 0
                    },
                    "y": {
                      "type": "integer",
                      "minimum": -2147483648,
                      "maximum": 255,
                      "default": 64
                    }
                  }
                },
                "single": {
                  "type": "string",
                  "default": "one"
                },
                "wrapper": {
                  "type": "string",
                  "default": "wrapped"
                },
                "item": {
                  "type": "object",
                  "properties": {
                    "id": {
                      "description": "The item's id",
                      "type": "string",
                      "default": "stone"
                    },
                    "amount": {
                      "type": "integer",
                      "minimum": -2147483648,
                      "maximum": 2147483647,
                      "default": 1
                    },
                    "next": {}
                  }
                },
                "points": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "x": {
                        "type": "integer",
                        "minimum": -2147483648,
                        "maximum": 2147483647
                      },
                      "y": {
                        "type": "integer",
                        "minimum": -2147483648,
                        "maximum": 255
                      }
                    }
                  },
                  "default": [
                    {
                      "x": 1,
                      "y": 2
                    }
                  ]
                }
              }
            }
            """, new DataTypes());
    }

    @Test
    void polymorphicValuesAreAnyOfTheirImplementations() {
        assertSchema("""
            {
              "$schema": "http://json-schema.org/draft-07/schema#",
              "type": "object",
              "properties": {
                "shape": {
                  "type": "object",
                  "properties": {
                    "type": {
                      "type": "string",
                      "enum": [
                        "circle",
                        "square"
                      ]
                    }
                  },
                  "anyOf": [
                    {
                      "description": "A circle",
                      "properties": {
                        "type": {
                          "const": "circle"
                        },
                        "radius": {
                          "type": "integer",
                          "minimum": 1,
                          "maximum": 2147483647,
                          "default": 1
                        }
                      }
                    },
                    {
                      "properties": {
                        "type": {
                          "const": "square"
                        },
                        "side": {
                          "type": "integer",
                          "minimum": -2147483648,
                          "maximum": 2147483647
                        }
                      }
                    }
                  ]
                },
                "shapes": {
                  "type": "array",
                  "items": {
                    "type": "object",
                    "properties": {
                      "kind": {
                        "type": "string",
                        "enum": [
                          "circle",
                          "square"
                        ]
                      }
                    },
                    "anyOf": [
                      {
                        "description": "A circle",
                        "properties": {
                          "kind": {
                            "const": "circle"
                          },
                          "radius": {
                            "type": "integer",
                            "minimum": 1,
                            "maximum": 2147483647
                          }
                        }
                      },
                      {
                        "properties": {
                          "kind": {
                            "const": "square"
                          },
                          "side": {
                            "type": "integer",
                            "minimum": -2147483648,
                            "maximum": 2147483647
                          }
                        }
                      }
                    ]
                  },
                  "default": [
                    {
                      "kind": "square",
                      "side": 2
                    }
                  ]
                }
              }
            }
            """, new Shapes());
    }

    // </editor-fold>

    // <editor-fold desc="Sections: subjects">

    @Polymorphic({
        @Polymorphic.Subtype(name = "circle", type = Circle.class),
        @Polymorphic.Subtype(name = "square", type = Square.class)
    })
    interface Shape {}

    static class Sections {

        @Comment("Where to connect")
        @ConfigObject
        Network network = new Network();

        @ConfigObject
        Limits limits = new Limits();

        @Key("limits.players")
        @Max(maxInt = 100)
        int players = 20;

        @Key("a.b.c")
        String deep = "deep";
    }

    @Key.Naming(Key.Naming.Style.DOTTED)
    static class DottedNames {

        @Max(maxInt = 100)
        int serverMaxPlayers = 20;

        @ConfigObject
        Limits chatLimits = new Limits();

        Point spawnPoint = new Point(1, 2);
    }

    static class Limits {

        int rate = 5;
    }

    static class Containers {

        List<@Max(maxInt = 100) Integer> scores = new ArrayList<>(List.of(1, 2));

        Map<@OneOf({"red", "blue"}) String, Integer> teams = new LinkedHashMap<>(Map.of("red", 1));

        Map<String, List<String>> groups = new LinkedHashMap<>(Map.of("admins", List.of("ivan")));

        List<? extends @Min(minLong = 0) Long> wildcard = new ArrayList<>(List.of(3L));

        Set<String> tags = new LinkedHashSet<>(List.of("a", "b"));

        String[][] grid = {{"a", "b"}};

        Object anything = "text";
    }

    record Point(int x, @Max(maxInt = 255) int y) {}

    record Single(String value) {}

    static class Wrapper {

        String value = "wrapped";
    }

    static class Item {

        @Comment("The item's id")
        String id = "stone";

        int amount = 1;

        Item next;
    }

    static class DataTypes {

        Point spawn = new Point(0, 64);

        Single single = new Single("one");

        Wrapper wrapper = new Wrapper();

        Item item = new Item();

        List<Point> points = new ArrayList<>(List.of(new Point(1, 2)));
    }

    @Comment("A circle")
    static class Circle implements Shape {

        @Min(minInt = 1)
        int radius = 1;
    }

    static class Square implements Shape {

        int side = 2;
    }

    static class Shapes {

        Shape shape = new Circle();

        @Polymorphic(
                discriminator = "kind",
                value = {
                    @Polymorphic.Subtype(name = "circle", type = Circle.class),
                    @Polymorphic.Subtype(name = "square", type = Square.class)
                })
        List<Shape> shapes = new ArrayList<>(List.of(new Square()));
    }

    static class Sized {

        @Min(minInt = 1)
        @Max(maxInt = 3)
        List<String> names = List.of("a");

        int @Max(maxInt = 2) [] slots = {1};

        @Min(minInt = 1)
        @Max(maxInt = 5)
        Map<String, Integer> ranks = Map.of("a", 1);

        @Max(maxInt = 10)
        int[] weights = {1};
    }

    // </editor-fold>

    // <editor-fold desc="Dotted keys into sections">

    @Test
    @SuppressWarnings("unchecked")
    void aDottedKeyBeforeItsSectionIsMergedIntoIt() {
        Map<String, Object> outer =
                (Map<String, Object>) schemaOf(new DottedFirst()).get("a");
        Map<String, Object> inner = (Map<String, Object>) ((Map<String, Object>) outer.get("properties")).get("b");
        Assertions.assertEquals("The outer section", outer.get("description"));
        Assertions.assertEquals("The inner section", inner.get("description"));
        Assertions.assertEquals(
                List.of("y", "x"), List.copyOf(((Map<String, Object>) inner.get("properties")).keySet()));
    }

    // </editor-fold>

    // <editor-fold desc="Dotted keys into sections: subjects">

    static class DottedFirst {

        @Key("a.b.y")
        int y = 1;

        @Comment("The outer section")
        @ConfigObject
        OuterSection a = new OuterSection();
    }

    static class OuterSection {

        @Comment("The inner section")
        @ConfigObject
        InnerSection b = new InnerSection();
    }

    static class InnerSection {
        int x = 1;
    }

    // </editor-fold>

    // <editor-fold desc="Reference">

    @Test
    void aReferenceWithALineBreakIsRejected() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> dump(new Referenced(), reference("a.json\n# injected")));

        Assertions.assertTrue(e.getMessage().contains("line break"), e.getMessage());
    }

    // </editor-fold>

    // <editor-fold desc="Reference: subjects">

    @Comment("The server's settings")
    @ConfigVersion(1)
    static class Referenced {

        int port = 25565;

        String motd = "hi";
    }

    // </editor-fold>
}
