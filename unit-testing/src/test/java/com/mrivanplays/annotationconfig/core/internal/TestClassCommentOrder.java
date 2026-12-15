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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// With `FIND_PARENT_FIELDS`, the layout lists the commented classes of the hierarchy, the class a
/// config extends before the config's class, and the fields of all of them. The written comments are
/// checked by the `fields` scenarios.
class TestClassCommentOrder {

    private static ConfigLayout layout(boolean reverseFields) {
        Settings settings = ACDefaultSettings.getDefault()
                .copyWithOverrides(new Settings()
                        .put(ACDefaultSettings.FIND_PARENT_FIELDS, true)
                        .put(ACDefaultSettings.SHOULD_REVERSE_FIELDS, reverseFields));
        return AnnotatedConfigResolver.layout(new Child(), settings);
    }

    private static List<String> names(ConfigLayout layout) {
        return layout.fields().stream().map(FieldInfo::name).toList();
    }

    @Test
    void theClassesFurtherUpComeFirst() {
        Assertions.assertEquals(
                List.of(Grandparent.class, Parent.class, Child.class),
                layout(false).commentedClasses());
    }

    @Test
    void reversingTheFieldsGivesDeclarationOrderFromTheConfigsClassUp() {
        // SHOULD_REVERSE_FIELDS means declaration order; its name is kept
        Assertions.assertEquals(List.of("c1", "c2", "p1", "p2", "g1", "g2"), names(layout(true)));
        Assertions.assertEquals(List.of("g2", "g1", "p2", "p1", "c2", "c1"), names(layout(false)));
    }

    @Comment("grandparent comment")
    static class Grandparent {

        int g1 = 1;
        int g2 = 2;
    }

    @Comment("parent comment")
    static class Parent extends Grandparent {

        int p1 = 3;
        int p2 = 4;
    }

    @Comment("child comment")
    static class Child extends Parent {

        int c1 = 5;
        int c2 = 6;
    }
}
