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

package com.mrivanplays.annotationconfig.toml;

import com.fasterxml.jackson.dataformat.toml.TomlMapper;
import com.fasterxml.jackson.dataformat.toml.TomlReadFeature;
import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;

/// Helpers shared by the TOML tests.
final class TomlTesting {

    static final ConfigResolver RESOLVER = TomlConfig.getConfigResolver();

    private static final TomlMapper PARSER = TomlMapper.builder()
            .configure(TomlReadFeature.PARSE_JAVA_TIME, true)
            .build();

    private TomlTesting() {}

    /// Dumps `config`, checks that the output is valid TOML and returns it with LF endings.
    static String dump(Object config) {
        String toml = RESOLVER.dumpToString(config);
        parse(toml);
        return toml;
    }

    static <T> T load(T config, String toml) {
        RESOLVER.loadFromString(config, toml);
        return config;
    }

    /// Parses TOML with a parser of its own, independently of AnnotationConfig.
    @SuppressWarnings("unchecked")
    static Map<String, Object> parse(String toml) {
        try {
            return PARSER.readValue(toml, LinkedHashMap.class);
        } catch (IOException e) {
            throw new UncheckedIOException("Not valid TOML:\n" + toml, e);
        }
    }
}
