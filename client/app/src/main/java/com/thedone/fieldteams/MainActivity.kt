package com.thedone.fieldteams

import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.RequiresApi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thedone.fieldteams.data.remote.decodeJwtClaims
import com.thedone.fieldteams.ui.login.LoginScreen
import com.thedone.fieldteams.ui.login.LoginViewModel
import com.thedone.fieldteams.ui.taskList.TaskListScreen
import com.thedone.fieldteams.ui.taskList.TaskListViewModel
import com.thedone.fieldteams.ui.taskdetail.TaskDetailScreen
import com.thedone.fieldteams.ui.taskdetail.TaskDetailViewModel
import com.thedone.fieldteams.ui.theme.FieldTeamsTheme

class MainActivity : ComponentActivity() {

    private lateinit var container: AppContainer

    @RequiresApi(Build.VERSION_CODES.O)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        container = AppContainer(applicationContext)

        setContent {
            FieldTeamsTheme {
                var isLoggedIn by remember { mutableStateOf(container.tokenStore.getTokens() != null) }
                var selectedTaskId by remember { mutableStateOf<String?>(null) }
                val pendingCount by container.repository.observePendingCount(container.currentUserId)
                    .collectAsStateWithLifecycle(initialValue = 0)

                when {
                    !isLoggedIn -> {
                        val loginVm = remember(pendingCount) {
                            LoginViewModel(
                                initialPendingCount = pendingCount,
                                onLoginRequest = { username, password ->
                                    runCatching {
                                        val tokens = container.api.login(username, password)
                                        val claims = decodeJwtClaims(tokens.accessToken)

                                        Log.d("AUTH", "claims=$claims")

                                        if (claims != null) {
                                            container.currentUserId = claims.userId
                                            container.currentTeamId = claims.teamId
                                        }
                                        Log.d("AUTH", "userId=${container.currentUserId}, teamId=${container.currentTeamId}")

                                        container.syncEngine.syncAll(container.currentUserId)
                                    }
                                },
                                onLoginSuccess = { isLoggedIn = true }
                            )
                        }
                        LoginScreen(viewModel = loginVm)
                    }

                    selectedTaskId == null -> {
                        val listVm = remember(container.currentUserId, container.currentTeamId) {
                            TaskListViewModel(
                                userId = container.currentUserId,
                                teamId = container.currentTeamId,
                                repo = container.repository,
                                sessionExpired = container.tokenRefresher.sessionExpired
                            )
                        }
                        TaskListScreen(
                            viewModel = listVm,
                            onTaskClick = { selectedTaskId = it },
                            onReLoginClick = { isLoggedIn = false }
                        )
                    }

                    else -> {
                        val taskId = selectedTaskId!!
                        val detailVm = remember(taskId) {
                            TaskDetailViewModel(
                                userId = container.currentUserId,
                                taskId = taskId,
                                repository = container.repository,
                                updateStatus = container.updateStatus,
                                changePriority = container.changePriority,
                                addNote = container.addNote,
                                resolveConflict = container.resolveConflict
                            )
                        }
                        TaskDetailScreen(
                            viewModel = detailVm,
                            onBack = { selectedTaskId = null }
                        )
                    }
                }
            }

        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::container.isInitialized) container.close()
    }
}