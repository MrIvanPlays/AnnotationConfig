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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRuleContext;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.Rule;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.ConfigSchema;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.AnnotatedType;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/// Rules registered in [AnnotationRules] for annotations of the tests' own, on fields, element types,
/// sections, records and custom data types.
class TestAnnotationRules extends YamlTesting {

    private static final String RULES_SECTIONS = """
        routes: {a: 80}
        server: {port: 8080}
        endpoint: {host: example, port: 443}
        """;

    private static final List<AnnotationRuleContext<Recorded>> RECORDED = new CopyOnWriteArrayList<>();

    @BeforeAll
    static void registerRules() {
        AnnotationRules.INSTANCE.register(Port.class, new PortRule());
        AnnotationRules.INSTANCE.register(Even.class, new EvenRule());
        AnnotationRules.INSTANCE.register(Recorded.class, context -> {
            RECORDED.add(context);
            return ValidationResult.valid();
        });
        AnnotationRules.INSTANCE.register(AtMostTwo.class, new AtMostTwoRule());
        AnnotationRules.INSTANCE.register(Privileged.class, new PrivilegedRule());
        AnnotationRules.INSTANCE.register(Small.class, new SmallRule());
        AnnotationRules.INSTANCE.register(Local.class, new LocalRule());
    }

    @AfterAll
    static void unregisterRules() {
        AnnotationRules.INSTANCE.unregister(Port.class);
        AnnotationRules.INSTANCE.unregister(Even.class);
        AnnotationRules.INSTANCE.unregister(Recorded.class);
        AnnotationRules.INSTANCE.unregister(AtMostTwo.class);
        AnnotationRules.INSTANCE.unregister(Privileged.class);
        AnnotationRules.INSTANCE.unregister(Small.class);
        AnnotationRules.INSTANCE.unregister(Local.class);
    }

    // <editor-fold desc="Checking values">

    @Test
    void anInvalidValueIsRejectedWithItsOptionAndTheRulesMessage() {
        assertRejected(new Ports(), """
            port: 0
            ports: [80]
            """, "int port ; not a port: 0");
    }

    @Test
    void theElementsOfAListAreCheckedWithTheirPosition() {
        assertRejected(new Ports(), """
            port: 80
            ports: [80, 70000]
            """, "ports[1] ; not a port: 70000");
    }

    @Test
    void mapValuesRecordComponentsAndTheFieldsOfDataTypesAreChecked() {
        Sections sections = load(new Sections(), RULES_SECTIONS);
        Assertions.assertEquals(Map.of("a", 80), sections.routes);
        Assertions.assertEquals(new Server(8080), sections.server);
        Assertions.assertEquals(443, sections.endpoint.port);

        assertRejected(new Sections(), "routes: {a: 80, b: 70000}\n", "routes.b ; not a port: 70000");
        assertRejected(new Sections(), "server: {port: 0}\n", "port ; not a port: 0");
        assertRejected(new Sections(), "endpoint: {host: example, port: 0}\n", "port ; not a port: 0");
    }

    @Test
    void anAnnotationOnlyOnTypesIsCheckedOnAField() {
        // @Even can't be on a field, only on its type
        Assertions.assertEquals(4, load(new Evens(), """
            count: 4
            evens: [4, 6]
            """).count);
    }

    @Test
    void aFieldOnlyAnnotationOnAnArrayGetsTheArrayAndATypeAnnotationTheElements() {
        PortArrays arrays = load(new PortArrays(), """
            values: [1, 2]
            ports: [80]
            """);
        Assertions.assertArrayEquals(new int[] {1, 2}, arrays.values);
        Assertions.assertArrayEquals(new int[] {80}, arrays.ports);

        assertRejected(new PortArrays(), """
            values: [1, 2, 3]
            ports: [80]
            """, "values ; more than 2 values");
        assertRejected(new PortArrays(), """
            values: [1]
            ports: [80, 0]
            """, "ports[1] ; not a port: 0");
    }

    @Test
    void theRulesOnALowerBoundCheckTheElements() {
        // List<? super @Small Integer>: only upper bounds were followed, so the rule was skipped
        Assertions.assertEquals(2, load(new SuperPorts(), """
            port: 8080
            ports: [80, 443]
            """).ports.size());
        assertRejected(new SuperPorts(), """
            port: 80
            ports: [80, 70000]
            """, "ports[1] ; too big: 70000");
    }

    @Test
    void aSerializerOnALowerBoundReadsTheElements() {
        // without it, the elements of a List<? super Integer> are read as YAML holds them
        Assertions.assertEquals(List.of(80, 443), load(new SuperTexts(), """
            port: 8080
            ports: [80, 443]
            """).ports);
    }

    // </editor-fold>

    // <editor-fold desc="Keeping the default">

    @Test
    void useDefaultKeepsTheFieldsValue() {
        Evens evens = load(new Evens(), """
            count: 3
            evens: [2]
            """);
        Assertions.assertEquals(2, evens.count);
        Assertions.assertEquals(List.of(2), evens.evens);
    }

    @Test
    void useDefaultOnAnElementKeepsTheWholeValue() {
        Evens evens = load(new Evens(), """
            count: 4
            evens: [2, 3]
            """);
        Assertions.assertEquals(4, evens.count);
        Assertions.assertEquals(List.of(8), evens.evens);
    }

    @Test
    void aSectionReadWholeIsChecked() {
        // a record @ConfigObject and a @Polymorphic record are read whole, as a record option is, but
        // the rules on their fields were skipped
        WholeSections sections = load(new WholeSections(), """
            server: {port: 8080}
            host: {type: Server, port: 8080}
            """);
        Assertions.assertEquals(new Server(80), sections.server);
        Assertions.assertEquals(new Server(81), sections.host);
    }

    @Test
    void aSectionFilledInPlaceIsCheckedAndGetsItsValuesBack() {
        // the rules on a section that is filled field by field were skipped
        InPlaceSection config = new InPlaceSection();
        Endpoint held = config.endpoint;
        load(config, RULES_SECTIONS);
        Assertions.assertSame(held, config.endpoint);
        Assertions.assertEquals("localhost", held.host);
        Assertions.assertEquals(80, held.port);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aRejectedSectionGetsItsValuesBackInBothErrorModes(boolean reportAll) {
        InPlaceSection config = new InPlaceSection();
        Endpoint held = config.endpoint;
        String input = "endpoint: {host: '', port: 443}\n";
        if (reportAll) {
            ConfigLoadException failure = Assertions.assertThrows(
                    ConfigLoadException.class, () -> load(config, input, TestReportAllErrors.reportAll()));
            Assertions.assertEquals(List.of("endpoint"), TestReportAllErrors.keys(failure));
        } else {
            assertRejected(config, input, "endpoint", "empty host");
        }
        Assertions.assertSame(held, config.endpoint);
        Assertions.assertEquals("localhost", held.host);
        Assertions.assertEquals(80, held.port);
    }

    // </editor-fold>

    // <editor-fold desc="Context">

    @Test
    void theContextDescribesTheValueAndWhereItIs() {
        RECORDED.clear();
        load(new Names(), "names: [a, b]\n", new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true));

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
        Assertions.assertEquals(5, load(new Late(), "late: 5\n").late);
        AnnotationRules.INSTANCE.register(LateRule.class, _ -> ValidationResult.invalid("rejected"));
        try {
            assertRejected(new Late(), "late: 5\n", "late ; rejected");
        } finally {
            AnnotationRules.INSTANCE.unregister(LateRule.class);
        }
        Assertions.assertEquals(5, load(new Late(), "late: 5\n").late);
    }

    // </editor-fold>

    // <editor-fold desc="Schema">

    @Test
    @SuppressWarnings("unchecked")
    void rulesDescribeWhatTheyAllowInTheSchema() {
        ConfigSchema schema = RESOLVER.schema(new Ports());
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
    void theRulesOnALowerBoundDescribeTheElements() {
        ConfigSchema schema = RESOLVER.schema(new SuperPortSchema());
        Map<String, Object> properties = (Map<String, Object>) schema.asMap().get("properties");

        // an element of a List<? super Integer> can be of any type, so only the rules describe it
        Map<String, Object> ports = (Map<String, Object>) properties.get("ports");
        Assertions.assertEquals(Map.of("minimum", 1, "maximum", 65535), ports.get("items"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aValueASerializerWritesGetsOnlyItsDefault() {
        ConfigSchema schema = RESOLVER.schema(new SerializedPort());
        Map<String, Object> properties = (Map<String, Object>) schema.asMap().get("properties");

        // only the serializer knows what it writes, whatever the rules check after reading it
        Assertions.assertEquals(Map.of("default", "1"), properties.get("port"));
    }

    // </editor-fold>

    // <editor-fold desc="@Rule">

    @Test
    void notRegisteredRuleAppliedByRuleStillRuns() {
        assertRejected(new NotRegisteredSubject(), "foo: 2\n", "int foo ; Called!");
    }

    @Test
    void aRegisteredRuleIsUsedInsteadOfTheNamedOne() {
        AnnotationRules.INSTANCE.register(NotRegistered.class, _ -> ValidationResult.valid());
        try {
            Assertions.assertEquals(2, load(new NotRegisteredSubject(), "foo: 2\n").foo);
        } finally {
            AnnotationRules.INSTANCE.unregister(NotRegistered.class);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void aNamedRuleDescribesWhatItAllowsInTheSchema() {
        ConfigSchema schema = RESOLVER.schema(new NotRegisteredSubject());
        Map<String, Object> properties = (Map<String, Object>) schema.asMap().get("properties");

        Assertions.assertEquals(5, ((Map<String, Object>) properties.get("foo")).get("minimum"));
    }

    @Test
    void aNamedRuleOfASectionThatCantBeCreatedIsReportedWithTheOtherErrors() {
        Settings settings = new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true);
        ConfigLoadException e =
                Assertions.assertThrows(ConfigLoadException.class, () -> load(new UncreatableSubject(), """
            section: {port: 8080}
            count: many
            """, settings));
        Assertions.assertEquals(2, e.problems().size());
    }

    // </editor-fold>

    // <editor-fold desc="Schema: subjects">

    /// Writes a port as text.
    @NullMarked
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

    @SuppressWarnings("unused")
    static class SuperPortSchema {

        List<? super @Port Integer> ports = List.of(80);
    }

    @SuppressWarnings("unused")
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

    @NullMarked
    static final class AtMostTwoRule implements AnnotationRule<AtMostTwo> {

        @Override
        public ValidationResult check(AnnotationRuleContext<AtMostTwo> context) {
            return context.value() instanceof int[] values && values.length <= 2
                    ? ValidationResult.valid()
                    : ValidationResult.invalid("more than 2 values");
        }
    }

    /// A number of at most 1000, of whatever type it was read as.
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.TYPE_USE})
    @interface Small {}

    @NullMarked
    static final class SmallRule implements AnnotationRule<Small> {

        @Override
        public ValidationResult check(AnnotationRuleContext<Small> context) {
            return new BigDecimal(String.valueOf(context.value())).compareTo(BigDecimal.valueOf(1000)) <= 0
                    ? ValidationResult.valid()
                    : ValidationResult.invalid("too big: " + context.value());
        }
    }

    static class SuperPorts {

        List<? super @Small Integer> ports = List.of(1);
    }

    static class SuperTexts {

        List<? super @Serializer(PortAsText.class) Integer> ports = List.of(1);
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

    sealed interface Host permits Server {}

    record Server(@Port int port) implements Host {}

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

    @NullMarked
    static final class EvenRule implements AnnotationRule<Even> {

        @Override
        public ValidationResult check(AnnotationRuleContext<Even> context) {
            return ((Integer) context.value()) % 2 == 0 ? ValidationResult.valid() : ValidationResult.useDefault();
        }
    }

    static class Evens {

        @Even
        int count = 2;

        List<@Even Integer> evens = List.of(8);
    }

    /// A server on a privileged port, below 1024; others keep the default.
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.TYPE_USE})
    @interface Privileged {}

    @NullMarked
    static final class PrivilegedRule implements AnnotationRule<Privileged> {

        @Override
        public ValidationResult check(AnnotationRuleContext<Privileged> context) {
            return context.value() instanceof Server server && server.port() < 1024
                    ? ValidationResult.valid()
                    : ValidationResult.useDefault();
        }
    }

    /// Only localhost is accepted. An empty host fails the load and other hosts keep the default.
    @Retention(RetentionPolicy.RUNTIME)
    @Target({ElementType.FIELD, ElementType.TYPE_USE})
    @interface Local {}

    @NullMarked
    static final class LocalRule implements AnnotationRule<Local> {

        @Override
        public ValidationResult check(AnnotationRuleContext<Local> context) {
            Endpoint endpoint = (Endpoint) context.value();
            return switch (endpoint.host) {
                case "localhost" -> ValidationResult.valid();
                case "" -> ValidationResult.invalid("empty host");
                default -> ValidationResult.useDefault();
            };
        }
    }

    static class InPlaceSection {

        @ConfigObject
        @Local
        Endpoint endpoint = new Endpoint();
    }

    static class WholeSections {

        @ConfigObject
        @Privileged
        Server server = new Server(80);

        @Polymorphic
        @Privileged
        Host host = new Server(81);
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

    // <editor-fold desc="@Rule: subjects">

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @Rule(NotRegisteredRule.class)
    @interface NotRegistered {}

    @NullMarked
    static class NotRegisteredRule implements AnnotationRule<NotRegistered> {

        NotRegisteredRule() {}

        @Override
        public ValidationResult check(AnnotationRuleContext<NotRegistered> context) {
            return ValidationResult.invalid("Called!");
        }

        @Override
        public void populateSchema(NotRegistered annotation, AnnotatedType annotatedType, Map<String, Object> schema) {
            schema.put("minimum", 5);
        }
    }

    static class NotRegisteredSubject {

        @NotRegistered
        int foo = 1;
    }

    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @Rule(UncreatableRule.class)
    @interface Uncreatable {}

    @NullMarked
    record UncreatableRule(String message) implements AnnotationRule<Uncreatable> {

        @Override
        public ValidationResult check(AnnotationRuleContext<Uncreatable> context) {
            return ValidationResult.invalid(this.message);
        }
    }

    static class UncreatableSubject {

        @ConfigObject
        @Uncreatable
        Section section = new Section();

        int count = 1;

        /// Not a record, which would be read as one value.
        static class Section {
            int port = 80;
        }
    }

    // </editor-fold>
}
