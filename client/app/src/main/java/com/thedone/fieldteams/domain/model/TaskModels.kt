package com.thedone.fieldteams.domain.model

enum class TaskStatus(val wireValue: String, val label: String) {
    ASSIGNED("ASSIGNED", "Atandı"),
    STARTED("STARTED", "Başladı"),
    COMPLETED("COMPLETED", "Tamamlandı");

    companion object {
        fun fromWire(value: String): TaskStatus? =
            entries.firstOrNull { it.wireValue == value }
    }
}

enum class TaskPriority(val wireValue: String, val label: String) {
    LOW("LOW", "Düşük"),
    NORMAL("NORMAL", "Normal"),
    HIGH("HIGH", "Yüksek");

    companion object {
        fun fromWire(value: String): TaskPriority? =
            entries.firstOrNull { it.wireValue == value }
    }
}

enum class SyncStatus(val label: String) {
    PENDING("Bekliyor"),
    SENT("Gönderildi"),
    ERROR("Hata"),
    CONFLICT("Çakışma")
}

enum class OperationType(val wireValue: String) {
    CHANGE_STATUS("CHANGE_STATUS"),
    CHANGE_PRIORITY("CHANGE_PRIORITY"),
    ADD_NOTE("ADD_NOTE")
}

enum class OperationState {
    PENDING,    // Gönderilmeyi bekliyor
    SYNCING,    // İstek atıldı (yanıt bekleniyor)
    CONFLICT,   // Sunucu conflict döndü, kullanıcı kararı bekliyor
    REJECTED,   // Sunucu rejected döndü
    FAILED      // Ağ/geçici hata, tekrar denenecek
}

data class TaskNote(
    val id: String,
    val taskId: String,
    val text: String,
    val authorId: String,
    val createdAtIso: String
)


data class Task(
    val id: String,
    val title: String,
    val description: String,
    val status: TaskStatus,
    val priority: TaskPriority,
    val teamId: String,
    val teamName: String,
    val version: Long,
    val dueDate: String? = null, // v2 optional
    val notes: List<TaskNote> = emptyList()
)

data class ConflictInfo(
    val operationId: String,
    val taskId: String,
    val type: OperationType,
    val localValue: String,
    val serverValue: String,
    val serverVersion: Long,
    val serverStatus: TaskStatus,
    val serverPriority: TaskPriority,
    val reason: String
)