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

import com.mrivanplays.annotationconfig.core.serialization.AnnotationAccessor;
import java.io.IOException;
import java.io.InputStream;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

/// `AnnotationAccessor.EMPTY` is set whichever of `AnnotationAccessor` and its implementation is
/// initialized first. Other tests have usually initialized both, so the package is loaded again by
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

    @Test
    void emptyIsSetWhenTheInterfaceIsInitializedFirst() throws Exception {
        ClassLoader loader = new PackageFirstLoader(AnnotationAccessor.class.getClassLoader());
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
