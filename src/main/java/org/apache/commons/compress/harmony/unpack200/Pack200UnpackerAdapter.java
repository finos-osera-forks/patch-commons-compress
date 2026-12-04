/*
 *  Licensed to the Apache Software Foundation (ASF) under one or more
 *  contributor license agreements.  See the NOTICE file distributed with
 *  this work for additional information regarding copyright ownership.
 *  The ASF licenses this file to You under the Apache License, Version 2.0
 *  (the "License"); you may not use this file except in compliance with
 *  the License.  You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 *  Unless required by applicable law or agreed to in writing, software
 *  distributed under the License is distributed on an "AS IS" BASIS,
 *  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 *  See the License for the specific language governing permissions and
 *  limitations under the License.
 */
package org.apache.commons.compress.harmony.unpack200;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.jar.JarOutputStream;

import org.apache.commons.compress.harmony.pack200.Pack200Adapter;
import org.apache.commons.compress.harmony.pack200.Pack200Exception;
import org.apache.commons.compress.java.util.jar.Pack200.Unpacker;
import org.apache.commons.compress.utils.BoundedInputStream;
import org.apache.commons.compress.utils.CloseShieldFilterInputStream;

/**
 * This class provides the binding between the standard Pack200 interface and the internal interface for (un)packing. As
 * this uses generics for the SortedMap, this class must be compiled and run on a Java 1.5 system. However, Java 1.5 is
 * not necessary to use the internal libraries for unpacking.
 */
public class Pack200UnpackerAdapter extends Pack200Adapter implements Unpacker {

    static BoundedInputStream newBoundedInputStream(final File file) throws IOException {
        return newBoundedInputStream(file.toPath());
    }

    private static BoundedInputStream newBoundedInputStream(final FileInputStream fileInputStream) throws IOException {
        final String path = readPathString(fileInputStream);
        if (path == null) {
            return newUnboundedInputStream(fileInputStream);
        }
        return newBoundedInputStream(path);
    }

    static BoundedInputStream newBoundedInputStream(final InputStream inputStream) throws IOException {
        if (inputStream instanceof BoundedInputStream) {
            return (BoundedInputStream) inputStream;
        }
        if (inputStream instanceof CloseShieldFilterInputStream) {
            // Don't unwrap to keep close shield.
            return newUnboundedInputStream(inputStream);
        }
        if (inputStream instanceof FilterInputStream) {
            final InputStream unwrapped = unwrap((FilterInputStream) inputStream);
            return unwrapped == null ? newUnboundedInputStream(inputStream) : newBoundedInputStream(unwrapped);
        }
        if (inputStream instanceof FileInputStream) {
            return newBoundedInputStream((FileInputStream) inputStream);
        }
        return newUnboundedInputStream(inputStream);
    }

    static BoundedInputStream newBoundedInputStream(final Path path) throws IOException {
        return new BoundedInputStream(new BufferedInputStream(Files.newInputStream(path)), Files.size(path));
    }

    static BoundedInputStream newBoundedInputStream(final String first, final String... more) throws IOException {
        return newBoundedInputStream(Paths.get(first, more));
    }

    static BoundedInputStream newBoundedInputStream(final URL url) throws IOException, URISyntaxException {
        return newBoundedInputStream(Paths.get(url.toURI()));
    }

    private static BoundedInputStream newUnboundedInputStream(final InputStream inputStream) {
        return new BoundedInputStream(inputStream, Long.MAX_VALUE);
    }

    @SuppressWarnings("unchecked")
    private static <T> T readField(final Object object, final Class<?> declaringClass, final String fieldName) {
        try {
            final Field field = declaringClass.getDeclaredField(fieldName);
            field.setAccessible(true);
            return (T) field.get(object);
        } catch (final ReflectiveOperationException | RuntimeException e) {
            // Java 16+ refuses access to java.io internals; callers fall back to an unbounded stream.
            return null;
        }
    }

    static String readPathString(final FileInputStream fis) {
        return readField(fis, FileInputStream.class, "path");
    }

    static InputStream unwrap(final FilterInputStream filterInputStream) {
        return readField(filterInputStream, FilterInputStream.class, "in");
    }

    /*
     * (non-Javadoc)
     *
     * @see org.apache.commons.compress.java.util.jar.Pack200.Unpacker#unpack(java.io.InputStream,
     * java.util.jar.JarOutputStream)
     */
    @Override
    public void unpack(final InputStream in, final JarOutputStream out) throws IOException {
        if (in == null || out == null) {
            throw new IllegalArgumentException("Must specify both input and output streams");
        }
        completed(0);
        try {
            new Archive(in, out).unpack();
        } catch (final Pack200Exception e) {
            throw new IOException("Failed to unpack Jar:" + String.valueOf(e));
        }
        completed(1);
        in.close();
    }

    /*
     * (non-Javadoc)
     *
     * @see org.apache.commons.compress.java.util.jar.Pack200.Unpacker#unpack(java.io.File,
     * java.util.jar.JarOutputStream)
     */
    @Override
    public void unpack(final File file, final JarOutputStream out) throws IOException {
        if (file == null || out == null) {
            throw new IllegalArgumentException("Must specify both input and output streams");
        }
        final long size = file.length();
        final int bufferSize = (size > 0 && size < DEFAULT_BUFFER_SIZE ? (int) size : DEFAULT_BUFFER_SIZE);
        try (InputStream in = new BufferedInputStream(new FileInputStream(file), bufferSize)) {
            unpack(new BoundedInputStream(in, size), out);
        }
    }
}
