package com.v2ray.ang.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SplitAppListTest {
    @Test
    fun readsFullPackageNamesAndRemovesDuplicates() {
        assertEquals(
            setOf("org.telegram.messenger", "com.example.app"),
            SplitAppList.parse("# bypass\n org.telegram.messenger \ncom.example.app\norg.telegram.messenger\n"),
        )
    }

    @Test
    fun rejectsEmptyAndInvalidLists() {
        assertNull(SplitAppList.parse("# only a comment\n"))
        assertNull(SplitAppList.parse("com.example.app\ncom.example.app2 extra"))
        assertNull(SplitAppList.parse("true\ncom.example.app"))
    }
}
