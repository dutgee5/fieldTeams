package com.example

import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import com.example.auth.AuthConfig
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.auth.Authentication
import io.ktor.server.auth.jwt.JWTPrincipal
import io.ktor.server.auth.jwt.jwt
import io.ktor.utils.io.ExperimentalKtorApi

@OptIn(ExperimentalKtorApi::class)
fun Application.configureSecurity(authConfig: AuthConfig) {
    install(Authentication) {
        jwt("auth-jwt") {
            realm = authConfig.jwtIssuer
            verifier(
                JWT.require(Algorithm.HMAC256(authConfig.jwtSecret))
                    .withIssuer(authConfig.jwtIssuer)
                    .withAudience(authConfig.jwtAudience)
                    .build()
            )
            validate { credential ->
                val sub = credential.payload.subject
                val role = credential.payload.getClaim("role").asString()
                if (sub != null && !role.isNullOrBlank()) {
                    JWTPrincipal(credential.payload)
                } else {
                    null
                }
            }
        }
    }
}