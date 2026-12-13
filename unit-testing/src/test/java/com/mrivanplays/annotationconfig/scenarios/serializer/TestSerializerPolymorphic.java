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

package com.mrivanplays.annotationconfig.scenarios.serializer;

import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.NullMarked;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.ResourceLock;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// `@Serializer` together with `@Polymorphic`: the discriminator names the implementation, and the
/// serializer writes and reads the rest of its section. In every format with sections.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.WITH_SECTIONS)
class TestSerializerPolymorphic extends Scenario {

    // the formats run in parallel, and register the same serializers
    private static final String REGISTERED = "TestSerializerPolymorphic.registered";

    TestSerializerPolymorphic(Format format) {
        super(format, "serializer");
    }

    @Test
    void theSerializerWritesTheSectionBelowTheDiscriminator() {
        String written = assertDump("polymorphic", new Shapes());
        Shapes read = loadText(new Shapes(), written);
        Assertions.assertEquals(new Circle(2), read.sized);
        Assertions.assertEquals(new Square(3), read.declared);
        Assertions.assertEquals(new Circle(1), read.plain);
        Assertions.assertEquals(List.of(new Circle(4), new Square(5)), read.list);
        Assertions.assertEquals(List.of(new Circle(6), new Square(7)), read.sizedList);
        Assertions.assertEquals(new Dog("rex"), read.pet);

        Shapes config = load(new Shapes(), "polymorphic-read");
        Assertions.assertEquals(new Square(12), config.sized);
        Assertions.assertEquals(new Square(13), config.declared);
        Assertions.assertEquals(new Square(11), config.plain);
        Assertions.assertEquals(List.of(new Square(14), new Circle(15)), config.list);
        Assertions.assertEquals(List.of(new Square(16)), config.sizedList);
        Assertions.assertEquals(new Cat("tom"), config.pet);
    }

    @Test
    @ResourceLock(REGISTERED)
    void aRegisteredSerializerWritesTheSectionOfItsImplementation() {
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        registry.registerSerializer(Car.class, new Car.Seats());
        // the serializer Square's declaration names wins over a registered one
        registry.registerSerializer(Square.class, new Car.Seats());
        try {
            String written = assertDump("polymorphic-registered", new Vehicles());
            Vehicles read = loadText(new Vehicles(), written);
            Assertions.assertEquals(new Car(2), read.vehicle);
            Assertions.assertEquals(List.of(new Car(5), new Bike(21)), read.vehicles);
            Assertions.assertEquals(new Square(3), read.square);
        } finally {
            registry.unregisterSerializer(Car.class);
            registry.unregisterSerializer(Square.class);
        }
    }

    @Test
    void aSerializerThatWritesNoSectionFails() {
        IllegalArgumentException error =
                Assertions.assertThrows(IllegalArgumentException.class, () -> dump(new Bare()));
        Assertions.assertTrue(error.getMessage().contains("must write a section"), error.getMessage());
    }

    // <editor-fold desc="Subjects">

    static class Shapes {

        // the field's own serializer, for every implementation
        @Serializer(Sized.class)
        Shape sized = new Circle(2);

        // the serializer the declaration of Square names
        Shape declared = new Square(3);

        // Circle declares none: written field by field
        Shape plain = new Circle(1);

        List<Shape> list = List.of(new Circle(4), new Square(5));

        List<@Serializer(Sized.class) Shape> sizedList = List.of(new Circle(6), new Square(7));

        // the serializer the declaration of the polymorphic type names
        Pet pet = new Dog("rex");
    }

    @Polymorphic
    sealed interface Shape permits Circle, Square {}

    record Circle(int radius) implements Shape {}

    @Serializer(Square.Centimetres.class)
    record Square(int side) implements Shape {

        /// Writes the side with its unit.
        @NullMarked
        static final class Centimetres implements ContextFreeFieldTypeSerializer<Square> {

            @Override
            public Square deserializeSimple(DataObject data) {
                String side = Objects.requireNonNull(data.get("side")).getAsString();
                return new Square(Integer.parseInt(side.substring(0, side.length() - 2)));
            }

            @Override
            public DataObject serializeSimple(Square value) {
                DataObject data = new DataObject();
                data.put("side", value.side() + "cm");
                return data;
            }
        }
    }

    /// Writes any shape as its size; reads the implementation its context names.
    @NullMarked
    static final class Sized implements FieldTypeSerializer<Shape> {

        @Override
        public Shape deserialize(DataObject data, SerializationContext<Shape> context, AnnotationAccessor annotations) {
            int size = Objects.requireNonNull(data.get("size")).getAsInt();
            return context.getClassType() == Square.class ? new Square(size) : new Circle(size);
        }

        @Override
        public DataObject serialize(Shape value, SerializationContext<Shape> context, AnnotationAccessor annotations) {
            DataObject data = new DataObject();
            data.put("size", value instanceof Square square ? square.side() : ((Circle) value).radius());
            return data;
        }
    }

    @Polymorphic
    @Serializer(Pet.Called.class)
    sealed interface Pet permits Cat, Dog {

        String name();

        /// Writes any pet as what it is called; reads the implementation its context names.
        @NullMarked
        final class Called implements FieldTypeSerializer<Pet> {

            @Override
            public Pet deserialize(DataObject data, SerializationContext<Pet> context, AnnotationAccessor annotations) {
                String name = Objects.requireNonNull(data.get("called")).getAsString();
                return context.getClassType() == Cat.class ? new Cat(name) : new Dog(name);
            }

            @Override
            public DataObject serialize(Pet value, SerializationContext<Pet> context, AnnotationAccessor annotations) {
                DataObject data = new DataObject();
                data.put("called", value.name());
                return data;
            }
        }
    }

    record Cat(String name) implements Pet {}

    record Dog(String name) implements Pet {}

    static class Vehicles {

        Vehicle vehicle = new Car(2);

        List<Vehicle> vehicles = List.of(new Car(5), new Bike(21));

        Shape square = new Square(3);
    }

    @Polymorphic
    sealed interface Vehicle permits Car, Bike {}

    /// Written by the serializer the test registers for it.
    record Car(int seats) implements Vehicle {

        /// Writes the seats with their unit; registered for `Car` and, to check that it is not used,
        /// for `Square`.
        @NullMarked
        static final class Seats implements ContextFreeFieldTypeSerializer<Object> {

            @Override
            public Object deserializeSimple(DataObject data) {
                String seats = Objects.requireNonNull(data.get("seats")).getAsString();
                return new Car(Integer.parseInt(seats.substring(0, seats.indexOf(' '))));
            }

            @Override
            public DataObject serializeSimple(Object value) {
                DataObject data = new DataObject();
                data.put("seats", ((Car) value).seats() + " seats");
                return data;
            }
        }
    }

    /// Written field by field.
    record Bike(int gears) implements Vehicle {}

    static class Bare {

        @Serializer(Bare.Text.class)
        Shape shape = new Circle(1);

        /// Writes a shape as text, which has no room for the discriminator.
        @NullMarked
        static final class Text implements ContextFreeFieldTypeSerializer<Shape> {

            @Override
            public Shape deserializeSimple(DataObject data) {
                return new Circle(1);
            }

            @Override
            public DataObject serializeSimple(Shape value) {
                return new DataObject("a shape");
            }
        }
    }

    // </editor-fold>
}
