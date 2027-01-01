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

package com.mrivanplays.annotationconfig.core.internal;

import com.mrivanplays.annotationconfig.core.annotations.Validate;
import com.mrivanplays.annotationconfig.core.resolver.ValidateException;
import com.mrivanplays.annotationconfig.core.resolver.settings.ACDefaultSettings;
import com.mrivanplays.annotationconfig.core.resolver.settings.Settings;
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
final class ValidateMethods {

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

    /// Runs the methods of `value`.
    ///
    /// @param name what is checked: the path of a section, empty for the config itself, or the name of
    ///   the field a custom data type or record is in; `null` if it is an element
    /// @param settings the settings of the load, see [#failure]; `null` for a dump
    /// @throws ValidateException if one rejects it
    static void run(Object value, @Nullable String name, @Nullable Settings settings) {
        ValidateException failure =
                failure(value, name != null ? name : value.getClass().getSimpleName(), settings);
        if (failure != null) {
            throw failure;
        }
    }

    /// Runs the methods of `value` until one rejects it; with `REPORT_ALL_ERRORS` in `settings` all of
    /// them, and the further failures are suppressed by the first.
    ///
    /// @param name what is checked, for the message; empty for the config itself
    /// @param settings the settings of the load; `null` for a dump, which stops at the first
    /// @return the first failure, `null` if no method rejects it
    static @Nullable ValidateException failure(Object value, String name, @Nullable Settings settings) {
        ValidateException first = null;
        for (MethodHandle method : METHODS.get(value.getClass())) {
            try {
                method.invokeExact(value);
            } catch (Error e) {
                throw e;
            } catch (Throwable e) {
                String message = message(e);
                ValidateException failure = new ValidateException(name.isEmpty() ? message : name + " ; " + message, e);
                if (first != null) {
                    first.addSuppressed(failure);
                } else if (settings != null
                        && settings.get(ACDefaultSettings.REPORT_ALL_ERRORS).orElse(false)) {
                    first = failure;
                } else {
                    return failure;
                }
            }
        }
        return first;
    }

    /// The message of `thrown`, or what it is if it has none.
    static String message(Throwable thrown) {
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

    /// The methods `type` declares; none if the type of parameter or return value of one is not on the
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
            throw new IllegalArgumentException("@Validate method '" + method.getName() + "' of "
                    + method.getDeclaringClass().getName()
                    + " must be an instance method without parameters that returns nothing");
        }
        method.setAccessible(true);
        try {
            return MethodHandles.lookup().unreflect(method).asType(TYPE);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("@Validate method became inaccessible: " + method, e);
        }
    }
}
