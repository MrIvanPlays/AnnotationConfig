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
import com.mrivanplays.annotationconfig.core.annotations.Ignore;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

/// The checks of `@Polymorphic` annotations, and where their errors are reported.
@SuppressWarnings("unused")
class TestPolymorphicChecks {

    private static final ConfigResolver RESOLVER = PropertyConfig.getConfigResolver();

    private static String dump(Object config) {
        return RESOLVER.dumpToString(config);
    }

    private static String rejected(Object config) {
        return Assertions.assertThrows(IllegalArgumentException.class, () -> dump(config))
                .getMessage();
    }

    private static void assertRejected(Object config, String... parts) {
        String message = rejected(config);
        for (String part : parts) {
            Assertions.assertTrue(message.contains(part), message);
        }
    }

    @Test
    void theDiscriminatorMustNotBeBlankOrDotted() {
        assertRejected(
                new BlankDiscriminator(),
                "Field 'value' of ",
                "BlankDiscriminator",
                "the discriminator must not be blank");
        assertRejected(new DottedDiscriminator(), "'meta.type' must not hold a dot");
    }

    @Test
    void anImplementationMustBeASubtype() {
        assertRejected(new NotASubtype(), Other.class.getName() + " is not a " + Base.class.getName());
    }

    @Test
    void anImplementationMustBeConcrete() {
        assertRejected(new AbstractImplementation(), "is not a concrete class or a record");
    }

    @Test
    void anImplementationNeedsAnEmptyConstructor() {
        assertRejected(new InnerImplementation(), "has no empty constructor", "non-static inner class");
        assertRejected(new NoEmptyConstructor(), "has no empty constructor");
    }

    @Test
    void namesAndImplementationsAreUnique() {
        assertRejected(new DuplicateName(), "the name 'a' is used for both");
        assertRejected(new DuplicateType(), "is listed twice, as 'a' and 'b'");
    }

    @Test
    void theNameMustNotBeBlank() {
        assertRejected(new BlankName(), "is blank");
    }

    @Test
    void noFieldMayHaveTheDiscriminatorsKey() {
        assertRejected(new KeyClash(), "the field 'type'", "has the key 'kind', which is the discriminator");
        // also a field inherited from a parent class
        assertRejected(new InheritedKeyClash(), "has the key 'kind'");
    }

    @Test
    void aStaticFieldWithTheDiscriminatorsKeyClashesWhenStaticFieldsAreOptions() {
        Map<String, Object> values = Map.of("value", Map.of("type", "a", "name", "read"));
        // a value read by the default serializer, and a section
        for (Object config : List.of(new StaticKeyClash(), new StaticKeyClashSection())) {
            // a constant, not an option, without FIND_STATIC_FIELDS
            RESOLVER.load(config, values);
            Assertions.assertDoesNotThrow(() -> RESOLVER.schema(config));

            // with it, it would be written over the discriminator
            Settings settings = new Settings().put(ACDefaultSettings.FIND_STATIC_FIELDS, true);
            for (Executable use : List.<Executable>of(
                    () -> RESOLVER.dumpToString(config, settings),
                    () -> RESOLVER.load(config, values, settings),
                    () -> RESOLVER.schema(config, settings))) {
                String message = Assertions.assertThrows(IllegalArgumentException.class, use)
                        .getMessage();
                for (String part : List.of("the field 'TYPE'", "has the key 'type', which is the discriminator")) {
                    Assertions.assertTrue(message.contains(part), message);
                }
            }
        }
        Assertions.assertEquals("a", WithStaticType.TYPE);
    }

    @Test
    void onlyASealedTypeMayListNoSubtypes() {
        assertRejected(new NoSubtypes(), "lists no subtypes");
        assertRejected(new UnsealedPermitted(), "is abstract and not sealed");
    }

    @Test
    void aMapFieldCantBeAnnotatedForItsValues() {
        assertRejected(new OnAMap(), "for the values of a map, put it on the declaration of their type");
    }

    @Test
    void anInvalidAnnotationOnAnIgnoredFieldIsNotChecked() {
        Assertions.assertEquals("value=1\n", dump(new IgnoredInvalid()));
    }

    @Test
    void anAnnotationOnTheTypeMakesAFieldASection() {
        // .properties has no sections, so the values are loaded from a map
        TypeAnnotated config = new TypeAnnotated();
        A held = (A) config.value;
        RESOLVER.load(config, Map.of("value", Map.of("type", "a", "n", 5)));
        Assertions.assertSame(held, config.value);
        Assertions.assertEquals(5, held.n);
    }

    @Test
    void anImplementationTwoSealedTypesPermitIsListedOnce() {
        // Coin is permitted by both Round and Angular, so it was added twice and the annotation was
        // rejected as listing it twice
        Diamond config = new Diamond();
        RESOLVER.load(config, Map.of("value", Map.of("type", "Coin")));
        Assertions.assertInstanceOf(Coin.class, config.value);
    }

    @Test
    void aConcreteSealedClassIsAnImplementationAndSoAreItsSubclasses() {
        // Plain and Fancy are concrete and sealed: Plain, the base type, was not an implementation,
        // and Fanciest, which Fancy permits, was not either
        ConcreteSealed config = new ConcreteSealed();
        RESOLVER.load(config, Map.of("value", Map.of("type", "Plain")));
        Assertions.assertEquals(Plain.class, config.value.getClass());
        RESOLVER.load(config, Map.of("value", Map.of("type", "Fancy")));
        Assertions.assertEquals(Fancy.class, config.value.getClass());
        RESOLVER.load(config, Map.of("value", Map.of("type", "Fanciest")));
        Assertions.assertInstanceOf(Fanciest.class, config.value);
    }

    // <editor-fold desc="subjects">

    interface Base {}

    @Polymorphic({@Polymorphic.Subtype(name = "a", type = A.class)})
    interface Annotated {}

    sealed interface Sealed permits Unsealed {}

    abstract static non-sealed class Unsealed implements Sealed {}

    static class Concrete extends Unsealed {}

    sealed interface Round extends Shape permits Coin {}

    sealed interface Angular extends Shape permits Coin {}

    sealed interface Shape permits Round, Angular {}

    static final class Coin implements Round, Angular {}

    static sealed class Plain permits Fancy {}

    static sealed class Fancy extends Plain permits Fanciest {}

    static final class Fanciest extends Fancy {}

    static class Diamond {

        @Polymorphic
        Shape value = new Coin();
    }

    static class ConcreteSealed {

        @Polymorphic
        Plain value = new Fancy();
    }

    static class BlankDiscriminator {

        @Polymorphic(
                discriminator = " ",
                value = {@Polymorphic.Subtype(name = "a", type = A.class)})
        Base value = new A();
    }

    static class DottedDiscriminator {

        @Polymorphic(
                discriminator = "meta.type",
                value = {@Polymorphic.Subtype(name = "a", type = A.class)})
        Base value = new A();
    }

    static class NotASubtype {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = Other.class)})
        Base value = new A();
    }

    static class AbstractImplementation {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = AbstractA.class)})
        Base value = new A();
    }

    static class InnerImplementation {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = Inner.class)})
        Base value = new A();

        @SuppressWarnings("InnerClassMayBeStatic") // on purpose
        class Inner implements Base {}
    }

    static class NoEmptyConstructor {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = WithArgument.class)})
        Base value = new A();
    }

    static class DuplicateName {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = A.class), @Polymorphic.Subtype(name = "a", type = B.class)
        })
        Base value = new A();
    }

    static class DuplicateType {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = A.class), @Polymorphic.Subtype(name = "b", type = A.class)
        })
        Base value = new A();
    }

    static class BlankName {

        @Polymorphic({@Polymorphic.Subtype(name = "", type = A.class)})
        Base value = new A();
    }

    static class KeyClash {

        @Polymorphic(
                discriminator = "kind",
                value = {@Polymorphic.Subtype(name = "a", type = WithKind.class)})
        Base value = new WithKind();
    }

    static class InheritedKeyClash {

        @Polymorphic(
                discriminator = "kind",
                value = {@Polymorphic.Subtype(name = "a", type = ChildOfWithKind.class)})
        Base value = new ChildOfWithKind();
    }

    static class StaticKeyClash {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = WithStaticType.class)})
        Base value = new WithStaticType();
    }

    static class StaticKeyClashSection {

        @ConfigObject
        @Polymorphic({@Polymorphic.Subtype(name = "a", type = WithStaticType.class)})
        Base value = new WithStaticType();
    }

    static class NoSubtypes {

        @Polymorphic
        Base value = new A();
    }

    static class UnsealedPermitted {

        @Polymorphic
        Sealed value = new Concrete();
    }

    static class OnAMap {

        @Polymorphic({@Polymorphic.Subtype(name = "a", type = A.class)})
        Map<String, Base> value = Map.of();
    }

    static class IgnoredInvalid {

        @Ignore
        @Polymorphic
        Base ignored = new A();

        int value = 1;
    }

    static class TypeAnnotated {

        Annotated value = new A();
    }

    static class A implements Base, Annotated {

        int n = 1;
    }

    static class B implements Base {}

    static class Other {}

    abstract static class AbstractA implements Base {}

    static class WithArgument implements Base {

        WithArgument(int n) {}
    }

    static class WithKind implements Base {

        @Key("kind")
        String type = "x";
    }

    static class ChildOfWithKind extends WithKind {}

    static class WithStaticType implements Base {

        @Key("type")
        static String TYPE = "a";

        String name = "default";
    }

    // </editor-fold>
}
