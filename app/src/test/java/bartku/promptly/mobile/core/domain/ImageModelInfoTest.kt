package bartku.promptly.mobile.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageModelInfoTest {
    private val model = ImageModelInfo(
        providerId = "openai",
        modelId = "test",
        displayName = "Test",
        aspectRatios = listOf("1:1", "3:2", "2:3", "16:9"),
        resolutions = listOf(
            "1024x1024",
            "1536x1024",
            "1024x1536",
            "1536x864",
            "2048x2048",
        ),
        qualities = listOf("low", "medium", "high"),
        costs = mapOf("low" to 0.01, "medium" to 0.02, "high" to 0.04),
        sizeMultipliers = mapOf("2048x2048" to 2.0),
    )

    @Test
    fun mapsAspectToPreferredStandardSize() {
        assertEquals("1024x1024", model.sizeForAspect("1:1"))
        assertEquals("1536x1024", model.sizeForAspect("3:2"))
        assertEquals("1024x1536", model.sizeForAspect("2:3"))
        assertEquals("1536x864", model.sizeForAspect("16:9"))
    }

    @Test
    fun derivesAspectFromSize() {
        assertEquals("1:1", model.aspectForSize("2048x2048"))
        assertEquals("3:2", model.aspectForSize("1536x1024"))
        assertEquals(null, model.aspectForSize("1K"))
    }

    @Test
    fun appliesSizeMultiplierToEstimate() {
        assertEquals(0.02, model.estimateCost("medium", "1024x1024")!!, 0.0001)
        assertEquals(0.04, model.estimateCost("medium", "2048x2048")!!, 0.0001)
        assertTrue(model.estimateCost("high", "2048x2048")!! > model.estimateCost("medium", "2048x2048")!!)
    }
}
