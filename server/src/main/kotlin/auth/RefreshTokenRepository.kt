package auth

import com.example.db.RefreshTokensTable
import com.example.db.UsersTable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import org.jetbrains.exposed.v1.jdbc.update
import java.security.MessageDigest
import java.time.Instant
import java.util.UUID
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

sealed interface RotateResult {
    data class Success(
        val userId: UUID,
        val role: String,
        val newRefreshToken: String
    ) : RotateResult

    data object Invalid : RotateResult
    data object Expired : RotateResult
    data object ReuseDetected : RotateResult
}

@OptIn(ExperimentalUuidApi::class)
class RefreshTokenRepository {

    private fun UUID.toKotlinUuid(): Uuid = Uuid.parse(this.toString())
    private fun Uuid.toJavaUuid(): UUID = UUID.fromString(this.toString())

    private fun sha256Hex(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun rotateRefreshToken(
        rawRefreshToken: String,
        ttlSeconds: Long = 60L * 60L * 24L * 7L,
        nowEpochSec: Long = Instant.now().epochSecond
    ): RotateResult = transaction {
        val tokenHash = sha256Hex(rawRefreshToken)

        val tokenRow = RefreshTokensTable
            .selectAll()
            .where { RefreshTokensTable.tokenHash eq tokenHash }
            .limit(1)
            .singleOrNull()
            ?: return@transaction RotateResult.Invalid

        val userIdKotlin = tokenRow[RefreshTokensTable.userId]
        val userIdJava = userIdKotlin.toJavaUuid()
        val isRevoked = tokenRow[RefreshTokensTable.revoked]
        val expiresAt = tokenRow[RefreshTokensTable.expiresAtEpochSec]

        if (isRevoked) {

            RefreshTokensTable.update({ RefreshTokensTable.userId eq userIdKotlin }) {
                it[revoked] = true
            }
            return@transaction RotateResult.ReuseDetected
        }

        if (expiresAt <= nowEpochSec) {
            RefreshTokensTable.update({ RefreshTokensTable.id eq tokenRow[RefreshTokensTable.id] }) {
                it[revoked] = true
            }
            return@transaction RotateResult.Expired
        }

        val userRow = UsersTable
            .selectAll()
            .where { UsersTable.id eq userIdKotlin }
            .limit(1)
            .singleOrNull()
            ?: return@transaction RotateResult.Invalid

        RefreshTokensTable.update({ RefreshTokensTable.id eq tokenRow[RefreshTokensTable.id] }) {
            it[revoked] = true
        }

        val nextRawToken = UUID.randomUUID().toString()
        val nextHash = sha256Hex(nextRawToken)
        val nextId = UUID.randomUUID().toKotlinUuid()

        RefreshTokensTable.insert {
            it[id] = nextId
            it[userId] = userIdKotlin
            it[RefreshTokensTable.tokenHash] = nextHash
            it[expiresAtEpochSec] = nowEpochSec + ttlSeconds
            it[revoked] = false
        }

        RotateResult.Success(
            userId = userIdJava,
            role = userRow[UsersTable.role],
            newRefreshToken = nextRawToken
        )
    }
}
