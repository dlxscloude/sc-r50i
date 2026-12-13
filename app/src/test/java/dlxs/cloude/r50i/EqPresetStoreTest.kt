package dlxs.cloude.r50i

import dlxs.cloude.r50i.data.EqPresetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EqPresetStoreTest {
    @Test
    fun builtInPresetsHaveEightBandsWithinBounds() {
        assertEquals(6, EqPresetStore.builtInPresets.size)
        for (preset in EqPresetStore.builtInPresets) {
            assertEquals("${preset.name} must have 8 bands", 8, preset.gains.size)
            assertTrue(
                "${preset.name} gains out of [-60, 60]",
                preset.gains.all { it in -60..60 }
            )
        }
    }

    @Test
    fun bandLabelsMatchEightSoundcoreBands() {
        assertEquals(8, EqPresetStore.bandLabels.size)
        assertEquals("100", EqPresetStore.bandLabels.first())
        assertEquals("12.8k", EqPresetStore.bandLabels.last())
    }
}
