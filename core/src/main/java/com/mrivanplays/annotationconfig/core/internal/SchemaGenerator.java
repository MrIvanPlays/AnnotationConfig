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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.Polymorphic;
import com.mrivanplays.annotationconfig.core.annotations.Serializer;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.resolver.MultilineString;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedArrayType;
import java.lang.reflect.AnnotatedParameterizedType;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.lang.reflect.Array;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Generates the JSON Schema (draft-07) of the files a config is written to, from the same layout
/// and settings a dump uses. The defaults are the values a dump writes.
///
/// Config fields and sections are described from their layout, as `AnnotatedConfigResolver` writes
/// them (dotted keys boxed by the key resolver); the values of fields, list elements, records and
/// custom data types from their types, as `DefaultSerializer` writes them.
///
/// @hidden
@NullMarked
final class SchemaGenerator {

    static final String DRAFT = "http://json-schema.org/draft-07/schema#";

    // what a key resolver boxes in place of a schema, to find where it puts the key
    private static final Object SLOT = new Object();

    // the types written as JSON Schema integers and numbers
    private static final Set<Class<?>> INTEGERS = Set.of(
            int.class,
            Integer.class,
            long.class,
            Long.class,
            short.class,
            Short.class,
            byte.class,
            Byte.class,
            BigInteger.class);

    private static final Set<Class<?>> NUMBERS =
            Set.of(double.class, Double.class, float.class, Float.class, BigDecimal.class, Number.class);

    private final Settings settings;
    private final KeyResolver keyResolver;
    private final boolean findStaticFields;
    // the custom data types being described, so that a type that holds itself ends
    private final Set<Class<?>> describing = new HashSet<>();

    private SchemaGenerator(Settings settings) {
        this.settings = settings;
        this.keyResolver = settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow();
        this.findStaticFields =
                settings.get(ACDefaultSettings.FIND_STATIC_FIELDS).orElseThrow();
    }

    /// The schema of `config`, written with `layout`.
    static Map<String, Object> generate(Object config, ConfigLayout layout, Settings settings) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("$schema", DRAFT);
        describe(schema, layout.classComments());
        schema.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        ConfigVersion version = ConfigMigrator.versionOf(config.getClass());
        if (version != null) {
            Map<String, Object> node = new LinkedHashMap<>();
            describe(node, FieldInfo.applyPlaceholders(List.of(version.comments())));
            node.put("type", "integer");
            node.put("default", version.value());
            properties.put(version.key(), node);
        }
        Map<String, @Nullable Object> values = AnnotatedConfigResolver.values(config, layout, settings);
        new SchemaGenerator(settings).putFields(config, layout, values, properties);
        schema.put("properties", properties);
        return schema;
    }

    /// Whether a value of `raw` is written as a JSON Schema integer or number.
    static boolean isNumber(Class<?> raw) {
        return INTEGERS.contains(raw) || NUMBERS.contains(raw);
    }

    // <editor-fold desc="Config fields and sections" defaultstate="collapsed">

    /// Puts the schemas of the fields of a config or section, laid out as `layout`, into
    /// `properties`.
    ///
    /// @param instance the config or section, if there is one: it tells the classes of sections
    /// @param values what a dump writes for it, for the defaults
    private void putFields(
            @Nullable Object instance,
            ConfigLayout layout,
            @Nullable Map<String, @Nullable Object> values,
            Map<String, Object> properties) {
        for (FieldInfo info : layout.fields()) {
            if (info.rawConfig()) {
                continue;
            }
            String key = info.key();
            Object written = values == null ? null : this.keyResolver.unbox(key, values);
            Map<String, Object> node = new LinkedHashMap<>();
            if (!info.configObject()) {
                describe(node, info.comments());
                // a serializer's description doesn't replace the comments
                this.fieldSchema(info, written).forEach(node::putIfAbsent);
            } else {
                Object section = instance == null ? null : AnnotatedConfigResolver.fieldValue(info, instance);
                Class<?> sectionType = section != null ? section.getClass() : info.type();
                PolymorphicInfo polymorphic = info.polymorphic();
                List<String> comments = info.comments();
                if (polymorphic != null) {
                    describe(node, comments);
                    node.putAll(this.polymorphicSchema(polymorphic, sectionType, asMap(written), true));
                } else {
                    AnnotatedConfigResolver.checkRecordSection(sectionType);
                    ConfigLayout sectionLayout = this.layout(sectionType);
                    describe(node, comments.isEmpty() ? sectionLayout.classComments() : comments);
                    node.putAll(this.sectionSchema(section, sectionLayout, asMap(written)));
                }
            }
            DeprecatedOption deprecation = info.deprecation();
            if (deprecation != null) {
                // `deprecated` is a keyword since draft 2019-09, which editors read in draft-07 schemas
                // too; VS Code shows `deprecationMessage`
                node.put("deprecated", true);
                if (!deprecation.message().isEmpty()) {
                    node.put("deprecationMessage", deprecation.message());
                }
            }
            // a section is boxed by the key resolver too, as a dump does
            this.box(properties, key, node);
        }
    }

    /// The layout of `type` with the generator's settings.
    private ConfigLayout layout(Class<?> type) {
        return ClassInfo.of(type).layout(this.settings);
    }

    /// The schema of a section laid out as `layout`, as a dump writes it.
    private Map<String, Object> sectionSchema(
            @Nullable Object instance, ConfigLayout layout, @Nullable Map<String, @Nullable Object> values) {
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "object");
        Map<String, Object> properties = new LinkedHashMap<>();
        this.putFields(instance, layout, values, properties);
        node.put("properties", properties);
        return node;
    }

    /// Puts `node` where the key resolver puts the value of `key`.
    private void box(Map<String, Object> properties, String key, Map<String, Object> node) {
        Map<String, Object> boxed = new LinkedHashMap<>();
        this.keyResolver.boxTo(key, SLOT, boxed);
        place(properties, boxed, node);
    }

    @SuppressWarnings("unchecked")
    private static void place(Map<String, Object> properties, Map<String, Object> boxed, Map<String, Object> node) {
        for (Map.Entry<String, Object> entry : boxed.entrySet()) {
            if (entry.getValue() instanceof Map<?, ?> nested) {
                // a dotted key: the parts before the last are sections
                Map<String, Object> section = new LinkedHashMap<>();
                section.put("type", "object");
                section.put("properties", new LinkedHashMap<String, Object>());
                section = merge(properties, entry.getKey(), section);
                place((Map<String, Object>) section.get("properties"), (Map<String, Object>) nested, node);
            } else {
                merge(properties, entry.getKey(), node);
            }
        }
    }

    /// Puts `node` under `key`; when both it and the schema there have properties, as a section and a
    /// dotted key into it do, they are merged into the one there.
    ///
    /// @return the schema under `key`
    @SuppressWarnings("unchecked")
    private static Map<String, Object> merge(Map<String, Object> properties, String key, Map<String, Object> node) {
        Object existing = properties.get(key);
        if (existing instanceof Map<?, ?> map
                && map.get("properties") instanceof Map<?, ?> existingProperties
                && node.get("properties") instanceof Map<?, ?> nodeProperties) {
            ((Map<String, Object>) existingProperties).putAll((Map<String, Object>) nodeProperties);
            return (Map<String, Object>) map;
        }
        properties.put(key, node);
        return node;
    }

    // </editor-fold>

    // <editor-fold desc="Values" defaultstate="collapsed">

    /// The schema of the value of a field that isn't a section, with its default.
    private Map<String, Object> fieldSchema(FieldInfo info, @Nullable Object written) {
        AnnotatedType type = info.field().getAnnotatedType();
        FieldTypeSerializer<Object> own = info.serializer();
        FieldTypeSerializer<Object> serializer = own != null ? own : serializerOf(type);
        if (serializer != null) {
            return withDefault(serializedSchema(serializer), written);
        }
        Map<String, Object> node = this.valueSchema(type, written, info.elementPolymorphic());
        // the annotations Java puts on the field only; valueSchema applied those on its type
        List<Annotation> fieldOnly = new ArrayList<>(FieldValidation.fieldAnnotations(info.field()));
        fieldOnly.removeAll(Arrays.asList(type.getAnnotations()));
        return rules(node, type, fieldOnly);
    }

    /// The serializer that writes a value of `annotated`: the one a `@Serializer` on it names, else on
    /// the declaration of its type, else the one registered for it; `null` for the default one.
    @SuppressWarnings("unchecked") // every serializer takes the values of its type as Object
    private static @Nullable FieldTypeSerializer<Object> serializerOf(AnnotatedType annotated) {
        Type type = annotated.getType();
        Class<?> raw = ClassInfo.rawClass(type);
        Serializer annotation = annotated.getAnnotation(Serializer.class);
        Serializers.Lazy named = annotation != null
                ? new Serializers.Lazy(annotation.value(), "The type " + type.getTypeName())
                : Serializers.declaration(raw);
        if (named != null) {
            return Serializers.polymorphic(PolymorphicInfo.ofType(raw), named.get());
        }
        SerializerRegistry registry = SerializerRegistry.INSTANCE;
        return (FieldTypeSerializer<Object>) registry.getSerializer(type)
                .or(() -> registry.getSerializer(raw))
                .orElse(null);
    }

    /// What `serializer` adds to the schema of its values: nothing unless it describes them.
    private static Map<String, Object> serializedSchema(FieldTypeSerializer<Object> serializer) {
        Map<String, Object> node = new LinkedHashMap<>();
        serializer.populateSchema(node);
        return node;
    }

    /// The schema of a value of `annotated`, as the default serializer writes it, with what the rules
    /// of the annotations on it allow.
    ///
    /// @param written what a dump writes for it, for the default
    /// @param elementPolymorphic the `@Polymorphic` of a list or array field, for its elements
    private Map<String, Object> valueSchema(
            AnnotatedType annotated, @Nullable Object written, @Nullable Polymorphic elementPolymorphic) {
        FieldTypeSerializer<Object> serializer = serializerOf(annotated);
        if (serializer != null) {
            return withDefault(serializedSchema(serializer), written);
        }
        return rules(
                this.typeSchema(annotated, written, elementPolymorphic),
                annotated,
                Arrays.asList(annotated.getAnnotations()));
    }

    /// [#valueSchema] without the rules of the annotations on `annotated`, for a type no serializer
    /// writes.
    private Map<String, Object> typeSchema(
            AnnotatedType annotated, @Nullable Object written, @Nullable Polymorphic elementPolymorphic) {
        if (annotated instanceof AnnotatedWildcardType wildcard) {
            AnnotatedType bound = ClassInfo.bound(wildcard);
            if (wildcard.getAnnotatedLowerBounds().length > 0) {
                // ? super T: a value can be of any supertype of T, and is read as it is, so only the
                // rules on T describe it
                return rules(withDefault(new LinkedHashMap<>(), written), bound, Arrays.asList(bound.getAnnotations()));
            }
            return this.valueSchema(bound, written, elementPolymorphic);
        }
        Class<?> raw = ClassInfo.rawClass(annotated.getType());
        Map<String, Object> node = new LinkedHashMap<>();
        if (raw == String.class || raw == char.class || raw == Character.class) {
            node.put("type", "string");
            return withDefault(node, written);
        }
        if (raw == boolean.class || raw == Boolean.class) {
            node.put("type", "boolean");
            return withDefault(node, written);
        }
        if (INTEGERS.contains(raw)) {
            node.put("type", "integer");
            return withDefault(node, written);
        }
        if (NUMBERS.contains(raw)) {
            node.put("type", "number");
            return withDefault(node, written);
        }
        if (raw.isEnum()) {
            node.put("type", "string");
            List<Object> names = new ArrayList<>();
            for (Object constant : raw.getEnumConstants()) {
                // as they are written; they are read ignoring case
                names.add(((Enum<?>) constant).name().toLowerCase(Locale.ROOT));
            }
            node.put("enum", names);
            return withDefault(node, written);
        }
        if (annotated instanceof AnnotatedArrayType array) {
            node.put("type", "array");
            node.put("items", this.elementSchema(array.getAnnotatedGenericComponentType(), elementPolymorphic));
            return withDefault(node, written);
        }
        if (Collection.class.isAssignableFrom(raw)) {
            node.put("type", "array");
            node.put(
                    "items",
                    annotated instanceof AnnotatedParameterizedType parameterized
                            ? this.elementSchema(parameterized.getAnnotatedActualTypeArguments()[0], elementPolymorphic)
                            : new LinkedHashMap<>());
            if (Set.class.isAssignableFrom(raw)) {
                // written without repeated elements, and a repeated one is read once
                node.put("uniqueItems", true);
            }
            return withDefault(node, written);
        }
        if (Map.class.isAssignableFrom(raw)) {
            node.put("type", "object");
            if (annotated instanceof AnnotatedParameterizedType parameterized) {
                AnnotatedType[] arguments = parameterized.getAnnotatedActualTypeArguments();
                Map<String, Object> keys = this.valueSchema(arguments[0], null, null);
                if (ClassInfo.rawClass(arguments[0].getType()) == String.class && keys.size() > 1) {
                    // a String key with @OneOf, @Matches or a length
                    node.put("propertyNames", keys);
                }
                node.put("additionalProperties", this.valueSchema(arguments[1], null, null));
            }
            return withDefault(node, written);
        }
        PolymorphicInfo polymorphic = PolymorphicInfo.ofType(raw);
        if (polymorphic != null) {
            return this.polymorphicSchema(polymorphic, null, asMap(written), false);
        }
        if (raw == Object.class
                || raw == DataObject.class
                || raw.isInterface()
                || Modifier.isAbstract(raw.getModifiers())) {
            // anything
            return withDefault(node, written);
        }
        return this.dataSchema(raw, written);
    }

    /// The schema of the elements of a list or array.
    private Map<String, Object> elementSchema(AnnotatedType element, @Nullable Polymorphic polymorphic) {
        if (polymorphic != null) {
            return this.polymorphicSchema(
                    PolymorphicInfo.of(polymorphic, ClassInfo.rawClass(element.getType())), null, null, false);
        }
        return this.valueSchema(element, null, null);
    }

    /// The schema of a record or custom data type, as the default serializer writes it.
    private Map<String, Object> dataSchema(Class<?> type, @Nullable Object written) {
        if (!this.describing.add(type)) {
            // a type that holds itself; described once
            return new LinkedHashMap<>();
        }
        try {
            List<FieldInfo> fields = this.dataFields(type);
            if (fields.size() == 1) {
                // written as its one field's value, a record's too
                FieldInfo only = fields.getFirst();
                return only.ignored() ? new LinkedHashMap<>() : this.fieldSchema(only, written);
            }
            Map<String, Object> node = new LinkedHashMap<>();
            node.put("type", "object");
            node.put("properties", this.dataProperties(fields, asMap(written)));
            return node;
        } finally {
            this.describing.remove(type);
        }
    }

    private List<FieldInfo> dataFields(Class<?> type) {
        // record components are never static
        return type.isRecord()
                ? ClassInfo.of(type).record().components()
                : ClassInfo.of(type).dataFields(this.findStaticFields);
    }

    /// The schemas of `fields` of a record or custom data type, by their keys.
    private Map<String, Object> dataProperties(List<FieldInfo> fields, @Nullable Map<String, @Nullable Object> values) {
        Map<String, Object> properties = new LinkedHashMap<>();
        for (FieldInfo info : fields) {
            if (info.ignored() || info.rawConfig()) {
                continue;
            }
            Map<String, Object> node = new LinkedHashMap<>();
            describe(node, info.comments());
            this.fieldSchema(info, values == null ? null : values.get(info.key()))
                    .forEach(node::putIfAbsent);
            properties.put(info.key(), node);
        }
        return properties;
    }

    /// The schema of a `@Polymorphic` value: any of its implementations, chosen by the discriminator.
    /// Only the implementation `values` names (or `current`) gets the defaults.
    ///
    /// @param current the class of the value a section holds, if any
    /// @param section whether it is a config section, written as sections are, or a value written by
    ///   the default serializer
    private Map<String, Object> polymorphicSchema(
            PolymorphicInfo polymorphic,
            @Nullable Class<?> current,
            @Nullable Map<String, @Nullable Object> values,
            boolean section) {
        polymorphic.checkStaticFields(this.findStaticFields);
        String discriminator = polymorphic.discriminator();
        Map<String, Class<?>> types = polymorphic.types();
        Class<?> chosen = current;
        if (values != null && values.get(discriminator) != null) {
            chosen = types.get(String.valueOf(values.get(discriminator)));
        }
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("type", "object");
        Map<String, Object> names = new LinkedHashMap<>();
        names.put("type", "string");
        names.put("enum", new ArrayList<Object>(types.keySet()));
        Map<String, Object> properties = new LinkedHashMap<>();
        properties.put(discriminator, names);
        node.put("properties", properties);
        // anyOf and not oneOf: without the discriminator, which a section can leave out, every
        // implementation matches
        List<Object> anyOf = new ArrayList<>();
        for (Map.Entry<String, Class<?>> entry : types.entrySet()) {
            Class<?> type = entry.getValue();
            Map<String, @Nullable Object> branchValues = type == chosen ? values : null;
            Map<String, Object> branch = new LinkedHashMap<>();
            Map<String, Object> branchProperties = new LinkedHashMap<>();
            Map<String, Object> name = new LinkedHashMap<>();
            name.put("const", entry.getKey());
            branchProperties.put(discriminator, name);
            FieldTypeSerializer<Object> serializer = Serializers.implementation(type);
            if (serializer != null) {
                // written by the serializer its declaration names or registered for it, below the
                // discriminator
                describe(branch, ClassInfo.of(type).comments());
                Map<String, Object> serialized = serializedSchema(serializer);
                Map<String, @Nullable Object> written = asMap(serialized.remove("properties"));
                if (written != null) {
                    written.forEach(branchProperties::putIfAbsent);
                }
                serialized.forEach(branch::putIfAbsent);
            } else if (section && !type.isRecord()) {
                ConfigLayout layout = this.layout(type);
                describe(branch, layout.classComments());
                this.putFields(null, layout, branchValues, branchProperties);
            } else if (this.describing.add(type)) {
                describe(branch, ClassInfo.of(type).comments());
                try {
                    branchProperties.putAll(this.dataProperties(this.dataFields(type), branchValues));
                } finally {
                    this.describing.remove(type);
                }
            }
            branch.put("properties", branchProperties);
            anyOf.add(branch);
        }
        node.put("anyOf", anyOf);
        return node;
    }

    // </editor-fold>

    // <editor-fold desc="Annotations" defaultstate="collapsed">

    /// Puts the comments into `node` as its description.
    private static void describe(Map<String, Object> node, List<String> comments) {
        StringBuilder description = new StringBuilder();
        for (String comment : comments) {
            if (!description.isEmpty()) {
                description.append('\n');
            }
            description.append(comment.strip());
        }
        String text = description.toString().strip();
        if (!text.isEmpty()) {
            node.put("description", text);
        }
    }

    /// Lets the rules of `annotations`, on `type`, describe what they allow in `node`.
    @SuppressWarnings("unchecked")
    private static Map<String, Object> rules(
            Map<String, Object> node, AnnotatedType type, List<Annotation> annotations) {
        for (Annotation annotation : annotations) {
            AnnotationRules.INSTANCE
                    .ruleFor((Class<Annotation>) annotation.annotationType())
                    .ifPresent(rule -> rule.populateSchema(annotation, type, node));
        }
        return node;
    }

    // </editor-fold>

    // <editor-fold desc="Defaults" defaultstate="collapsed">

    private static Map<String, Object> withDefault(Map<String, Object> node, @Nullable Object written) {
        Object value = json(written);
        if (value != null) {
            node.put("default", value);
        }
        return node;
    }

    /// `written` as a JSON value; `null` for what JSON can't hold.
    private static @Nullable Object json(@Nullable Object written) {
        return switch (written) {
            case null -> null;
            case String string -> string;
            case Boolean bool -> bool;
            case MultilineString multiline -> multiline.getString();
            case Character character -> character.toString();
            case Double d when !Double.isFinite(d) -> null;
            case Float f when !Float.isFinite(f) -> null;
            case Number number -> number;
            case Map<?, ?> map -> {
                Map<String, @Nullable Object> converted = new LinkedHashMap<>();
                map.forEach((key, value) -> converted.put(String.valueOf(key), json(value)));
                yield converted;
            }
            case Collection<?> collection -> {
                List<@Nullable Object> converted = new ArrayList<>(collection.size());
                collection.forEach(element -> converted.add(json(element)));
                yield converted;
            }
            default -> {
                if (written.getClass().isArray()) {
                    int length = Array.getLength(written);
                    List<@Nullable Object> converted = new ArrayList<>(length);
                    for (int i = 0; i < length; i++) {
                        converted.add(json(Array.get(written, i)));
                    }
                    yield converted;
                }
                // such as a java.time value a registered serializer writes
                yield written.toString();
            }
        };
    }

    @SuppressWarnings("unchecked")
    private static @Nullable Map<String, @Nullable Object> asMap(@Nullable Object value) {
        return value instanceof Map<?, ?> map ? (Map<String, @Nullable Object>) map : null;
    }

    // </editor-fold>
}
