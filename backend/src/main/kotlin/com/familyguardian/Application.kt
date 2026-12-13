package com.familyguardian

import io.ktor.http.*
import io.ktor.server.application.*
import io.ktor.server.engine.*
import io.ktor.server.netty.*
import io.ktor.server.plugins.contentnegotiation.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import io.ktor.server.request.*
import io.ktor.server.response.*
import io.ktor.server.routing.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.Instant
import java.util.Base64
import java.util.UUID

private val random = SecureRandom()
private val dbUrl = System.getenv("DB_URL") ?: "jdbc:postgresql://database:5432/familyguardian"
private val dbUser = System.getenv("DB_USER") ?: "familyguardian"
private val dbPassword = System.getenv("DB_PASSWORD") ?: ""
private val adminKey = System.getenv("ADMIN_API_KEY") ?: ""

private fun db(): Connection {
    if (dbUrl.startsWith("jdbc:postgresql://")) return DriverManager.getConnection(dbUrl, dbUser, dbPassword)
    val uri = java.net.URI(dbUrl)
    val credentials = uri.userInfo?.split(":", limit = 2)
    val user = credentials?.getOrNull(0)?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: dbUser
    val password = credentials?.getOrNull(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") } ?: dbPassword
    val jdbc = "jdbc:postgresql://${uri.host}:${if (uri.port > 0) uri.port else 5432}${uri.path}" +
        (uri.query?.let { "?$it" } ?: "?sslmode=require")
    return DriverManager.getConnection(jdbc, user, password)
}
private fun validAdminKey(candidate: String?): Boolean =
    candidate != null && MessageDigest.isEqual(candidate.toByteArray(Charsets.UTF_8), adminKey.toByteArray(Charsets.UTF_8))

private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

private fun Connection.ensureSchema() {
    createStatement().use { s ->
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS accounts (
              id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
              email TEXT NOT NULL UNIQUE,
              password_hash TEXT NOT NULL,
              created_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
        """.trimIndent())
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS child_profiles (
              id UUID PRIMARY KEY,
              account_id UUID NOT NULL REFERENCES accounts(id) ON DELETE CASCADE,
              display_name TEXT NOT NULL,
              created_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
        """.trimIndent())
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS enrollment_tokens (
              id UUID PRIMARY KEY,
              child_profile_id UUID NOT NULL REFERENCES child_profiles(id) ON DELETE CASCADE,
              token_hash TEXT NOT NULL UNIQUE,
              expires_at TIMESTAMPTZ NOT NULL,
              used_at TIMESTAMPTZ,
              revoked_at TIMESTAMPTZ,
              created_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
        """.trimIndent())
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS consent_events (
              id UUID PRIMARY KEY,
              child_profile_id UUID NOT NULL REFERENCES child_profiles(id) ON DELETE CASCADE,
              permission_key TEXT NOT NULL,
              granted BOOLEAN NOT NULL,
              recorded_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
        """.trimIndent())
        s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_enrollment_expiry ON enrollment_tokens(expires_at)")
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS managed_devices (
              id UUID PRIMARY KEY,
              child_profile_id UUID NOT NULL REFERENCES child_profiles(id) ON DELETE CASCADE,
              device_name TEXT NOT NULL,
              device_model TEXT NOT NULL,
              app_version TEXT NOT NULL,
              status TEXT NOT NULL CHECK (status IN ('PENDING','APPROVED','REJECTED')),
              registered_at TIMESTAMPTZ NOT NULL DEFAULT now(),
              decided_at TIMESTAMPTZ
            )
        """.trimIndent())
        s.executeUpdate("ALTER TABLE managed_devices ADD COLUMN IF NOT EXISTS last_seen TIMESTAMPTZ")
        s.executeUpdate("ALTER TABLE managed_devices ADD COLUMN IF NOT EXISTS device_secret_hash TEXT")
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS location_reports (
              id UUID PRIMARY KEY, device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
              latitude DOUBLE PRECISION NOT NULL, longitude DOUBLE PRECISION NOT NULL,
              accuracy_m DOUBLE PRECISION, recorded_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
        """.trimIndent())
        s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_location_device_time ON location_reports(device_id, recorded_at DESC)")
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS usage_reports (
              id UUID PRIMARY KEY, device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
              total_minutes INTEGER NOT NULL, app_summary TEXT NOT NULL DEFAULT '', recorded_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
        """.trimIndent())
        s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_usage_device_time ON usage_reports(device_id, recorded_at DESC)")
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS sos_alerts (
              id UUID PRIMARY KEY, device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
              message TEXT NOT NULL DEFAULT 'Yardım çağrısı', status TEXT NOT NULL DEFAULT 'OPEN',
              created_at TIMESTAMPTZ NOT NULL DEFAULT now(), acknowledged_at TIMESTAMPTZ
            )
        """.trimIndent())
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS geofences (
              id UUID PRIMARY KEY, device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
              name TEXT NOT NULL, latitude DOUBLE PRECISION NOT NULL, longitude DOUBLE PRECISION NOT NULL,
              radius_m DOUBLE PRECISION NOT NULL CHECK (radius_m BETWEEN 50 AND 5000),
              enabled BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
              UNIQUE(device_id, name)
            )
        """.trimIndent())
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS geofence_state (
              geofence_id UUID NOT NULL REFERENCES geofences(id) ON DELETE CASCADE,
              device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
              inside BOOLEAN NOT NULL, updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
              PRIMARY KEY(geofence_id, device_id)
            )
        """.trimIndent())
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS geofence_events (
              id UUID PRIMARY KEY, geofence_id UUID NOT NULL REFERENCES geofences(id) ON DELETE CASCADE,
              device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
              transition TEXT NOT NULL CHECK (transition IN ('ENTERED','EXITED')),
              created_at TIMESTAMPTZ NOT NULL DEFAULT now()
            )
        """.trimIndent())
        s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_geofence_event_device_time ON geofence_events(device_id, created_at DESC)")
        s.executeUpdate("""
            CREATE TABLE IF NOT EXISTS app_limits (
              id UUID PRIMARY KEY, device_id UUID NOT NULL REFERENCES managed_devices(id) ON DELETE CASCADE,
              package_name TEXT NOT NULL, daily_limit_minutes INTEGER NOT NULL CHECK (daily_limit_minutes BETWEEN 1 AND 1440),
              enabled BOOLEAN NOT NULL DEFAULT TRUE, created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
              UNIQUE(device_id, package_name)
            )
        """.trimIndent())

        s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_sos_device_time ON sos_alerts(device_id, created_at DESC)")
        s.executeUpdate("CREATE INDEX IF NOT EXISTS idx_managed_devices_profile ON managed_devices(child_profile_id, registered_at DESC)")
    }
}

private fun Connection.applyRetention() {
    // Conservative default retention windows; values can be overridden in Render.
    val locationDays = (System.getenv("LOCATION_RETENTION_DAYS")?.toIntOrNull() ?: 90).coerceIn(1, 3650)
    val usageDays = (System.getenv("USAGE_RETENTION_DAYS")?.toIntOrNull() ?: 180).coerceIn(1, 3650)
    val sosDays = (System.getenv("SOS_RETENTION_DAYS")?.toIntOrNull() ?: 365).coerceIn(1, 3650)
    prepareStatement("DELETE FROM location_reports WHERE recorded_at < now() - (? * INTERVAL '1 day')").use {
        it.setInt(1, locationDays); it.executeUpdate()
    }
    prepareStatement("DELETE FROM usage_reports WHERE recorded_at < now() - (? * INTERVAL '1 day')").use {
        it.setInt(1, usageDays); it.executeUpdate()
    }
    prepareStatement("DELETE FROM geofence_events WHERE created_at < now() - (? * INTERVAL '1 day')").use {
        it.setInt(1, locationDays); it.executeUpdate()
    }
    prepareStatement("DELETE FROM sos_alerts WHERE created_at < now() - (? * INTERVAL '1 day')").use {
        it.setInt(1, sosDays); it.executeUpdate()
    }
    createStatement().use { it.executeUpdate("DELETE FROM enrollment_tokens WHERE expires_at < now() - INTERVAL '7 days'") }
}

private fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val earth = 6371000.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
        kotlin.math.cos(Math.toRadians(lat1)) * kotlin.math.cos(Math.toRadians(lat2)) *
        kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
    return earth * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
}

private fun ResultSet.deviceMap(): Map<String, String> = mapOf(
    "id" to getString("id"),
    "childProfileId" to getString("child_profile_id"),
    "childName" to getString("child_name"),
    "deviceName" to getString("device_name"),
    "deviceModel" to getString("device_model"),
    "appVersion" to getString("app_version"),
    "status" to getString("status"),
    "registeredAt" to getTimestamp("registered_at").toInstant().toString(),
    "decidedAt" to (getTimestamp("decided_at")?.toInstant()?.toString() ?: ""),
    "lastSeen" to (getTimestamp("last_seen")?.toInstant()?.toString() ?: "")
)

fun main() {
    require(adminKey.length >= 32) { "ADMIN_API_KEY must be configured with at least 32 characters." }
    Class.forName("org.postgresql.Driver")
    db().use { it.ensureSchema(); it.applyRetention() }

    embeddedServer(Netty, port = System.getenv("PORT")?.toIntOrNull() ?: 8080, host = "0.0.0.0") {
        install(ContentNegotiation) { json() }
        routing {
            get("/health") {
                val databaseReady = runCatching {
                    withContext(Dispatchers.IO) {
                        db().use { connection ->
                            connection.createStatement().use { statement ->
                                statement.executeQuery("SELECT 1").use { result -> result.next() }
                            }
                        }
                    }
                }.getOrDefault(false)
                if (databaseReady) {
                    call.respond(mapOf("status" to "ok", "database" to "connected", "service" to "aile-takip-api"))
                } else {
                    call.respond(HttpStatusCode.ServiceUnavailable, mapOf("status" to "degraded", "database" to "unavailable", "service" to "aile-takip-api"))
                }
            }

            post("/v1/admin/children") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@post
                }
                val name = call.receive<Map<String, String>>()["displayName"]?.trim().orEmpty()
                if (name.isBlank() || name.length > 80) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "displayName_required")); return@post
                }
                val profile = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.autoCommit = false
                        try {
                            val accountId = c.prepareStatement("SELECT id FROM accounts ORDER BY created_at LIMIT 1").use { ps ->
                                ps.executeQuery().use { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) else null }
                            } ?: c.prepareStatement("""
                                INSERT INTO accounts(email, password_hash) VALUES ('owner@familyguardian.local', 'managed-by-admin-key')
                                RETURNING id
                            """.trimIndent()).use { ps -> ps.executeQuery().use { rs -> rs.next(); rs.getObject(1, UUID::class.java) } }
                            val id = UUID.randomUUID()
                            c.prepareStatement("INSERT INTO child_profiles(id, account_id, display_name) VALUES (?, ?, ?)").use { ps ->
                                ps.setObject(1, id); ps.setObject(2, accountId); ps.setString(3, name); ps.executeUpdate()
                            }
                            c.commit()
                            mapOf("id" to id.toString(), "displayName" to name)
                        } catch (e: Exception) { c.rollback(); throw e }
                    }
                }
                call.respond(HttpStatusCode.Created, profile)
            }

            get("/v1/admin/children") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@get
                }
                val children = withContext(Dispatchers.IO) {
                    db().use { c -> c.prepareStatement("SELECT id, display_name FROM child_profiles ORDER BY created_at DESC").use { ps ->
                        ps.executeQuery().use { rs -> buildList {
                            while (rs.next()) add(mapOf("id" to rs.getString("id"), "displayName" to rs.getString("display_name")))
                        } }
                    } }
                }
                call.respond(mapOf("children" to children))
            }

            get("/v1/admin/children/{childId}/export") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@get
                }
                val childId = runCatching { UUID.fromString(call.parameters["childId"]) }.getOrNull()
                if (childId == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_child_id")); return@get
                }
                val exported = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            SELECT jsonb_build_object(
                              'child', jsonb_build_object('id', p.id, 'displayName', p.display_name, 'createdAt', p.created_at),
                              'devices', COALESCE((
                                SELECT jsonb_agg(jsonb_build_object(
                                  'id', d.id, 'deviceName', d.device_name, 'deviceModel', d.device_model,
                                  'appVersion', d.app_version, 'status', d.status, 'registeredAt', d.registered_at,
                                  'lastSeen', d.last_seen,
                                  'locations', (SELECT COALESCE(jsonb_agg(jsonb_build_object('latitude', l.latitude,
                                    'longitude', l.longitude, 'accuracyMeters', l.accuracy_m, 'recordedAt', l.recorded_at)
                                    ORDER BY l.recorded_at DESC), '[]'::jsonb) FROM location_reports l WHERE l.device_id = d.id),
                                  'usageReports', (SELECT COALESCE(jsonb_agg(jsonb_build_object('totalMinutes', u.total_minutes,
                                    'appSummary', u.app_summary, 'recordedAt', u.recorded_at)
                                    ORDER BY u.recorded_at DESC), '[]'::jsonb) FROM usage_reports u WHERE u.device_id = d.id),
                                  'sosAlerts', (SELECT COALESCE(jsonb_agg(jsonb_build_object('message', s.message,
                                    'status', s.status, 'createdAt', s.created_at, 'acknowledgedAt', s.acknowledged_at)
                                    ORDER BY s.created_at DESC), '[]'::jsonb) FROM sos_alerts s WHERE s.device_id = d.id),
                                  'geofenceEvents', (SELECT COALESCE(jsonb_agg(jsonb_build_object('transition', e.transition,
                                    'createdAt', e.created_at, 'geofenceName', g.name)
                                    ORDER BY e.created_at DESC), '[]'::jsonb) FROM geofence_events e
                                    JOIN geofences g ON g.id = e.geofence_id WHERE e.device_id = d.id),
                                  'appLimits', (SELECT COALESCE(jsonb_agg(jsonb_build_object('packageName', a.package_name,
                                    'dailyLimitMinutes', a.daily_limit_minutes, 'enabled', a.enabled)), '[]'::jsonb)
                                    FROM app_limits a WHERE a.device_id = d.id)
                                ) ORDER BY d.registered_at), '[]'::jsonb)
                                FROM managed_devices d WHERE d.child_profile_id = p.id
                              ), 'exportedAt', now()
                            )::text
                            FROM child_profiles p WHERE p.id = ?
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, childId)
                            ps.executeQuery().use { rs -> if (rs.next()) rs.getString(1) else null }
                        }
                    }
                }
                if (exported == null) call.respond(HttpStatusCode.NotFound, mapOf("error" to "child_profile_not_found"))
                else call.respondText(exported, ContentType.Application.Json)
            }

            delete("/v1/admin/children/{childId}") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@delete
                }
                val childId = runCatching { UUID.fromString(call.parameters["childId"]) }.getOrNull()
                if (childId == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_child_id")); return@delete
                }
                val deleted = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("DELETE FROM child_profiles WHERE id = ?").use { ps ->
                            ps.setObject(1, childId); ps.executeUpdate()
                        }
                    }
                }
                if (deleted == 0) call.respond(HttpStatusCode.NotFound, mapOf("error" to "child_profile_not_found"))
                else call.respond(mapOf("deleted" to true, "childProfileId" to childId.toString(),
                    "message" to "Profil ve bağlı cihaz/konum/kullanım/SOS kayıtları silindi."))
            }

            post("/v1/admin/invitations") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@post
                }
                val body = call.receive<Map<String, String>>()
                val profileId = runCatching { UUID.fromString(body["childProfileId"]) }.getOrNull()
                if (profileId == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "childProfileId is required")); return@post
                }
                val tokenBytes = ByteArray(32).also(random::nextBytes)
                val token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes)
                val invitationId = UUID.randomUUID()
                val expiresAt = Instant.now().plusSeconds(15 * 60L)
                val inserted = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            INSERT INTO enrollment_tokens(id, child_profile_id, token_hash, expires_at)
                            SELECT ?, id, ?, ? FROM child_profiles WHERE id = ?
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, invitationId); ps.setString(2, digest(token))
                            ps.setTimestamp(3, java.sql.Timestamp.from(expiresAt)); ps.setObject(4, profileId)
                            ps.executeUpdate() == 1
                        }
                    }
                }
                if (!inserted) {
                    call.respond(HttpStatusCode.NotFound, mapOf("error" to "child_profile_not_found")); return@post
                }
                call.respond(HttpStatusCode.Created, mapOf(
                    "invitationId" to invitationId.toString(),
                    "token" to token,
                    "expiresAt" to expiresAt.toString(),
                    "expiresInSeconds" to "900"
                ))
            }

            post("/v1/devices/register") {
                val body = call.receive<Map<String, String>>()
                val token = body["token"].orEmpty()
                val deviceName = body["deviceName"]?.trim().orEmpty()
                val deviceModel = body["deviceModel"]?.trim().orEmpty()
                val appVersion = body["appVersion"]?.trim().orEmpty()
                if (token.length !in 32..128 || deviceName.isBlank() || deviceModel.isBlank() || appVersion.isBlank()) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_registration_fields")); return@post
                }
                val deviceId = UUID.randomUUID()
                val deviceSecret = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
                val result = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.autoCommit = false
                        try {
                            val profileId = c.prepareStatement("""
                                UPDATE enrollment_tokens SET used_at = now()
                                WHERE token_hash = ? AND used_at IS NULL AND revoked_at IS NULL AND expires_at > now()
                                RETURNING child_profile_id
                            """.trimIndent()).use { ps ->
                                ps.setString(1, digest(token))
                                ps.executeQuery().use { rs -> if (rs.next()) rs.getObject(1, UUID::class.java) else null }
                            }
                            if (profileId == null) { c.rollback(); "invalid" }
                            else {
                                c.prepareStatement("""
                                    INSERT INTO managed_devices(id, child_profile_id, device_name, device_model, app_version, status, device_secret_hash, last_seen)
                                    VALUES (?, ?, ?, ?, ?, 'PENDING', ?, now())
                                """.trimIndent()).use { ps ->
                                    ps.setObject(1, deviceId); ps.setObject(2, profileId)
                                    ps.setString(3, deviceName.take(100)); ps.setString(4, deviceModel.take(120))
                                    ps.setString(5, appVersion.take(40)); ps.setString(6, digest(deviceSecret)); ps.executeUpdate()
                                }
                                c.commit(); "ok"
                            }
                        } catch (e: Exception) { c.rollback(); throw e }
                    }
                }
                if (result != "ok") call.respond(HttpStatusCode.Gone, mapOf("error" to "invitation_invalid_or_expired"))
                else call.respond(HttpStatusCode.Created, mapOf("deviceId" to deviceId.toString(), "deviceSecret" to deviceSecret, "status" to "PENDING"))
            }

            post("/v1/devices/{deviceId}/heartbeat") {
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val secret = call.request.headers["X-Device-Secret"].orEmpty()
                if (deviceId == null || secret.length !in 32..128) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_device_credentials")); return@post
                }
                val updated = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("UPDATE managed_devices SET last_seen = now() WHERE id = ? AND device_secret_hash = ? AND status = 'APPROVED'").use { ps ->
                            ps.setObject(1, deviceId); ps.setString(2, digest(secret)); ps.executeUpdate()
                        }
                    }
                }
                if (updated == 0) call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "device_not_approved_or_invalid"))
                else call.respond(mapOf("ok" to true, "serverTime" to Instant.now().toString()))
            }

            get("/v1/devices/{deviceId}/status") {
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                if (deviceId == null) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_device_id")); return@get
                }
                val status = withContext(Dispatchers.IO) {
                    db().use { c -> c.prepareStatement("SELECT status FROM managed_devices WHERE id = ?").use { ps ->
                        ps.setObject(1, deviceId)
                        ps.executeQuery().use { rs -> if (rs.next()) rs.getString("status") else null }
                    } }
                }
                if (status == null) call.respond(HttpStatusCode.NotFound, mapOf("error" to "device_not_found"))
                else call.respond(mapOf("deviceId" to deviceId.toString(), "status" to status))
            }

            post("/v1/devices/{deviceId}/location") {
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val secret = call.request.headers["X-Device-Secret"].orEmpty()
                val body = call.receive<Map<String, String>>()
                val lat = body["latitude"]?.toDoubleOrNull()
                val lon = body["longitude"]?.toDoubleOrNull()
                val accuracy = body["accuracy"]?.toDoubleOrNull()
                if (deviceId == null || secret.length !in 32..128 || lat == null || lon == null ||
                    lat !in -90.0..90.0 || lon !in -180.0..180.0) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_location")); return@post
                }
                val saved = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            INSERT INTO location_reports(id, device_id, latitude, longitude, accuracy_m)
                            SELECT ?, id, ?, ?, ? FROM managed_devices
                            WHERE id = ? AND device_secret_hash = ? AND status = 'APPROVED'
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, UUID.randomUUID()); ps.setDouble(2, lat); ps.setDouble(3, lon)
                            if (accuracy == null) ps.setNull(4, java.sql.Types.DOUBLE) else ps.setDouble(4, accuracy)
                            ps.setObject(5, deviceId); ps.setString(6, digest(secret)); ps.executeUpdate()
                        }
                    }
                }
                if (saved == 0) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "device_not_approved_or_invalid"))
                } else {
                    withContext(Dispatchers.IO) {
                        db().use { c ->
                            val fences = c.prepareStatement("SELECT id, latitude, longitude, radius_m FROM geofences WHERE device_id = ? AND enabled = TRUE").use { ps ->
                                ps.setObject(1, deviceId)
                                ps.executeQuery().use { rs -> buildList {
                                    while (rs.next()) add(Triple(rs.getObject(1, UUID::class.java), rs.getDouble(2), rs.getDouble(3)) to rs.getDouble(4))
                                } }
                            }
                            c.autoCommit = false
                            try {
                                fences.forEach { (fence, radius) ->
                                    val (fenceId, fenceLat, fenceLon) = fence
                                    val inside = distanceMeters(lat, lon, fenceLat, fenceLon) <= radius
                                    val previous = c.prepareStatement("SELECT inside FROM geofence_state WHERE geofence_id = ? AND device_id = ?").use { ps ->
                                        ps.setObject(1, fenceId); ps.setObject(2, deviceId)
                                        ps.executeQuery().use { rs -> if (rs.next()) rs.getBoolean(1) else null }
                                    }
                                    if (previous == null) {
                                        c.prepareStatement("INSERT INTO geofence_state(geofence_id, device_id, inside) VALUES (?, ?, ?)").use { ps ->
                                            ps.setObject(1, fenceId); ps.setObject(2, deviceId); ps.setBoolean(3, inside); ps.executeUpdate()
                                        }
                                        if (inside) {
                                            c.prepareStatement("INSERT INTO geofence_events(id, geofence_id, device_id, transition) VALUES (?, ?, ?, 'ENTERED')").use { ps ->
                                                ps.setObject(1, UUID.randomUUID()); ps.setObject(2, fenceId); ps.setObject(3, deviceId); ps.executeUpdate()
                                            }
                                        }
                                    } else if (previous != inside) {
                                        c.prepareStatement("UPDATE geofence_state SET inside = ?, updated_at = now() WHERE geofence_id = ? AND device_id = ?").use { ps ->
                                            ps.setBoolean(1, inside); ps.setObject(2, fenceId); ps.setObject(3, deviceId); ps.executeUpdate()
                                        }
                                        c.prepareStatement("INSERT INTO geofence_events(id, geofence_id, device_id, transition) VALUES (?, ?, ?, ?)").use { ps ->
                                            ps.setObject(1, UUID.randomUUID()); ps.setObject(2, fenceId); ps.setObject(3, deviceId)
                                            ps.setString(4, if (inside) "ENTERED" else "EXITED"); ps.executeUpdate()
                                        }
                                    }
                                }
                                c.commit()
                            } catch (e: Exception) { c.rollback(); throw e }
                        }
                    }
                    call.respond(HttpStatusCode.Created, mapOf("saved" to true))
                }
            }

            post("/v1/devices/{deviceId}/usage") {
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val secret = call.request.headers["X-Device-Secret"].orEmpty()
                val body = call.receive<Map<String, String>>()
                val total = body["totalMinutes"]?.toIntOrNull()
                val summary = body["appSummary"].orEmpty().take(12000)
                if (deviceId == null || secret.length !in 32..128 || total == null || total !in 0..1440) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_usage_report")); return@post
                }
                val saved = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            INSERT INTO usage_reports(id, device_id, total_minutes, app_summary)
                            SELECT ?, id, ?, ? FROM managed_devices
                            WHERE id = ? AND device_secret_hash = ? AND status = 'APPROVED'
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, UUID.randomUUID()); ps.setInt(2, total); ps.setString(3, summary)
                            ps.setObject(4, deviceId); ps.setString(5, digest(secret)); ps.executeUpdate()
                        }
                    }
                }
                if (saved == 0) call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "device_not_approved_or_invalid"))
                else call.respond(HttpStatusCode.Created, mapOf("saved" to true))
            }

            post("/v1/devices/{deviceId}/sos") {
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val secret = call.request.headers["X-Device-Secret"].orEmpty()
                val body = call.receive<Map<String, String>>()
                val message = body["message"]?.trim()?.take(240).orEmpty().ifBlank { "Yardım çağrısı" }
                if (deviceId == null || secret.length !in 32..128) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_device_credentials")); return@post
                }
                val saved = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            INSERT INTO sos_alerts(id, device_id, message)
                            SELECT ?, id, ? FROM managed_devices
                            WHERE id = ? AND device_secret_hash = ? AND status = 'APPROVED'
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, UUID.randomUUID()); ps.setString(2, message)
                            ps.setObject(3, deviceId); ps.setString(4, digest(secret)); ps.executeUpdate()
                        }
                    }
                }
                if (saved == 0) call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "device_not_approved_or_invalid"))
                else call.respond(HttpStatusCode.Created, mapOf("saved" to true))
            }

            post("/v1/admin/devices/{deviceId}/app-limits") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@post
                }
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val body = call.receive<Map<String, String>>()
                val packageName = body["packageName"]?.trim().orEmpty()
                val minutes = body["dailyLimitMinutes"]?.toIntOrNull()
                if (deviceId == null || !packageName.matches(Regex("[A-Za-z0-9_.]{3,255}")) ||
                    minutes == null || minutes !in 1..1440) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_app_limit")); return@post
                }
                val saved = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            INSERT INTO app_limits(id, device_id, package_name, daily_limit_minutes)
                            SELECT ?, id, ?, ? FROM managed_devices WHERE id = ? AND status = 'APPROVED'
                            ON CONFLICT(device_id, package_name) DO UPDATE SET
                                daily_limit_minutes = EXCLUDED.daily_limit_minutes, enabled = TRUE
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, UUID.randomUUID()); ps.setString(2, packageName)
                            ps.setInt(3, minutes); ps.setObject(4, deviceId); ps.executeUpdate()
                        }
                    }
                }
                if (saved == 0) call.respond(HttpStatusCode.NotFound, mapOf("error" to "approved_device_not_found"))
                else call.respond(HttpStatusCode.Created, mapOf("saved" to true, "packageName" to packageName, "dailyLimitMinutes" to minutes))
            }

            get("/v1/devices/{deviceId}/app-limits") {
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val secret = call.request.headers["X-Device-Secret"].orEmpty()
                if (deviceId == null || secret.length !in 32..128) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_device_credentials")); return@get
                }
                val limits = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            SELECT a.package_name, a.daily_limit_minutes FROM app_limits a
                            JOIN managed_devices d ON d.id = a.device_id
                            WHERE a.device_id = ? AND d.device_secret_hash = ? AND d.status = 'APPROVED' AND a.enabled = TRUE
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, deviceId); ps.setString(2, digest(secret))
                            ps.executeQuery().use { rs -> buildList {
                                while (rs.next()) add(JsonObject(mapOf(
                                    "packageName" to JsonPrimitive(rs.getString(1)),
                                    "dailyLimitMinutes" to JsonPrimitive(rs.getInt(2))
                                )))
                            } }
                        }
                    }
                }
                call.respond(JsonArray(limits))
            }

            post("/v1/admin/devices/{deviceId}/geofences") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@post
                }
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val body = call.receive<Map<String, String>>()
                val name = body["name"]?.trim()?.take(80).orEmpty().ifBlank { "Güvenli Alan" }
                val lat = body["latitude"]?.toDoubleOrNull()
                val lon = body["longitude"]?.toDoubleOrNull()
                val radius = body["radiusMeters"]?.toDoubleOrNull() ?: 200.0
                if (deviceId == null || lat == null || lon == null || lat !in -90.0..90.0 ||
                    lon !in -180.0..180.0 || radius !in 50.0..5000.0) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_geofence")); return@post
                }
                val saved = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            INSERT INTO geofences(id, device_id, name, latitude, longitude, radius_m)
                            SELECT ?, id, ?, ?, ?, ? FROM managed_devices WHERE id = ? AND status = 'APPROVED'
                            ON CONFLICT(device_id, name) DO UPDATE SET latitude = EXCLUDED.latitude,
                                longitude = EXCLUDED.longitude, radius_m = EXCLUDED.radius_m, enabled = TRUE
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, UUID.randomUUID()); ps.setString(2, name); ps.setDouble(3, lat)
                            ps.setDouble(4, lon); ps.setDouble(5, radius); ps.setObject(6, deviceId); ps.executeUpdate()
                        }
                    }
                }
                if (saved == 0) call.respond(HttpStatusCode.NotFound, mapOf("error" to "approved_device_not_found"))
                else call.respond(HttpStatusCode.Created, mapOf("saved" to true, "name" to name, "radiusMeters" to radius))
            }

            get("/v1/devices/{deviceId}/geofences") {
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val secret = call.request.headers["X-Device-Secret"].orEmpty()
                if (deviceId == null || secret.length !in 32..128) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_device_credentials")); return@get
                }
                val fences = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            SELECT g.id, g.name, g.latitude, g.longitude, g.radius_m FROM geofences g
                            JOIN managed_devices d ON d.id = g.device_id
                            WHERE g.device_id = ? AND d.device_secret_hash = ? AND d.status = 'APPROVED' AND g.enabled = TRUE
                            ORDER BY g.created_at
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, deviceId); ps.setString(2, digest(secret))
                            ps.executeQuery().use { rs -> buildList {
                                while (rs.next()) add(JsonObject(mapOf(
                                    "id" to JsonPrimitive(rs.getString(1)),
                                    "name" to JsonPrimitive(rs.getString(2)),
                                    "latitude" to JsonPrimitive(rs.getDouble(3)),
                                    "longitude" to JsonPrimitive(rs.getDouble(4)),
                                    "radiusMeters" to JsonPrimitive(rs.getDouble(5))
                                )))
                            } }
                        }
                    }
                }
                call.respond(JsonArray(fences))
            }

            post("/v1/admin/sos/{alertId}/acknowledge") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@post
                }
                val alertId = runCatching { UUID.fromString(call.parameters["alertId"]) }.getOrNull()
                if (alertId == null) { call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_alert_id")); return@post }
                val changed = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("UPDATE sos_alerts SET status = 'ACKNOWLEDGED', acknowledged_at = now() WHERE id = ? AND status = 'OPEN'").use { ps ->
                            ps.setObject(1, alertId); ps.executeUpdate()
                        }
                    }
                }
                if (changed == 0) call.respond(HttpStatusCode.Conflict, mapOf("error" to "alert_not_open_or_not_found"))
                else call.respond(mapOf("id" to alertId.toString(), "status" to "ACKNOWLEDGED"))
            }

            get("/v1/admin/devices/{deviceId}/snapshot") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@get
                }
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                if (deviceId == null) { call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_device_id")); return@get }
                val snapshot = withContext(Dispatchers.IO) {
                    db().use { c ->
                        val exists = c.prepareStatement("SELECT 1 FROM managed_devices WHERE id = ?").use { ps ->
                            ps.setObject(1, deviceId); ps.executeQuery().use { it.next() }
                        }
                        if (!exists) null else {
                            val location = c.prepareStatement("""
                                SELECT latitude, longitude, accuracy_m, recorded_at FROM location_reports
                                WHERE device_id = ? ORDER BY recorded_at DESC LIMIT 1
                            """.trimIndent()).use { ps ->
                                ps.setObject(1, deviceId); ps.executeQuery().use { rs ->
                                    if (rs.next()) mapOf("latitude" to rs.getDouble(1), "longitude" to rs.getDouble(2),
                                        "accuracyMeters" to (rs.getObject(3) as? Number)?.toDouble(),
                                        "recordedAt" to rs.getTimestamp(4).toInstant().toString()) else null
                                }
                            }
                            val locationHistory = c.prepareStatement("""
                                SELECT latitude, longitude, accuracy_m, recorded_at FROM location_reports
                                WHERE device_id = ? ORDER BY recorded_at DESC LIMIT 20
                            """.trimIndent()).use { ps ->
                                ps.setObject(1, deviceId); ps.executeQuery().use { rs ->
                                    buildList { while (rs.next()) add(JsonObject(mapOf(
                                        "latitude" to JsonPrimitive(rs.getDouble(1)),
                                        "longitude" to JsonPrimitive(rs.getDouble(2)),
                                        "accuracyMeters" to ((rs.getObject(3) as? Number)?.toDouble()?.let { value -> JsonPrimitive(value) } ?: JsonNull),
                                        "recordedAt" to JsonPrimitive(rs.getTimestamp(4).toInstant().toString())
                                    ))) }
                                }
                            }
                            val usage = c.prepareStatement("""
                                SELECT total_minutes, app_summary, recorded_at FROM usage_reports
                                WHERE device_id = ? ORDER BY recorded_at DESC LIMIT 1
                            """.trimIndent()).use { ps ->
                                ps.setObject(1, deviceId); ps.executeQuery().use { rs ->
                                    if (rs.next()) mapOf("totalMinutes" to rs.getInt(1), "appSummary" to rs.getString(2),
                                        "recordedAt" to rs.getTimestamp(3).toInstant().toString()) else null
                                }
                            }
                            val appLimits = c.prepareStatement("""
                                SELECT package_name, daily_limit_minutes FROM app_limits
                                WHERE device_id = ? AND enabled = TRUE ORDER BY package_name
                            """.trimIndent()).use { ps ->
                                ps.setObject(1, deviceId); ps.executeQuery().use { rs ->
                                    buildList { while (rs.next()) add(JsonObject(mapOf(
                                        "packageName" to JsonPrimitive(rs.getString(1)),
                                        "dailyLimitMinutes" to JsonPrimitive(rs.getInt(2))
                                    ))) }
                                }
                            }
                            val geofenceEvents = c.prepareStatement("""
                                SELECT g.name, e.transition, e.created_at FROM geofence_events e
                                JOIN geofences g ON g.id = e.geofence_id
                                WHERE e.device_id = ? ORDER BY e.created_at DESC LIMIT 20
                            """.trimIndent()).use { ps ->
                                ps.setObject(1, deviceId); ps.executeQuery().use { rs ->
                                    buildList { while (rs.next()) add(JsonObject(mapOf(
                                        "name" to JsonPrimitive(rs.getString(1)),
                                        "transition" to JsonPrimitive(rs.getString(2)),
                                        "createdAt" to JsonPrimitive(rs.getTimestamp(3).toInstant().toString())
                                    ))) }
                                }
                            }
                            val alerts = c.prepareStatement("""
                                SELECT id, message, status, created_at FROM sos_alerts
                                WHERE device_id = ? ORDER BY created_at DESC LIMIT 20
                            """.trimIndent()).use { ps ->
                                ps.setObject(1, deviceId); ps.executeQuery().use { rs ->
                                    buildList { while (rs.next()) add(mapOf("id" to rs.getString(1),
                                        "message" to rs.getString(2), "status" to rs.getString(3),
                                        "createdAt" to rs.getTimestamp(4).toInstant().toString())) }
                                }
                            }
                            val locationJson = location?.let {
                                JsonObject(mapOf(
                                    "latitude" to JsonPrimitive(it["latitude"] as Double),
                                    "longitude" to JsonPrimitive(it["longitude"] as Double),
                                    "accuracyMeters" to ((it["accuracyMeters"] as? Double)?.let { value -> JsonPrimitive(value) } ?: JsonNull),
                                    "recordedAt" to JsonPrimitive(it["recordedAt"] as String)
                                ))
                            } ?: JsonNull
                            val usageJson = usage?.let {
                                JsonObject(mapOf(
                                    "totalMinutes" to JsonPrimitive(it["totalMinutes"] as Int),
                                    "appSummary" to JsonPrimitive(it["appSummary"] as String),
                                    "recordedAt" to JsonPrimitive(it["recordedAt"] as String)
                                ))
                            } ?: JsonNull
                            val alertJson = JsonArray(alerts.map { alert ->
                                JsonObject(mapOf(
                                    "id" to JsonPrimitive(alert["id"] as String),
                                    "message" to JsonPrimitive(alert["message"] as String),
                                    "status" to JsonPrimitive(alert["status"] as String),
                                    "createdAt" to JsonPrimitive(alert["createdAt"] as String)
                                ))
                            })
                            JsonObject(mapOf("location" to locationJson, "locationHistory" to JsonArray(locationHistory), "usage" to usageJson, "sosAlerts" to alertJson, "geofenceEvents" to JsonArray(geofenceEvents), "appLimits" to JsonArray(appLimits)))
                        }
                    }
                }
                if (snapshot == null) call.respond(HttpStatusCode.NotFound, mapOf("error" to "device_not_found"))
                else call.respond(snapshot)
            }

            get("/v1/admin/devices") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@get
                }
                val devices = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            SELECT d.*, p.display_name AS child_name
                            FROM managed_devices d JOIN child_profiles p ON p.id = d.child_profile_id
                            ORDER BY d.registered_at DESC LIMIT 200
                        """.trimIndent()).use { ps ->
                            ps.executeQuery().use { rs ->
                                buildList { while (rs.next()) add(rs.deviceMap()) }
                            }
                        }
                    }
                }
                call.respond(mapOf("devices" to devices))
            }

            post("/v1/admin/devices/{deviceId}/revoke") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@post
                }
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                if (deviceId == null) { call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_device_id")); return@post }
                val changed = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            UPDATE managed_devices SET status = 'REJECTED', device_secret_hash = NULL, decided_at = now()
                            WHERE id = ? AND status IN ('PENDING','APPROVED')
                        """.trimIndent()).use { ps ->
                            ps.setObject(1, deviceId); ps.executeUpdate()
                        }
                    }
                }
                if (changed == 0) call.respond(HttpStatusCode.NotFound, mapOf("error" to "device_not_found_or_already_revoked"))
                else call.respond(mapOf("deviceId" to deviceId.toString(), "status" to "REJECTED"))
            }

            post("/v1/admin/devices/{deviceId}/decision") {
                if (!validAdminKey(call.request.headers["X-Admin-Key"])) {
                    call.respond(HttpStatusCode.Unauthorized, mapOf("error" to "unauthorized")); return@post
                }
                val deviceId = runCatching { UUID.fromString(call.parameters["deviceId"]) }.getOrNull()
                val decision = call.receive<Map<String, String>>()["decision"]
                if (deviceId == null || decision !in setOf("APPROVED", "REJECTED")) {
                    call.respond(HttpStatusCode.BadRequest, mapOf("error" to "invalid_decision")); return@post
                }
                val changed = withContext(Dispatchers.IO) {
                    db().use { c ->
                        c.prepareStatement("""
                            UPDATE managed_devices SET status = ?, decided_at = now()
                            WHERE id = ? AND status = 'PENDING'
                        """.trimIndent()).use { ps ->
                            ps.setString(1, decision); ps.setObject(2, deviceId); ps.executeUpdate()
                        }
                    }
                }
                if (changed == 0) call.respond(HttpStatusCode.Conflict, mapOf("error" to "device_not_pending_or_not_found"))
                else call.respond(mapOf("deviceId" to deviceId.toString(), "status" to decision))
            }
        }
    }.start(wait = true)
}
