package bartku.promptly.mobile.core.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelInfoTest {
    @Test
    fun estimatesCostFromPerMillionPricing() {
        val model = ModelInfo(
            providerId = "test",
            modelId = "model",
            displayName = "Model",
            inputCostPerMillionUsd = 2.0,
            outputCostPerMillionUsd = 10.0,
        )
        assertEquals(0.006, model.estimateCostUsd(1000, 400)!!, 1e-9)
    }

    @Test
    fun returnsNullWhenPricingOrTokensAreMissing() {
        val noPricing = ModelInfo("test", "model", "Model")
        assertNull(noPricing.estimateCostUsd(1000, 500))

        val priced = ModelInfo(
            providerId = "test",
            modelId = "model",
            displayName = "Model",
            inputCostPerMillionUsd = 1.0,
            outputCostPerMillionUsd = 1.0,
        )
        assertNull(priced.estimateCostUsd(null, null))
    }
}
