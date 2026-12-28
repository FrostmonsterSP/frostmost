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
    protected val profileValues = mutableMapOf<String, String>()
    protected val affiliationValues = mutableMapOf<String, String>()
    protected val rawValues = mutableMapOf<String, String>()

    @BeforeEach
    fun prepareStorage() {
        mainValues.clear()
        subValues.clear()
        settingsValues.clear()
        profileValues.clear()
        affiliationValues.clear()
        rawValues.clear()
        stub(main, mainValues)
        stub(subs, subValues)
        stub(settings, settingsValues)
        stub(profiles, profileValues)
        stub(affiliations, affiliationValues)
        stub(raws, rawValues)
        stubBatchRemoval(settings, settingsValues)
        stubBatchRemoval(profiles, profileValues)
        stubBatchRemoval(affiliations, affiliationValues)
        stubBatchRemoval(raws, rawValues)
    }

    private fun stubBatchRemoval(storage: MMKV, values: MutableMap<String, String>) {
        whenever(storage.removeValuesForKeys(any())).thenAnswer {
            it.getArgument<Array<String>>(0).forEach(values::remove)
        }
    }

    private fun stub(storage: MMKV, values: MutableMap<String, String>) {
        reset(storage)
        whenever(storage.decodeString(any())).thenAnswer { values[it.getArgument<String>(0)] }
        whenever(storage.encode(any<String>(), any<String>())).thenAnswer {
            values[it.getArgument(0)] = it.getArgument(1)
            true
        }
        whenever(storage.encode(any<String>(), any<Long>())).thenAnswer {
            values[it.getArgument(0)] = it.getArgument<Long>(1).toString()
            true
        }
        whenever(storage.decodeLong(any(), any())).thenAnswer {
            values[it.getArgument<String>(0)]?.toLongOrNull() ?: it.getArgument<Long>(1)
        }
        whenever(storage.allKeys()).thenAnswer { values.keys.toTypedArray() }
        whenever(storage.remove(any())).thenAnswer {
            values.remove(it.getArgument<String>(0))
            storage
        }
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
                SubscriptionStore.decodeSubscriptions()
                MmkvManager.decodeSettingsString("test-initialize")
                it.`when`<MMKV> { MMKV.mmkvWithID("SERVER_AFF", MMKV.MULTI_PROCESS_MODE) }.thenReturn(affiliations)
                it.`when`<MMKV> { MMKV.mmkvWithID("SERVER_RAW", MMKV.MULTI_PROCESS_MODE) }.thenReturn(raws)
                MmkvManager.decodeServerConfig("test-initialize")
                MmkvManager.decodeServerAffiliationInfo("test-initialize")
                MmkvManager.decodeServerRaw("test-initialize")
            }
        }

        // The subclass can override native methods: lock and unlock, used to publish the index, and
        // the batch removal of the server stores and the settings.
        private fun nativeMock(): MMKV = Mockito.mock(
            MMKV::class.java,
            Mockito.withSettings().mockMaker(MockMakers.SUBCLASS),
        )

        internal val main: MMKV = nativeMock()
        internal val subs: MMKV = mock()
        internal val settings: MMKV = nativeMock()
        internal val profiles: MMKV = nativeMock()
        private val affiliations: MMKV = nativeMock()
        private val raws: MMKV = nativeMock()
    }
}
