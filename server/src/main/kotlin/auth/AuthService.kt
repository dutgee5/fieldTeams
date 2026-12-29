package com.example.auth

import auth.RefreshTokenRepository
import auth.RotateResult
import auth.UserRepository
import com.auth0.jwt.JWT
import com.auth0.jwt.algorithms.Algorithm
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.util.Base64
import java.util.UUID

data class AuthConfig(
    val jwtSecret: String,
    val jwtIssuer: String,
    val jwtAudience: String,
    val accessTokenMinutes: Long = 2
)

data class TokenPair(
    val accessToken: String,
    val refreshToken: String,
    val expiresInSeconds: Long
)

sealed interface RefreshResult {
    data class Rotated(val tokens: TokenPair) : RefreshResult
    data object Invalid : RefreshResult
    data object Expired : RefreshResult
    data object ReuseDetected : RefreshResult
}

sealed interface RegisterResult {
    data class Created(val userId: UUID, val username: String, val tokens: TokenPair) : RegisterResult
    data object UsernameTaken : RegisterResult
}

sealed interface LoginResult {
    data class Authenticated(val userId: UUID, val username: String, val tokens: TokenPair) : LoginResult
    data object InvalidCredentials : LoginResult
}

class AuthService(
    private val refreshTokenRepository: RefreshTokenRepository,
    private val userRepository: UserRepository,
    private val passwordHasher: PasswordHasher,
    private val config: AuthConfig
) {
    private val algorithm = Algorithm.HMAC256(config.jwtSecret)
    private val secureRandom = SecureRandom()

    suspend fun refresh(rawRefreshToken: String): RefreshResult {
        return when (val rotated = refreshTokenRepository.rotateRefreshToken(rawRefreshToken)) {
            is RotateResult.Success -> {
                val accessToken = issueAccessToken(
                    userId = rotated.userId,
                    role = rotated.role
                )
                RefreshResult.Rotated(
                    TokenPair(
                        accessToken = accessToken,
                        refreshToken = rotated.newRefreshToken,
                        expiresInSeconds = config.accessTokenMinutes * 60
                    )
                )
            }

            RotateResult.Invalid -> RefreshResult.Invalid
            RotateResult.Expired -> RefreshResult.Expired
            RotateResult.ReuseDetected -> RefreshResult.ReuseDetected
        }
    }

    fun issueAccessToken(userId: UUID, role: String): String {
        val now = Instant.now()
        val expiresAt = now.plusSeconds(config.accessTokenMinutes * 60)

        return JWT.create()
            .withIssuer(config.jwtIssuer)
            .withAudience(config.jwtAudience)
            .withSubject(userId.toString())
            .withClaim("role", role)
            .withIssuedAt(now)
            .withExpiresAt(expiresAt)
            .sign(algorithm)
    }

    suspend fun register(
        username: String,
        rawPassword: String,
        role: String = "USER",
        refreshTtlSeconds: Long = 60L * 60L * 24L * 7L
    ): RegisterResult {
        val normalized = username.trim().lowercase()
        if (userRepository.findByUsername(normalized) != null) {
            return RegisterResult.UsernameTaken
        }

        val passwordHash = passwordHasher.hash(rawPassword)
        val user = userRepository.createUser(
            username = normalized,
            passwordHash = passwordHash,
            role = role
        )

        val tokens = issueSessionTokens(
            userId = user.id,
            role = user.role,
            refreshTtlSeconds = refreshTtlSeconds
        )

        return RegisterResult.Created(
            userId = user.id,
            username = user.username,
            tokens = tokens
        )
    }

    suspend fun login(
        username: String,
        rawPassword: String,
        refreshTtlSeconds: Long = 60L * 60L * 24L * 7L
    ): LoginResult {
        val normalized = username.trim().lowercase()
        val user = userRepository.findByUsername(normalized)
            ?: return LoginResult.InvalidCredentials

        if (!passwordHasher.verify(rawPassword, user.passwordHash)) {
            return LoginResult.InvalidCredentials
        }

        val tokens = issueSessionTokens(
            userId = user.id,
            role = user.role,
            refreshTtlSeconds = refreshTtlSeconds
        )

        return LoginResult.Authenticated(
            userId = user.id,
            username = user.username,
            tokens = tokens
        )
    }

    private fun issueSessionTokens(
        userId: UUID,
        role: String,
        refreshTtlSeconds: Long
    ): TokenPair {
        val rawRefreshToken = generateOpaqueToken()
        val refreshHash = sha256Hex(rawRefreshToken)
        val expiresAtEpochSec = Instant.now().epochSecond + refreshTtlSeconds

        userRepository.saveRefreshToken(
            userId = userId,
            tokenHash = refreshHash,
            expiresAtEpochSec = expiresAtEpochSec
        )

        return TokenPair(
            accessToken = issueAccessToken(userId = userId, role = role),
            refreshToken = rawRefreshToken,
            expiresInSeconds = config.accessTokenMinutes * 60
        )
    }

    private fun generateOpaqueToken(): String {
        val bytes = ByteArray(32)
        secureRandom.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private fun sha256Hex(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
