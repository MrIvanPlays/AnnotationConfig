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

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.utils.TypeToken;
import com.mrivanplays.annotationconfig.core.utils.TypeUtils;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class TestTypeUtils {

    @Test
    void aWildcardIsKeptUntilItsArgumentsAreRequested() {
        Type list = new TypeToken<List<? extends Map<String, Integer>>>() {}.getType();
        Type map = Assertions.assertInstanceOf(WildcardType.class, TypeUtils.typeArgument(list, 0));
        Assertions.assertEquals(Map.class, TypeUtils.rawClass(map));
        Assertions.assertEquals(String.class, TypeUtils.typeArgument(map, 0));
        Assertions.assertEquals(Integer.class, TypeUtils.typeArgument(map, 1));
        Assertions.assertNull(TypeUtils.typeArgument(map, -1));
        Assertions.assertNull(TypeUtils.typeArgument(map, 2));
        Assertions.assertNull(TypeUtils.typeArgument(Map.class, 1));
    }

    @Test
    void anArrayKeepsTheArgumentsOfItsComponentType() {
        Type list = new TypeToken<List<String>>() {}.getType();
        Type array = new TypeToken<List<String>[]>() {}.getType();
        Type arrays = new TypeToken<List<? extends List<String>[]>>() {}.getType();
        Type wildcard = Assertions.assertInstanceOf(WildcardType.class, TypeUtils.typeArgument(arrays, 0));
        Assertions.assertEquals(list, TypeUtils.componentType(array));
        Assertions.assertEquals(list, TypeUtils.componentType(wildcard));
        Assertions.assertEquals(int[].class, TypeUtils.componentType(int[][].class));
        Assertions.assertEquals(int.class, TypeUtils.componentType(int[].class));
        Assertions.assertNull(TypeUtils.componentType(list));
    }

    @Test
    void aTypeVariableIsLookedThroughToItsBound() throws NoSuchFieldException {
        Type list = new TypeToken<List<String>>() {}.getType();
        // U extends T, T extends List<String>
        Type variable = Variables.class.getDeclaredField("list").getGenericType();
        Type array = Variables.class.getDeclaredField("array").getGenericType();
        Assertions.assertEquals(List.class, TypeUtils.rawClass(variable));
        Assertions.assertEquals(String.class, TypeUtils.typeArgument(variable, 0));
        Assertions.assertEquals(
                list, TypeUtils.typeArgument(Objects.requireNonNull(TypeUtils.componentType(array)), 0));
    }

    static class Variables<T extends List<String>, U extends T, A extends List<List<String>>> {
        U list;
        A[] array;
    }

    @Test
    void aLowerBoundDoesNotDetermineTheTypeOfTheValue() {
        Type lists = new TypeToken<List<? super List<String>>>() {}.getType();
        Type arrays = new TypeToken<List<? super String[]>>() {}.getType();
        Type any = new TypeToken<List<?>>() {}.getType();
        for (Type type : List.of(lists, arrays, any)) {
            Type wildcard = Assertions.assertInstanceOf(WildcardType.class, TypeUtils.typeArgument(type, 0));
            Assertions.assertEquals(Object.class, TypeUtils.rawClass(wildcard));
            Assertions.assertNull(TypeUtils.typeArgument(wildcard, 0));
            Assertions.assertNull(TypeUtils.componentType(wildcard));
        }
    }
}
