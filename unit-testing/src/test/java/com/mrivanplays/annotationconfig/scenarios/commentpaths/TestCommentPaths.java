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

package com.mrivanplays.annotationconfig.scenarios.commentpaths;

import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.io.IOException;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// Comments are looked up by dotted path only in the maps that hold a commented key; the others are
/// written the same way without building the paths of their keys. The comments of a top-level "pool"
/// are not written for "plain.pool". The expected outputs are in the resources `scenarios/comment-paths.<extension>`.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.WITH_COMMENTED_SECTIONS)
class TestCommentPaths extends Scenario {

    TestCommentPaths(Format format) {
        super(format, "comment-paths");
    }

    private static Map<String, Object> map(Object... entries) {
        Map<String, Object> map = new LinkedHashMap<>();
        for (int i = 0; i < entries.length; i += 2) {
            map.put((String) entries[i], entries[i + 1]);
        }
        return map;
    }

    @Test
    void commentsInSomeMapsOnly() throws IOException {
        final Map<String, Object> values = map(
                "top", 1,
                "plain", map("x", map("y", 2), "pool", map("z", 5)),
                "commented", map("inner", map("deep", 3), "flat", 4));
        Map<String, List<String>> comments = new LinkedHashMap<>();
        comments.put("top", List.of());
        comments.put("commented.inner.deep", List.of("deep comment"));
        comments.put("commented.flat", List.of("flat comment", "two\nlines"));
        comments.put("pool", List.of("pool comment"));

        StringWriter out = new StringWriter();
        this.format.commentingWriter().write(values, comments, out, new Settings());
        assertOutput("output", out.toString());
        Assertions.assertEquals(numbersAsDecimals(values), numbersAsDecimals(this.format.parse(out.toString())));
    }
}
