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
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationValidator;
import com.mrivanplays.annotationconfig.core.annotations.custom.CustomAnnotationRegistry;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.resolver.MultilineString;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.NullReadHandleOption;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializationContext;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.MapUtils;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.UncheckedIOException;
import java.io.Writer;
import java.lang.annotation.Annotation;
import java.lang.reflect.Field;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFileAttributeView;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
final class AnnotatedConfigResolver {

    private static final String INACCESSIBLE = "A field became inaccessible";

    // the key a JSON Schema reference has in JSON
    private static final String SCHEMA_KEY = "$schema";

    private AnnotatedConfigResolver() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// The commented classes and the fields of `annotatedClass`'s class, in the order they are
    /// written. The list is cached per class and settings, and can't be modified.
    public static List<AnnotationHolder> resolveAnnotationHolders(Object annotatedClass, Settings settings) {
        boolean findParentFields =
                settings.get(ACDefaultSettings.FIND_PARENT_FIELDS).orElseThrow();
        boolean reverseFields =
                settings.get(ACDefaultSettings.SHOULD_REVERSE_FIELDS).orElseThrow();
        boolean findStaticFields =
                settings.get(ACDefaultSettings.FIND_STATIC_FIELDS).orElseThrow();
        return ClassInfo.of(annotatedClass.getClass()).holders(findParentFields, reverseFields, findStaticFields);
    }

    public static void dump(
            Object annotatedConfig,
            List<AnnotationHolder> holders,
            Path path,
            Settings settings,
            @Nullable String commentChar,
            ValueWriter valueWriter) {
        Path tmp = null;
        Path created = null;
        try {
            // a symbolic link stays a link: the file it points to is written
            Path target = followLinks(path.toAbsolutePath());
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }

            if (Files.notExists(target)) {
                // nothing to keep if writing fails, so the file is written in place, and gets the
                // permissions a new file gets; a temporary file is only readable by its owner
                created = target;
                writeTo(target, annotatedConfig, holders, commentChar, valueWriter, settings);
                created = null;
                return;
            }

            // the old file is replaced only once the new one is complete
            // only a root has no name, and the callers reject a directory or write a loaded file
            Path name = Objects.requireNonNull(target.getFileName(), "file name");
            // a path with a file name has a parent, as it is absolute; null would be the temp directory
            tmp = Files.createTempFile(Objects.requireNonNull(parent, "parent"), name + ".", ".tmp");
            writeTo(tmp, annotatedConfig, holders, commentChar, valueWriter, settings);
            // the temporary file is only readable by its owner; the config keeps its permissions
            //noinspection ConstantValue: null where the file system has no POSIX permissions
            if (Files.getFileAttributeView(target, PosixFileAttributeView.class) != null) {
                Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(target));
            }
            try {
                Files.move(tmp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to dump configuration to " + path, e);
        } finally {
            // best effort clean-up of a temporary file, or of a new file that couldn't be written
            for (Path leftOver : new @Nullable Path[] {tmp, created}) {
                if (leftOver != null) {
                    try {
                        Files.deleteIfExists(leftOver);
                    } catch (IOException e) {
                        // ignored
                    }
                }
            }
        }
    }

    public static void dump(
            Object annotatedConfig,
            List<AnnotationHolder> holders,
            Writer writerFeed,
            Settings settings,
            @Nullable String commentChar,
            ValueWriter valueWriter) {
        try (PrintWriter writer = new PrintWriter(writerFeed)) {
            toWriter(annotatedConfig, writer, holders, commentChar, valueWriter, settings);

            if (writer.checkError()) {
                throw new IOException("Failed to write configuration");
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to dump configuration to writer", e);
        }
    }

    private static void writeTo(
            Path file,
            Object annotatedConfig,
            List<AnnotationHolder> holders,
            @Nullable String commentChar,
            ValueWriter valueWriter,
            Settings settings)
            throws IOException {
        try (PrintWriter writer = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
            toWriter(annotatedConfig, writer, holders, commentChar, valueWriter, settings);
            // checkError() flushes first
            if (writer.checkError()) {
                throw new IOException("Failed to write configuration");
            }
        }
    }

    /// The file `path` points to, following symbolic links, also to a file that is missing.
    private static Path followLinks(Path path) throws IOException {
        Path current = path;
        // a cycle of links is not followed forever
        for (int i = 0; i < 40 && Files.isSymbolicLink(current); i++) {
            Path link = Files.readSymbolicLink(current);
            Path parent = current.getParent();
            current = (parent == null ? link : parent.resolve(link)).normalize();
        }
        return current;
    }

    private static void toWriter(
            Object annotatedConfig,
            PrintWriter writer,
            List<AnnotationHolder> holders,
            @Nullable String commentChar,
            ValueWriter valueWriter,
            Settings settings)
            throws IOException {
        WriteContext context = new WriteContext(
                settings,
                settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow(),
                // a writer without comments gets none, so they aren't collected
                valueWriter.writesComments() ? new LinkedHashMap<>() : null);
        Map<String, @Nullable Object> toWrite = values(annotatedConfig, holders, context, true);
        // first, as editors look for it at the start of the file
        String schema = settings.get(ACDefaultSettings.SCHEMA_REFERENCE).orElse(null);
        if (schema != null) {
            if (schema.indexOf('\n') != -1 || schema.indexOf('\r') != -1) {
                throw new IllegalArgumentException("The schema reference must not hold a line break: '" + schema + "'");
            }
            String comment = valueWriter.schemaComment(schema);
            if (comment != null) {
                writer.print(comment);
                writer.append('\n');
            }
            if (valueWriter.writesSchemaKey()) {
                toWrite = withSchemaKey(toWrite, schema);
            }
        }
        // the blank line separates the comments from the values; without comments (e.g. JSON, which
        // has none) it would be a stray leading line
        if (commentChar != null) {
            for (AnnotationHolder holder : holders) {
                if (!holder.isClass()) {
                    continue;
                }
                List<String> comments = ClassInfo.of(holder.getClazz()).comments();
                if (!comments.isEmpty()) {
                    for (String comment : comments) {
                        writer.print(commentChar + comment);
                        writer.append('\n');
                    }
                    writer.append('\n');
                }
            }
        }
        Map<String, List<String>> fieldComments =
                context.comments() == null ? Collections.emptyMap() : context.comments();
        valueWriter.write(toWrite, fieldComments, writer, settings);
    }

    /// `values` after a `"$schema"` key holding `schema`.
    private static Map<String, @Nullable Object> withSchemaKey(Map<String, @Nullable Object> values, String schema) {
        if (values.containsKey(SCHEMA_KEY)) {
            // as for any duplicate key; a config field may not take the key the reference needs
            throw new IllegalArgumentException("Duplicate key '" + SCHEMA_KEY + "': it holds the schema reference");
        }
        Map<String, @Nullable Object> withKey = LinkedHashMap.newLinkedHashMap(values.size() + 1);
        withKey.put(SCHEMA_KEY, schema);
        withKey.putAll(values);
        return withKey;
    }

    /// The values a dump of `annotatedConfig` with `settings` writes, as the map the [ValueWriter]
    /// gets. The `@RawConfig` field is left as it is.
    public static Map<String, @Nullable Object> values(
            Object annotatedConfig, List<AnnotationHolder> holders, Settings settings) {
        KeyResolver keyResolver = settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow();
        return values(annotatedConfig, holders, new WriteContext(settings, keyResolver, null), false);
    }

    /// The values to write, and their comments into the context.
    ///
    /// @param setRawConfig whether the `@RawConfig` field gets the values, as a dump does
    private static Map<String, @Nullable Object> values(
            Object annotatedConfig, List<AnnotationHolder> holders, WriteContext context, boolean setRawConfig) {
        Map<String, @Nullable Object> toWrite = LinkedHashMap.newLinkedHashMap(holders.size());
        // the version first, so that a reader sees it before the options; a field with the same key
        // fails as a duplicate key
        ConfigVersion version = ConfigMigrator.versionOf(annotatedConfig.getClass());
        Map<String, List<String>> comments = context.comments();
        if (version != null) {
            toWrite.put(version.key(), version.value());
            if (comments != null) {
                String[] versionComments = version.comments();
                if (versionComments.length > 0) {
                    comments.put(version.key(), FieldInfo.applyPlaceholders(List.of(versionComments)));
                }
            }
        }
        FieldInfo rawConfigField = null;
        for (AnnotationHolder holder : holders) {
            if (holder.isClass()) {
                continue;
            }
            FieldInfo field = holder.getInfo();
            if (field.rawConfig()) {
                rawConfigField = field;
                continue;
            }
            try {
                writeField(annotatedConfig, field, context, toWrite, "");
            } catch (IllegalAccessException e) {
                throw new IllegalArgumentException(INACCESSIBLE, e);
            }
        }
        if (rawConfigField != null && setRawConfig) {
            setRawConfig(rawConfigField, annotatedConfig, toWrite);
        }
        return toWrite;
    }

    /// The written form of a serialized value: the value itself, a list, or a map for a section.
    private static @Nullable Object unwrap(DataObject serialized) {
        return serialized.isSingleValue() ? serialized.getAsObject() : serialized.getAsMap();
    }

    /// The serializer of the field, see [Serializers#of(FieldInfo,FieldTypeSerializer)].
    private static FieldTypeSerializer<Object> serializerFor(FieldInfo info) {
        return Serializers.of(info, SerializerRegistry.INSTANCE.getDefaultSerializer());
    }

    /// The registered serializer of `type`, or the default serializer.
    private static FieldTypeSerializer<Object> serializerFor(Type type) {
        return Serializers.registered(type, SerializerRegistry.INSTANCE.getDefaultSerializer());
    }

    /// `value`, a section: a map whose keys are strings, as the readers and the key resolver make
    /// them.
    @SuppressWarnings("unchecked")
    private static Map<String, @Nullable Object> asSection(Object value) {
        return (Map<String, @Nullable Object>) value;
    }

    private static DataObject requireSerialized(@Nullable DataObject serialized, Field field, Class<?> type) {
        if (serialized == null) {
            throw new NullPointerException("Expected DataObject, but got null ; Field: "
                    + field.getName()
                    + " ; Field type: "
                    + type.getName());
        }
        return serialized;
    }

    /// The value of the `@ConfigObject` field `field`, which must be initialized.
    private static Object section(Field field, Object annotatedConfig) {
        Object section;
        try {
            section = field.get(annotatedConfig);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(
                    "Could not get config object from annotated config '"
                            + annotatedConfig.getClass().getSimpleName()
                            + "'",
                    e);
        }
        if (section == null) {
            throw new IllegalArgumentException("Non initialized config object found in annotated config '"
                    + annotatedConfig.getClass().getSimpleName()
                    + "'");
        }
        return section;
    }

    /// Puts the read or written values into a `@RawConfig` field.
    private static void setRawConfig(FieldInfo info, Object annotatedConfig, Map<String, @Nullable Object> values) {
        Field field = info.ensureAccessible();
        if (!field.getType().isAssignableFrom(DataObject.class)) {
            throw new IllegalArgumentException("@RawConfig on a field which is not DataObject");
        }
        setField(field, annotatedConfig, new DataObject(values, true));
    }

    /// The section of `info` in `annotatedConfig`, for error messages.
    private static String describe(FieldInfo info, Object annotatedConfig) {
        return "the section '"
                + info.key()
                + "' (field "
                + info.name()
                + " of "
                + annotatedConfig.getClass().getName()
                + ")";
    }

    /// Reads the `@Polymorphic` section `section` into `field`: the value it holds is filled when the
    /// section names its class, and otherwise replaced by a new instance of the class the section
    /// names.
    ///
    /// @param errors as for [#setFields]
    /// @param path the dotted path of the section followed by a dot
    /// @return whether options are missing, the discriminator included
    private static boolean setPolymorphic(
            FieldInfo info,
            PolymorphicInfo polymorphic,
            Object annotatedConfig,
            Map<String, @Nullable Object> section,
            Settings settings,
            @Nullable LoadErrors errors,
            String path) {
        Field field = info.field();
        Object current;
        try {
            current = field.get(annotatedConfig);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
        Class<?> type = polymorphic.typeOf(section, current, () -> describe(info, annotatedConfig));
        boolean missingOptions = polymorphic.lacksDiscriminator(section);
        boolean sameType = current != null && current.getClass() == type;
        FieldTypeSerializer<Object> own = Serializers.implementation(type);
        if (own == null && type.isRecord()) {
            // as a record @ConfigObject: read whole, the components missing from the section taking
            // their values from the record the field holds if it is of that type
            own = SerializerRegistry.INSTANCE.getDefaultSerializer();
        }
        if (own != null) {
            // read from the section without the discriminator; an empty section keeps the field's value
            Object read = section.isEmpty()
                    ? null
                    : PolymorphicSerializer.read(polymorphic, own, section, type, current, annotatedConfig, settings);
            if (read != null) {
                setField(field, annotatedConfig, read);
            }
            return missingOptions;
        }
        Object value = sameType ? current : ClassInfo.newInstance(type);
        missingOptions |= setFields(value, section, resolveAnnotationHolders(value, settings), settings, errors, path);
        if (!sameType) {
            // set once it is read, so a failure leaves the field as it was
            setField(field, annotatedConfig, value);
        }
        return missingOptions;
    }

    /// Serializes `field` of `annotatedConfig` into `toWrite`, the values of the section it is in,
    /// and its comments into the context under `commentPath` + its key.
    ///
    /// @param commentPath the dotted path of the section followed by a dot, "" at the top level
    private static void writeField(
            Object annotatedConfig,
            FieldInfo info,
            WriteContext context,
            Map<String, @Nullable Object> toWrite,
            String commentPath)
            throws IllegalAccessException {
        Field field = info.ensureAccessible();
        String keyName = info.key();
        Map<String, List<String>> allComments = context.comments();
        if (info.configObject()) {
            Object cfgObject = field.get(annotatedConfig);
            if (cfgObject == null) {
                throw new IllegalArgumentException("Non initialized config object '"
                        + field.getName()
                        + "' found in annotated config '"
                        + annotatedConfig.getClass().getSimpleName()
                        + "'");
            }
            PolymorphicInfo polymorphic = info.polymorphic();
            Map<String, @Nullable Object> sectionValues = new LinkedHashMap<>();
            // an implementation with a serializer (declared or registered) is written by it, below the
            // discriminator, instead of field by field
            FieldTypeSerializer<Object> own = null;
            if (polymorphic != null) {
                polymorphic.checkStaticFields(context.settings()
                        .get(ACDefaultSettings.FIND_STATIC_FIELDS)
                        .orElseThrow());
                own = Serializers.implementation(cfgObject.getClass());
                if (own != null) {
                    sectionValues.putAll(PolymorphicSerializer.write(
                                    polymorphic,
                                    own,
                                    cfgObject,
                                    SerializationContext.of(
                                            field.getName(),
                                            cfgObject,
                                            field.getType(),
                                            info.genericType(),
                                            annotatedConfig,
                                            context.settings()),
                                    info.accessor())
                            .getAsMap());
                } else {
                    // first, so that it is the first key of the section
                    sectionValues.put(
                            polymorphic.discriminator(),
                            polymorphic.nameOf(cfgObject.getClass(), () -> describe(info, annotatedConfig)));
                }
            }
            // the comments of the section's classes, used when the field itself has none
            List<String> classComments = null;
            String sectionPath = allComments == null ? "" : commentPath + keyName + ".";
            for (AnnotationHolder child : resolveAnnotationHolders(cfgObject, context.settings())) {
                if (child.isClass()) {
                    // the holder's class, not cfgObject's: with FIND_PARENT_FIELDS a holder can be a
                    // parent class, whose comments were replaced by a duplicate of the child's
                    if (allComments != null) {
                        List<String> comments = ClassInfo.of(child.getClazz()).comments();
                        if (!comments.isEmpty()) {
                            if (classComments == null) {
                                classComments = new ArrayList<>(comments.size());
                            }
                            classComments.addAll(comments);
                        }
                    }
                    continue;
                }
                if (own == null) {
                    writeField(cfgObject, child.getInfo(), context, sectionValues, sectionPath);
                }
            }
            // boxed as an option is, so that a dotted key is nested as loading reads it
            boxInto(context, toWrite, keyName, sectionValues);

            if (allComments != null) {
                List<String> comments = info.comments();
                if (!comments.isEmpty()) {
                    allComments.put(commentPath + keyName, comments);
                } else if (classComments != null) {
                    allComments.put(commentPath + keyName, classComments);
                }
            }
            return;
        }
        Object defaultsToValueObject = field.get(annotatedConfig);
        if (defaultsToValueObject == null) {
            throw new IllegalArgumentException("No default value for field '" + field.getName() + "'");
        }
        FieldTypeSerializer<Object> serializer = serializerFor(info);
        DataObject serialized = requireSerialized(
                serializer.serialize(
                        defaultsToValueObject,
                        SerializationContext.of(
                                field.getName(),
                                defaultsToValueObject,
                                field.getType(),
                                info.genericType(),
                                annotatedConfig,
                                context.settings()),
                        info.accessor()),
                field,
                field.getType());
        // a serializer that writes nothing leaves the option out, but an empty map is a value: left
        // out,
        // loading the output kept the field's default instead of the empty map
        if (serialized.isEmpty() && !(defaultsToValueObject instanceof Map)) {
            return;
        }
        // the default serializer's map is taken over without a copy: nothing else holds it. Another
        // serializer may keep the data object it returned, so its map is copied
        defaultsToValueObject = serializer == SerializerRegistry.INSTANCE.getDefaultSerializer()
                ? SerializationAccess.writtenForm(serialized)
                : unwrap(serialized);
        // check for multiline string
        Multiline multiline = info.multiline();
        if (multiline != null) {
            if (!(defaultsToValueObject instanceof String string)) {
                throw new IllegalArgumentException("@Multiline put on a value which is not a String!");
            }
            defaultsToValueObject = new MultilineString(string, multiline.value());
        }
        // check for custom annotations writeValue implementations
        CustomAnnotationRegistry caRegistry = CustomAnnotationRegistry.INSTANCE;
        if (!caRegistry.isEmpty()) {
            Class<? extends Annotation> foundWriteAnnotation = null;
            for (Annotation annotation : info.annotations()) {
                Class<? extends Annotation> type = annotation.annotationType();
                if (AnnotationType.match(type).isPresent()) {
                    continue;
                }
                Optional<AnnotationValidator<? extends Annotation>> validatorOpt = caRegistry.getValidator(type);
                if (validatorOpt.isPresent()) {
                    AnnotationValidator<? extends Annotation> validator = validatorOpt.get();
                    // writeValue takes a value; there is none when a serializer wrote null
                    Object val = defaultsToValueObject != null ? validator.writeValue(defaultsToValueObject) : null;
                    if (val == null || Objects.equals(val, defaultsToValueObject)) {
                        continue;
                    }
                    if (foundWriteAnnotation == null) {
                        // the context describes val, which is what is serialized now
                        DataObject newSerialized = requireSerialized(
                                Serializers.of(val.getClass(), SerializerRegistry.INSTANCE.getDefaultSerializer())
                                        .serialize(
                                                val,
                                                SerializationContext.of(
                                                        field.getName(),
                                                        val,
                                                        val.getClass(),
                                                        val.getClass(),
                                                        annotatedConfig,
                                                        context.settings()),
                                                info.accessor()),
                                field,
                                val.getClass());
                        if (newSerialized.isEmpty()) {
                            continue;
                        }
                        defaultsToValueObject = unwrap(newSerialized);
                        foundWriteAnnotation = type;
                    } else {
                        throw new IllegalArgumentException("Found 2 custom annotations on field '"
                                + field.getName()
                                + "' which implement 'writeValue': @"
                                + foundWriteAnnotation.getSimpleName()
                                + " and @"
                                + type.getSimpleName());
                    }
                }
            }
        }
        // manipulate the defaultsToValueObject once again before sending it to the writer
        boxInto(context, toWrite, keyName, defaultsToValueObject);

        if (allComments != null) {
            allComments.put(commentPath + keyName, info.comments());
        }
    }

    /// Puts `value` into `toWrite` under `key`, boxed by the context's key resolver.
    private static void boxInto(
            WriteContext context, Map<String, @Nullable Object> toWrite, String key, @Nullable Object value) {
        Map<String, @Nullable Object> boxed = context.boxed();
        boxed.clear();
        context.keyResolver().boxTo(key, value, boxed);
        if (boxed.size() != 1) {
            throw new IllegalArgumentException("Invalid key resolver.");
        }
        Map.Entry<String, @Nullable Object> entry = boxed.entrySet().iterator().next();
        combineMapToData(toWrite, entry.getKey(), entry.getValue());
    }

    private static void combineMapToData(Map<String, @Nullable Object> toWrite, String key, @Nullable Object value) {
        Object stored = toWrite.get(key);
        if (stored == null && !toWrite.containsKey(key)) {
            toWrite.put(key, value);
            return;
        }
        if (!(value instanceof Map)) {
            throw new IllegalArgumentException("Duplicate key '" + key + "'");
        }
        if (!(stored instanceof Map)) {
            throw new IllegalArgumentException(
                    "Key '" + key + "' is both a value and a section ; check your annotated config.");
        }
        // populateFirst merges into the stored map in place
        MapUtils.populateFirst(asSection(stored), asSection(value));
    }

    /// Reads `values` into the fields of `annotatedConfig`.
    ///
    /// @param errors where the options that can't be read go; `null` to throw the first
    /// @param path the dotted path of the section followed by a dot, "" at the top level; for
    ///   `errors`
    ///
    /// @return whether options are missing
    public static boolean setFields(
            Object annotatedConfig,
            Map<String, @Nullable Object> values,
            List<AnnotationHolder> holders,
            Settings settings,
            @Nullable LoadErrors errors,
            String path) {
        KeyResolver keyResolver = settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow();
        NullReadHandleOption nullReadHandler =
                settings.get(ACDefaultSettings.NULL_READ_HANDLER).orElseThrow();
        boolean missingOptions = false;
        for (AnnotationHolder holder : holders) {
            if (holder.isClass()) {
                continue;
            }
            FieldInfo info = holder.getInfo();
            if (info.rawConfig()) {
                setRawConfig(info, annotatedConfig, values);
                continue;
            }
            Field field = info.ensureAccessible();
            String keyName = info.key();
            Object value = keyResolver.unbox(keyName, values);
            boolean thisMissingOption = value == null;
            missingOptions |= thisMissingOption;
            if (info.configObject()) {
                PolymorphicInfo polymorphic = info.polymorphic();
                if (polymorphic != null) {
                    // an invalid annotation, so not collected with REPORT_ALL_ERRORS
                    polymorphic.checkStaticFields(
                            settings.get(ACDefaultSettings.FIND_STATIC_FIELDS).orElseThrow());
                    // as for @ConfigObject: a value that is no section keeps the field's value
                    if (value instanceof Map) {
                        try {
                            missingOptions |= setPolymorphic(
                                    info,
                                    polymorphic,
                                    annotatedConfig,
                                    asSection(value),
                                    settings,
                                    errors,
                                    path + keyName + ".");
                        } catch (RuntimeException e) {
                            // an unknown discriminator; the options of the section report themselves
                            LoadErrors.report(errors, path + keyName, value, e);
                        }
                    }
                    continue;
                }
                Object section = section(field, annotatedConfig);
                if (!(value instanceof Map)) {
                    // sections not supported, continue on
                    continue;
                }
                if (field.getType().isRecord()) {
                    // directly deserialize the value and set the field, do NOT try to set record fields
                    Type fieldType = info.genericType();
                    Object deserialized;
                    try {
                        deserialized = serializerFor(fieldType)
                                .deserialize(
                                        new DataObject(value, true),
                                        SerializationContext.of(
                                                field.getName(),
                                                section,
                                                field.getType(),
                                                fieldType,
                                                annotatedConfig,
                                                settings),
                                        info.accessor());
                    } catch (RuntimeException e) {
                        LoadErrors.report(errors, path + keyName, value, e);
                        continue;
                    }
                    // never a missing option: the value is a map
                    if (!skipNull(deserialized, false, nullReadHandler)) {
                        setField(field, annotatedConfig, deserialized);
                    }
                    continue;
                }
                missingOptions |= setFields(
                        section,
                        asSection(value),
                        resolveAnnotationHolders(section, settings),
                        settings,
                        errors,
                        path + keyName + ".");
                continue;
            }
            // an invalid @Serializer, so not collected with REPORT_ALL_ERRORS
            FieldTypeSerializer<Object> serializer = serializerFor(info);
            Object deserialized;
            try {
                // a scalar read by the default serializer is read without the data object and context
                deserialized = serializer == SerializerRegistry.INSTANCE.getDefaultSerializer()
                        ? SerializationAccess.readScalar(value, field.getType())
                        : SerializationAccess.NOT_SCALAR;
                if (deserialized == SerializationAccess.NOT_SCALAR) {
                    deserialized = serializer.deserialize(
                            new DataObject(value, true),
                            SerializationContext.ofField(field, annotatedConfig, settings),
                            info.accessor());
                }
            } catch (RuntimeException e) {
                LoadErrors.report(errors, path + keyName, value, e);
                continue;
            }
            if (skipNull(deserialized, thisMissingOption, nullReadHandler)
                    || (deserialized == null && field.getType().isPrimitive())) {
                // a primitive field can't hold null, so it keeps its value even with SET_NULL
                continue;
            }
            // @Min, @Max and custom annotations; a validator that fails silently keeps the field's value
            try {
                if (!FieldValidation.validate(info, keyName, deserialized, settings)) {
                    continue;
                }
            } catch (RuntimeException e) {
                LoadErrors.report(errors, path + keyName, value, e);
                continue;
            }
            setField(field, annotatedConfig, deserialized);
        }
        return missingOptions;
    }

    /// Whether a deserialized `null` should leave the field untouched: always when the option is
    /// missing, and when it is present but read as null only with `USE_DEFAULT_VALUE`.
    private static boolean skipNull(
            @Nullable Object deserialized, boolean missingOption, NullReadHandleOption handler) {
        return deserialized == null && (missingOption || handler == NullReadHandleOption.USE_DEFAULT_VALUE);
    }

    private static void setField(Field field, Object target, @Nullable Object value) {
        try {
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
    }

    /// What stays the same while one config is dumped.
    ///
    /// @param comments where the comments of all options go, under their dotted path from the root;
    ///   `null` when the writer doesn't write comments
    /// @param boxed a map reused for every [KeyResolver#boxTo] call, instead of a new one per option
    private record WriteContext(
            Settings settings,
            KeyResolver keyResolver,
            @Nullable Map<String, List<String>> comments,
            Map<String, @Nullable Object> boxed) {

        WriteContext(Settings settings, KeyResolver keyResolver, @Nullable Map<String, List<String>> comments) {
            this(settings, keyResolver, comments, new LinkedHashMap<>(4));
        }
    }
}
