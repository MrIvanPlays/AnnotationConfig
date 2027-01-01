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

package com.mrivanplays.annotationconfig.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import com.mrivanplays.annotationconfig.core.resolver.ConfigResolver;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.DataObjectBuilder;
import java.util.Map;
import org.junit.jupiter.api.Test;

/// Copies of builders are independent of the original.
class TestBuilderCopies {

    @Test
    void dataObjectBuilderCopyIsIndependent() {
        DataObjectBuilder original =
                new DataObjectBuilder().with("a", 1).with("section", new DataObjectBuilder().with("b", 2));
        DataObjectBuilder copy = original.copy();
        copy.with("c", 3);
        DataObject section = copy.build().get("section");
        assertNotNull(section);
        section.put("d", 4);

        assertEquals(Map.of("a", 1, "section", Map.of("b", 2)), original.build().getAsMap());
    }

    @Test
    void configResolverBuilderCopyIsIndependent() {
        ConfigResolver.Builder original = ConfigResolver.newBuilder()
                .withValueReader((_, _) -> Map.of())
                .withValueWriter((_, _, _, _) -> {})
                .withSetting(ACDefaultSettings.FIND_STATIC_FIELDS, false)
                .withFileExtension(".a");
        original.copy().withSetting(ACDefaultSettings.FIND_STATIC_FIELDS, true);

        assertFalse(original.build().settings().getOrThrow(ACDefaultSettings.FIND_STATIC_FIELDS));
    }
}
