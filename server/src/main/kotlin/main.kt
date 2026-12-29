package com.example

import auth.RefreshTokenRepository
import auth.UserRepository
import com.example.auth.AuthConfig
import com.example.auth.AuthService
import com.example.auth.BcryptPasswordHasher
import com.example.auth.PasswordHasher
import com.example.config.toAppConfig
import com.example.db.DatabaseFactory
import io.ktor.server.application.*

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


    DatabaseFactory.init(config.database)
    configureSerialization()
    configureSecurity(authConfig)
    configureStatusPages()
    configureRouting(authService)
}
