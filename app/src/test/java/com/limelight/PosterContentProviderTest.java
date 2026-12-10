package com.limelight;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.FileNotFoundException;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

public class PosterContentProviderTest {
    @Rule
    public TemporaryFolder temporaryFolder = new TemporaryFolder();

    @Test
    public void resolvesValidBoxArtFileInsideCacheRoot() throws Exception {
        File cacheDir = temporaryFolder.newFolder("cache");
        File resolved = PosterContentProvider.resolveBoxArtFile(
                cacheDir, Arrays.asList("boxart", "host-uuid-123", "10814404"));

        File expected = new File(new File(new File(cacheDir, "boxart"), "host-uuid-123"), "10814404.png")
                .getCanonicalFile();
        assertEquals(expected, resolved);
    }

    @Test
    public void rejectsPathTraversalAndMalformedSegments() throws Exception {
        File cacheDir = temporaryFolder.newFolder("cache");

        assertRejected(cacheDir, Arrays.asList("boxart", "..", "123"));
        assertRejected(cacheDir, Arrays.asList("boxart", "../other", "123"));
        assertRejected(cacheDir, Arrays.asList("boxart", "a/b", "123"));
        assertRejected(cacheDir, Arrays.asList("boxart", "a\\b", "123"));
        assertRejected(cacheDir, Arrays.asList("boxart", "", "123"));
        assertRejected(cacheDir, Arrays.asList("boxart", "host-1", "not-a-number"));
        assertRejected(cacheDir, Arrays.asList("other", "host-1", "123"));
        assertRejected(cacheDir, Arrays.asList("boxart", "host-1"));
        assertRejected(cacheDir, Collections.emptyList());
    }

    private static void assertRejected(File cacheDir, java.util.List<String> segments) {
        try {
            PosterContentProvider.resolveBoxArtFile(cacheDir, segments);
            fail("Expected FileNotFoundException for segments=" + segments);
        } catch (FileNotFoundException expected) {
            // Expected
        }
    }
}
