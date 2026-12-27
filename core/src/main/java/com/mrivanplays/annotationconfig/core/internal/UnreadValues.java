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

import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.reflect.AnnotatedType;
import java.lang.reflect.AnnotatedWildcardType;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Checks the classes of the values that a load finds nothing for in the file, or a dump leaves out, so
/// that an invalid class (see [ClassInfo#dataFields(boolean)]) fails also then. Reading or writing a
/// value checks its class itself.
///
/// It follows the values the fields hold, as deep as a dump does: sections, records, custom data types
/// and the elements of lists, sets, arrays and maps. What a serializer has is not looked into.
///
/// @hidden
@NullMarked
final class UnreadValues {

    private final Settings settings;
    // Two instances of the same class can hold different values. Follow each instance once,
    // falling back to its class for a null value so recursive types also terminate.
    private final Set<Object> checked = Collections.newSetFromMap(new IdentityHashMap<>(4));

    private UnreadValues(Settings settings) {
        this.settings = settings;
    }

    /// Checks the class of the value of `info` in `holder`, and the classes of the values it holds.
    ///
    /// @param holder the object with the field; `null` for a record that isn't created yet
    /// @throws IllegalArgumentException if one of them is invalid
    static void check(FieldInfo info, @Nullable Object holder, Settings settings) {
        // most options are scalars, which hold nothing to check
        if (FieldInfo.holdsElements(info.type()) || Map.class.isAssignableFrom(info.type()) || mayBeData(info.type())) {
            new UnreadValues(settings).checkField(info, holder);
        }
    }

    private void checkField(FieldInfo info, @Nullable Object holder) {
        Object value = holder == null ? null : info.get(holder);
        if (info.configObject()) {
            if (value != null && Serializers.implementation(value.getClass()) == null) {
                ClassInfo section = ClassInfo.of(value.getClass());
                section.checkSection();
                this.checkFields(value.getClass(), section.layout(this.settings).fields(), value);
            }
        } else if (info.serializer() == null && !info.elementSerializers()) {
            this.checkValue(value, info.type(), info.field().getAnnotatedType());
        }
    }

    /// @param type the class of `value` if it is `null`
    /// @param declared the type `value` is declared with
    private void checkValue(@Nullable Object value, Class<?> type, AnnotatedType declared) {
        if (Serializers.registered(declared.getType()) != DefaultSerializer.INSTANCE) {
            return;
        }
        Collection<?> elements = value instanceof Object[] array
                ? Arrays.asList(array)
                : value instanceof Collection<?> collection ? collection : List.of();
        AnnotatedType[] elementTypes = TypeUtils.elementTypes(declared);
        if (elementTypes.length == 1) {
            this.checkElements(elements, elementTypes[0]);
        } else if (elementTypes.length == 2 && value instanceof Map<?, ?> map) {
            this.checkEntries(map.keySet(), elementTypes[0]);
            this.checkEntries(map.values(), elementTypes[1]);
        }
        Class<?> data = value == null ? type : value.getClass();
        if (mayBeData(data) && Serializers.implementation(data) == null) {
            boolean findStaticFields = this.settings.getOrThrow(ACDefaultSettings.FIND_STATIC_FIELDS);
            this.checkFields(data, ClassInfo.of(data).dataFields(findStaticFields), value);
        }
    }

    /// Checks the keys or values `entries` of a map, unless they are written as they are.
    private void checkEntries(Collection<?> entries, AnnotatedType declared) {
        if (TypeUtils.rawClass(declared.getType()) != Object.class) {
            this.checkElements(entries, declared);
        }
    }

    private void checkElements(Collection<?> elements, AnnotatedType declared) {
        AnnotatedType type = declared instanceof AnnotatedWildcardType wildcard ? TypeUtils.bound(wildcard) : declared;
        for (Object element : elements) {
            if (element != null) {
                this.checkValue(element, element.getClass(), type);
            }
        }
    }

    /// Checks the values of `fields`, the fields of `type`, in `holder`.
    private void checkFields(Class<?> type, List<FieldInfo> fields, @Nullable Object holder) {
        if (this.checked.add(holder != null ? holder : type)) {
            for (FieldInfo field : fields) {
                if (!field.ignored() && !field.rawConfig()) {
                    this.checkField(field, holder);
                }
            }
        }
    }

    /// Whether `type` can be a record or custom data type.
    private static boolean mayBeData(Class<?> type) {
        return !type.isPrimitive()
                && !type.isArray()
                && !Enum.class.isAssignableFrom(type)
                && !DefaultSerializer.isDate(type)
                && !Map.class.isAssignableFrom(type)
                && !Collection.class.isAssignableFrom(type)
                && !ClassInfo.isJdkType(type);
    }
}
