package bartku.promptly.mobile.feature.chat

import bartku.promptly.mobile.core.domain.ImageModelInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageGenerationToolTest {
    private val kModel = ImageModelInfo(
        providerId = "gemini",
        modelId = "image-model",
        displayName = "Image Model",
        aspectRatios = listOf("1:1", "16:9", "9:16"),
        resolutions = listOf("1K", "2K", "4K"),
        costs = mapOf("1K" to 0.05, "2K" to 0.1),
    )

    private val pixelModel = ImageModelInfo(
        providerId = "openai",
        modelId = "image-pixel",
        displayName = "Pixel Image Model",
        aspectRatios = listOf("1:1", "16:9"),
        resolutions = listOf("1024x1024", "1536x864", "2048x1152", "3840x2160"),
        qualities = listOf("low", "medium", "high"),
        costs = mapOf("medium" to 0.05),
    )

    @Test
    fun defaultsToOneByOneAndOneK() {
        val resolution = ImageGenerationTool.resolve(
            kModel,
            """{"prompt":"A red cat"}""",
        )

        assertTrue(resolution is ImageToolResolution.Ready)
        val request = (resolution as ImageToolResolution.Ready).request
        assertEquals("A red cat", request.prompt)
        assertEquals("1:1", request.aspectRatio)
        assertEquals("1K", request.resolution)
        assertEquals(0.05, request.estimatedCostUsd!!, 0.0001)
    }

    @Test
    fun usesRequestedAspectAndResolution() {
        val resolution = ImageGenerationTool.resolve(
            kModel,
            """{"prompt":"A wide landscape","aspect_ratio":"16:9","resolution":"2K"}""",
        )

        val request = (resolution as ImageToolResolution.Ready).request
        assertEquals("16:9", request.aspectRatio)
        assertEquals("2K", request.resolution)
    }

    @Test
    fun rejectsUnsupportedAspectAndListsOptions() {
        val resolution = ImageGenerationTool.resolve(
            kModel,
            """{"prompt":"A square","aspect_ratio":"4:3"}""",
        )

        assertTrue(resolution is ImageToolResolution.Error)
        val message = (resolution as ImageToolResolution.Error).message
        assertTrue(message.contains("4:3"))
        assertTrue(message.contains("1:1"))
        assertTrue(message.contains("16:9"))
    }

    @Test
    fun pixelModelDefaultsTo1024SquareAndMapsGenericKResolution() {
        val defaultResolution = ImageGenerationTool.resolve(
            pixelModel,
            """{"prompt":"A red cat"}""",
        )
        val defaultRequest = (defaultResolution as ImageToolResolution.Ready).request
        assertEquals("1:1", defaultRequest.aspectRatio)
        assertEquals("1024x1024", defaultRequest.resolution)
        assertEquals("1024x1024", defaultRequest.size)
        assertEquals("medium", defaultRequest.quality)

        val wide = ImageGenerationTool.resolve(
            pixelModel,
            """{"prompt":"Wide","aspect_ratio":"16:9","resolution":"2K"}""",
        ) as ImageToolResolution.Ready
        assertEquals("2048x1152", wide.request.resolution)
    }

    @Test
    fun definitionListsAvailableModelsAndParsesRequestedModel() {
        val other = kModel.copy(
            providerId = "openai",
            modelId = "gpt-image-test",
            displayName = "GPT Image Test",
        )
        val tool = ImageGenerationTool.definition(
            model = kModel,
            availableModels = listOf(
                ImageToolModelOption(
                    key = "gemini::image-model",
                    displayName = kModel.displayName,
                    providerName = "Google Gemini",
                    model = kModel,
                ),
                ImageToolModelOption(
                    key = "openai::gpt-image-test",
                    displayName = other.displayName,
                    providerName = "OpenAI",
                    model = other,
                ),
            ),
            defaultModelKey = "gemini::image-model",
        )
        val modelParam = tool.parameters.single { it.name == "model" }
        assertTrue("gemini::image-model" in modelParam.enumValues)
        assertTrue("openai::gpt-image-test" in modelParam.enumValues)
        assertTrue("GPT Image Test" in modelParam.enumValues)
        assertTrue(modelParam.description.contains("GPT Image Test"))
        assertTrue(modelParam.description.contains("Google Gemini"))
        assertTrue(modelParam.description.contains("default graphics model (gemini::image-model)"))
        assertTrue(modelParam.description.contains("provider-qualified key"))
        assertEquals(
            "openai::gpt-image-test",
            ImageGenerationTool.requestedModel(
                """{"prompt":"cat","model":"openai::gpt-image-test"}""",
            ),
        )
        assertTrue(
            ImageGenerationTool.requestedModel("""{"prompt":"cat"}""") == null,
        )
    }

    @Test
    fun definitionDoesNotHardcodeProviderNames() {
        val tool = ImageGenerationTool.definition(model = kModel)
        listOf("OpenCode", "OpenRouter", "OpenAI", "Google Gemini").forEach { name ->
            assertFalse(tool.description.contains(name))
        }
        assertTrue(tool.parameters.none { it.name == "model" })
    }

    @Test
    fun modelParameterExplainsWhenNoDefaultModelIsConfigured() {
        val tool = ImageGenerationTool.definition(
            model = kModel,
            availableModels = listOf(
                ImageToolModelOption(
                    key = "gemini::image-model",
                    displayName = kModel.displayName,
                    providerName = "Google Gemini",
                    model = kModel,
                ),
            ),
            defaultModelKey = null,
        )
        val modelParam = tool.parameters.single { it.name == "model" }
        assertTrue(
            modelParam.description.contains(
                "Omit only if a default graphics model is configured in Settings",
            ),
        )
        assertTrue(modelParam.description.contains("Google Gemini"))
        assertFalse(modelParam.description.contains("OpenCode"))
        assertFalse(modelParam.description.contains("native provider"))
    }

    @Test
    fun requiresPromptArgument() {
        val resolution = ImageGenerationTool.resolve(kModel, """{"prompt":"  "}""")
        assertTrue(resolution is ImageToolResolution.Error)
    }
}
