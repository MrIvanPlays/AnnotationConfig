/*
 * Copyright (c) 2020-2027 Ivan Pekov and Contributors
 *
 * This file is part of AnnotationConfig.
 *
 * Licensed under the MIT License.
 * See the LICENSE file in the project root for details.
 *
 * SPDX-License-Identifier: MIT
 */

package com.mrivanplays.annotationconfig.core.resolver;

import com.mrivanplays.annotationconfig.core.annotations.ConfigVersion;
import com.mrivanplays.annotationconfig.core.annotations.DeprecatedOption;
import com.mrivanplays.annotationconfig.core.annotations.RawConfig;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.internal.ConfigResolverImpl;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Setting;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.resolver.versioning.MigrationResult;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedType;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Represents a resolver of configurations.
///
/// Should be used for implementing new configuration types: a new type is a resolver created with
/// [#newBuilder()], given the [ValueWriter] and [ValueReader] of the format.
///
/// This interface is not meant to be implemented: create resolvers only with [#newBuilder()].
/// Methods may be added to it in any version, also in a patch release, without a default
/// implementation. A class that implements it anyway depends on internals that may change without
/// notice, and its author deals with the consequences.
///
/// @since 2.0.0
/// @author Ivan Pekov
@NullMarked
@SuppressWarnings("unused") // for users of the library
public interface ConfigResolver {

    /// Creates a new [ConfigResolver.Builder].
    ///
    /// @return new builder
    static ConfigResolver.Builder newBuilder() {
        return new ConfigResolver.Builder();
    }

    /// Returns the [ValueReader] this config resolver uses to read values.
    ///
    /// @return value reader
    /// @since 3.1.1
    ValueReader valueReader();

    /// Returns the [ValueWriter] this config resolver uses to write values.
    ///
    /// @return value writer
    /// @since 3.1.1
    ValueWriter valueWriter();

    /// Returns the comment prefix for this config resolver. May be null if the config type this
    /// resolver implements does not support comments. For example, for JSON this will always return
    /// `null`, while for YAML this will return `"# "`
    ///
    /// @return comment prefix
    /// @since 3.1.1
    @Nullable
    String commentPrefix();

    /// Returns an immutable [List] copy of the file extensions, supported by this config resolver.
    ///
    /// @return file extensions
    /// @since 3.1.1
    List<String> fileExtensions();

    /// Returns the [Settings] instance held by this config resolver.
    ///
    /// @return settings
    /// @see Settings
    Settings settings();

    /// Dumps the specified `annotatedConfig` to the specified [File] `file`. An existing file is
    /// replaced once the new one is written, and keeps its permissions; missing directories are
    /// created.
    ///
    /// To write the defaults only when the file doesn't exist yet and load it otherwise, use
    /// [#loadOrDump(Object,File)].
    ///
    /// @param annotatedConfig the annotated config you want to dump
    /// @param file the file you want to dump the annotated config to
    /// @throws FileNotWrittenException if the file can't be written
    default void dump(Object annotatedConfig, File file) {
        this.dump(annotatedConfig, file, this.settings());
    }

    /// Dumps the specified `annotatedConfig` to the specified [`file`][File], using the specified
    /// [`settings`][Settings]. An existing file is replaced once the new one is written, and keeps
    /// its permissions; missing directories are created.
    ///
    /// To write the defaults only when the file doesn't exist yet and load it otherwise, use
    /// [#loadOrDump(Object,File,Settings)].
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @param file the file to dump to
    /// @param settings the settings to use
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @throws FileNotWrittenException if the file can't be written
    /// @since 3.1.0
    default void dump(Object annotatedConfig, File file, Settings settings) {
        Objects.requireNonNull(file, "file");
        this.dump(annotatedConfig, file.toPath(), settings);
    }

    /// Dumps the specified `annotatedConfig` to the specified [Path] `path`. An existing file is
    /// replaced once the new one is written, and keeps its permissions; missing directories are
    /// created.
    ///
    /// To write the defaults only when the file doesn't exist yet and load it otherwise, use
    /// [#loadOrDump(Object,Path)].
    ///
    /// @param annotatedConfig the annotated config you want to dump
    /// @param path the file path you want to dump the annotation config to
    /// @throws FileNotWrittenException if the file can't be written
    default void dump(Object annotatedConfig, Path path) {
        this.dump(annotatedConfig, path, this.settings());
    }

    /// Dumps the specified `annotatedConfig` to the specified [`path`][Path], using the specified
    /// [`settings`][Settings]. An existing file is replaced once the new one is written, and keeps
    /// its permissions; missing directories are created.
    ///
    /// To write the defaults only when the file doesn't exist yet and load it otherwise, use
    /// [#loadOrDump(Object,Path,Settings)].
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @param path the file path to dump to
    /// @param settings the settings to use
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @throws FileNotWrittenException if the file can't be written
    /// @since 3.1.0
    void dump(Object annotatedConfig, Path path, Settings settings);

    /// Dumps the specified `annotatedConfig` to the specified [OutputStream] `os`, written in the
    /// [ACDefaultSettings#CONFIG_CHARSET] of this config resolver, UTF-8 by default. The stream is closed
    /// afterwards.
    ///
    /// @param annotatedConfig the annotated config you want to dump
    /// @param os the output stream to dump the annotated config to
    default void dump(Object annotatedConfig, OutputStream os) {
        this.dump(annotatedConfig, os, this.settings());
    }

    /// Dumps the specified `annotatedConfig` to the specified [`output stream`][OutputStream],
    /// using the specified [`settings`][Settings]. It is written in their
    /// [ACDefaultSettings#CONFIG_CHARSET], UTF-8 by default. The stream is closed afterwards.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @param os the output stream to dump to
    /// @param settings the settings to use
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @since 3.1.0
    void dump(Object annotatedConfig, OutputStream os, Settings settings);

    /// Dumps the specified `annotatedConfig` to the specified [`writable object`][WritableObject].
    /// Its writer is closed afterwards.
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @param writableObject the writable object to dump to
    /// @since 3.1.0
    default void dump(Object annotatedConfig, WritableObject writableObject) {
        this.dump(annotatedConfig, writableObject, this.settings());
    }

    /// Dumps the specified `annotatedConfig` to the specified [`writable object`][WritableObject]
    /// using the specified [`settings`][Settings]. Its writer is closed afterwards.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @param writableObject the writable object to dump to
    /// @param settings the settings to use
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @since 3.1.0
    void dump(Object annotatedConfig, WritableObject writableObject, Settings settings);

    /// Dumps the specified `annotatedConfig` to the specified [Writer] `writer`. The writer is closed
    /// afterwards.
    ///
    /// @param annotatedConfig the annotated config you want to dump
    /// @param writer the writer to dump the annotated config to
    default void dump(Object annotatedConfig, Writer writer) {
        this.dump(annotatedConfig, writer, this.settings());
    }

    /// Dumps the specified `annotatedConfig` to the specified [`writer`][Writer], using the provided
    /// [`settings`][Settings]. The writer is closed afterwards.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the config to dump
    /// @param writer the writer to dump to
    /// @param settings the settings to use
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @since 3.1.0
    void dump(Object annotatedConfig, Writer writer, Settings settings);

    /// Dumps the specified `annotatedConfig` to a [String], using the default [Settings] from the
    /// builder of this config resolver, or [ACDefaultSettings#getDefault()]. The text is what
    /// [#dump(Object,File)] would write to a file, comments and the final line break included.
    ///
    /// ```java
    /// String yaml = YamlConfig.getConfigResolver().dumpToString(config);
    /// ```
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @return the config as text in this resolver's format
    /// @since 3.1.1
    default String dumpToString(Object annotatedConfig) {
        return this.dumpToString(annotatedConfig, this.settings());
    }

    /// Dumps the specified `annotatedConfig` to a [String], using the specified
    /// [`settings`][Settings]. The text is what [#dump(Object,File,Settings)] would write to a file,
    /// comments and the final line break included.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @param settings the settings to use
    /// @return the config as text in this resolver's format
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @since 3.1.1
    String dumpToString(Object annotatedConfig, Settings settings);

    /// Dumps the specified `annotatedConfig` to a [Map], using the default [Settings] from the builder of
    /// this config resolver, or [ACDefaultSettings#getDefault()]. See [#dumpToMap(Object,Settings)].
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @return the values of the config, as a new, mutable map
    /// @since 3.2.2
    default Map<String, @Nullable Object> dumpToMap(Object annotatedConfig) {
        return this.dumpToMap(annotatedConfig, this.settings());
    }

    /// Dumps the specified `annotatedConfig` to a [Map], using the specified [`settings`][Settings]. It
    /// holds the values [#dump(Object,File,Settings)] would write to a file, without the comments and
    /// the schema reference, and [#load(Object,Map)] reads it back.
    ///
    /// ```java
    /// Map<String, Object> before = resolver.dumpToMap(config);
    /// resolver.load(config, file);
    /// boolean changed = !before.equals(resolver.dumpToMap(config));
    /// ```
    ///
    /// - A section, record, custom data type or map is a map, and a list, set or array is a list.
    /// - Numbers, booleans and characters are those of the fields. An enum constant is its text, and so
    ///   is a date or time, unless [ACDefaultSettings#NATIVE_DATES] is set. What has a serializer is what
    ///   the serializer writes.
    /// - Keys are where the key resolver puts them: `server.port` is in the map under `server`, except in
    ///   `.properties`, where it is a key of its own.
    /// - The map is a copy: changing it, or loading the config again, doesn't change the other.
    ///
    /// No format writes the values, so one the format can't hold, such as a section in `.properties`,
    /// doesn't fail. Everything else is as in a dump: [ACDefaultSettings#VALIDATE_BEFORE_DUMP] applies, a
    /// [RawConfig] field is set, and the options with [DeprecatedOption] are left out.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config to dump
    /// @param settings the settings to use
    /// @return the values of the config, as a new, mutable map
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @since 3.2.2
    Map<String, @Nullable Object> dumpToMap(Object annotatedConfig, Settings settings);

    /// Loads the specified `annotatedConfig` from the specified [File] `file` using the default
    /// [Settings] from the builder of this config resolver, or [ACDefaultSettings#getDefault()].
    ///
    /// To write the defaults when the file doesn't exist yet, use [#loadOrDump(Object,File)].
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param file the file you want to load
    /// @throws ConfigLoadException if an option can't be read
    default void load(Object annotatedConfig, File file) {
        this.load(annotatedConfig, file, this.settings());
    }

    /// Loads the specified `annotatedConfig` from the specified [Path] `path` using the default
    /// [Settings] from the builder of this config resolver, or [ACDefaultSettings#getDefault()].
    ///
    /// To write the defaults when the file doesn't exist yet, use [#loadOrDump(Object,Path)].
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param path the file path you want to load
    /// @throws ConfigLoadException if an option can't be read
    default void load(Object annotatedConfig, Path path) {
        this.load(annotatedConfig, path, this.settings());
    }

    /// Loads the specified `annotatedConfig` from the specified [File] `file` using the [Settings]
    /// `settings` specified.
    ///
    /// To write the defaults when the file doesn't exist yet, use
    /// [#loadOrDump(Object,File,Settings)].
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param file the file you want to load
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    default void load(Object annotatedConfig, File file, Settings settings) {
        Objects.requireNonNull(file, "file");
        this.load(annotatedConfig, file.toPath(), settings);
    }

    /// Loads the specified `annotatedConfig` from the specified [Path] `path` using the [Settings]
    /// `settings` specified.
    ///
    /// To write the defaults when the file doesn't exist yet, use
    /// [#loadOrDump(Object,Path,Settings)].
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param path the file path you want to load
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    void load(Object annotatedConfig, Path path, Settings settings);

    /// Loads the specified `annotatedConfig` from the specified [Map] `values` using the default
    /// [Settings] from the builder of this config resolver, or [ACDefaultSettings#getDefault()].
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param values the values you want to load
    /// @throws ConfigLoadException if an option can't be read
    default void load(Object annotatedConfig, Map<String, @Nullable Object> values) {
        this.load(annotatedConfig, values, this.settings());
    }

    /// Loads the specified `annotatedConfig` from the specified [Map] `values` using the [Settings]
    /// `settings` specified.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param values the values you want to load
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    void load(Object annotatedConfig, Map<String, @Nullable Object> values, Settings settings);

    /// Loads the specified `annotatedConfig` from the specified [InputStream] `in` using the
    /// default [Settings] from the builder of this config resolver, or
    /// [ACDefaultSettings#getDefault()]. The stream is read in their
    /// [ACDefaultSettings#CONFIG_CHARSET], UTF-8 by default, and closed afterwards.
    ///
    /// If you have a [File] or [Path], consider using [#load(Object,File)] or [#load(Object,Path)].
    /// This way AnnotationConfig can add missing options to the file if the load settings allow it.
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param in the input stream you want to load
    /// @throws ConfigLoadException if an option can't be read
    default void load(Object annotatedConfig, InputStream in) {
        this.load(annotatedConfig, in, this.settings());
    }

    /// Loads the specified `annotatedConfig` from the specified [InputStream] `in` using the
    /// [Settings] `settings` specified.
    ///
    /// The stream is read in the settings' [ACDefaultSettings#CONFIG_CHARSET], UTF-8 by default, and
    /// closed afterwards. If you have a [File] or [Path], consider using
    /// [#load(Object,File,Settings)] or [#load(Object,Path,Settings)]. This way AnnotationConfig can
    /// add missing options to the file if the load settings allow it.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param in the input stream you want to load
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    void load(Object annotatedConfig, InputStream in, Settings settings);

    /// Loads the specified `annotatedConfig` from the specified [Reader] `reader` using the default
    /// [Settings] from the builder of this config resolver, or [ACDefaultSettings#getDefault()]. The
    /// reader is closed afterwards.
    ///
    /// If you have a [File] or [Path], consider using [#load(Object,File)] or [#load(Object,Path)].
    /// This way AnnotationConfig can add missing options to the file if the load settings allow it.
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param reader the reader you want to load
    /// @throws ConfigLoadException if an option can't be read
    default void load(Object annotatedConfig, Reader reader) {
        this.load(annotatedConfig, reader, this.settings());
    }

    /// Loads the specified `annotatedConfig` from the specified [Reader] `reader` using the
    /// [Settings] `settings` specified. The reader is closed afterwards.
    ///
    /// If you have a [File] or [Path], consider using [#load(Object,File,Settings)] or
    /// [#load(Object,Path,Settings)]. This way AnnotationConfig can add missing options to the file
    /// if the load settings allow it.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config you want to load to
    /// @param reader the reader you want to load
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    void load(Object annotatedConfig, Reader reader, Settings settings);

    /// Loads the specified `annotatedConfig` from `text`, the text of a config in this resolver's
    /// format, using the default [Settings] from the builder of this config resolver, or
    /// [ACDefaultSettings#getDefault()].
    ///
    /// ```java
    /// YamlConfig.getConfigResolver().loadFromString(config, "port: 8080\n");
    /// ```
    ///
    /// A config with a [ConfigVersion] is migrated in memory, as from a [Reader]: there is no file
    /// to write the missing options or the migrated config back to. If you have a [File] or [Path],
    /// consider using [#load(Object,File)] or [#load(Object,Path)].
    ///
    /// @param annotatedConfig the annotated config to load to
    /// @param text the text to load
    /// @throws ConfigLoadException if an option can't be read
    /// @since 3.1.1
    default void loadFromString(Object annotatedConfig, String text) {
        this.loadFromString(annotatedConfig, text, this.settings());
    }

    /// Loads the specified `annotatedConfig` from `text`, the text of a config in this resolver's
    /// format, using the [Settings] `settings` specified.
    ///
    /// A config with a [ConfigVersion] is migrated in memory, as from a [Reader]: there is no file
    /// to write the missing options or the migrated config back to. If you have a [File] or [Path],
    /// consider using [#load(Object,File,Settings)] or [#load(Object,Path,Settings)].
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config to load to
    /// @param text the text to load
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @since 3.1.1
    void loadFromString(Object annotatedConfig, String text, Settings settings);

    /// Loads the specified `annotatedConfig` from the specified [File] `file`, if it exists, if not,
    /// dumps the specified `annotatedConfig` to the specified file, using the default [Settings] from
    /// the builder of this config resolver, or [ACDefaultSettings#getDefault()].
    ///
    /// @param annotatedConfig the annotated config you want to load/dump
    /// @param file the file you want to load/dump to
    /// @throws ConfigLoadException if an option can't be read
    default void loadOrDump(Object annotatedConfig, File file) {
        this.loadOrDump(annotatedConfig, file, this.settings());
    }

    /// Loads the specified `annotatedConfig` from the specified [Path] `path`, if it exists, if not,
    /// dumps the specified `annotatedConfig` to the specified file, using the default [Settings] from
    /// the builder of this config resolver, or [ACDefaultSettings#getDefault()].
    ///
    /// @param annotatedConfig the annotated config you want to load/dump
    /// @param path the file path you want to load/dump to
    /// @throws ConfigLoadException if an option can't be read
    default void loadOrDump(Object annotatedConfig, Path path) {
        this.loadOrDump(annotatedConfig, path, this.settings());
    }

    /// Loads the specified `annotatedConfig` from the specified [File] `file`, if it exists, if not,
    /// dumps the specified `annotatedConfig` to the specified file, using the [Settings] `settings`
    /// specified.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config you want to load/dump
    /// @param file the file you want to load/dump to
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    default void loadOrDump(Object annotatedConfig, File file, Settings settings) {
        Objects.requireNonNull(file, "file");
        this.loadOrDump(annotatedConfig, file.toPath(), settings);
    }

    /// Loads the specified `annotatedConfig` from the specified [Path] `path`, if it exists, if not,
    /// dumps the specified `annotatedConfig` to the specified file, using the [Settings] `settings`
    /// specified.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param annotatedConfig the annotated config you want to load/dump
    /// @param path the file path you want to load/dump to
    /// @param settings the load settings
    /// @throws ConfigLoadException if an option can't be read
    /// @throws IllegalArgumentException if the provided settings are immutable
    void loadOrDump(Object annotatedConfig, Path path, Settings settings);

    /// Loads the configurations in the [File] `dir` specified. If it holds none, the defaults are
    /// dumped to the specified [WritableObject] `dumpFile`.
    ///
    /// **The specified [File] `dir` has to be a directory.** It is created if it does not exist.
    ///
    /// @param dir the directory to load configurations from
    /// @param configToResolveTo a [Supplier] of the needed configuration objects
    /// @param dumpFile the default dump file
    /// @param <T> configuration type needed
    /// @return a map of the loaded configurations, key being the file name. If the map is empty then
    ///   AnnotationConfig couldn't find any configurations in the folder, and you should fall back to
    ///   the defaults.
    /// @throws IllegalArgumentException if the specified `dir` exists and is not a directory
    default <T> Map<String, T> resolveMultiple(File dir, Supplier<T> configToResolveTo, WritableObject dumpFile) {
        return this.resolveMultiple(dir, configToResolveTo, dumpFile, this.settings());
    }

    /// Loads the configurations in the [File] `dir` specified. If it holds none, the defaults are
    /// dumped to the specified [WritableObject] `dumpFile`.
    ///
    /// **The specified [File] `dir` has to be a directory.** It is created if it does not exist.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param dir the directory to load configurations from
    /// @param configToResolveTo a [Supplier] of the needed configuration objects
    /// @param dumpFile the default dump file
    /// @param settings the load settings to use when loading the configurations
    /// @return a map of the loaded configurations, key being the file name. If the map is empty then
    ///   AnnotationConfig couldn't find any configurations in the folder, and you should fall back to
    ///   the defaults.
    /// @throws IllegalArgumentException if the specified `dir` exists and is not a directory
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @param <T> configuration type needed
    default <T> Map<String, T> resolveMultiple(
            File dir, Supplier<T> configToResolveTo, WritableObject dumpFile, Settings settings) {
        Objects.requireNonNull(dir, "dir");
        return this.resolveMultiple(dir.toPath(), configToResolveTo, dumpFile, settings);
    }

    /// Loads the configurations in the [Path] `dir` specified. If it holds none, the defaults are
    /// dumped to the specified [WritableObject] `dumpFile`.
    ///
    /// **The specified [Path] `dir` has to be a directory.** It is created if it does not exist.
    ///
    /// @param dir the directory to load configurations from
    /// @param configToResolveTo a [Supplier] of the needed configuration objects
    /// @param dumpFile the default dump file
    /// @param <T> configuration type needed
    /// @return a map of the loaded configurations, key being the file name. If the map is empty then
    ///   AnnotationConfig couldn't find any configurations in the folder, and you should fall back to
    ///   the defaults.
    /// @throws IllegalArgumentException if the specified `dir` exists and is not a directory
    default <T> Map<String, T> resolveMultiple(Path dir, Supplier<T> configToResolveTo, WritableObject dumpFile) {
        return this.resolveMultiple(dir, configToResolveTo, dumpFile, this.settings());
    }

    /// Loads the configurations in the [Path] `dir` specified. If it holds none, the defaults are
    /// dumped to the specified [WritableObject] `dumpFile`.
    ///
    /// **The specified [Path] `dir` has to be a directory.** It is created if it does not exist.
    ///
    /// The provided settings must be _mutable_ as AnnotationConfig will fill them with defaults if
    /// they are missing.
    ///
    /// @param dir the directory to load configurations from
    /// @param configToResolveTo a [Supplier] of the needed configuration objects
    /// @param dumpFile the default dump file
    /// @param settings the load settings to use when loading the configurations
    /// @return a map of the loaded configurations, key being the file name. If the map is empty then
    ///   AnnotationConfig couldn't find any configurations in the folder, and you should fall back to
    ///   the defaults.
    /// @throws IllegalArgumentException if the specified `dir` exists and is not a directory
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @param <T> configuration type needed
    <T> Map<String, T> resolveMultiple(
            Path dir, Supplier<T> configToResolveTo, WritableObject dumpFile, Settings settings);

    /// Generates a [JSON Schema](https://json-schema.org/) of the files this resolver writes for
    /// `annotatedConfig`, using the default [Settings] from the builder of this config resolver, or
    /// [ACDefaultSettings#getDefault()] if none were specified. See [#schema(Object,Settings)].
    ///
    /// @param annotatedConfig the config to describe; its values are the defaults of the schema
    /// @return the schema
    /// @since 3.1.1
    default ConfigSchema schema(Object annotatedConfig) {
        return this.schema(annotatedConfig, this.settings());
    }

    /// Generates a [JSON Schema](https://json-schema.org/) (draft-07) of the files this resolver
    /// writes for `annotatedConfig`. Editors use it to complete and check a config as it is typed: VS
    /// Code for JSON and, with an extension, YAML, and Taplo for TOML. It describes the file, so it
    /// follows the settings as a dump does: dotted keys are nested where the key resolver nests them,
    /// and fields come in the order they are written.
    ///
    /// Each option gets the type of its field, its comments as its description, and the value
    /// `annotatedConfig` holds as its default. `@Min` and `@Max` become `minimum` and `maximum` (on
    /// strings, `minLength` and `maxLength`; on lists, sets and arrays, `minItems` and `maxItems`; on
    /// maps, `minProperties` and `maxProperties`), `@OneOf` and enums become `enum` (with `ignoreCase`,
    /// the values are only `examples`), and `@Matches` becomes `pattern` (left out with `ignoreCase`),
    /// also on element types. Sections, records, custom data types, lists, sets, arrays and maps are
    /// described down to their values, and a `@Polymorphic` value as one of its implementations, chosen
    /// by the discriminator.
    ///
    /// The schema doesn't require any option, as a config loads without them, and allows keys it
    /// doesn't describe, as loading ignores them. A value written by a serializer, from the
    /// [SerializerRegistry] or named by a `@Serializer`, is described by what the serializer adds in
    /// [FieldTypeSerializer#populateSchema(Map)], and an annotation of your own by what its rule adds in
    /// [AnnotationRule#populateSchema(Annotation,AnnotatedType,Map)]; both add nothing by default.
    ///
    /// @param annotatedConfig the config to describe; its values are the defaults of the schema
    /// @param settings the settings to describe the files of; mutable, as for
    ///   [#dump(Object,Path,Settings)]
    /// @return the schema
    /// @throws IllegalArgumentException if the provided settings are immutable
    /// @since 3.1.1
    ConfigSchema schema(Object annotatedConfig, Settings settings);

    /// Migrates the values of `file` as [#load(Object,File)] would, without changing the file or
    /// `annotatedConfig`, using the default [Settings] from the builder of this config resolver, or
    /// [ACDefaultSettings#getDefault()]. See [#dryMigrate(Object,Path,Settings)].
    ///
    /// @param annotatedConfig the config the file is of
    /// @param file the file to read
    /// @return what a load would migrate
    /// @since 3.2.1
    default MigrationResult dryMigrate(Object annotatedConfig, File file) {
        return this.dryMigrate(annotatedConfig, file, this.settings());
    }

    /// Migrates the values of `file` as [#load(Object,File,Settings)] would, without changing the
    /// file or `annotatedConfig`. See [#dryMigrate(Object,Path,Settings)].
    ///
    /// @param annotatedConfig the config the file is of
    /// @param file the file to read
    /// @param settings the settings to read the file with; mutable, as for
    ///   [#load(Object,File,Settings)]
    /// @return what a load would migrate
    /// @since 3.2.1
    default MigrationResult dryMigrate(Object annotatedConfig, File file, Settings settings) {
        Objects.requireNonNull(file, "file");
        return this.dryMigrate(annotatedConfig, file.toPath(), settings);
    }

    /// Migrates the values of the file at `path` as [#load(Object,Path)] would, without changing the
    /// file or `annotatedConfig`, using the default [Settings] from the builder of this config
    /// resolver, or [ACDefaultSettings#getDefault()]. See [#dryMigrate(Object,Path,Settings)].
    ///
    /// @param annotatedConfig the config the file is of
    /// @param path the path of the file to read
    /// @return what a load would migrate
    /// @since 3.2.1
    default MigrationResult dryMigrate(Object annotatedConfig, Path path) {
        return this.dryMigrate(annotatedConfig, path, this.settings());
    }

    /// Migrates the values of the file at `path` as [#load(Object,Path,Settings)] would, without
    /// changing anything: the file is neither rewritten nor backed up, and the fields of
    /// `annotatedConfig` are not set.
    ///
    /// The registered migration strategies are really run, on a copy of the values, and the dry run
    /// fails where the migration of a load does. The migrated values are not read into fields, so an
    /// option a load would reject afterwards is not noticed.
    ///
    /// A file that doesn't exist has no values and is not migrated, as with a load.
    ///
    /// @param annotatedConfig the config the file is of, whose class has a [ConfigVersion]
    /// @param path the path of the file to read
    /// @param settings the settings to read the file with; mutable, as for
    ///   [#load(Object,Path,Settings)]
    /// @return what a load would migrate
    /// @throws IllegalArgumentException if the class has no [ConfigVersion], the file can't be parsed,
    ///   its version is invalid or newer than the class's, or the provided settings are immutable
    /// @throws IllegalStateException if a migration strategy is missing or fails
    /// @since 3.2.1
    MigrationResult dryMigrate(Object annotatedConfig, Path path, Settings settings);

    /// Represents a builder of a [ConfigResolver].
    ///
    /// @since 2.0.0
    /// @author Ivan Pekov
    class Builder {

        @Nullable
        private String commentPrefix;

        @Nullable
        private ValueWriter valueWriter;

        @Nullable
        private ValueReader valueReader;

        @Nullable
        private Settings settings;

        @Nullable
        private List<String> fileExtensions;

        public Builder() {}

        /// Creates a copy of the specified builder.
        ///
        /// @param copy the builder you want to copy
        public Builder(ConfigResolver.Builder copy) {
            this.commentPrefix = copy.commentPrefix;
            this.valueWriter = copy.valueWriter;
            this.valueReader = copy.valueReader;
            this.settings = copy.settings == null ? null : copy.settings.copy(false);
            this.fileExtensions =
                    copy.fileExtensions == null ? new ArrayList<>() : new ArrayList<>(copy.fileExtensions);
        }

        /// Creates a copy of this builder.
        ///
        /// @return a new builder instance, copy of this builder instance
        public Builder copy() {
            return new Builder(this);
        }

        /// Sets the comment prefix for the config type you want to generate configs. Formats without
        /// comments, such as JSON, set none.
        ///
        /// @param val the comment prefix you want to set
        /// @return this instance for chaining
        public Builder withCommentPrefix(@Nullable String val) {
            this.commentPrefix = val;
            return this;
        }

        /// Sets a [ValueWriter] for the config type you want to generate configs. This cannot be null.
        ///
        /// @param val the value writer you want to set
        /// @return this instance for chaining
        public Builder withValueWriter(ValueWriter val) {
            this.valueWriter = val;
            return this;
        }

        /// Sets the value reader for the config type you want to generate configs. This cannot be null.
        ///
        /// @param val the value reader you want to set
        /// @return this instance for chaining
        public Builder withValueReader(ValueReader val) {
            this.valueReader = val;
            return this;
        }

        /// Binds the specified `value` to the specified [Setting] `setting` in the default [Settings].
        ///
        /// @param setting the setting you want this value to be bound to
        /// @param value the value bound
        /// @param <T> value type
        /// @return this instance for chaining
        public <T> Builder withSetting(Setting<T> setting, T value) {
            if (this.settings == null) {
                this.settings = ACDefaultSettings.getDefault().copy();
            }
            this.settings.put(setting, value);
            return this;
        }

        /// Sets a file extension for the config type you want to generate configs for.
        ///
        /// A config file can have multiple extensions, so calling this method multiple times with
        /// different values is allowed.
        ///
        /// As an example, the file extension for YAML is ".yml".
        ///
        /// @param fileExtension file extension
        /// @return this instance for chaining
        public Builder withFileExtension(String fileExtension) {
            if (this.fileExtensions == null) {
                this.fileExtensions = new ArrayList<>();
            }
            if (!this.fileExtensions.contains(fileExtension)) {
                this.fileExtensions.add(fileExtension);
            }
            return this;
        }

        /// Builds a new [ConfigResolver] ready for use.
        ///
        /// @return new config resolver instance
        public ConfigResolver build() {
            if (this.fileExtensions == null || this.fileExtensions.isEmpty()) {
                throw new IllegalArgumentException("No file extensions specified");
            }
            return new ConfigResolverImpl(
                    this.commentPrefix,
                    Objects.requireNonNull(this.valueWriter, "No value writer specified"),
                    Objects.requireNonNull(this.valueReader, "No value reader specified"),
                    this.settings,
                    List.copyOf(this.fileExtensions));
        }
    }
}
