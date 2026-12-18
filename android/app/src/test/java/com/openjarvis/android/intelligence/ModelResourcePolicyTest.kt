package com.openjarvis.android.intelligence

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ModelResourcePolicyTest {
    @Test fun storageRequiresModelAndReservedHeadroom() {
        val model = ModelCatalog.starter.estimatedBytes
        assertNull(ModelResourcePolicy.storageIssue(model, model + ModelResourcePolicy.STORAGE_HEADROOM_BYTES))
        assertEquals(
            "Not enough free storage. Keep at least 512 MB free after adding the model.",
            ModelResourcePolicy.storageIssue(model, model + ModelResourcePolicy.STORAGE_HEADROOM_BYTES - 1)
        )
        assertEquals("Models larger than 4 GB are not supported by this phone profile.",
            ModelResourcePolicy.storageIssue(ModelResourcePolicy.MAX_MODEL_BYTES + 1, Long.MAX_VALUE))
    }

    @Test fun modelLoadIsBlockedForLowRamLowMemoryAndSevereThermalState() {
        val modelSize = ModelCatalog.starter.estimatedBytes
        assertNull(ModelResourcePolicy.loadIssue(modelSize, 4L * 1024 * 1024 * 1024, false, 0))
        assertEquals(
            "The device is too hot to load a local model. Let it cool and try again.",
            ModelResourcePolicy.loadIssue(modelSize, Long.MAX_VALUE, false, 4)
        )
        assertEquals(
            "Android reports low memory. Close other apps before loading this model.",
            ModelResourcePolicy.loadIssue(modelSize, Long.MAX_VALUE, true, 0)
        )
        assertEquals(
            "JARVIS estimates at least 2500 MB free RAM for this model; Android currently reports 1024 MB.",
            ModelResourcePolicy.loadIssue(modelSize, 1024L * 1024 * 1024, false, 0)
        )
    }
}
