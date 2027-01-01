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

import com.mrivanplays.annotationconfig.core.resolver.ConfigLoadException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.resolver.settings.StringToBooleanParser;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestStringToBooleanParser extends YamlTesting {

    @Test
    void customParserGetsTrimmedTextAndSkipsBooleansAndBlanks() {
        StringToBooleanParser parser = value -> switch (value) {
            case "enabled" -> true;
            case "disabled" -> false;
            default -> throw new IllegalArgumentException(value);
        };
        Settings settings = new Settings().put(ACDefaultSettings.STRING_TO_BOOLEAN_PARSER, parser);
        Flags flags = load(new Flags(), """
                active: ' enabled '
                optional: '  '
                options: {visible: enabled}
                flags: [true, disabled, enabled, false]
                pairs: {enabled: disabled, disabled: enabled}
                """, settings);
        Assertions.assertTrue(flags.active);
        Assertions.assertNull(flags.optional);
        Assertions.assertTrue(flags.options.visible());
        Assertions.assertEquals(List.of(true, false, true, false), flags.flags);
        Assertions.assertEquals(Map.of(true, false, false, true), flags.pairs);
    }

    @Test
    void strictParserAcceptsAllSixWordsInAnyCase() {
        Settings settings =
                new Settings().put(ACDefaultSettings.STRING_TO_BOOLEAN_PARSER, StringToBooleanParser.STRICT);
        Flags flags = load(new Flags(), "flags: ['TrUe', 'FALSE', 'Yes', 'no', ' on ', 'Off']\n", settings);
        Assertions.assertEquals(List.of(true, false, true, false, true, false), flags.flags);
    }

    @Test
    void strictParserReportsTheBadValuesOnlyForThisLoad() {
        Settings settings = TestReportAllErrors.reportAll()
                .put(ACDefaultSettings.STRING_TO_BOOLEAN_PARSER, StringToBooleanParser.STRICT);
        String text = "active: ture\nflags: [true, typo]\n";
        ConfigLoadException error =
                Assertions.assertThrows(ConfigLoadException.class, () -> load(new Flags(), text, settings));
        Assertions.assertEquals(List.of("active", "flags[1]"), TestReportAllErrors.keys(error));
        Assertions.assertEquals("typo", error.problems().getLast().value());
        Assertions.assertTrue(error.getMessage().contains("ture"), error.getMessage());

        Flags defaults = load(new Flags(), text);
        Assertions.assertFalse(defaults.active);
        Assertions.assertEquals(List.of(true, false), defaults.flags);
    }

    static class Flags {
        boolean active = true;
        Boolean optional = true;
        Options options = new Options(false);
        List<Boolean> flags = List.of();
        Map<Boolean, Boolean> pairs = Map.of();
    }

    record Options(boolean visible) {}
}
