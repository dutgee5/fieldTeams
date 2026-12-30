package com.thedone.fieldteams

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.room.Room
import com.thedone.fieldteams.data.local.AppDatabase
import com.thedone.fieldteams.data.repo.TaskRepositoryImpl
import com.thedone.fieldteams.data.sync.WorkManagerSyncScheduler
import com.thedone.fieldteams.domain.repository.TaskRepository
import com.thedone.fieldteams.domain.sync.SyncScheduler
import com.thedone.fieldteams.domain.usecase.AddTaskNoteUseCase
import com.thedone.fieldteams.domain.usecase.ChangeTaskPriorityUseCase
import com.thedone.fieldteams.domain.usecase.ResolveConflictUseCase
import com.thedone.fieldteams.domain.usecase.UpdateTaskStatusUseCase
import com.thedone.fieldteams.ui.FakeTaskRepository
import com.thedone.fieldteams.ui.NoOpSyncScheduler
import com.thedone.fieldteams.ui.taskList.TaskListScreen
import com.thedone.fieldteams.ui.taskList.TaskListViewModel
import com.thedone.fieldteams.ui.taskdetail.TaskDetailScreen
import com.thedone.fieldteams.ui.taskdetail.TaskDetailViewModel
import com.thedone.fieldteams.ui.theme.FieldTeamsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()


        val userId = "demo-user"
        val teamId = "ekip-a"

        val db = Room.databaseBuilder(
            applicationContext,
            AppDatabase::class.java,
            "field_teams.db"
        )
            .addMigrations(AppDatabase.MIGRATION_1_2)
            .build()


        val repository: TaskRepository = TaskRepositoryImpl(db)
        val syncScheduler: SyncScheduler = WorkManagerSyncScheduler(applicationContext)

        val updateStatus = UpdateTaskStatusUseCase(repository, syncScheduler)
        val changePriority = ChangeTaskPriorityUseCase(repository, syncScheduler)
        val addNote = AddTaskNoteUseCase(repository, syncScheduler)
        val resolveConflict = ResolveConflictUseCase(repository, syncScheduler)

        val listViewModel = TaskListViewModel(userId, teamId, repository)

        setContent {
            FieldTeamsTheme {
                var selectedTaskId by remember { mutableStateOf<String?>(null) }

                val currentTaskId = selectedTaskId
                if (currentTaskId == null) {
                    TaskListScreen(
                        viewModel = listViewModel,
                        onTaskClick = { selectedTaskId = it },
                        onReLoginClick = {}
                    )
                } else {
                    val detailViewModel = remember(currentTaskId) {
                        TaskDetailViewModel(
                            userId = userId,
                            taskId = currentTaskId,
                            repository = repository,
                            updateStatus = updateStatus,
                            changePriority = changePriority,
                            addNote = addNote,
                            resolveConflict = resolveConflict
                        )
                    }
                    TaskDetailScreen(
                        viewModel = detailViewModel,
                        onBack = { selectedTaskId = null }
                    )
                }
            }
        }
    }
}