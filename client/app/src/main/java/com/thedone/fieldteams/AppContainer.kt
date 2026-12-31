package com.thedone.fieldteams

import android.content.Context
import android.provider.Settings
import androidx.room.Room
import com.thedone.fieldteams.data.local.AppDatabase
import com.thedone.fieldteams.data.remote.InMemoryTokenStore
import com.thedone.fieldteams.data.remote.KtorFieldTeamsApi
import com.thedone.fieldteams.data.remote.SingleFlightTokenRefresher
import com.thedone.fieldteams.data.repo.TaskRepositoryImpl
import com.thedone.fieldteams.data.sync.RoomSyncLocalStore
import com.thedone.fieldteams.data.sync.SyncEngine
import com.thedone.fieldteams.data.sync.SyncRunner
import com.thedone.fieldteams.data.sync.SyncWorkerDependencies
import com.thedone.fieldteams.data.sync.WorkManagerSyncScheduler
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.sync.SyncScheduler
import com.thedone.fieldteams.domain.usecase.AddTaskNoteUseCase
import com.thedone.fieldteams.domain.usecase.ChangeTaskPriorityUseCase
import com.thedone.fieldteams.domain.usecase.ResolveConflictUseCase
import com.thedone.fieldteams.domain.usecase.UpdateTaskStatusUseCase
import io.ktor.client.HttpClient
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json

class AppContainer(context: Context, baseUrl: String = "http://10.0.2.2:8080") {


    var currentUserId: String = ""
    var currentTeamId: String = ""

    private val deviceId: String =
        Settings.Secure.getString(context.contentResolver, Settings.Secure.ANDROID_ID)
            ?: "android-device"

    private val db: AppDatabase = Room.databaseBuilder(
        context.applicationContext,
        AppDatabase::class.java,
        "field_teams.db"
    )
        .addMigrations(AppDatabase.MIGRATION_1_2)
        .build()

    val httpClient: HttpClient = HttpClient {
        install(ContentNegotiation) {
            json(Json { ignoreUnknownKeys = true })
        }
    }

    val tokenStore = InMemoryTokenStore()
    lateinit var api: KtorFieldTeamsApi
        private set

    val tokenRefresher = SingleFlightTokenRefresher(tokenStore) { refreshToken ->
        api.refresh(refreshToken)
    }

    val repository: TaskRepository = TaskRepositoryImpl(db)
    val syncScheduler: SyncScheduler = WorkManagerSyncScheduler(context.applicationContext)
    val syncEngine: SyncEngine

    val updateStatus = UpdateTaskStatusUseCase(repository, syncScheduler)
    val changePriority = ChangeTaskPriorityUseCase(repository, syncScheduler)
    val addNote = AddTaskNoteUseCase(repository, syncScheduler)
    val resolveConflict = ResolveConflictUseCase(repository, syncScheduler)

    init {
        api = KtorFieldTeamsApi(
            baseUrl = baseUrl,
            client = httpClient,
            tokenStore = tokenStore,
            tokenRefresher = tokenRefresher
        )
        syncEngine = SyncEngine(
            deviceId = deviceId,
            local = RoomSyncLocalStore(db),
            remote = api
        )
        SyncWorkerDependencies.syncRunner = SyncRunner {
            syncEngine.syncAll(currentUserId)
        }
    }

    fun close() {
        httpClient.close()
    }
}