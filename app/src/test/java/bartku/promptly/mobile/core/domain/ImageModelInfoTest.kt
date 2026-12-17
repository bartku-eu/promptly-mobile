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

    @Test
    fun mergeUsesDiscoveredCapabilitiesAndKeepsCuratedPricing() {
        val curated = ImageModelInfo(
            providerId = "openrouter",
            modelId = "known",
            displayName = "Known",
            description = "Curated description",
            supportsReferenceImages = false,
            aspectRatios = listOf("1:1"),
            resolutions = listOf("1K"),
            qualities = listOf("medium"),
            maxImages = 1,
            costs = mapOf("1K" to 0.03, "medium" to 0.02),
        )
        val discoveredKnown = ImageModelInfo(
            providerId = "openrouter",
            modelId = "known",
            displayName = "Remote Known",
            description = "Remote description",
            supportsReferenceImages = true,
            minReferenceImages = 1,
            aspectRatios = listOf("1:1", "16:9"),
            resolutions = listOf("1K", "2K"),
            qualities = emptyList(),
            maxImages = 4,
        )
        val discoveredNew = ImageModelInfo(
            providerId = "openrouter",
            modelId = "new",
            displayName = "New Model",
            aspectRatios = listOf("1:1", "3:2"),
            resolutions = listOf("1K", "2K"),
        )

        val merged = mergeImageModels(listOf(curated), listOf(discoveredKnown, discoveredNew))

        assertEquals(listOf("known", "new"), merged.map { it.modelId })
        val known = merged.first()
        assertEquals("Known", known.displayName)
        assertEquals("Curated description", known.description)
        assertTrue(known.supportsReferenceImages)
        assertEquals(1, known.minReferenceImages)
        assertEquals(listOf("1:1", "16:9"), known.aspectRatios)
        assertEquals(listOf("1K", "2K"), known.resolutions)
        assertTrue(known.qualities.isEmpty())
        assertEquals(4, known.maxImages)
        assertEquals(mapOf("1K" to 0.03, "medium" to 0.02), known.costs)
        assertEquals(0.03, known.estimateCost("medium", "1K", 1) ?: 0.0, 0.0001)
        assertEquals(null, known.estimateCost("medium", "2K", 1))
        val added = merged.last()
        assertEquals(listOf("1:1", "3:2"), added.aspectRatios)
        assertEquals(listOf("1K", "2K"), added.resolutions)
    }

    @Test
    fun unknownOptionDoesNotFallBackToAnotherPrice() {
        val priced = model.copy(costs = mapOf("medium" to 0.02))
        assertEquals(null, priced.estimateCost("high", "1024x1024", 1))
        assertEquals(null, priced.estimateCost("low", "1024x1024", 1))
    }
}
