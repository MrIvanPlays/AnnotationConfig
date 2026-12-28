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
