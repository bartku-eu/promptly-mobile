package bartku.promptly.mobile.core.domain

enum class EffortLevel(val storageKey: String) {
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high");

    companion object {
        fun fromStorage(value: String?): EffortLevel =
            entries.firstOrNull { it.storageKey == value } ?: MEDIUM
    }
}
