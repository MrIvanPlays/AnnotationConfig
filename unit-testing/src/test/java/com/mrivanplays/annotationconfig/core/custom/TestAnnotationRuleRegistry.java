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

package com.mrivanplays.annotationconfig.core.custom;

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.Matches;
import com.mrivanplays.annotationconfig.core.annotations.Max;
import com.mrivanplays.annotationconfig.core.annotations.Min;
import com.mrivanplays.annotationconfig.core.annotations.OneOf;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestAnnotationRuleRegistry {

    private static final AnnotationRules RULES = AnnotationRules.INSTANCE;

    @Test
    void theBuiltInRulesAreRegisteredAndCantBeReplacedOrUnregistered() {
        Assertions.assertTrue(RULES.hasRule(Min.class));
        Assertions.assertTrue(RULES.hasRule(Max.class));
        Assertions.assertTrue(RULES.hasRule(OneOf.class));
        Assertions.assertTrue(RULES.hasRule(Matches.class));

        //noinspection DataFlowIssue: on purpose
        Assertions.assertThrows(IllegalArgumentException.class, () -> RULES.register(Max.class, _ -> null));
        IllegalArgumentException e =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RULES.unregister(Max.class));
        Assertions.assertTrue(e.getMessage().contains("AnnotationConfig's own"), e.getMessage());
        Assertions.assertTrue(RULES.hasRule(Max.class));
    }

    @Test
    void annotationConfigsOwnAnnotationsCantHaveRules() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> RULES.register(Key.class, _ -> ValidationResult.valid()));
        Assertions.assertTrue(e.getMessage().contains("AnnotationConfig's own"), e.getMessage());
        Assertions.assertFalse(RULES.hasRule(Key.class));
    }
}
