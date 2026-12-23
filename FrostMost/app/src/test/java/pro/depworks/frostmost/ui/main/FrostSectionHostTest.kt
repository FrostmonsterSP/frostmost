package pro.depworks.frostmost.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class FrostSectionHostTest {
    class Entry : ViewModel() {
        var cleared = false
        override fun onCleared() { cleared = true }
    }

    @Test
    fun editorPopKeepsParentAndReopeningCreatesFreshOwner() {
        val stores = SectionStores()
        fun model(key: String) = ViewModelProvider(
            stores.owner(key), ViewModelProvider.NewInstanceFactory()
        )[Entry::class.java]
        val list = model("list")
        val editor = model("editor")
        assertNotSame(list, editor)
        assertSame(editor, model("editor"))
        stores.release("editor")
        assertTrue(editor.cleared)
        assertFalse(list.cleared)
        assertSame(list, model("list"))
        assertNotSame(editor, model("editor"))
    }
}
