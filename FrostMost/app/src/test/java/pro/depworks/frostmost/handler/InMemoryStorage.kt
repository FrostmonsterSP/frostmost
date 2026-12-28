package pro.depworks.frostmost.handler

import com.tencent.mmkv.MMKV
import org.mockito.MockMakers
import org.mockito.Mockito
import org.mockito.Mockito.mockStatic
import java.util.concurrent.ConcurrentHashMap

/** The stores of MMKV in memory, for the tests that run on Robolectric. The others extend [MmkvStorageTestCase]. */
internal object InMemoryStorage {
    /** Empties the stores. Every handle is resolved here: the threads of the app are not reached by the replacement. */
    fun install() {
        stores.values.forEach { it.clear() }
        mockStatic(MMKV::class.java).use { mmkv ->
            mmkv.`when`<MMKV> { MMKV.mmkvWithID(Mockito.anyString(), Mockito.anyInt()) }.thenAnswer { store(it.getArgument(0)) }
            MmkvManager::class.java.declaredFields.filter { it.name.endsWith("\$delegate") }.forEach {
                it.isAccessible = true
                (it.get(MmkvManager) as Lazy<*>).value
            }
        }
    }

    private val stores = ConcurrentHashMap<String, ConcurrentHashMap<String, Any>>()

    private fun store(id: String): MMKV {
        val values = stores.getOrPut(id) { ConcurrentHashMap() }
        val settings = Mockito.withSettings().mockMaker(MockMakers.SUBCLASS).stubOnly().defaultAnswer { call ->
            val key = call.arguments.getOrNull(0)
            val name = call.method.name
            when {
                name == "encode" -> true.also {
                    val value = call.arguments[1]
                    if (value == null) values.remove(key as String) else values[key as String] = value
                }

                name.startsWith("decode") -> values[key] ?: call.arguments.getOrNull(1) ?: empty(call.method.returnType)
                name == "containsKey" -> values.containsKey(key)
                name == "allKeys" -> values.keys.toTypedArray()
                name == "removeValueForKey" -> null.also { values.remove(key) }
                name == "removeValuesForKeys" -> null.also { (key as Array<*>).forEach { values.remove(it) } }
                name == "remove" -> call.mock.also { values.remove(key) }
                else -> empty(call.method.returnType)
            }
        }
        return Mockito.mock(MMKV::class.java, settings)
    }

    private fun empty(type: Class<*>): Any? = when (type) {
        Boolean::class.java -> false
        Int::class.java -> 0
        Long::class.java -> 0L
        else -> null
    }
}
