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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mrivanplays.annotationconfig.core.resolver.key.DottedResolver;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// An immutable data object reads the map it holds only when it is accessed. It has to behave as
/// one that wrapped the whole map up front, as mutable data objects still do.
///
/// [DataObject#renameKey(String,String)], which migrations use to rename options.
///
/// [DataObject#renameDottedKey(String,String,KeyResolver)] with the key resolvers of the formats:
/// `KeyResolver.DEFAULT` (`.properties`), [DottedResolver] (YAML, JSON) and one that reads a dotted
/// key as one key first, as TOML's does. The values are shaped as each format's parser reads them;
/// the migration scenarios run it through the formats themselves.
class TestDataObject {

    /// `actual` fails as `expected` does, with the same message.
    private static void assertSameFailure(Runnable expected, Runnable actual) {
        NumberFormatException expectedFailure = assertThrows(NumberFormatException.class, expected::run);
        NumberFormatException actualFailure = assertThrows(NumberFormatException.class, actual::run);
        assertEquals(expectedFailure.getMessage(), actualFailure.getMessage());
    }

    private static Map<Object, Object> source() {
        Map<Object, Object> inner = new LinkedHashMap<>();
        inner.put("b", 2);
        inner.put(3, "number key");
        Map<Object, Object> source = new LinkedHashMap<>();
        source.put("a", inner);
        source.put("list", List.of(1, 2));
        source.put(1, "one");
        return source;
    }

    private static final KeyResolver DOTTED = DottedResolver.getInstance();

    // as TomlConfig's: 'server.port' = 1, how 3.0.x wrote it, is read first, then the tables
    private static final KeyResolver WHOLE_KEY_FIRST = new KeyResolver() {
        @Override
        public @Nullable Object unbox(@NonNull String key, @NonNull Map<String, @Nullable Object> values) {
            Object value = values.get(key);
            return value != null ? value : DOTTED.unbox(key, values);
        }

        @Override
        public void boxTo(@NonNull String key, @Nullable Object value, @NonNull Map<String, @Nullable Object> values) {
            DOTTED.boxTo(key, value, values);
        }
    };

    /// A mutable data object with the keys and values `keysAndValues`, in that order.
    private static DataObject of(Object... keysAndValues) {
        return new DataObject(map(keysAndValues), false);
    }

    /// A mutable map with the keys and values `keysAndValues`, in that order.
    private static Map<String, Object> map(Object... keysAndValues) {
        Map<String, Object> values = new LinkedHashMap<>();
        for (int i = 0; i < keysAndValues.length; i += 2) {
            values.put((String) keysAndValues[i], keysAndValues[i + 1]);
        }
        return values;
    }

    // <editor-fold desc="Getters">

    @Test
    void getListKeepsSubclassesOfTheTypeAndSkipsNulls() {
        DataObject data = new DataObject(Arrays.asList(1, 2L, "text", null, 3.5));
        assertEquals(List.of(1, 2L, 3.5), data.getList(Number.class));
        assertEquals(List.of("text"), data.getList(String.class));
    }

    @Test
    void getAsCharReadsOneCharacterStrings() {
        assertEquals('a', new DataObject("a").getAsChar());
        assertEquals('b', new DataObject('b').getAsChar());
        assertThrows(IllegalArgumentException.class, () -> new DataObject("ab").getAsChar());
    }

    @Test
    void bigNumbersAreReadExactly() {
        String decimal = "0.1000000000000000055511151231257827";
        assertEquals(new BigDecimal(decimal), new DataObject(decimal).getAsBigDecimal());
        String integer = "123456789012345678901234567890";
        assertEquals(new BigInteger(integer), new DataObject(integer).getAsBigInteger());
    }

    @Test
    void numberGettersReadNumbersAsFieldsDo() {
        // a whole number that a format read as a decimal; the getters failed to parse "1.0" before
        assertEquals(1, new DataObject(1.0).getAsInt());
        assertEquals(2L, new DataObject(new BigDecimal("2.0")).getAsLong());
        assertEquals((short) 3, new DataObject("3.9").getAsShort());
        assertEquals((byte) 4, new DataObject(4.0f).getAsByte());
        assertEquals(BigInteger.valueOf(5), new DataObject(5.5).getAsBigInteger());
        assertEquals(2_000_000_000, new DataObject(2.0E9).getAsInt());
        assertEquals(0.1, new DataObject(new BigDecimal("0.1")).getAsDouble());
        assertEquals(3.11f, new DataObject(3.11f).getAsFloat());
        // no number is still an error
        assertThrows(NumberFormatException.class, () -> new DataObject("abc").getAsInt());
        assertThrows(NumberFormatException.class, () -> new DataObject("").getAsLong());
        assertThrows(NumberFormatException.class, () -> new DataObject((Object) null).getAsDouble());
    }

    @Test
    void wholeNumbersAreConvertedAsTheirTextIs() {
        // Gson and Jackson's TOML parser read numbers as BigDecimal, which is converted without its
        // text: cut at the decimal point, towards zero, as the text is
        assertEquals(8080, new DataObject(new BigDecimal("8080")).getAsInt());
        assertEquals(8080, new DataObject(new BigDecimal("8080.9")).getAsInt());
        assertEquals(-8080, new DataObject(new BigDecimal("-8080.9")).getAsInt());
        assertEquals(0, new DataObject(new BigDecimal("-0.5")).getAsInt());
        assertEquals(1000, new DataObject(new BigDecimal("1E+3")).getAsInt());
        assertEquals(0L, new DataObject(new BigDecimal("0E-10")).getAsLong());
        // other whole numbers too: YAML reads small integers as Integer, also for a long
        assertEquals(7L, new DataObject(7).getAsLong());
        assertEquals((byte) -128, new DataObject(-128).getAsByte());
        assertEquals((short) 32767, new DataObject(32767L).getAsShort());
        assertEquals(BigInteger.valueOf(12), new DataObject(new BigDecimal("12.7")).getAsBigInteger());
        // the ends of long's range, which go through the text
        assertEquals(Long.MIN_VALUE, new DataObject(Long.MIN_VALUE).getAsLong());
        assertEquals(Long.MAX_VALUE, new DataObject(new BigDecimal("9223372036854775807")).getAsLong());
        assertEquals(
                new BigInteger("123456789012345678901234567890"),
                new DataObject(new BigDecimal("123456789012345678901234567890.5")).getAsBigInteger());
    }

    @SuppressWarnings({"DataFlowIssue", "ResultOfMethodCallIgnored"}) // on purpose
    @Test
    void wholeNumbersOutOfRangeFailAsTheirTextDoes() {
        assertSameFailure(
                () -> Integer.parseInt("2147483648"), () -> new DataObject(new BigDecimal("2147483648")).getAsInt());
        assertSameFailure(() -> Integer.parseInt("5000000000"), () -> new DataObject(5_000_000_000L).getAsInt());
        assertSameFailure(() -> Byte.parseByte("300"), () -> new DataObject(300).getAsByte());
        assertSameFailure(() -> Short.parseShort("-40000"), () -> new DataObject(-40000).getAsShort());
        assertSameFailure(
                () -> Long.parseLong("9223372036854775808"),
                () -> new DataObject(BigInteger.ONE.shiftLeft(63)).getAsLong());
    }

    @Test
    void getAsBooleanReadsYesAndOn() {
        assertTrue(new DataObject(true).getAsBoolean());
        assertTrue(new DataObject("TRUE").getAsBoolean());
        // yes and on were read as false before
        assertTrue(new DataObject("yes").getAsBoolean());
        assertTrue(new DataObject("On").getAsBoolean());
        assertFalse(new DataObject("no").getAsBoolean());
        assertFalse(new DataObject("off").getAsBoolean());
        // anything else is false, as it was
        assertFalse(new DataObject("ture").getAsBoolean());
    }

    @Test
    void anEmptyDataObjectIsAnEmptyMap() {
        DataObject empty = new DataObject();
        // it was a single value, null, and not empty before
        assertFalse(empty.isSingleValue());
        assertTrue(empty.isEmpty());
        assertEquals(Map.of(), empty.getAsMap());
        assertEquals(new DataObject(Map.of()), empty);
    }

    @Test
    void getAsMapOfASingleValueIsMutable() {
        Map<String, Object> map = new DataObject("value").getAsMap();
        map.put("key", 1);
        assertEquals(Map.of("key", 1), map);
    }

    // </editor-fold>

    // <editor-fold desc="Maps">

    @Test
    void immutableAndMutableDataObjectsAreEqual() {
        DataObject immutable = new DataObject(source(), true);
        DataObject mutable = new DataObject(source(), false);
        Assertions.assertEquals(mutable, immutable);
        Assertions.assertEquals(immutable, mutable);
        Assertions.assertEquals(mutable.hashCode(), immutable.hashCode());
        Assertions.assertEquals(mutable.getAsMap(), immutable.getAsMap());
    }

    @Test
    void keysAreReadAsText() {
        DataObject data = new DataObject(source(), true);
        Assertions.assertEquals("one", Objects.requireNonNull(data.get("1")).getAsObject());
        Assertions.assertTrue(data.has("1"));
        Assertions.assertEquals(
                "number key",
                Objects.requireNonNull(Objects.requireNonNull(data.get("a")).get("3"))
                        .getAsObject());
        Map<String, Object> map = data.getAsMap();
        Assertions.assertEquals(Map.of("b", 2, "3", "number key"), map.get("a"));
        Assertions.assertEquals("one", map.get("1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void getAsMapIsACopy() {
        Map<Object, Object> source = source();
        DataObject data = new DataObject(source, true);
        Map<String, Object> map = data.getAsMap();
        map.put("added", true);
        ((Map<String, Object>) map.get("a")).put("added", true);
        Assertions.assertFalse(source.containsKey("added"));
        Assertions.assertFalse(((Map<?, ?>) source.get("a")).containsKey("added"));
        Assertions.assertFalse(data.has("added"));
        Assertions.assertEquals(source(), new LinkedHashMap<>(source));
    }

    @Test
    void emptyAndSingleValues() {
        DataObject empty = new DataObject(Map.of(), true);
        Assertions.assertFalse(empty.isSingleValue());
        Assertions.assertTrue(empty.isEmpty());
        Assertions.assertEquals(Map.of(), empty.getAsMap());

        DataObject map = new DataObject(Map.of("a", 1), true);
        Assertions.assertFalse(map.isSingleValue());
        Assertions.assertFalse(map.isEmpty());

        DataObject single = new DataObject("value", true);
        Assertions.assertTrue(single.isSingleValue());
        Assertions.assertFalse(single.isEmpty());
        Assertions.assertEquals(Map.of(), single.getAsMap());
    }

    @Test
    void immutableDataObjectsCannotBeChanged() {
        DataObject data = new DataObject(source(), true);
        Assertions.assertThrows(UnsupportedOperationException.class, () -> data.put("x", "y"));
        Assertions.assertThrows(UnsupportedOperationException.class, () -> data.remove("a"));
        Assertions.assertThrows(
                UnsupportedOperationException.class,
                () -> Objects.requireNonNull(data.get("a")).put("x", 1));
    }

    @Test
    void getAsMapKeepsBigNumbers() {
        // getAsMap() turned a BigDecimal into a double and a BigInteger into an int, which threw
        // beyond the int range
        BigDecimal decimal = new BigDecimal("0.12345678901234567890");
        BigInteger integer = new BigInteger("123456789012345678901234567890");
        Map<String, Object> values = Map.of("decimal", decimal, "integer", integer);
        Map<String, Object> map = new DataObject(values).getAsMap();
        Assertions.assertEquals(decimal, map.get("decimal"));
        Assertions.assertEquals(integer, map.get("integer"));
    }

    // </editor-fold>

    // <editor-fold desc="renameKey">

    @Test
    void theValueMovesToTheNewKey() {
        DataObject data = of("port", 25565, "motd", "Hello");
        Assertions.assertTrue(data.renameKey("port", "server-port"));
        // the renamed key comes last
        Assertions.assertEquals(
                List.of("motd", "server-port"), List.copyOf(data.getAsMap().keySet()));
        Assertions.assertEquals(
                25565, Objects.requireNonNull(data.get("server-port")).getAsInt());
        Assertions.assertFalse(data.has("port"));
    }

    @Test
    void aSectionMovesWithItsValues() {
        DataObject data = of("server", Map.of("port", 25565));
        Assertions.assertTrue(data.renameKey("server", "network"));
        Assertions.assertEquals(Map.of("network", Map.of("port", 25565)), data.getAsMap());
    }

    @Test
    void aNullValueIsMoved() {
        DataObject data = of("port", null);
        Assertions.assertTrue(data.renameKey("port", "server-port"));
        Assertions.assertTrue(data.has("server-port"));
        Assertions.assertNull(Objects.requireNonNull(data.get("server-port")).getAsObject());
        Assertions.assertFalse(data.has("port"));
    }

    @Test
    void aMissingKeyChangesNothing() {
        DataObject data = of("motd", "Hello");
        Assertions.assertFalse(data.renameKey("port", "server-port"));
        Assertions.assertEquals(Map.of("motd", "Hello"), data.getAsMap());
    }

    @Test
    void aValueUnderTheNewKeyIsKept() {
        DataObject data = of("port", 1, "server-port", 2);
        Assertions.assertTrue(data.renameKey("port", "server-port"));
        Assertions.assertEquals(Map.of("server-port", 2), data.getAsMap());
    }

    @Test
    void renamingAKeyToItselfChangesNothing() {
        DataObject data = of("port", 1, "motd", "Hello");
        Assertions.assertTrue(data.renameKey("port", "port"));
        Assertions.assertFalse(data.renameKey("missing", "missing"));
        Assertions.assertEquals(
                List.of("port", "motd"), List.copyOf(data.getAsMap().keySet()));
    }

    @Test
    void aDottedKeyIsOneKeyOfThisDataObject() {
        // as in YAML, JSON and TOML: server.port is the key port of the section server
        DataObject nested = of("server", Map.of("port", 1));
        Assertions.assertFalse(nested.renameKey("server.port", "server.server-port"));
        // as in .properties: server.port is one key
        DataObject flat = of("server.port", 1);
        Assertions.assertTrue(flat.renameKey("server.port", "server.server-port"));
        Assertions.assertEquals(Map.of("server.server-port", 1), flat.getAsMap());
    }

    @Test
    void anEmptyKeyIsRejected() {
        DataObject data = of("port", 1);
        IllegalArgumentException emptyFrom =
                Assertions.assertThrows(IllegalArgumentException.class, () -> data.renameKey("", "server-port"));
        Assertions.assertEquals("The key 'from' of renameKey is empty", emptyFrom.getMessage());
        IllegalArgumentException emptyTo =
                Assertions.assertThrows(IllegalArgumentException.class, () -> data.renameKey("port", ""));
        Assertions.assertEquals("The key 'to' of renameKey is empty", emptyTo.getMessage());
        // nothing was moved
        Assertions.assertEquals(Map.of("port", 1), data.getAsMap());

        // checked first: an immutable data object fails for the empty key, not for being immutable
        DataObject immutable = new DataObject(Map.of("port", 1), true);
        Assertions.assertThrows(IllegalArgumentException.class, () -> immutable.renameKey("", "a"));
    }

    @Test
    void onlyAMutableMapCanBeChanged() {
        DataObject immutable = new DataObject(Map.of("port", 1), true);
        Assertions.assertThrows(UnsupportedOperationException.class, () -> immutable.renameKey("port", "server-port"));
        Assertions.assertThrows(IllegalArgumentException.class, () -> new DataObject("value").renameKey("a", "b"));
    }

    // </editor-fold>

    // <editor-fold desc="transformKey">

    @Test
    void transformKeyReplacesTheValueInItsPlace() {
        DataObject data = of("timeout", 30, "server.port", 1);
        assertTrue(data.transformKey("timeout", old -> old.getAsLong() + "s"));
        // a dotted key is one key
        assertTrue(data.transformKey("server.port", _ -> new DataObject(2)));
        assertEquals(map("timeout", "30s", "server.port", 2), data.getAsMap());
        assertEquals(
                List.of("timeout", "server.port"), List.copyOf(data.getAsMap().keySet()));
    }

    @Test
    void transformKeySkipsMissingAndNullValues() {
        DataObject data = of("timeout", null, "server", map("port", 1));
        for (String key : List.of("missing", "timeout", "server.port")) {
            assertFalse(data.transformKey(key, _ -> {
                throw new AssertionError(key);
            }));
        }
        assertEquals(map("timeout", null, "server", map("port", 1)), data.getAsMap());
    }

    @Test
    void transformKeyChangesASectionOnlyIfTheTransformationSucceeds() {
        DataObject data = of("server", map("port", 1));
        IllegalArgumentException failure = new IllegalArgumentException("bad port");
        IllegalArgumentException thrown = assertThrows(
                IllegalArgumentException.class,
                () -> data.transformKey("server", server -> {
                    server.put("host", "localhost");
                    throw failure;
                }));
        assertEquals("Can't transform 'server': bad port", thrown.getMessage());
        Assertions.assertSame(failure, thrown.getCause());
        assertEquals(map("server", map("port", 1)), data.getAsMap());

        assertTrue(data.transformKey("server", server -> {
            server.put("host", "localhost");
            return server;
        }));
        assertEquals(map("server", map("port", 1, "host", "localhost")), data.getAsMap());
    }

    @Test
    void transformKeyRejectsInvalidUses() {
        DataObject data = of("timeout", 30);
        assertThrows(IllegalArgumentException.class, () -> data.transformKey("", old -> old));
        //noinspection DataFlowIssue: on purpose
        assertThrows(NullPointerException.class, () -> data.transformKey("timeout", _ -> null));
        assertEquals(map("timeout", 30), data.getAsMap());
        DataObject immutable = new DataObject(data.getAsMap(), true);
        assertThrows(UnsupportedOperationException.class, () -> immutable.transformKey("timeout", old -> old));
        DataObject scalar = new DataObject(30);
        assertThrows(IllegalArgumentException.class, () -> scalar.transformKey("timeout", old -> old));
    }

    // </editor-fold>

    // <editor-fold desc="transformDottedKey">

    @Test
    void transformsNestedAndFlatOptions() {
        DataObject nested = of("network", map("timeout", 30, "port", 25565));
        assertTrue(nested.transformDottedKey("network.timeout", DOTTED, old -> old.getAsLong() + "s"));
        assertEquals(map("network", map("timeout", "30s", "port", 25565)), nested.getAsMap());

        DataObject flat = of("network.timeout", "30");
        assertTrue(flat.transformDottedKey("network.timeout", KeyResolver.DEFAULT, old -> old.getAsLong() + "s"));
        assertEquals(map("network.timeout", "30s"), flat.getAsMap());
    }

    @Test
    void transformsOnlyTheEntryReadEvenWhenBothValuesAreIdentical() {
        DataObject data = of("server.port", 1, "server", map("port", 1));
        assertTrue(data.transformDottedKey("server.port", WHOLE_KEY_FIRST, _ -> 2));
        assertEquals(map("server.port", 2, "server", map("port", 1)), data.getAsMap());
        assertTrue(data.transformDottedKey("server.port", DOTTED, _ -> new DataObject(3)));
        assertEquals(map("server.port", 2, "server", map("port", 3)), data.getAsMap());
    }

    @Test
    void canEditAndReturnASection() {
        DataObject data = of("network", map("server", map("port", 1)));
        assertTrue(data.transformDottedKey("network.server", DOTTED, server -> {
            server.put("host", "localhost");
            return server;
        }));
        assertEquals(map("network", map("server", map("port", 1, "host", "localhost"))), data.getAsMap());
    }

    @Test
    void missingNullAndBlockedKeysSkipTheTransformation() {
        DataObject data = of("server", 1, "timeout", null);
        for (String key : List.of("missing", "timeout", "server.port")) {
            assertFalse(data.transformDottedKey(key, DOTTED, _ -> {
                throw new AssertionError(key);
            }));
        }
        assertEquals(map("server", 1, "timeout", null), data.getAsMap());
    }

    @Test
    void aFailedTransformationNamesTheKeyAndChangesNothing() {
        DataObject data = of("network", map("timeout", "soon"));
        DataObject network = data.get("network");
        IllegalArgumentException thrown = assertThrows(
                IllegalArgumentException.class,
                () -> data.transformDottedKey("network", DOTTED, section -> {
                    section.put("host", "localhost");
                    return Objects.requireNonNull(section.get("timeout")).getAsLong();
                }));
        Assertions.assertInstanceOf(NumberFormatException.class, thrown.getCause());
        assertEquals("Can't transform 'network': " + thrown.getCause().getMessage(), thrown.getMessage());
        Assertions.assertSame(network, data.get("network"));
        assertEquals(map("network", map("timeout", "soon")), data.getAsMap());
    }

    @Test
    void rejectsInvalidTransformations() {
        DataObject data = of("timeout", 30);
        assertThrows(IllegalArgumentException.class, () -> data.transformDottedKey("", DOTTED, old -> old));
        //noinspection DataFlowIssue: on purpose
        assertThrows(NullPointerException.class, () -> data.transformDottedKey("timeout", DOTTED, _ -> null));
        assertEquals(map("timeout", 30), data.getAsMap());
        DataObject immutable = new DataObject(data.getAsMap(), true);
        assertThrows(
                UnsupportedOperationException.class, () -> immutable.transformDottedKey("timeout", DOTTED, old -> old));
        DataObject scalar = new DataObject(30);
        assertThrows(IllegalArgumentException.class, () -> scalar.transformDottedKey("timeout", DOTTED, old -> old));
    }

    // </editor-fold>

    // <editor-fold desc="renameDottedKey: Sections">

    @Test
    void anOptionMovesBetweenSections() {
        DataObject data = of("server", map("host", "example.org", "port", 25565));
        Assertions.assertTrue(data.renameDottedKey("server.port", "network.port", DOTTED));
        Assertions.assertEquals(
                map("server", map("host", "example.org"), "network", map("port", 25565)), data.getAsMap());
    }

    @Test
    void aSectionLeftEmptyIsRemoved() {
        DataObject data = of("a", map("b", map("c", 1)), "d", 2);
        Assertions.assertTrue(data.renameDottedKey("a.b.c", "e", DOTTED));
        Assertions.assertEquals(map("d", 2, "e", 1), data.getAsMap());
    }

    @Test
    void aTopLevelOptionMovesIntoASection() {
        DataObject nested = of("port", 25565);
        Assertions.assertTrue(nested.renameDottedKey("port", "network.port", DOTTED));
        Assertions.assertEquals(map("network", map("port", 25565)), nested.getAsMap());

        // .properties reads network.port as one key, so it is written as one
        DataObject flat = of("port", 25565);
        Assertions.assertTrue(flat.renameDottedKey("port", "network.port", KeyResolver.DEFAULT));
        Assertions.assertEquals(map("network.port", 25565), flat.getAsMap());
    }

    @Test
    void anOptionInASectionMovesToTheTopLevel() {
        DataObject data = of("server", map("port", 25565));
        Assertions.assertTrue(data.renameDottedKey("server.port", "port", DOTTED));
        Assertions.assertEquals(map("port", 25565), data.getAsMap());
    }

    @Test
    void aWholeSectionMoves() {
        DataObject data = of("server", map("network", map("port", 1, "host", "a")));
        Assertions.assertTrue(data.renameDottedKey("server.network", "network", DOTTED));
        Assertions.assertEquals(map("network", map("port", 1, "host", "a")), data.getAsMap());
    }

    // </editor-fold>

    // <editor-fold desc="renameDottedKey: Keys read as one key">

    @Test
    void aDottedKeyReadAsOneKeyIsMovedAsOne() {
        DataObject data = of("server.host", "example.org", "server.port", 25565);
        Assertions.assertTrue(data.renameDottedKey("server.port", "network.port", KeyResolver.DEFAULT));
        Assertions.assertEquals(map("server.host", "example.org", "network.port", 25565), data.getAsMap());
    }

    @Test
    void aSectionIsNotReadByAResolverOfWholeKeys() {
        DataObject data = of("server", map("port", 25565));
        Assertions.assertFalse(data.renameDottedKey("server.port", "network.port", KeyResolver.DEFAULT));
        Assertions.assertEquals(map("server", map("port", 25565)), data.getAsMap());
    }

    @Test
    void aResolverThatReadsWholeKeysFirstMovesEither() {
        // a TOML file of 3.0.x: one quoted key, written back as a table
        DataObject quoted = of("server.port", 25565);
        Assertions.assertTrue(quoted.renameDottedKey("server.port", "network.port", WHOLE_KEY_FIRST));
        Assertions.assertEquals(map("network", map("port", 25565)), quoted.getAsMap());

        DataObject table = of("server", map("port", 25565));
        Assertions.assertTrue(table.renameDottedKey("server.port", "network.port", WHOLE_KEY_FIRST));
        Assertions.assertEquals(map("network", map("port", 25565)), table.getAsMap());
    }

    @Test
    void theValueTheResolverReadIsTheOneMoved() {
        // both hold 1, which is one cached Integer: the resolver reads the table, so it moves
        DataObject data = of("server.port", 1, "server", map("port", 1));
        Assertions.assertTrue(data.renameDottedKey("server.port", "network.port", DOTTED));
        Assertions.assertEquals(map("server.port", 1, "network", map("port", 1)), data.getAsMap());
    }

    // </editor-fold>

    // <editor-fold desc="renameDottedKey: Existing and missing values">

    @Test
    void aValueUnderTheNewDottedKeyIsKept() {
        DataObject data = of("server", map("port", 1), "network", map("port", 2, "host", "a"));
        Assertions.assertTrue(data.renameDottedKey("server.port", "network.port", DOTTED));
        Assertions.assertEquals(map("network", map("port", 2, "host", "a")), data.getAsMap());
    }

    @Test
    void anExistingSectionGetsTheValue() {
        DataObject data = of("server", map("port", 1), "network", map("host", "a"));
        Assertions.assertTrue(data.renameDottedKey("server.port", "network.port", DOTTED));
        Assertions.assertEquals(map("network", map("host", "a", "port", 1)), data.getAsMap());
    }

    @Test
    void aMissingDottedKeyChangesNothing() {
        DataObject data = of("server", map("host", "a"));
        Assertions.assertFalse(data.renameDottedKey("server.port", "network.port", DOTTED));
        Assertions.assertFalse(data.renameDottedKey("client.port", "network.port", DOTTED));
        Assertions.assertEquals(map("server", map("host", "a")), data.getAsMap());
    }

    @Test
    void aKeyWhoseSectionIsAValueIsMissing() {
        DataObject data = of("server", 5);
        Assertions.assertFalse(data.renameDottedKey("server.port", "network.port", DOTTED));
        Assertions.assertEquals(map("server", 5), data.getAsMap());
    }

    @Test
    void aNewKeyWhoseSectionIsAValueFailsWithoutChanges() {
        DataObject data = of("server", map("port", 1), "network", "lan");
        DataObject server = data.get("server");
        IllegalArgumentException error = Assertions.assertThrows(
                IllegalArgumentException.class, () -> data.renameDottedKey("server.port", "network.port", DOTTED));
        Assertions.assertTrue(error.getMessage().contains("'network'"), error.getMessage());
        Assertions.assertEquals(map("server", map("port", 1), "network", "lan"), data.getAsMap());
        // nothing was rebuilt either
        Assertions.assertSame(server, data.get("server"));
    }

    @Test
    void renamingADottedKeyToItselfChangesNothing() {
        DataObject data = of("server", map("port", 1));
        Assertions.assertTrue(data.renameDottedKey("server.port", "server.port", DOTTED));
        Assertions.assertFalse(data.renameDottedKey("server.host", "server.host", DOTTED));
        Assertions.assertEquals(map("server", map("port", 1)), data.getAsMap());
    }

    // </editor-fold>

    // <editor-fold desc="renameDottedKey: Invalid calls">

    @Test
    void anEmptyDottedKeyIsRejected() {
        DataObject data = of("port", 1);
        IllegalArgumentException emptyFrom =
                Assertions.assertThrows(IllegalArgumentException.class, () -> data.renameDottedKey("", "a", DOTTED));
        Assertions.assertEquals("The key 'from' of renameDottedKey is empty", emptyFrom.getMessage());
        IllegalArgumentException emptyTo =
                Assertions.assertThrows(IllegalArgumentException.class, () -> data.renameDottedKey("port", "", DOTTED));
        Assertions.assertEquals("The key 'to' of renameDottedKey is empty", emptyTo.getMessage());
        Assertions.assertEquals(map("port", 1), data.getAsMap());
    }

    @Test
    void onlyAMutableMapCanHaveADottedKeyRenamed() {
        DataObject immutable = new DataObject(map("port", 1), true);
        Assertions.assertThrows(
                UnsupportedOperationException.class, () -> immutable.renameDottedKey("port", "a.port", DOTTED));
        Assertions.assertThrows(
                IllegalArgumentException.class, () -> new DataObject("value").renameDottedKey("a", "b", DOTTED));
    }

    // </editor-fold>
}
