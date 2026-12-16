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
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRule;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRuleContext;
import com.mrivanplays.annotationconfig.core.annotations.custom.AnnotationRules;
import com.mrivanplays.annotationconfig.core.annotations.custom.ValidationResult;
import com.mrivanplays.annotationconfig.core.annotations.type.AnnotationType;
import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.lang.reflect.Field;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestAnnotationRuleRegistry {

    private static final AnnotationRules RULES = AnnotationRules.INSTANCE;
    private static final AnnotationRule<Checked> RULE = _ -> ValidationResult.valid();

    // the registry is global, so no test may leave the rule registered
    @AfterEach
    void unregister() {
        if (RULES.hasRule(Checked.class)) {
            RULES.unregister(Checked.class);
        }
    }

    @Test
    void registerAndUnregister() {
        RULES.register(Checked.class, RULE);
        Assertions.assertTrue(RULES.hasRule(Checked.class));
        Assertions.assertSame(RULE, RULES.ruleFor(Checked.class).orElseThrow());

        RULES.unregister(Checked.class);
        Assertions.assertFalse(RULES.hasRule(Checked.class));
        Assertions.assertTrue(RULES.ruleFor(Checked.class).isEmpty());
    }

    @Test
    void registeringTwiceIsRejected() {
        RULES.register(Checked.class, RULE);
        AnnotationRule<Checked> other = _ -> ValidationResult.useDefault();

        IllegalArgumentException e =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RULES.register(Checked.class, other));
        Assertions.assertTrue(e.getMessage().contains("already registered"), e.getMessage());
        Assertions.assertSame(RULE, RULES.ruleFor(Checked.class).orElseThrow());
    }

    @Test
    void unregisteringWithoutRuleIsRejected() {
        IllegalArgumentException e =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RULES.unregister(Checked.class));
        Assertions.assertTrue(e.getMessage().contains("never registered"), e.getMessage());
    }

    @Test
    void theBuiltInRulesAreRegisteredAndCantBeReplacedOrUnregistered() {
        Assertions.assertTrue(RULES.hasRule(Min.class));
        Assertions.assertTrue(RULES.hasRule(Max.class));
        Assertions.assertTrue(RULES.hasRule(OneOf.class));
        Assertions.assertTrue(RULES.hasRule(Matches.class));

        Assertions.assertThrows(IllegalArgumentException.class, () -> RULES.register(Max.class, _ -> null));
        IllegalArgumentException e =
                Assertions.assertThrows(IllegalArgumentException.class, () -> RULES.unregister(Max.class));
        Assertions.assertTrue(e.getMessage().contains("AnnotationConfig's own"), e.getMessage());
        Assertions.assertTrue(RULES.hasRule(Max.class));
    }

    @Test
    void theAnnotationTypesWithABuiltInRuleAreOfRuleType() {
        Set<AnnotationType> ofRuleType = EnumSet.noneOf(AnnotationType.class);
        for (AnnotationType type : AnnotationType.values()) {
            if (type.isOfRuleType()) {
                ofRuleType.add(type);
            }
        }
        Assertions.assertEquals(
                EnumSet.of(AnnotationType.MIN, AnnotationType.MAX, AnnotationType.ONE_OF, AnnotationType.MATCHES),
                ofRuleType);
    }

    @Test
    void annotationConfigsOwnAnnotationsCantHaveRules() {
        IllegalArgumentException e = Assertions.assertThrows(
                IllegalArgumentException.class, () -> RULES.register(Key.class, _ -> ValidationResult.valid()));
        Assertions.assertTrue(e.getMessage().contains("AnnotationConfig's own"), e.getMessage());
        Assertions.assertFalse(RULES.hasRule(Key.class));
    }

    @Test
    void aBuiltInRuleChecksAContext() throws NoSuchFieldException {
        Field field = Subject.class.getDeclaredField("small");
        Max max = field.getAnnotation(Max.class);
        AnnotationRule<Max> rule = RULES.ruleFor(Max.class).orElseThrow();

        Assertions.assertEquals(ValidationResult.valid(), rule.check(context(field, max, 3)));
        ValidationResult invalid = rule.check(context(field, max, 4));
        Assertions.assertEquals(ValidationResult.Result.FAIL_WITH_MESSAGE, invalid.enumValue());
        Assertions.assertEquals(
                "deserialized value is above the maximum allowed (3) ; got: 4", invalid.invalidMessage());
    }

    private static AnnotationRuleContext<Max> context(Field field, Max max, Object value) {
        return AnnotationRuleContext.of(
                "small",
                "small",
                max,
                field.getAnnotatedType(),
                null,
                value,
                AnnotationAccessor.createFromField(field));
    }

    /// An annotation only this test registers rules for.
    @Retention(RetentionPolicy.RUNTIME)
    @Target(ElementType.FIELD)
    @interface Checked {}

    static class Subject {

        @Max(maxInt = 3)
        int small = 1;
    }
}
