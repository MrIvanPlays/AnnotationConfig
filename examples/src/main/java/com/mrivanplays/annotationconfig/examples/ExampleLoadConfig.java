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

package com.mrivanplays.annotationconfig.examples;

import com.mrivanplays.annotationconfig.core.PropertyConfig;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholder;
import com.mrivanplays.annotationconfig.core.resolver.CommentPlaceholderRegistry;
import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.WritableObject;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import com.mrivanplays.annotationconfig.core.utils.TypeToken;
import com.mrivanplays.annotationconfig.examples.ExampleConfig.SectionObject;
import com.mrivanplays.annotationconfig.examples.ExampleConfig.SomethingToSerialize;
import com.mrivanplays.annotationconfig.json.JsonConfig;
import com.mrivanplays.annotationconfig.toml.TomlConfig;
import com.mrivanplays.annotationconfig.yaml.SectionObjectList;
import com.mrivanplays.annotationconfig.yaml.SectionObjectListSerializer;
import com.mrivanplays.annotationconfig.yaml.YamlConfig;
import java.io.File;
import java.nio.file.Path;
import java.util.Map;

/// Loads [ExampleConfig] and [ExampleConfigProperties], or writes defaults for the config type
/// there isn't a default for.
public class ExampleLoadConfig {

    static void main() {
        SerializerRegistry serializers = SerializerRegistry.INSTANCE;

        // register our custom serializers
        serializers.registerSerializer(SomethingToSerialize.class, new ExampleConfig.SomethingToSerializeSerializer());

        registerCommentPlaceholders();

        // loads if the file exists, otherwise writes the defaults to it
        ExampleConfig config = new ExampleConfig();

        // this main class is also used to generate the example files, so this is not an "exact"
        // practice of how to load a config. Make sure you're using the examples just as "examples".
        loadJson5(config);
        loadJson(config);
        loadToml(config);
        loadYaml(serializers);
        loadProperties();
        loadDirectory();
        config.useDeprecatedOptions();
        readAsMap(config);

        // do stuff with config ...
    }

    static void registerCommentPlaceholders() {
        CommentPlaceholderRegistry commentPlaceholders = CommentPlaceholderRegistry.INSTANCE;

        // register a custom placeholder; a real application would put its own version here
        commentPlaceholders.registerPlaceholder(CommentPlaceholder.simple("%version%", "3.2.2"));

        // {min}, {max}, {one_of} and {matches} in a comment are what the annotation next to it allows
        commentPlaceholders.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.MIN));
        commentPlaceholders.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.MAX));
        commentPlaceholders.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.ONE_OF));
        commentPlaceholders.registerPlaceholder(CommentPlaceholder.forAnnotation(AnnotationType.MATCHES));
    }

    private static void loadJson5(ExampleConfig cfg) {
        JsonConfig.getJson5ConfigResolver().loadOrDump(cfg, new File("examples/application-config.json5"));
    }

    private static void loadJson(ExampleConfig cfg) {
        // with REPORT_ALL_ERRORS, loading reads every option, then throws one exception that lists
        // every option it couldn't read, instead of stopping at the first
        try {
            JsonConfig.getConfigResolver()
                    .loadOrDump(
                            cfg,
                            new File("examples/application-config.json"),
                            new Settings().put(ACDefaultSettings.REPORT_ALL_ERRORS, true));
        } catch (ConfigLoadException e) {
            for (ConfigLoadException.Problem problem : e.problems()) {
                System.err.println(problem.key() + ": " + problem.cause().getMessage());
            }
        }
    }

    private static void loadToml(ExampleConfig cfg) {
        TomlConfig.getConfigResolver().loadOrDump(cfg, new File("examples/application-config.toml"));
    }

    private static void loadProperties() {
        // .properties is flat, so it has a config class of its own, without sections and objects
        PropertyConfig.getConfigResolver()
                .loadOrDump(new ExampleConfigProperties(), new File("examples/application-config.properties"));
    }

    private static void loadDirectory() {
        // loads every .properties file in the directory, each into a config of its own, by file name. If
        // there is none, it writes the defaults to the file given last and returns an empty map
        Map<String, ExampleConfigProperties> configs = PropertyConfig.getConfigResolver()
                .resolveMultiple(
                        Path.of("examples"),
                        ExampleConfigProperties::new,
                        WritableObject.createFromPath(Path.of("examples/application-config.properties")));
        System.out.println("Loaded " + configs.keySet());
    }

    private static void readAsMap(ExampleConfig cfg) {
        // the values as they are written, by key; a copy, so one taken before a reload can be compared
        // with one taken after it
        Map<String, Object> values = JsonConfig.getConfigResolver().dumpToMap(cfg);
        System.out.println("gamemode is " + values.get("gamemode"));
    }

    private static void loadYaml(SerializerRegistry serializers) {
        serializers.registerSerializer(
                new TypeToken<SectionObjectList<SectionObject>>() {}.getType(), new SectionObjectListSerializer<>());
        // example settings usage.
        ExampleConfigYaml yaml = new ExampleConfigYaml();
        YamlConfig.getConfigResolver()
                .loadOrDump(
                        yaml,
                        new File("examples/application-config.yaml"),
                        new Settings().put(ACDefaultSettings.FIND_PARENT_FIELDS, true));
    }
}
