package com.agorevski.haymaker

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.agorevski.haymaker.data.ModelQuality
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelAssetsTest {
    @Test fun poseModelsArePackagedUncompressed() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        for (m in ModelQuality.entries) {
            // openFd only succeeds for uncompressed assets, which MediaPipe needs to mmap the model.
            assets.openFd(m.assetPath).use { assertTrue("${m.assetPath} empty", it.length > 1_000_000) }
        }
    }
}
