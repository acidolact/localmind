package dev.ustno.mind.asr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {
    @Test
    fun hasFiveFilesWithUniqueNames() {
        assertEquals(5, ModelCatalog.files.size)
        assertEquals(5, ModelCatalog.files.map { it.name }.toSet().size)
    }

    @Test
    fun hashesAreLowercaseSha256() {
        val hex = Regex("[0-9a-f]{64}")
        for (f in ModelCatalog.files) {
            assertTrue(f.name, hex.matches(f.sha256))
        }
    }

    @Test
    fun sizesArePositiveAndTotalMatches() {
        assertTrue(ModelCatalog.files.all { it.size > 0 })
        assertEquals(248_044_031L, ModelCatalog.totalBytes)
    }

    @Test
    fun addressesAreHttpsAndEndWithFileName() {
        for (f in ModelCatalog.files) {
            assertTrue(f.url, f.url.startsWith("https://"))
            assertTrue(f.url, f.url.endsWith("/" + f.name))
        }
    }

    @Test
    fun modelFilesArePinnedToCommit() {
        val pinned = "963201ca6ea635f0c37efa8b1d1ab62f9b47cdb1"
        val model = ModelCatalog.files.filter { it.name != ModelCatalog.VAD }
        assertEquals(4, model.size)
        for (f in model) assertTrue(f.url, f.url.contains("/resolve/$pinned/"))
    }

    @Test
    fun byNameFindsFiles() {
        assertNotNull(ModelCatalog.byName(ModelCatalog.ENCODER))
        assertNotNull(ModelCatalog.byName(ModelCatalog.VAD))
        assertNull(ModelCatalog.byName("nope.onnx"))
    }

    @Test
    fun recognizerParameters() {
        assertEquals(16_000, ModelCatalog.SAMPLE_RATE)
        assertEquals(80, ModelCatalog.FEATURE_DIM)
        assertEquals("nemo_transducer", ModelCatalog.MODEL_TYPE)
        assertEquals("greedy_search", ModelCatalog.DECODING_METHOD)
    }
}
