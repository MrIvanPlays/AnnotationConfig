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

import com.mrivanplays.annotationconfig.core.annotations.ConfigObject;
import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Multiline;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// `ConfigResolver#dumpToMap`: the values are as they are written, and are a copy.
class TestDumpToMap extends YamlTesting {

    @Test
    void theMapHoldsTheValuesAsTheyAreWritten() {
        Map<String, Object> values = RESOLVER.dumpToMap(new Subject());

        Assertions.assertEquals(
                Map.of(
                        "server", Map.of("port", 8080, "mode", "fast"),
                        "motd", "a\nb",
                        "ports", List.of(1, 2),
                        "names", List.of("x"),
                        "limits", Map.of("a", List.of(1)),
                        "section", Map.of("inner", 5)),
                values);

        Subject read = new Subject();
        read.port = 0;
        read.ports = new int[0];
        read.section.inner = 0;
        RESOLVER.load(read, values);
        Assertions.assertEquals(values, RESOLVER.dumpToMap(read));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theMapIsACopy() {
        Subject config = new Subject();
        Map<String, Object> values = RESOLVER.dumpToMap(config);

        config.names.add("y");
        config.limits.get("a").add(2);
        Assertions.assertEquals(List.of("x"), values.get("names"));
        Assertions.assertEquals(Map.of("a", List.of(1)), values.get("limits"));

        ((List<Object>) values.get("names")).clear();
        Assertions.assertEquals(List.of("x", "y"), config.names);
    }

    static class Subject {

        @Key("server.port")
        int port = 8080;

        @Key("server.mode")
        Mode mode = Mode.FAST;

        @Multiline('|')
        String motd = "a\nb";

        int[] ports = {1, 2};

        List<String> names = new ArrayList<>(List.of("x"));

        Map<String, List<Integer>> limits = new LinkedHashMap<>(Map.of("a", new ArrayList<>(List.of(1))));

        @ConfigObject
        Section section = new Section();

        enum Mode {
            FAST
        }

        static class Section {

            int inner = 5;
        }
    }
}
