/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.commons.compress.archivers.dump;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.InputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.util.Map;

import org.apache.commons.compress.AbstractTestCase;
import org.apache.commons.compress.archivers.ArchiveEntry;
import org.apache.commons.compress.archivers.ArchiveException;
import org.apache.commons.compress.utils.IOUtils;
import org.junit.Test;

public class DumpArchiveInputStreamTest extends AbstractTestCase {

    @Test
    public void testNotADumpArchive() throws Exception {
        try (InputStream is = Files.newInputStream(getFile("bla.zip").toPath())) {
            new DumpArchiveInputStream(is).close();
            fail("expected an exception");
        } catch (final ArchiveException ex) {
            // expected
            assertTrue(ex.getCause() instanceof ShortFileException);
        }
    }

    @Test
    public void testNotADumpArchiveButBigEnough() throws Exception {
        try (InputStream is = Files.newInputStream(getFile("zip64support.tar.bz2").toPath())) {
            new DumpArchiveInputStream(is).close();
            fail("expected an exception");
        } catch (final ArchiveException ex) {
            // expected
            assertTrue(ex.getCause() instanceof UnrecognizedFormatException);
        }
    }

    @Test
    public void testConsumesArchiveCompletely() throws Exception {
        final InputStream is = DumpArchiveInputStreamTest.class
            .getResourceAsStream("/archive_with_trailer.dump");
        final DumpArchiveInputStream dump = new DumpArchiveInputStream(is);
        while (dump.getNextDumpEntry() != null) {
            // just consume the archive
        }
        final byte[] expected = new byte[] {
            'H', 'e', 'l', 'l', 'o', ',', ' ', 'w', 'o', 'r', 'l', 'd', '!', '\n'
        };
        final byte[] actual = new byte[expected.length];
        is.read(actual);
        assertArrayEquals(expected, actual);
        dump.close();
    }

    @Test
    public void singleByteReadConsistentlyReturnsMinusOneAtEof() throws Exception {
        try (InputStream in = Files.newInputStream(getFile("bla.dump").toPath());
             DumpArchiveInputStream archive = new DumpArchiveInputStream(in)) {
            final ArchiveEntry e = archive.getNextEntry();
            IOUtils.toByteArray(archive);
            assertEquals(-1, archive.read());
            assertEquals(-1, archive.read());
        }
    }

    @Test
    public void multiByteReadConsistentlyReturnsMinusOneAtEof() throws Exception {
        final byte[] buf = new byte[2];
        try (InputStream in = Files.newInputStream(getFile("bla.dump").toPath());
             DumpArchiveInputStream archive = new DumpArchiveInputStream(in)) {
            final ArchiveEntry e = archive.getNextEntry();
            IOUtils.toByteArray(archive);
            assertEquals(-1, archive.read(buf));
            assertEquals(-1, archive.read(buf));
        }
    }

    @Test(timeout = 15000)
    public void testLoopingInodes() throws Exception {
        try (InputStream is = Files.newInputStream(getFile("org/apache/commons/compress/dump/looping_inodes-fail.dump").toPath());
             DumpArchiveInputStream archive = new DumpArchiveInputStream(is)) {
            archive.getNextEntry();
            try {
                archive.getNextEntry();
                fail("expected a DumpArchiveException");
            } catch (final DumpArchiveException ex) {
                // expected
            }
        }
    }

    @Test(timeout = 20000)
    public void testRecLenZeroLongExecution() throws Exception {
        try (InputStream is = Files.newInputStream(getFile("org/apache/commons/compress/dump/reclen_zero-fail.dump").toPath());
             DumpArchiveInputStream archive = new DumpArchiveInputStream(is)) {
            try {
                archive.getNextEntry();
                fail("expected a DumpArchiveException");
            } catch (final DumpArchiveException ex) {
                // expected
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    public void getPathAcceptsInodeWithHighBitSet() throws Exception {
        final int ino = 0x80000002;
        final byte[] header = new byte[1024];
        header[20] = 2;
        header[23] = (byte) 0x80;
        try (InputStream in = Files.newInputStream(getFile("bla.dump").toPath());
             DumpArchiveInputStream archive = new DumpArchiveInputStream(in)) {
            final Field names = DumpArchiveInputStream.class.getDeclaredField("names");
            names.setAccessible(true);
            ((Map<Integer, Dirent>) names.get(archive)).put(ino, new Dirent(ino, ino, 4, "root"));
            final Method getPath = DumpArchiveInputStream.class.getDeclaredMethod("getPath", DumpArchiveEntry.class);
            getPath.setAccessible(true);
            final DumpArchiveEntry entry = DumpArchiveEntry.parse(header);
            assertEquals(ino, entry.getIno());
            assertEquals("root", getPath.invoke(archive, entry));
        }
    }

}
