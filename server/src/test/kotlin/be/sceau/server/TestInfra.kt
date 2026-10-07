package be.sceau.server

import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.testcontainers.service.connection.ServiceConnection
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Primary
import org.testcontainers.postgresql.PostgreSQLContainer
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Postgres réel (même version majeure que la prod visée) et horloge pilotable, partagés par toute la suite. */
@TestConfiguration(proxyBeanMethods = false)
class TestInfra {
    @Bean
    @ServiceConnection
    fun postgres() = PostgreSQLContainer("postgres:17-alpine")

    @Bean
    @Primary
    fun testClock() = MutableClock(Instant.parse("2026-10-07T12:00:00Z"))
}

/** Horloge qu'un test avance pour simuler le temps qui passe (expiration), jamais de sleep. */
class MutableClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId?): Clock = this
    override fun instant(): Instant = now
}
