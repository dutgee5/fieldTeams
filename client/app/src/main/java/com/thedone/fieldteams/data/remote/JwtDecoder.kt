package com.thedone.fieldteams.data.remote

import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Base64

data class JwtUserClaims(
    val userId: String,
    val teamId: String,
)

@RequiresApi(Build.VERSION_CODES.O)
fun decodeJwtClaims(accessToken: String): JwtUserClaims? = runCatching {
    val parts = accessToken.split(".")
    if (parts.size < 2) return null
    val payloadBytes = Base64.getUrlDecoder().decode(parts[1])
    val payloadStr = payloadBytes.decodeToString()
    Log.d("AUTH", "JWT payload=$payloadStr")
    val obj = Json.parseToJsonElement(payloadBytes.decodeToString()).jsonObject

    val userId = obj["userId"]?.jsonPrimitive?.content
        ?: obj["sub"]?.jsonPrimitive?.content
        ?: return null
    val teamId = obj["teamId"]?.jsonPrimitive?.content ?: return null

    JwtUserClaims(userId = userId, teamId = teamId)
}.getOrNull()