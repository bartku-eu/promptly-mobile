package bartku.promptly.mobile.feature.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class FileDiffTest {

    @Test
    fun marksAddedAndRemovedLines() {
        val diff = diffLines(
            original = "one\ntwo\nthree",
            updated = "one\nTWO\nthree\nfour",
        )

        assertEquals(
            listOf(
                FileDiffKind.CONTEXT to "one",
                FileDiffKind.REMOVED to "two",
                FileDiffKind.ADDED to "TWO",
                FileDiffKind.CONTEXT to "three",
                FileDiffKind.ADDED to "four",
            ),
            diff.map { it.kind to it.text },
        )
    }

    @Test
    fun unchangedContentHasNoChanges() {
        val diff = diffLines("same\nfile", "same\nfile")
        assertEquals(2, diff.size)
        assertEquals(true, diff.all { it.kind == FileDiffKind.CONTEXT })
    }

    @Test
    fun newFileIsAllAdded() {
        val diff = diffLines("", "line one\nline two")
        assertEquals(2, diff.count { it.kind == FileDiffKind.ADDED })
    }
}
