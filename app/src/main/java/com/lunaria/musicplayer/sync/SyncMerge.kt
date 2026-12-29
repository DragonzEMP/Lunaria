package com.lunaria.musicplayer.sync

import java.time.Instant

object SyncMerge {

    private fun parseTime(iso: String?): Long {
        if (iso.isNullOrBlank()) return 0L
        return try {
            Instant.parse(iso).toEpochMilli()
        } catch (_: Exception) {
            0L
        }
    }

    fun merge(local: LunariaSyncDocument, remote: LunariaSyncDocument): LunariaSyncDocument {
        val localAt = parseTime(local.updatedAt)
        val remoteAt = parseTime(remote.updatedAt)

        val theme = if (remoteAt > localAt) remote.theme else local.theme
        val eq = if (remoteAt > localAt) remote.eq else local.eq

        val (histFirst, histSecond) = if (remoteAt >= localAt) {
            remote.online.searchHistory to local.online.searchHistory
        } else {
            local.online.searchHistory to remote.online.searchHistory
        }

        val (savedFirst, savedSecond) = if (remoteAt >= localAt) {
            remote.online.savedTracks to local.online.savedTracks
        } else {
            local.online.savedTracks to remote.online.savedTracks
        }

        return local.copy(
            updatedAt = Instant.now().toString(),
            theme = theme,
            eq = eq,
            online = local.online.copy(
                searchHistory = mergeSearchHistory(histFirst, histSecond),
                savedTracks = mergeSaved(savedFirst, savedSecond),
                playlists = mergePlaylists(local.online.playlists, remote.online.playlists),
                recentPlays = mergeRecentPlays(local.online.recentPlays, remote.online.recentPlays),
            ),
            localBookmarks = local.localBookmarks.copy(
                folderRoots = mergeRoots(local.localBookmarks.folderRoots, remote.localBookmarks.folderRoots),
            ),
        )
    }

    private fun mergeSearchHistory(a: List<String>, b: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<String>()
        for (q in a + b) {
            val t = q.trim()
            if (t.isEmpty()) continue
            val key = t.lowercase()
            if (seen.add(key)) out.add(t)
        }
        return out.take(100)
    }

    private fun mergeSaved(a: List<SyncOnlineTrack>, b: List<SyncOnlineTrack>): List<SyncOnlineTrack> {
        val map = linkedMapOf<String, SyncOnlineTrack>()
        (b + a).forEach { map[it.videoId] = it }
        val order = mutableListOf<String>()
        val seen = mutableSetOf<String>()
        (a + b).forEach {
            if (seen.add(it.videoId)) order.add(it.videoId)
        }
        return order.mapNotNull { map[it] }
    }

    private fun mergePlaylists(a: List<SyncPlaylist>, b: List<SyncPlaylist>): List<SyncPlaylist> {
        val byId = linkedMapOf<String, SyncPlaylist>()
        for (p in a + b) {
            val prev = byId[p.id]
            if (prev == null || parseTime(p.updatedAt) >= parseTime(prev.updatedAt)) {
                byId[p.id] = p
            }
        }
        return byId.values.sortedByDescending { parseTime(it.updatedAt) }
    }

    private fun mergeRecentPlays(a: List<SyncRecentPlay>, b: List<SyncRecentPlay>): List<SyncRecentPlay> {
        val map = linkedMapOf<String, SyncRecentPlay>()
        for (item in a + b) {
            if (item.videoId.isBlank()) continue
            val prev = map[item.videoId]
            if (prev == null || parseTime(item.playedAt) >= parseTime(prev.playedAt)) {
                map[item.videoId] = item
            }
        }
        return map.values.sortedByDescending { parseTime(it.playedAt) }.take(20)
    }

    private fun mergeRoots(a: List<String>, b: List<String>): List<String> {
        val seen = mutableSetOf<String>()
        val out = mutableListOf<String>()
        for (p in a + b) {
            val t = p.trim()
            if (t.isNotEmpty() && seen.add(t)) out.add(t)
        }
        return out
    }
}