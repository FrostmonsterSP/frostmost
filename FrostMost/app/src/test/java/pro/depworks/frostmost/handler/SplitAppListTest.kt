package pro.depworks.frostmost.handler

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertSame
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

    @Test
    fun skipsInvalidLinesInsteadOfFailingTheWholeList() {
        val read = SplitAppList.read("com.example.app\nnot a package name\ntrue\norg.telegram.messenger")
        assertEquals(listOf("com.example.app", "org.telegram.messenger"), read?.entries)
        assertEquals(2, read?.skipped)
    }

    @Test
    fun trimsWhitespaceAroundEntries() {
        assertEquals(
            listOf("com.example.app", "org.telegram.messenger"),
            SplitAppList.read("  com.example.app  \n\torg.telegram.messenger\n")?.entries,
        )
    }

    @Test
    fun handlesWindowsLineEndings() {
        assertEquals(
            listOf("com.example.app", "org.telegram.messenger"),
            SplitAppList.read("com.example.app\r\norg.telegram.messenger\r\n")?.entries,
        )
    }

    @Test
    fun ignoresCommentsAndBlankLines() {
        val read = SplitAppList.read("# bypass\n\ncom.example.app\n")
        assertEquals(listOf("com.example.app"), read?.entries)
        assertEquals(0, read?.skipped)
    }

    @Test
    fun keepsNothingWhenNoEntrySurvives() {
        assertNull(SplitAppList.read(""))
        assertNull(SplitAppList.read("# only a comment\n"))
        assertNull(SplitAppList.read("true\ncom.example.app2 extra"))
    }

    @Test
    fun downloadsTheRemoteListThroughTheSuppliedFetch() {
        var requestedUrl: String? = null
        val entries = SplitAppList.load("https://example.test/list") { url ->
            requestedUrl = url
            "com.example.app\norg.telegram.messenger"
        }
        assertEquals("https://example.test/list", requestedUrl)
        assertEquals(listOf("com.example.app", "org.telegram.messenger"), entries?.entries)
    }

    @Test
    fun keepsTheSelectionWhenTheDownloadFails() {
        assertNull(SplitAppList.load("https://example.test/list") { null })
    }

    @Test
    fun periodicFetchRetriesOnlyWhenThereIsNoResponse() {
        assertSame(SplitAppList.PeriodicFetch.Unavailable, SplitAppList.classifyPeriodic(null))
    }

    @Test
    fun periodicFetchKeepsTheSelectionForAnInvalidOrEmptyList() {
        assertSame(SplitAppList.PeriodicFetch.Rejected, SplitAppList.classifyPeriodic("com.example.app\nnot a package"))
        assertSame(SplitAppList.PeriodicFetch.Rejected, SplitAppList.classifyPeriodic("# only a comment\n"))
        assertSame(SplitAppList.PeriodicFetch.Rejected, SplitAppList.classifyPeriodic(""))
    }

    @Test
    fun periodicFetchAppliesAValidListAsTheStrictParserReadsIt() {
        assertEquals(
            SplitAppList.PeriodicFetch.Valid(setOf("org.telegram.messenger", "com.example.app")),
            SplitAppList.classifyPeriodic("org.telegram.messenger\ncom.example.app\norg.telegram.messenger\n"),
        )
    }

    @Test
    fun writtenListReadsBackAsTheSameSelection() {
        val packages = setOf("org.telegram.messenger", "com.example.app")

        val written = SplitAppList.write(packages)

        assertEquals("com.example.app\norg.telegram.messenger", written)
        assertEquals(packages, SplitAppList.parse(written))
        assertEquals(packages, SplitAppList.readClipboard(written)?.entries?.toSet())
        assertEquals("", SplitAppList.write(emptySet()))
    }

    /** Version 1.0.1 exported its bypass mode as the first line, then one package name per line. */
    @Test
    fun clipboardReadsTheExportOfThePrecedingRelease() {
        listOf("true", "false").forEach { mode ->
            val read = SplitAppList.readClipboard("$mode\ncom.example.app\norg.telegram.messenger")

            assertEquals(listOf("com.example.app", "org.telegram.messenger"), read?.entries)
            assertEquals(0, read?.skipped)
        }
        assertEquals(listOf("com.example.app"), SplitAppList.readClipboard("true\r\ncom.example.app")?.entries)
    }

    @Test
    fun clipboardWithoutAPackageNameIsNotAList() {
        listOf("", "true", "null", "hello world").forEach { assertNull(SplitAppList.readClipboard(it)) }
    }
}
