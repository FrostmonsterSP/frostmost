package pro.depworks.frostmost.handler

import android.util.Log
import com.tencent.mmkv.MMKV
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.mockito.MockMakers
import org.mockito.Mockito
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.reset
import org.mockito.kotlin.whenever

/**
 * In-memory stand-in for the MMKV handles [MmkvManager] holds.
 *
 * The handles are static fields of a Kotlin object, so every suite that exercises them shares one
 * instance. Two suites that each `reset` and re-stub the same mock in `@BeforeEach` cancel each other
 * out — whichever runs second wipes the other's stubs. Extending this class gives every suite the same
 * stubbing of the same instances, so the order tests run in no longer matters.
 */
abstract class MmkvStorageTestCase {
    /** The index, subscription and profile stores, cleared before every test. */
    protected val mainValues = mutableMapOf<String, String>()
    protected val subValues = mutableMapOf<String, String>()
    protected val settingsValues = mutableMapOf<String, String>()
    private val profileValues = mutableMapOf<String, String>()

    @BeforeEach
    fun prepareStorage() {
        mainValues.clear()
        subValues.clear()
        settingsValues.clear()
        profileValues.clear()
        stub(main, mainValues)
        stub(subs, subValues)
        stub(settings, settingsValues)
        stub(profiles, profileValues)
    }

    private fun stub(storage: MMKV, values: MutableMap<String, String>) {
        reset(storage)
        whenever(storage.decodeString(any())).thenAnswer { values[it.getArgument<String>(0)] }
        whenever(storage.encode(any<String>(), any<String>())).thenAnswer {
            values[it.getArgument(0)] = it.getArgument(1)
            true
        }
        whenever(storage.allKeys()).thenAnswer { values.keys.toTypedArray() }
    }

    companion object {
        /** Resolves [MmkvManager]'s lazy handles against the mocks once for the whole test run. */
        @BeforeAll
        @JvmStatic
        fun installHandles() {
            mockStatic(MMKV::class.java).use {
                it.`when`<MMKV> { MMKV.mmkvWithID("MAIN", MMKV.MULTI_PROCESS_MODE) }.thenReturn(main)
                it.`when`<MMKV> { MMKV.mmkvWithID("SUB", MMKV.MULTI_PROCESS_MODE) }.thenReturn(subs)
                it.`when`<MMKV> { MMKV.mmkvWithID("SETTING", MMKV.MULTI_PROCESS_MODE) }.thenReturn(settings)
                it.`when`<MMKV> { MMKV.mmkvWithID("PROFILE_FULL_CONFIG", MMKV.MULTI_PROCESS_MODE) }.thenReturn(profiles)
                MmkvManager.decodeSubscriptions()
                MmkvManager.decodeSettingsString("test-initialize")
                MmkvManager.decodeServerConfig("test-initialize")
            }
        }

        // The subclass can override the native lock and unlock methods used to publish the index.
        internal val main: MMKV = Mockito.mock(
            MMKV::class.java,
            Mockito.withSettings().mockMaker(MockMakers.SUBCLASS),
        )
        internal val subs: MMKV = mock()
        internal val settings: MMKV = mock()
        private val profiles: MMKV = mock()
    }
}
