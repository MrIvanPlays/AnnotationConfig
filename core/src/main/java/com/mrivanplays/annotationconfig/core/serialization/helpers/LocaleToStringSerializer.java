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

package com.mrivanplays.annotationconfig.core.serialization.helpers;

import com.mrivanplays.annotationconfig.core.serialization.ContextFreeFieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.DataObject;
import com.mrivanplays.annotationconfig.core.serialization.FieldTypeSerializer;
import com.mrivanplays.annotationconfig.core.serialization.SerializerRegistry;
import java.util.IllformedLocaleException;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// A [Locale] serializer that writes locales as their language tag ([Locale#toLanguageTag()]), such as
/// `en-US`, and reads them from it.
///
/// It is not registered by default. Register it for the [Locale] fields of your configs before
/// loading or dumping them:
///
/// ```java
/// SerializerRegistry.INSTANCE.registerSerializer(Locale.class, new LocaleToStringSerializer());
/// ```
///
/// Reading ignores case and surrounding spaces. An empty value is no value, and text that is not a
/// language tag fails loading, also the `en_US` of [Locale#toString()] and the name of a language, such as
/// `english`. [Locale#ROOT] is `und`. In YAML, Norwegian has to be quoted (`"no"`): without quotes it is
/// a boolean.
///
/// @see SerializerRegistry#registerSerializer(Class, FieldTypeSerializer)
/// @author Ivan Pekov
/// @since 3.2.0
@NullMarked
public final class LocaleToStringSerializer implements ContextFreeFieldTypeSerializer<Locale> {

    /// Creates a locale serializer.
    public LocaleToStringSerializer() {}

    private static IllegalArgumentException invalid(String text, @Nullable Throwable cause) {
        return new IllegalArgumentException(
                "Invalid locale '" + text + "': expected a language tag, such as en or en-US", cause);
    }

    @Override
    public @Nullable Locale deserializeSimple(DataObject data) {
        if (data.isEmpty() || !data.isSingleValue()) {
            throw new IllegalArgumentException("Illegal locale to deserialize " + data);
        }
        String text = data.getAsString().trim();
        if (text.isEmpty()) {
            return null;
        }
        Locale locale;
        try {
            locale = new Locale.Builder().setLanguageTag(text).build();
        } catch (IllformedLocaleException e) {
            throw invalid(text, e);
        }
        // the syntax allows up to 8 letters, but no language has more than 3: it is a word, such as
        // "English", or the "false" YAML reads an unquoted no as
        if (locale.getLanguage().length() > 3) {
            throw invalid(text, null);
        }
        return locale;
    }

    @Override
    public DataObject serializeSimple(Locale value) {
        return new DataObject(value.toLanguageTag());
    }

    /// {@inheritDoc}
    @Override
    public void populateSchema(Map<String, Object> schema) {
        schema.put("type", "string");
    }
}
