package bartku.promptly.mobile.core.domain

enum class EffortLevel(val storageKey: String) {
    MINIMAL("minimal"),
    LOW("low"),
    MEDIUM("medium"),
    HIGH("high"),
    MAX("max");

    companion object {
        fun fromStorage(value: String?): EffortLevel =
            entries.firstOrNull { it.storageKey == value } ?: MEDIUM
    }
}
