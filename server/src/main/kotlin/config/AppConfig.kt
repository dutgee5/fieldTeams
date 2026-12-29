package com.example.config

import io.ktor.server.config.ApplicationConfig

data class DatabaseConfig(
    val url: String,
    val user: String,
    val password: String,
)

data class JwtConfig(
    val secret: String,
    val issuer: String,
    val audience: String,
    val realm: String,
    val accessTtlSeconds: Long,
    val refreshTtlSeconds: Long,
)

data class AppConfig(
    val serverPort: Int,
    val database: DatabaseConfig,
    val jwt: JwtConfig,
    val testModeEnabled: Boolean,
)

fun ApplicationConfig.toAppConfig(): AppConfig {
    val dbPassword = property("database.password").getString().trim()
    require(dbPassword.isNotEmpty()) { "DB_PASSWORD boş olamaz." }

    val jwtSecret = property("jwt.secret").getString().trim()
    require(jwtSecret.length >= 16) { "JWT_SECRET en az 16 karakter olmalıdır." }

    return AppConfig(
        serverPort = property("ktor.deployment.port").getString().trim().toInt(),
        database = DatabaseConfig(
            url = property("database.url").getString().trim(),
            user = property("database.user").getString().trim(),
            password = dbPassword,
        ),
        jwt = JwtConfig(
            secret = jwtSecret,
            issuer = property("jwt.issuer").getString().trim(),
            audience = property("jwt.audience").getString().trim(),
            realm = property("jwt.realm").getString().trim(),
            accessTtlSeconds = property("jwt.accessTtlSeconds").getString().trim().toLong(),
            refreshTtlSeconds = property("jwt.refreshTtlSeconds").getString().trim().toLong(),
        ),
        testModeEnabled = property("testMode.enabled").getString().trim().toBooleanStrict(),
    )
}
