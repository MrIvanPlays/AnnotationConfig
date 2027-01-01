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

package com.mrivanplays.annotationconfig.yaml;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.key.DottedResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Setting;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import org.jspecify.annotations.NullMarked;
import org.yaml.snakeyaml.Yaml;

/// Represents configuration, utilising YAML.
///
/// @since 1.0.0
/// @author Ivan Pekov
@NullMarked
public final class YamlConfig {

    /// The [Setting] with which the [Yaml] instance is referenced in the [Settings]. A configured instance is used for
    /// reading and writing, and has to be created with `DumperOptions.setProcessComments(true)`, otherwise comments are
    /// dropped.
    public static final Setting<Yaml> YAML_INSTANCE = Setting.of("yaml", Yaml.class);

    /// Whether to reject a repeated explicit key in the same mapping before loading any options: the
    /// load fails with an [IllegalArgumentException] whose cause is a [DuplicateKeyException]. Keys are
    /// compared as the text they are read as, so `1` and `'1'` are the same key. A key inherited through
    /// `<<` can still be overridden. Defaults to `false`, which leaves the policy to SnakeYAML (the last
    /// value wins by default).
    ///
    /// @since 3.2.0
    public static final Setting<Boolean> REJECT_DUPLICATE_KEYS = Setting.of("reject_duplicate_keys", Boolean.class);

    static final YamlHandler HANDLER = new YamlHandler();

    private YamlConfig() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Returns the [ConfigResolver] instance of YamlConfig.
    ///
    /// @return config resolver
    public static ConfigResolver getConfigResolver() {
        return ResolverHolder.RESOLVER;
    }

    // <editor-fold desc="Internal Implementation" defaultstate="collapsed">
    private static ConfigResolver createConfigResolver() {
        return ConfigResolver.newBuilder()
                .withValueReader(HANDLER)
                .withValueWriter(HANDLER)
                .withSetting(ACDefaultSettings.SHOULD_REVERSE_FIELDS, true)
                .withSetting(ACDefaultSettings.KEY_RESOLVER, DottedResolver.getInstance())
                .withSetting(REJECT_DUPLICATE_KEYS, false)
                .withCommentPrefix("# ")
                .withFileExtension(".yml")
                .withFileExtension(".yaml")
                .build();
    }

    /// Builds the resolver on first use; class initialisation makes that happen exactly once.
    private static final class ResolverHolder {

        static final ConfigResolver RESOLVER = createConfigResolver();
    }
    // </editor-fold>
}
