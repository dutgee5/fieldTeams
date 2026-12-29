package auth

import com.example.db.RefreshTokensTable
import com.example.db.UsersTable
import org.jetbrains.exposed.v1.core.eq
import org.jetbrains.exposed.v1.jdbc.insert
import org.jetbrains.exposed.v1.jdbc.selectAll
import org.jetbrains.exposed.v1.jdbc.transactions.transaction
import java.util.UUID
import kotlin.uuid.Uuid

data class UserRecord(
    val id: UUID, val username: String, val passwordHash: String, val role: String
)

class UserRepository {

    private fun UUID.toKotlinUuid(): Uuid = Uuid.parse(this.toString())
    private fun Uuid.toJavaUuid(): UUID = UUID.fromString(this.toString())


    fun findByUsername(username: String): UserRecord? = transaction {
        UsersTable.selectAll().where { UsersTable.username eq username }.limit(1).singleOrNull()?.let { row ->
                UserRecord(
                    id = row[UsersTable.id].toJavaUuid(),
                    username = row[UsersTable.username],
                    passwordHash = row[UsersTable.passwordHash],
                    role = row[UsersTable.role]
                )
            }
    }

    fun createUser(
        username: String, passwordHash: String, role: String = "USER"
    ): UserRecord = transaction {
        val id = UUID.randomUUID()
        UsersTable.insert {
            it[UsersTable.id] = id.toKotlinUuid()
            it[UsersTable.username] = username
            it[UsersTable.passwordHash] = passwordHash
            it[UsersTable.role] = role
        }
        UserRecord(
            id = id, username = username, passwordHash = passwordHash, role = role
        )

    }

    fun saveRefreshToken(
        userId: UUID,
        tokenHash: String,
        expiresAtEpochSec: Long,
    ) = transaction {
        RefreshTokensTable.insert {
            it[id] = UUID.randomUUID().toKotlinUuid()
            it[RefreshTokensTable.userId] = userId.toKotlinUuid()
            it[RefreshTokensTable.tokenHash] = tokenHash
            it[RefreshTokensTable.expiresAtEpochSec] = expiresAtEpochSec
            it[revoked] = false
        }
    }

}