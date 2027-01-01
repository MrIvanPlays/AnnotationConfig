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

package com.mrivanplays.annotationconfig.core;

import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// `AnnotationAccessor.EMPTY` is set also when its implementation is initialised before
/// `AnnotationAccessor`. Other tests have usually initialised both, so the package is loaded again by
/// a fresh class loader.
class TestAnnotationAccessorInit {

    private static final String PACKAGE = AnnotationAccessor.class.getPackageName();

    @Test
    void emptyIsSetWhenTheImplementationIsInitializedFirst() throws Exception {
        ClassLoader loader = new PackageFirstLoader(AnnotationAccessor.class.getClassLoader());
        Class.forName(PACKAGE + ".AnnotationAccessorImpl", true, loader);
        Class<?> accessor = Class.forName(AnnotationAccessor.class.getName(), true, loader);
        Assertions.assertNotNull(accessor.getField("EMPTY").get(null));
    }

    /// Defines the classes of the serialization package itself instead of asking its parent, so their
    /// static state starts fresh.
    private static final class PackageFirstLoader extends ClassLoader {

        PackageFirstLoader(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith(PACKAGE + ".") || name.indexOf('.', PACKAGE.length() + 1) >= 0) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded != null) {
                    return loaded;
                }
                try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                    if (in == null) {
                        throw new ClassNotFoundException(name);
                    }
                    byte[] bytes = in.readAllBytes();
                    return defineClass(name, bytes, 0, bytes.length);
                } catch (IOException e) {
                    throw new ClassNotFoundException(name, e);
                }
            }
        }
    }
}
