package com.omni.animation.util

import com.omni.animation.config.UpdateCheckerConfig
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.logging.Logger

enum class UpdateState {
    DISABLED,
    CHECKING,
    UP_TO_DATE,
    UPDATE_AVAILABLE,
    FAILED,
}

data class UpdateSnapshot(
    val state: UpdateState,
    val currentVersion: String,
    val latestVersion: String? = null,
    val source: String = "Modrinth",
)

/**
 * Asynchronous Modrinth and SpigotMC version checker.
 * All HTTP traffic executes off the server thread via CompletableFuture + HttpClient.
 */
class UpdateChecker(
    private val currentVersion: String,
    private val logger: Logger,
) {
    @Volatile
    var snapshot: UpdateSnapshot = UpdateSnapshot(UpdateState.DISABLED, currentVersion)
        private set

    private val versionNumberRegex = Regex("\"version_number\"\\s*:\\s*\"([^\"]+)\"")

    fun checkAsync(config: UpdateCheckerConfig) {
        if (!config.enabled) {
            snapshot = UpdateSnapshot(UpdateState.DISABLED, currentVersion)
            return
        }
        snapshot = UpdateSnapshot(UpdateState.CHECKING, currentVersion)
        CompletableFuture.runAsync {
            val client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build()

            val modrinthLatest = fetchModrinthLatest(client, config.modrinthSlug)
            if (modrinthLatest != null) {
                applyResult(modrinthLatest, "Modrinth")
                return@runAsync
            }

            val spigotLatest = fetchSpigotLatest(client, config.spigotResourceId)
            if (spigotLatest != null) {
                applyResult(spigotLatest, "SpigotMC")
                return@runAsync
            }

            snapshot = UpdateSnapshot(UpdateState.FAILED, currentVersion)
        }
    }

    private fun applyResult(latest: String, source: String) {
        val state = if (isNewer(latest, currentVersion)) UpdateState.UPDATE_AVAILABLE else UpdateState.UP_TO_DATE
        snapshot = UpdateSnapshot(state, currentVersion, latest, source)
        if (state == UpdateState.UPDATE_AVAILABLE) {
            logger.info("A newer OmniAnimation version is available on $source: $latest (running $currentVersion).")
        }
    }

    private fun fetchModrinthLatest(client: HttpClient, slug: String): String? {
        if (slug.isBlank()) return null
        return runCatching {
            val req = HttpRequest.newBuilder()
                .uri(URI.create("https://api.modrinth.com/v2/project/$slug/version"))
                .timeout(Duration.ofSeconds(5))
                .header("User-Agent", "OmniSMP/OmniAnimation/$currentVersion")
                .GET()
                .build()
            val res = client.send(req, HttpResponse.BodyHandlers.ofString())
            if (res.statusCode() !in 200..299) return null
            versionNumberRegex.find(res.body())?.groupValues?.getOrNull(1)?.trim()
        }.getOrNull()
    }

    private fun fetchSpigotLatest(client: HttpClient, resourceId: String): String? {
        if (resourceId.isBlank()) return null
        return runCatching {
            val req = HttpRequest.newBuilder()
                .uri(URI.create("https://api.spigotmc.org/legacy/update.php?resource=$resourceId"))
                .timeout(Duration.ofSeconds(5))
                .header("User-Agent", "OmniSMP/OmniAnimation/$currentVersion")
                .GET()
                .build()
            val res = client.send(req, HttpResponse.BodyHandlers.ofString())
            if (res.statusCode() !in 200..299) return null
            res.body().trim().takeIf { it.isNotBlank() && it.length <= 32 }
        }.getOrNull()
    }

    fun statusLine(): String = when (snapshot.state) {
        UpdateState.DISABLED -> "&7Update check: &8Disabled"
        UpdateState.CHECKING -> "&7Update check: &eChecking..."
        UpdateState.UP_TO_DATE -> "&7Update check: &aUp to date &7(${snapshot.source}: ${snapshot.latestVersion})"
        UpdateState.UPDATE_AVAILABLE -> "&7Update check: &6Update available! &e${snapshot.latestVersion} &7(${snapshot.source})"
        UpdateState.FAILED -> "&7Update check: &7Unavailable (offline or unpublished slug)"
    }

    companion object {
        fun isNewer(remote: String, local: String): Boolean {
            val r = parseParts(remote)
            val l = parseParts(local)
            val max = maxOf(r.size, l.size)
            for (i in 0 until max) {
                val rv = r.getOrElse(i) { 0 }
                val lv = l.getOrElse(i) { 0 }
                if (rv != lv) return rv > lv
            }
            return false
        }

        private fun parseParts(v: String): List<Int> =
            v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
    }
}
