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
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import com.mrivanplays.annotationconfig.core.resolver.MultilineString;
import com.mrivanplays.annotationconfig.core.resolver.ValueWriter;
import com.mrivanplays.annotationconfig.core.resolver.key.KeyResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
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
import java.lang.reflect.Field;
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
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// @hidden
@NullMarked
final class AnnotatedConfigResolver {

    private static final String INACCESSIBLE = "A field became inaccessible";

    private static final String SCHEMA_KEY = "$schema";

    private AnnotatedConfigResolver() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// The layout of `annotatedConfig`'s class with `settings`: its commented classes and the fields
    /// that are options, in the order they are written. Cached per class and settings.
    public static ConfigLayout layout(Object annotatedConfig, Settings settings) {
        return ClassInfo.of(annotatedConfig.getClass()).layout(settings);
    }

    // <editor-fold desc="Writing" defaultstate="collapsed">

    /// Writes `annotatedConfig` to the file `path`.
    ///
    /// @param read the values the file was read from when a load writes it back, so that the
    ///   deprecated options it has are kept; `null` for a dump, which leaves them out
    /// @param beforeReplace run once the new content is complete, before it replaces an existing
    ///   file; not run if writing it failed. `null` for nothing
    public static void dump(
            Object annotatedConfig,
            ConfigLayout layout,
            Path path,
            Settings settings,
            @Nullable String commentChar,
            ValueWriter valueWriter,
            @Nullable Map<String, @Nullable Object> read,
            @Nullable Runnable beforeReplace) {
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
                writeTo(target, annotatedConfig, layout, commentChar, valueWriter, settings, read);
                created = null;
                return;
            }

            // the old file is replaced only once the new one is complete
            // only a root has no name, and the callers reject a directory or write a loaded file
            Path name = Objects.requireNonNull(target.getFileName(), "file name");
            // a path with a file name has a parent, as it is absolute; null would be the temp directory
            tmp = Files.createTempFile(Objects.requireNonNull(parent, "parent"), name + ".", ".tmp");
            writeTo(tmp, annotatedConfig, layout, commentChar, valueWriter, settings, read);
            // the temporary file is only readable by its owner; the config keeps its permissions
            //noinspection ConstantValue: null where the file system has no POSIX permissions
            if (Files.getFileAttributeView(target, PosixFileAttributeView.class) != null) {
                Files.setPosixFilePermissions(tmp, Files.getPosixFilePermissions(target));
            }
            if (beforeReplace != null) {
                beforeReplace.run();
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
            ConfigLayout layout,
            Writer writerFeed,
            Settings settings,
            @Nullable String commentChar,
            ValueWriter valueWriter) {
        try (PrintWriter writer = new PrintWriter(writerFeed)) {
            write(annotatedConfig, writer, layout, commentChar, valueWriter, settings, null);
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to dump configuration to writer", e);
        }
    }

    private static void writeTo(
            Path file,
            Object annotatedConfig,
            ConfigLayout layout,
            @Nullable String commentChar,
            ValueWriter valueWriter,
            Settings settings,
            @Nullable Map<String, @Nullable Object> read)
            throws IOException {
        try (PrintWriter writer = new PrintWriter(Files.newBufferedWriter(file, StandardCharsets.UTF_8))) {
            write(annotatedConfig, writer, layout, commentChar, valueWriter, settings, read);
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

    /// Writes `annotatedConfig` to `writer`.
    ///
    /// @param read see [#dump(Object,ConfigLayout,Path,Settings,String,ValueWriter,Map,Runnable)]
    /// @throws IOException if writing failed
    private static void write(
            Object annotatedConfig,
            PrintWriter writer,
            ConfigLayout layout,
            @Nullable String commentChar,
            ValueWriter valueWriter,
            Settings settings,
            @Nullable Map<String, @Nullable Object> read)
            throws IOException {
        WriteContext context = new WriteContext(
                settings,
                settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow(),
                // a writer without comments gets none, so they aren't collected
                valueWriter.writesComments() ? new LinkedHashMap<>() : null);
        Map<String, @Nullable Object> toWrite = values(annotatedConfig, layout, context, true, read);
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
            for (Class<?> commented : layout.commentedClasses()) {
                for (String comment : ClassInfo.of(commented).comments()) {
                    writer.print(commentChar + comment);
                    writer.append('\n');
                }
                writer.append('\n');
            }
        }
        Map<String, List<String>> fieldComments =
                context.comments() == null ? Collections.emptyMap() : context.comments();
        valueWriter.write(toWrite, fieldComments, writer, settings);
        // checkError() flushes first
        if (writer.checkError()) {
            throw new IOException("Failed to write configuration");
        }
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
    public static Map<String, @Nullable Object> values(Object annotatedConfig, ConfigLayout layout, Settings settings) {
        // The default serializer also checks the fields of custom data types when dumping.
        // Describing their defaults for a schema is not a dump.
        if (settings.get(ACDefaultSettings.VALIDATE_BEFORE_DUMP).orElse(false)) {
            settings = settings.copy().put(ACDefaultSettings.VALIDATE_BEFORE_DUMP, false);
        }
        KeyResolver keyResolver = settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow();
        return values(annotatedConfig, layout, new WriteContext(settings, keyResolver, null), false, null);
    }

    /// The values to write, and their comments into the context.
    ///
    /// @param setRawConfig whether the `@RawConfig` field gets the values, as a dump does
    /// @param read the values read, see [#writeField]
    private static Map<String, @Nullable Object> values(
            Object annotatedConfig,
            ConfigLayout layout,
            WriteContext context,
            boolean setRawConfig,
            @Nullable Map<String, @Nullable Object> read) {
        Map<String, @Nullable Object> toWrite =
                LinkedHashMap.newLinkedHashMap(layout.fields().size());
        // the version first, so that a reader sees it before the options; a field with the same key
        // fails as a duplicate key
        ConfigVersion version = ConfigMigrator.versionOf(annotatedConfig.getClass());
        Map<String, List<String>> comments = context.comments();
        if (version != null) {
            toWrite.put(version.key(), version.value());
            if (comments != null) {
                List<String> versionComments =
                        ClassInfo.of(annotatedConfig.getClass()).commentsOf(version);
                if (!versionComments.isEmpty()) {
                    comments.put(version.key(), versionComments);
                }
            }
        }
        FieldInfo rawConfigField = null;
        for (FieldInfo field : layout.fields()) {
            if (field.rawConfig()) {
                rawConfigField = field;
            } else {
                writeField(annotatedConfig, field, context, toWrite, "", read);
            }
        }
        if (rawConfigField != null && setRawConfig) {
            setRawConfig(rawConfigField, annotatedConfig, toWrite, null);
        }
        // after the raw config is set, as on a load: a method can read it
        if (context.validate()) {
            ValidateMethods.run(annotatedConfig, "", null, null);
        }
        return toWrite;
    }

    /// Serializes `info` of `annotatedConfig` into `toWrite`, the values of the section it is in,
    /// and its comments into the context under `commentPath` + its key.
    ///
    /// @param commentPath the dotted path of the section followed by a dot, "" at the top level
    /// @param read the values read for the section when a load writes the file back, `null` for a
    ///   dump: a deprecated option is written only if they have it
    private static void writeField(
            Object annotatedConfig,
            FieldInfo info,
            WriteContext context,
            Map<String, @Nullable Object> toWrite,
            String commentPath,
            @Nullable Map<String, @Nullable Object> read) {
        if (info.deprecation() != null && (read == null || context.keyResolver().unbox(info.key(), read) == null)) {
            if (info.configObject()) {
                // left out, but an invalid one fails as it does when it is written
                Object section = fieldValue(info, annotatedConfig);
                if (section != null && Serializers.implementation(section.getClass()) == null) {
                    checkRecordSection(section.getClass());
                }
            }
            return;
        }
        if (info.configObject()) {
            writeSection(annotatedConfig, info, context, toWrite, commentPath, read);
            return;
        }
        Object value = fieldValue(info, annotatedConfig);
        if (value == null) {
            throw new IllegalArgumentException("No default value for field '" + info.name() + "'");
        }
        if (context.validate()) {
            FieldValidation.validateForDump(info, commentPath + info.key(), value, context.settings());
        }
        FieldTypeSerializer<Object> serializer = serializerFor(info);
        DataObject serialized = serializer.serialize(
                value,
                SerializationAccess.contextForField(info.field(), value, annotatedConfig, context.settings()),
                info.accessor());
        //noinspection ConstantValue: a serializer written in Java can still return null
        if (serialized == null) {
            throw new NullPointerException("Expected DataObject, but got null ; Field: "
                    + info.name()
                    + " ; Field type: "
                    + info.type().getName());
        }
        // a serializer that writes nothing leaves the option out, but an empty map is a value
        if (serialized.isEmpty() && !(value instanceof Map)) {
            return;
        }
        // the default serializer's map is taken over without a copy: nothing else holds it. Another
        // serializer may keep the data object it returned, so its map is copied
        Object written = serializer == SerializerRegistry.INSTANCE.getDefaultSerializer()
                ? SerializationAccess.writtenForm(serialized)
                : serialized.isSingleValue() ? serialized.getAsObject() : serialized.getAsMap();
        Multiline multiline = info.multiline();
        if (multiline != null) {
            if (!(written instanceof String string)) {
                throw new IllegalArgumentException("@Multiline put on a value which is not a String!");
            }
            written = new MultilineString(string, multiline.value());
        }
        boxInto(context, toWrite, info.key(), written);
        Map<String, List<String>> comments = context.comments();
        if (comments != null) {
            comments.put(commentPath + info.key(), commentsOf(info, info.comments()));
        }
    }

    /// Fails if `type`, the class of a section, is a record with a deprecated component: a record is
    /// written field by field, but read whole, as a data type is.
    static void checkRecordSection(Class<?> type) {
        if (type.isRecord()) {
            ClassInfo.of(type).checkNoDeprecatedFields();
        }
    }

    /// Writes the section of the `@ConfigObject` or `@Polymorphic` field `info`: field by field, or
    /// by the serializer of a `@Polymorphic` implementation, below the discriminator.
    private static void writeSection(
            Object annotatedConfig,
            FieldInfo info,
            WriteContext context,
            Map<String, @Nullable Object> toWrite,
            String commentPath,
            @Nullable Map<String, @Nullable Object> read) {
        Object section = section(info, annotatedConfig);
        String key = info.key();
        PolymorphicInfo polymorphic = info.polymorphic();
        Map<String, @Nullable Object> sectionValues = new LinkedHashMap<>();
        // an implementation with a serializer (declared or registered) is written by it, below the
        // discriminator
        FieldTypeSerializer<Object> own = null;
        if (polymorphic != null) {
            polymorphic.checkStaticFields(
                    context.settings().get(ACDefaultSettings.FIND_STATIC_FIELDS).orElseThrow());
            own = Serializers.implementation(section.getClass());
            if (own != null) {
                sectionValues.putAll(PolymorphicSerializer.write(
                                polymorphic,
                                own,
                                section,
                                SerializationAccess.contextForField(
                                        info.field(), section, annotatedConfig, context.settings()),
                                info.accessor())
                        .getAsMap());
            } else {
                // first, so that it is the first key of the section
                sectionValues.put(
                        polymorphic.discriminator(),
                        polymorphic.nameOf(section.getClass(), () -> describe(info, annotatedConfig)));
            }
        }
        ConfigLayout layout = layout(section, context.settings());
        Map<String, List<String>> comments = context.comments();
        if (own == null) {
            checkRecordSection(section.getClass());
            String sectionPath = comments == null && !context.validate() ? "" : commentPath + key + ".";
            Map<String, @Nullable Object> sectionRead =
                    read != null && context.keyResolver().unbox(key, read) instanceof Map<?, ?> map
                            ? asSection(map)
                            : null;
            for (FieldInfo child : layout.fields()) {
                writeField(section, child, context, sectionValues, sectionPath, sectionRead);
            }
        }
        if (context.validate()) {
            String path = commentPath + key;
            if (own == null) {
                ValidateMethods.run(section, path, null, null);
            }
            FieldValidation.validateForDump(info, path, section, context.settings());
        }
        // boxed as an option is, so that a dotted key is nested as loading reads it
        boxInto(context, toWrite, key, sectionValues);
        if (comments != null) {
            // without comments of its own, the section takes the comments of its classes: those of
            // the layout, as with FIND_PARENT_FIELDS they include the classes its class extends
            List<String> sectionComments = info.comments();
            if (sectionComments.isEmpty()) {
                sectionComments = layout.classComments();
            }
            sectionComments = commentsOf(info, sectionComments);
            if (!sectionComments.isEmpty()) {
                comments.put(commentPath + key, sectionComments);
            }
        }
    }

    /// `comments` of `info`, followed by the message of its `@DeprecatedOption`, if it has one.
    private static List<String> commentsOf(FieldInfo info, List<String> comments) {
        DeprecatedOption deprecation = info.deprecation();
        if (deprecation == null || deprecation.message().isEmpty()) {
            return comments;
        }
        List<String> withMessage = new ArrayList<>(comments.size() + 1);
        withMessage.addAll(comments);
        withMessage.add(deprecation.message());
        return withMessage;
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

    // </editor-fold>

    // <editor-fold desc="Reading" defaultstate="collapsed">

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
            ConfigLayout layout,
            Settings settings,
            @Nullable LoadErrors errors,
            String path) {
        return setFields(annotatedConfig, values, layout, settings, errors, path, null);
    }

    /// [#setFields(Object,Map,ConfigLayout,Settings,LoadErrors,String)], recording how to set back
    /// every field it sets into `undo`, if it is not `null`.
    private static boolean setFields(
            Object annotatedConfig,
            Map<String, @Nullable Object> values,
            ConfigLayout layout,
            Settings settings,
            @Nullable LoadErrors errors,
            String path,
            @Nullable List<Runnable> undo) {
        KeyResolver keyResolver = settings.get(ACDefaultSettings.KEY_RESOLVER).orElseThrow();
        int problems = LoadErrors.count(errors);
        boolean missingOptions = false;
        for (FieldInfo info : layout.fields()) {
            if (info.rawConfig()) {
                setRawConfig(info, annotatedConfig, values, undo);
                continue;
            }
            Object value = keyResolver.unbox(info.key(), values);
            boolean missing = value == null;
            if (info.configObject()) {
                missing |= setSection(info, annotatedConfig, value, settings, errors, path, undo);
            } else {
                setValue(info, annotatedConfig, value, settings, errors, path, undo);
            }
            // a deprecated option, or one of a deprecated section, is not written back for
            DeprecatedOption deprecation = info.deprecation();
            if (deprecation == null) {
                missingOptions |= missing;
            } else if (value != null) {
                settings.get(ACDefaultSettings.DEPRECATION_HANDLER)
                        .orElseThrow()
                        .handle(path + info.key(), deprecation);
            }
        }
        // not with options that failed and kept their values, which the file doesn't have
        if (LoadErrors.count(errors) == problems) {
            String section = path.isEmpty() ? path : path.substring(0, path.length() - 1);
            ValidateMethods.run(annotatedConfig, section, values, errors);
        }
        return missingOptions;
    }

    /// Reads `value`, `null` if it is missing, into the field `info`, which is not a section.
    private static void setValue(
            FieldInfo info,
            Object annotatedConfig,
            @Nullable Object value,
            Settings settings,
            @Nullable LoadErrors errors,
            String path,
            @Nullable List<Runnable> undo) {
        // an invalid @Serializer, so not collected with REPORT_ALL_ERRORS
        FieldTypeSerializer<Object> serializer = serializerFor(info);
        Object deserialized;
        boolean set = false;
        try {
            // a scalar read by the default serializer is read without the data object and context
            deserialized = serializer == SerializerRegistry.INSTANCE.getDefaultSerializer()
                    ? SerializationAccess.readScalar(value, info.type())
                    : SerializationAccess.NOT_SCALAR;
            if (deserialized == SerializationAccess.NOT_SCALAR) {
                deserialized = serializer.deserialize(
                        new DataObject(value, true),
                        SerializationContext.ofField(info.ensureAccessible(), annotatedConfig, settings),
                        info.accessor());
            }
            if (!skipNull(info, deserialized, value == null, settings)
                    && passesRules(info, deserialized, value, settings, errors, path)) {
                set = true;
            }
        } catch (RuntimeException e) {
            LoadErrors.report(errors, path + info.key(), value, e);
            return;
        }
        if (set) {
            setField(info, annotatedConfig, deserialized, undo);
        }
    }

    /// Reads `value`, `null` if it is missing, into the `@ConfigObject` or `@Polymorphic` field
    /// `info`. A value that is no section keeps the field's value.
    ///
    /// @return whether options of the section are missing
    private static boolean setSection(
            FieldInfo info,
            Object annotatedConfig,
            @Nullable Object value,
            Settings settings,
            @Nullable LoadErrors errors,
            String path,
            @Nullable List<Runnable> undo) {
        PolymorphicInfo polymorphic = info.polymorphic();
        if (polymorphic != null) {
            // an invalid annotation, so not collected with REPORT_ALL_ERRORS
            polymorphic.checkStaticFields(
                    settings.get(ACDefaultSettings.FIND_STATIC_FIELDS).orElseThrow());
            if (!(value instanceof Map)) {
                return false;
            }
            try {
                return setPolymorphic(
                        info, polymorphic, annotatedConfig, asSection(value), settings, errors, path, undo);
            } catch (RuntimeException e) {
                // an unknown discriminator; the options of the section report themselves
                LoadErrors.report(errors, path + info.key(), value, e);
                return false;
            }
        }
        Object section = section(info, annotatedConfig);
        if (!(value instanceof Map)) {
            return false;
        }
        if (!info.type().isRecord()) {
            return fill(info, annotatedConfig, section, asSection(value), settings, errors, path, undo, false);
        }
        // a record can't be filled field by field: it is read whole, and checked as one value
        Object deserialized;
        boolean set = false;
        try {
            deserialized = serializerFor(info)
                    .deserialize(
                            new DataObject(value, true),
                            SerializationAccess.contextForField(
                                    info.ensureAccessible(), section, annotatedConfig, settings),
                            info.accessor());
            // never a missing option: the value is a map
            if (!skipNull(info, deserialized, false, settings)
                    && passesRules(info, deserialized, value, settings, errors, path)) {
                set = true;
            }
        } catch (RuntimeException e) {
            LoadErrors.report(errors, path + info.key(), value, e);
            return false;
        }
        if (set) {
            setField(info, annotatedConfig, deserialized, undo);
        }
        return false;
    }

    /// Reads the `@Polymorphic` section `section` into `info`: the value it holds is filled when the
    /// section names its class, and otherwise replaced by a new instance of the class the section
    /// names. An implementation with a serializer, or a record, is read whole.
    ///
    /// @return whether options are missing, the discriminator included
    private static boolean setPolymorphic(
            FieldInfo info,
            PolymorphicInfo polymorphic,
            Object annotatedConfig,
            Map<String, @Nullable Object> section,
            Settings settings,
            @Nullable LoadErrors errors,
            String path,
            @Nullable List<Runnable> undo) {
        Object current = fieldValue(info, annotatedConfig);
        Class<?> type = polymorphic.typeOf(section, current, () -> describe(info, annotatedConfig));
        boolean missingOptions = polymorphic.lacksDiscriminator(section);
        FieldTypeSerializer<Object> own = Serializers.implementation(type);
        if (own == null && type.isRecord()) {
            // as a record @ConfigObject: read whole, the components missing from the section taking
            // their values from the record the field holds if it is of that type
            own = SerializerRegistry.INSTANCE.getDefaultSerializer();
        }
        if (own != null) {
            // read from the section without the discriminator; an empty section keeps the field's value
            if (section.isEmpty()) {
                return missingOptions;
            }
            Object read =
                    PolymorphicSerializer.read(polymorphic, own, section, type, current, annotatedConfig, settings);
            if (!skipNull(info, read, false, settings) && passesRules(info, read, section, settings, errors, path)) {
                setField(info, annotatedConfig, read, undo);
            }
            return missingOptions;
        }
        boolean sameType = current != null && current.getClass() == type;
        Object value = sameType ? current : ClassInfo.newInstance(type);
        return fill(info, annotatedConfig, value, section, settings, errors, path, undo, !sameType) || missingOptions;
    }

    /// Reads `values` into `section`, field by field, and checks it with the rules of `info`. A
    /// section that a rule rejects, or keeps the default for, gets back the values it had.
    ///
    /// @param replace whether `section` is a new value for `info`, set once it is read and passes the
    ///   rules, so that a failure leaves the field as it was; otherwise it is the field's value
    /// @return whether options are missing
    private static boolean fill(
            FieldInfo info,
            Object annotatedConfig,
            Object section,
            Map<String, @Nullable Object> values,
            Settings settings,
            @Nullable LoadErrors errors,
            String path,
            @Nullable List<Runnable> undo,
            boolean replace) {
        boolean checked = FieldValidation.hasRules(info);
        List<Runnable> sectionUndo = checked && !replace ? new ArrayList<>() : null;
        List<Runnable> fieldsUndo = replace ? null : sectionUndo != null ? sectionUndo : undo;
        boolean missingOptions = setFields(
                section, values, layout(section, settings), settings, errors, path + info.key() + ".", fieldsUndo);
        boolean accepted = !checked || passesRules(info, section, values, settings, errors, path);
        if (sectionUndo != null) {
            if (!accepted) {
                for (int i = sectionUndo.size() - 1; i >= 0; i--) {
                    sectionUndo.get(i).run();
                }
            } else if (undo != null) {
                undo.addAll(sectionUndo);
            }
        }
        if (replace && accepted) {
            setField(info, annotatedConfig, section, undo);
        }
        return missingOptions;
    }

    /// Whether `deserialized`, read for `info` from `value`, passes the rules of the field's
    /// annotations. A value a rule rejects is reported as for [#setFields]; one a rule asks to keep
    /// the default for is not set.
    private static boolean passesRules(
            FieldInfo info,
            @Nullable Object deserialized,
            @Nullable Object value,
            Settings settings,
            @Nullable LoadErrors errors,
            String path) {
        try {
            return FieldValidation.validate(info, info.key(), deserialized, settings);
        } catch (RuntimeException e) {
            LoadErrors.report(errors, path + info.key(), value, e);
            return false;
        }
    }

    /// Whether a deserialized `null` should leave the field untouched: always when the option is
    /// missing, or the field is primitive or a section, which can't be `null`; else only with
    /// `USE_DEFAULT_VALUE`.
    ///
    /// @throws IllegalArgumentException if a present option is read as null and `@RejectNull` or `FAIL`
    ///   rejects that
    private static boolean skipNull(
            FieldInfo info, @Nullable Object deserialized, boolean missingOption, Settings settings) {
        return deserialized == null
                && (missingOption
                        || !FieldValidation.checkNullRead(
                                info,
                                settings.get(ACDefaultSettings.NULL_READ_HANDLER)
                                        .orElseThrow())
                        || info.type().isPrimitive()
                        || info.section());
    }

    /// Puts the read or written values into a `@RawConfig` field.
    private static void setRawConfig(
            FieldInfo info,
            Object annotatedConfig,
            Map<String, @Nullable Object> values,
            @Nullable List<Runnable> undo) {
        if (!info.type().isAssignableFrom(DataObject.class)) {
            throw new IllegalArgumentException("@RawConfig on a field which is not DataObject");
        }
        setField(info, annotatedConfig, new DataObject(values, true), undo);
    }

    /// Sets `info` of `target` to `value`, and records how to set it back into `undo`, if it is not
    /// `null`.
    private static void setField(FieldInfo info, Object target, @Nullable Object value, @Nullable List<Runnable> undo) {
        Field field = info.ensureAccessible();
        try {
            if (undo != null) {
                Object previous = field.get(target);
                undo.add(() -> setField(info, target, previous, null));
            }
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
    }

    // </editor-fold>

    // <editor-fold desc="Helpers" defaultstate="collapsed">

    /// The value of `info` in `target`.
    static @Nullable Object fieldValue(FieldInfo info, Object target) {
        try {
            return info.ensureAccessible().get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalArgumentException(INACCESSIBLE, e);
        }
    }

    /// The value of the `@ConfigObject` field `info` in `annotatedConfig`, which must be initialized.
    private static Object section(FieldInfo info, Object annotatedConfig) {
        Object section = fieldValue(info, annotatedConfig);
        if (section == null) {
            throw new IllegalArgumentException("Non initialized config object '"
                    + info.name()
                    + "' found in annotated config '"
                    + annotatedConfig.getClass().getSimpleName()
                    + "'");
        }
        return section;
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

    /// The serializer of the field, see [Serializers#of(FieldInfo,FieldTypeSerializer)].
    private static FieldTypeSerializer<Object> serializerFor(FieldInfo info) {
        return Serializers.of(info, SerializerRegistry.INSTANCE.getDefaultSerializer());
    }

    /// `value`, a section: a map whose keys are strings, as the readers and the key resolver make
    /// them.
    @SuppressWarnings("unchecked")
    private static Map<String, @Nullable Object> asSection(Object value) {
        return (Map<String, @Nullable Object>) value;
    }

    // </editor-fold>

    /// What stays the same while one config is dumped.
    ///
    /// @param comments where the comments of all options go, under their dotted path from the root;
    ///   `null` when the writer doesn't write comments
    /// @param boxed a map reused for every [KeyResolver#boxTo] call, instead of a new one per option
    private record WriteContext(
            Settings settings,
            KeyResolver keyResolver,
            @Nullable Map<String, List<String>> comments,
            boolean validate,
            Map<String, @Nullable Object> boxed) {

        WriteContext(Settings settings, KeyResolver keyResolver, @Nullable Map<String, List<String>> comments) {
            this(
                    settings,
                    keyResolver,
                    comments,
                    settings.get(ACDefaultSettings.VALIDATE_BEFORE_DUMP).orElse(false),
                    new LinkedHashMap<>(4));
        }
    }
}
