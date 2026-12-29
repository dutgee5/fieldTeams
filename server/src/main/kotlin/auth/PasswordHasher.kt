package com.example.auth

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder

interface PasswordHasher {
    fun hash(rawPassword: String): String
    fun verify(rawPassword: String, passwordHash: String): Boolean
}

class BcryptPasswordHasher(
    strength: Int = 12
) : PasswordHasher {
    private val encoder = BCryptPasswordEncoder(strength)

    override fun hash(rawPassword: String): String = encoder.encode(rawPassword)!!

    override fun verify(rawPassword: String, passwordHash: String): Boolean =
        encoder.matches(rawPassword, passwordHash)
}
