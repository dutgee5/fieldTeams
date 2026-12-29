package com.example

import auth.RefreshTokenRepository
import auth.UserRepository
import com.example.auth.AuthConfig
import com.example.auth.AuthService
import com.example.auth.BcryptPasswordHasher
import com.example.auth.PasswordHasher
import com.example.config.toAppConfig
import com.example.db.DatabaseFactory
import com.example.sync.ExposedSyncStore
import com.example.sync.SyncService
import com.example.sync.syncRoutes
import com.example.sync.testRoutes
import io.ktor.server.application.*
import io.ktor.server.routing.routing

fun main(args: Array<String>) {
    io.ktor.server.netty.EngineMain.main(args)
}

fun Application.module() {
    val config = environment.config.toAppConfig()


    val authConfig = AuthConfig(
        jwtSecret = config.jwt.secret,
        jwtIssuer = config.jwt.issuer,
        jwtAudience = config.jwt.audience,
        accessTokenMinutes = 2
    )
    val refreshTokenRepository = RefreshTokenRepository()
    val userRepository = UserRepository()
    val passwordHasher: PasswordHasher = BcryptPasswordHasher()
    val authService = AuthService(
        refreshTokenRepository,
        userRepository,
        passwordHasher,
        authConfig
    )

    val syncStore = ExposedSyncStore()
    val syncService = SyncService(syncStore)
    val enableTestEndpoints =
        environment.config.propertyOrNull("app.enableTestEndpoints")?.getString()?.toBoolean() ?: true


    DatabaseFactory.init(config.database)
    configureSerialization()
    configureSecurity(authConfig)
    configureStatusPages()
    configureRouting(authService,syncService,enableTestEndpoints)

    routing {
        syncRoutes(syncService)
        if (enableTestEndpoints) {
            testRoutes()
        }
    }

}
