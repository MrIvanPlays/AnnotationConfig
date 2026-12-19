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

import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
import java.io.Serial;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.NullMarked;
import org.jspecify.annotations.Nullable;

/// Finds and runs the [Validate] methods of a class.
///
/// @hidden
@NullMarked
public final class ValidateMethods {

    private static final System.Logger LOGGER = System.getLogger(ValidateMethods.class.getName());

    private static final MethodType TYPE = MethodType.methodType(void.class, Object.class);

    /// The methods of a class and its superclasses, theirs first, each taking the instance as an
    /// `Object`. Method handles are called faster than a [Method].
    private static final ClassValue<List<MethodHandle>> METHODS = new ClassValue<>() {
        @Override
        protected List<MethodHandle> computeValue(Class<?> type) {
            return find(type).stream().map(ValidateMethods::handle).toList();
        }
    };

    private ValidateMethods() {
        throw new IllegalStateException("Instantiation of utility-type class");
    }

    /// Runs the methods of `value`, a custom data type or record that a dump writes.
    ///
    /// @param name the name of the field it is written for; `null` if it is an element
    /// @throws Failure if one rejects it, the first that does
    public static void runForDump(Object value, @Nullable String name) {
        run(value, name != null ? name : value.getClass().getSimpleName(), null, null, null);
    }

    /// Runs the methods of `value`, a custom data type or record that was read.
    ///
    /// @param name the name of the field it is read for; `null` if it is an element
    /// @param settings whether to run the remaining methods after one fails
    /// @throws Failure if one rejects it
    public static void run(Object value, @Nullable String name, Settings settings) {
        run(value, name != null ? name : value.getClass().getSimpleName(), null, null, settings);
    }

    /// Runs the methods of `instance`, reporting each that rejects it.
    ///
    /// @param where what is checked: the path of a section, empty for the config itself
    /// @param read the values `instance` was read from, for `errors`
    /// @param errors where the failures go; `null` to throw the first
    static void run(Object instance, String where, @Nullable Object read, @Nullable LoadErrors errors) {
        run(instance, where, read, errors, null);
    }

    private static void run(
            Object instance,
            String where,
            @Nullable Object read,
            @Nullable LoadErrors errors,
            @Nullable Settings settings) {
        Failure first = null;
        for (MethodHandle method : METHODS.get(instance.getClass())) {
            try {
                method.invokeExact(instance);
            } catch (Error e) {
                throw e;
            } catch (Throwable e) {
                String message = message(e);
                Failure failure = new Failure(where.isEmpty() ? message : where + " ; " + message, e);
                if (settings == null) {
                    LoadErrors.report(errors, where, read, failure);
                } else if (first != null) {
                    first.addSuppressed(failure);
                } else if (settings.get(ACDefaultSettings.REPORT_ALL_ERRORS).orElse(false)) {
                    first = failure;
                } else {
                    throw failure;
                }
            }
        }
        if (first != null) {
            throw first;
        }
    }

    /// A rejected value must not fall back to the raw input when converting a map. Its enclosing
    /// option supplies the key and raw value when the failures reach the load's error collector.
    public static final class Failure extends IllegalArgumentException {

        @Serial
        private static final long serialVersionUID = 1L;

        private Failure(String message, @Nullable Throwable cause) {
            super(message, cause);
        }
    }

    /// The message of `thrown`, or what it is if it has none.
    public static String message(Throwable thrown) {
        return thrown.getMessage() != null ? thrown.getMessage() : thrown.toString();
    }

    private static List<Method> find(Class<?> type) {
        List<Method> methods = new ArrayList<>();
        Class<?> superclass = type.getSuperclass();
        if (superclass != null) {
            methods.addAll(find(superclass));
        }
        List<Method> inherited = List.copyOf(methods);
        for (Method method : declaredMethods(type)) {
            // calling an inherited method calls the one that overrides it
            if (method.isAnnotationPresent(Validate.class)
                    && inherited.stream().noneMatch(above -> overrides(method, above))) {
                methods.add(method);
            }
        }
        return methods;
    }

    /// The methods `type` declares; none if the type of a parameter or return value of one is not on the
    /// class path, as for a class with a method for an optional dependency, which can still be loaded.
    private static Method[] declaredMethods(Class<?> type) {
        try {
            return type.getDeclaredMethods();
        } catch (NoClassDefFoundError e) {
            LOGGER.log(
                    System.Logger.Level.DEBUG,
                    "Could not look for @Validate methods in " + type.getName()
                            + ": a class its methods use is missing",
                    e);
            return new Method[0];
        }
    }

    /// Whether `method` overrides `above`, a method of a superclass.
    private static boolean overrides(Method method, Method above) {
        int modifiers = above.getModifiers();
        return method.getName().equals(above.getName())
                && method.getParameterCount() == 0
                && !Modifier.isPrivate(modifiers)
                && (Modifier.isPublic(modifiers)
                        || Modifier.isProtected(modifiers)
                        || method.getDeclaringClass()
                                .getPackageName()
                                .equals(above.getDeclaringClass().getPackageName()));
    }

    private static MethodHandle handle(Method method) {
        if (Modifier.isStatic(method.getModifiers())
                || method.getParameterCount() > 0
                || method.getReturnType() != void.class) {
            throw new Failure(
                    "@Validate method '" + method.getName() + "' of "
                            + method.getDeclaringClass().getName()
                            + " must be an instance method without parameters that returns nothing",
                    null);
        }
        method.setAccessible(true);
        try {
            return MethodHandles.lookup().unreflect(method).asType(TYPE);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("@Validate method became inaccessible: " + method, e);
        }
    }
}
