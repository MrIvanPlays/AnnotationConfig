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

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRuleContext;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.ConfigSchema;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AnnotatedType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// Rules registered in [AnnotationRules] for annotations of the tests' own, on fields, element types,
/// sections, records and custom data types, in every format. `.properties` has no sections, so it
/// skips the checks of maps, records and data types ([#assumeMaps()]).
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
// the formats run in parallel; the rules are global, and one test registers a rule while it runs and
// another records what its rule is called with
@ResourceLock("TestAnnotationRules")
class TestAnnotationRules extends Scenario {

    private static final List<AnnotationRuleContext<Recorded>> RECORDED = new CopyOnWriteArrayList<>();

    TestAnnotationRules(Format format) {
        super(format, "validation");
    }

    @BeforeAll
    static void registerRules() {
        AnnotationRules.INSTANCE.register(Port.class, new PortRule());
        AnnotationRules.INSTANCE.register(Even.class, new EvenRule());
        AnnotationRules.INSTANCE.register(Recorded.class, context -> {
            RECORDED.add(context);
            return ValidationResult.valid();
        });
        AnnotationRules.INSTANCE.register(AtMostTwo.class, new AtMostTwoRule());
    }

    @AfterAll
    static void unregisterRules() {
        AnnotationRules.INSTANCE.unregister(Port.class);
        AnnotationRules.INSTANCE.unregister(Even.class);
        AnnotationRules.INSTANCE.unregister(Recorded.class);
        AnnotationRules.INSTANCE.unregister(AtMostTwo.class);
    }

    /// Skips the test in a format without sections, which can't hold a map: maps, records and data
    /// types are read from one.
    private void assumeMaps() {
        Assumptions.assumeTrue(this.format.has(Format.Feature.SECTIONS));
    }

    /// Loads `input` into `config`, which must fail with a message that holds every one of `parts`.
    private void assertRejected(Object config, String input, String... parts) {
        String message = rejected(config, input);
        for (String part : parts) {
            Assertions.assertTrue(message.contains(part), message);
        }
    }

    // <editor-fold desc="Checking values">

    @Test
    void validValuesAreLoaded() {
        Ports ports = load(new Ports(), "rules-ports");
        Assertions.assertEquals(8080, ports.port);
        Assertions.assertEquals(List.of(80, 443), ports.ports);
    }

    @Test
    void anInvalidValueIsRejectedWithItsOptionAndTheRulesMessage() {
        assertRejected(new Ports(), "rules-port-invalid", "int port ; not a port: 0");
    }

    @Test
    void theElementsOfAListAreCheckedWithTheirPosition() {
        assertRejected(new Ports(), "rules-ports-invalid", "ports[1] ; not a port: 70000");
    }

    @Test
    void mapValuesRecordComponentsAndTheFieldsOfDataTypesAreChecked() {
        assumeMaps();
        Sections sections = load(new Sections(), "rules-sections");
        Assertions.assertEquals(Map.of("a", 80), sections.routes);
        Assertions.assertEquals(new Server(8080), sections.server);
        Assertions.assertEquals(443, sections.endpoint.port);

        assertRejected(new Sections(), "rules-route-invalid", "routes.b ; not a port: 70000");
        assertRejected(new Sections(), "rules-server-invalid", "port ; not a port: 0");
        assertRejected(new Sections(), "rules-endpoint-invalid", "port ; not a port: 0");
    }

    @Test
    void anAnnotationOnlyOnTypesIsCheckedOnAField() {
        // @Even can't be on a field, only on its type
        Assertions.assertEquals(4, load(new Evens(), "rules-even").count);
    }

    @Test
    void aFieldOnlyAnnotationOnAnArrayGetsTheArrayAndATypeAnnotationTheElements() {
        PortArrays arrays = load(new PortArrays(), "rules-arrays");
        Assertions.assertArrayEquals(new int[] {1, 2}, arrays.values);
        Assertions.assertArrayEquals(new int[] {80}, arrays.ports);

        assertRejected(new PortArrays(), "rules-array-too-long", "values ; more than 2 values");
        assertRejected(new PortArrays(), "rules-array-port-invalid", "ports[1] ; not a port: 0");
    }

    // </editor-fold>

    // <editor-fold desc="Keeping the default">

    @Test
    void useDefaultKeepsTheFieldsValue() {
        Evens evens = load(new Evens(), "rules-odd");
        Assertions.assertEquals(2, evens.count);
        Assertions.assertEquals(List.of(2), evens.evens);
    }

    @Test
    void useDefaultOnAnElementKeepsTheWholeValue() {
        Evens evens = load(new Evens(), "rules-odd-element");
        Assertions.assertEquals(4, evens.count);
        Assertions.assertEquals(List.of(8), evens.evens);
    }

    // </editor-fold>

    // <editor-fold desc="Context">

    @Test
    void theContextDescribesTheValueAndWhereItIs() {
        RECORDED.clear();
        load(new Names(), "rules-names", new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true));

        Assertions.assertEquals(2, RECORDED.size());
        for (int index = 0; index < 2; index++) {
            AnnotationRuleContext<Recorded> context = RECORDED.get(index);
            Assertions.assertEquals(List.of("a", "b").get(index), context.value());
            Assertions.assertEquals("list", context.fieldName());
            Assertions.assertEquals("names[" + index + "]", context.errorPath());
            Assertions.assertEquals(String.class, context.annotatedType().getType());
            Assertions.assertEquals("element", context.annotation().value());
            Assertions.assertTrue(context.annotationAccessor().hasAnnotation(Marker.class));
            Assertions.assertEquals(Optional.of(true), context.setting(ACDefaultSettings.REPORT_ALL_ERRORS));
        }
    }

    // </editor-fold>

    // <editor-fold desc="Registry">

    @Test
    void aRuleRegisteredAfterAClassWasLoadedApplies() {
        Assertions.assertEquals(5, load(new Late(), "rules-late").late);
        AnnotationRules.INSTANCE.register(LateRule.class, _ -> ValidationResult.invalid("rejected"));
        try {
            assertRejected(new Late(), "rules-late", "late ; rejected");
        } finally {
            AnnotationRules.INSTANCE.unregister(LateRule.class);
        }
        Assertions.assertEquals(5, load(new Late(), "rules-late").late);
    }

    @Test
    void reportAllErrorsCollectsWhatRulesReject() {
        ConfigLoadException e = Assertions.assertThrows(
                ConfigLoadException.class,
                () -> load(new Ports(), "rules-both-invalid", TestReportAllErrors.reportAll()));
        List<String> expected = this.format == Format.PROPERTIES ? List.of("ports", "port") : List.of("port", "ports");
        Assertions.assertEquals(expected, TestReportAllErrors.keys(e));
    }

    // </editor-fold>

    // <editor-fold desc="Schema">

    @Test
    @SuppressWarnings("unchecked")
    void rulesDescribeWhatTheyAllowInTheSchema() {
        ConfigSchema schema = this.resolver.schema(new Ports());
        Map<String, Object> properties = (Map<String, Object>) schema.asMap().get("properties");

        Map<String, Object> port = (Map<String, Object>) properties.get("port");
        Assertions.assertEquals(1, port.get("minimum"));
        Assertions.assertEquals(65535, port.get("maximum"));
        Map<String, Object> ports = (Map<String, Object>) properties.get("ports");
        Map<String, Object> items = (Map<String, Object>) ports.get("items");
        Assertions.assertEquals(1, items.get("minimum"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aValueASerializerWritesGetsOnlyItsDefault() {
        ConfigSchema schema = this.resolver.schema(new SerializedPort());
        Map<String, Object> properties = (Map<String, Object>) schema.asMap().get("properties");

        // only the serializer knows what it writes, whatever the rules check after reading it
        Assertions.assertEquals(Map.of("default", "1"), properties.get("port"));
    }

    // </editor-fold>

    // <editor-fold desc="Schema: subjects">

    /// Writes a port as text.
    static final class PortAsText implements ContextFreeFieldTypeSerializer<Integer> {

        @Override
        public Integer deserializeSimple(DataObject data) {
            return Integer.valueOf(data.getAsString());
        }

        @Override
        public DataObject serializeSimple(Integer value) {
            return new DataObject(value.toString());
        }
    }

    static class SerializedPort {

        @Port
        @Serializer(PortAsText.class)
        Integer port = 1;
    }

    // </editor-fold>

    // <editor-fold desc="Checking values: subjects">

    /// A TCP port, from 1 to 65535.
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.TYPE_USE})
    @interface Port {}

    @NullMarked
    static final class PortRule implements AnnotationRule<Port> {

        @Override
        public ValidationResult check(AnnotationRuleContext<Port> context) {
            return context.value() instanceof Integer port && port >= 1 && port <= 65535
                    ? ValidationResult.valid()
                    : ValidationResult.invalid("not a port: " + context.value());
        }

        @Override
        public void populateSchema(Port annotation, AnnotatedType annotatedType, Map<String, Object> schema) {
            schema.put("minimum", 1);
            schema.put("maximum", 65535);
        }
    }

    /// An array of at most two values; only on fields, so on an array field it gets the array.
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface AtMostTwo {}

    static final class AtMostTwoRule implements AnnotationRule<AtMostTwo> {

        @Override
        public ValidationResult check(@NonNull AnnotationRuleContext<AtMostTwo> context) {
            return context.value() instanceof int[] values && values.length <= 2
                    ? ValidationResult.valid()
                    : ValidationResult.invalid("more than 2 values");
        }
    }

    static class Ports {

        @Port
        int port = 25565;

        List<@Port Integer> ports = List.of(25565);
    }

    static class Sections {

        Map<String, @Port Integer> routes = Map.of();
        Server server = new Server(80);
        Endpoint endpoint = new Endpoint();
    }

    record Server(@Port int port) {}

    static class Endpoint {

        String host = "localhost";

        @Port
        int port = 80;
    }

    static class PortArrays {

        @AtMostTwo
        int[] values = {1};

        @Port
        int[] ports = {80};
    }

    // </editor-fold>

    // <editor-fold desc="Keeping the default: subjects">

    /// An even number; odd ones keep the default. Only on types.
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.TYPE_USE)
    @interface Even {}

    static final class EvenRule implements AnnotationRule<Even> {

        @Override
        public ValidationResult check(@NonNull AnnotationRuleContext<Even> context) {
            return ((Integer) context.value()) % 2 == 0 ? ValidationResult.valid() : ValidationResult.useDefault();
        }
    }

    static class Evens {

        @Even
        int count = 2;

        List<@Even Integer> evens = List.of(8);
    }

    // </editor-fold>

    // <editor-fold desc="Context: subjects">

    /// Records what its rule is called with.
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.TYPE_USE})
    @interface Recorded {
        String value();
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface Marker {}

    static class Names {

        @Key("names")
        @Marker
        List<@Recorded("element") String> list = List.of();
    }

    // </editor-fold>

    // <editor-fold desc="Registry: subjects">

    /// Has a rule only while [#aRuleRegisteredAfterAClassWasLoadedApplies()] runs.
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface LateRule {}

    static class Late {

        @LateRule
        int late = 1;
    }

    // </editor-fold>
}
