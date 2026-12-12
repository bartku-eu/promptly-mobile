package bartku.promptly.mobile.feature.chat

enum class FileDiffKind {
    CONTEXT,
    ADDED,
    REMOVED,
}

data class FileDiffLine(
    val kind: FileDiffKind,
    val text: String,
)

fun diffLines(original: String, updated: String): List<FileDiffLine> {
    val oldLines = original.split('\n')
    val newLines = updated.split('\n')
    if (oldLines.size * newLines.size > 4_000_000) {
        return updated.split('\n').map { FileDiffLine(FileDiffKind.ADDED, it) }
    }

    val lcs = Array(oldLines.size + 1) { IntArray(newLines.size + 1) }
    for (i in oldLines.indices.reversed()) {
        for (j in newLines.indices.reversed()) {
            lcs[i][j] = if (oldLines[i] == newLines[j]) {
                lcs[i + 1][j + 1] + 1
            } else {
                maxOf(lcs[i + 1][j], lcs[i][j + 1])
            }
        }
    }

    val result = mutableListOf<FileDiffLine>()
    var i = 0
    var j = 0
    while (i < oldLines.size && j < newLines.size) {
        when {
            oldLines[i] == newLines[j] -> {
                result += FileDiffLine(FileDiffKind.CONTEXT, oldLines[i])
                i++
                j++
            }

            lcs[i + 1][j] >= lcs[i][j + 1] -> {
                result += FileDiffLine(FileDiffKind.REMOVED, oldLines[i])
                i++
            }

            else -> {
                result += FileDiffLine(FileDiffKind.ADDED, newLines[j])
                j++
            }
        }
    }
    while (i < oldLines.size) {
        result += FileDiffLine(FileDiffKind.REMOVED, oldLines[i])
        i++
    }
    while (j < newLines.size) {
        result += FileDiffLine(FileDiffKind.ADDED, newLines[j])
        j++
    }
    return result
}
