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

package com.mrivanplays.annotationconfig.scenarios.fields;

import com.mrivanplays.annotationconfig.core.annotations.Key;
import com.mrivanplays.annotationconfig.core.annotations.comment.Comment;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.scenarios.Format;
import com.mrivanplays.annotationconfig.scenarios.Scenario;
import com.mrivanplays.annotationconfig.scenarios.Sources;
import java.util.List;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.provider.MethodSource;

/// The order of the fields and their comments, and dotted names, in every format: `.properties` writes
/// fields in reverse and keeps dotted keys whole. `core.TestFields` covers which fields are options.
@ParameterizedClass(name = "{0}")
@MethodSource(Sources.ALL)
class TestFields extends Scenario {

    TestFields(Format format) {
        super(format, "fields");
    }

    // passed per call: changing the shared resolver's settings would leak into other tests
    private static Settings findParentFields() {
        return new Settings().put(ACDefaultSettings.FIND_PARENT_FIELDS, true);
    }

    // <editor-fold desc="Parent classes">

    @Test
    void theCommentsOfAncestorsComeFirst() {
        String written = dump(new Child(), findParentFields());
        assertOutput("hierarchy", written);
        Child read = new Child();
        read.g1 = 0;
        read.p1 = 0;
        read.c2 = 0;
        loadText(read, written, findParentFields());
        Assertions.assertEquals(
                List.of(1, 2, 3, 4, 5, 6), List.of(read.g1, read.g2, read.p1, read.p2, read.c1, read.c2));
    }

    // </editor-fold>

    // <editor-fold desc="Field names">

    @Test
    void dottedNamesAreNested() {
        // nested in every format but .properties, which writes server.name=lobby
        String written = assertDump("dotted-names", new DottedNames());
        DottedNames read = new DottedNames();
        read.serverName = null;
        read.serverMaxPlayers = 0;
        loadText(read, written);
        Assertions.assertEquals("lobby", read.serverName);
        Assertions.assertEquals(20, read.serverMaxPlayers);
        DottedNames config = load(new DottedNames(), "dotted-names-read");
        Assertions.assertEquals("hub", config.serverName);
        Assertions.assertEquals(50, config.serverMaxPlayers);
    }

    // </editor-fold>

    // <editor-fold desc="Parent classes: subjects">

    @Comment("grandparent comment")
    static class Grandparent {

        int g1 = 1;
        int g2 = 2;
    }

    @Comment("parent comment")
    static class Middle extends Grandparent {

        int p1 = 3;
        int p2 = 4;
    }

    @Comment("child comment")
    static class Child extends Middle {

        int c1 = 5;
        int c2 = 6;
    }

    // </editor-fold>

    // <editor-fold desc="Field names: subjects">

    @Key.Naming(Key.Naming.Style.DOTTED)
    static class DottedNames {

        @Comment("The server's name")
        String serverName = "lobby";

        int serverMaxPlayers = 20;
    }

    // </editor-fold>
}
