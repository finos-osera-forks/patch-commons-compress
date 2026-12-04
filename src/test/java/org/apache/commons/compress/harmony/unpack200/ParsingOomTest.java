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

import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collection;
import java.util.jar.JarOutputStream;

import org.apache.commons.compress.compressors.pack200.Pack200CompressorInputStream;
import org.apache.commons.compress.harmony.pack200.Pack200Exception;
import org.apache.commons.compress.utils.BoundedInputStream;
import org.junit.Test;
import org.junit.function.ThrowingRunnable;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;
import org.junit.runners.Parameterized.Parameters;

/**
 * Pack files whose bands claim more values than the file holds must fail with an exception, not an OutOfMemoryError.
 */
@RunWith(Parameterized.class)
public class ParsingOomTest {

    @Parameters(name = "{0}")
    public static Collection<Object[]> data() {
        return Arrays.asList(new Object[][] {
            { "bandint_oom.pack" },
            { "cpfloat_oom.pack" },
            { "cputf8_oom.pack" },
            { "favoured_oom.pack" },
            { "filebits_oom.pack" },
            { "flags_oom.pack" },
            { "references_oom.pack" },
            { "segment_header_oom.pack" },
            { "signatures_oom.pack" }
        });
    }

    private final String testFileName;

    public ParsingOomTest(final String testFileName) {
        this.testFileName = testFileName;
    }

    private static void assertRejected(final ThrowingRunnable runnable) {
        final Exception e = assertThrows(Exception.class, runnable);
        assertTrue(e.toString(), e instanceof IOException || e instanceof Pack200Exception);
    }

    private URL url() {
        return Segment.class.getResource("/org/apache/commons/compress/pack/" + testFileName);
    }

    private BoundedInputStream newBoundedInputStream() throws Exception {
        final Path path = Paths.get(url().toURI());
        return new BoundedInputStream(new BufferedInputStream(Files.newInputStream(path)), Files.size(path));
    }

    @Test
    public void segmentRejectsBoundedInput() throws Exception {
        try (BoundedInputStream in = newBoundedInputStream();
                JarOutputStream out = new JarOutputStream(new ByteArrayOutputStream())) {
            assertRejected(() -> new Segment().unpack(in, out));
        }
    }

    @Test
    public void segmentRejectsResourceInput() throws Exception {
        try (InputStream in = url().openStream();
                JarOutputStream out = new JarOutputStream(new ByteArrayOutputStream())) {
            assertRejected(() -> new Segment().unpack(in, out));
        }
    }

    @Test
    public void archiveRejectsBoundedInput() throws Exception {
        try (BoundedInputStream in = newBoundedInputStream();
                JarOutputStream out = new JarOutputStream(new ByteArrayOutputStream())) {
            assertRejected(() -> new Archive(in, out).unpack());
        }
    }

    @Test
    public void archiveRejectsResourceInput() throws Exception {
        try (InputStream in = url().openStream();
                JarOutputStream out = new JarOutputStream(new ByteArrayOutputStream())) {
            assertRejected(() -> new Archive(in, out).unpack());
        }
    }

    @Test
    public void compressorStreamRejectsFile() throws Exception {
        final File file = new File(url().toURI());
        assertRejected(() -> new Pack200CompressorInputStream(file).close());
    }
}
