package com.example

import com.example.config.toAppConfig
import io.ktor.server.application.Application

fun main(args: Array<String>) {
    io.ktor.server.netty.EngineMain.main(args)
}

fun Application.module() {
    val config = environment.config.toAppConfig()

//    DatabaseFactory.init(config.database)
//    configureSerialization()
//    configureSecurity(config.jwt)
//    configureStatusPages()
//    configureRouting(config)
}