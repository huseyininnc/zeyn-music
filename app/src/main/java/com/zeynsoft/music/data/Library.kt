package com.zeynsoft.music.data

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Library: likes, history, playlists, searches, downloads (Room). */
object Library {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var dao: MusicDao

    lateinit var likedIds: StateFlow<Set<String>>; private set
    lateinit var downloadedIds: StateFlow<Set<String>>; private set

    fun init(c: Context) {
        if (::dao.isInitialized) return
        dao = MusicDb.get(c).dao()
        appCtx = c.applicationContext
        likedIds = dao.likedIds().map { it.toSet() }.stateIn(scope, SharingStarted.Eagerly, emptySet())
        downloadedIds = dao.downloads().map { l -> l.filter { it.done }.map { it.songId }.toSet() }.stateIn(scope, SharingStarted.Eagerly, emptySet())
    }

    // Flows are created once and shared, so Compose does not get a new Flow and resubscribe on every recomposition.
    private fun <T> Flow<T>.shared(initial: T) = stateIn(scope, SharingStarted.WhileSubscribed(5_000), initial)
    val liked: StateFlow<List<Song>> by lazy { dao.liked().map { l -> l.map { it.toSong() } }.shared(emptyList()) }
    private val historyFlows = java.util.concurrent.ConcurrentHashMap<Int, StateFlow<List<Song>>>()
    fun history(limit: Int = 50): StateFlow<List<Song>> = historyFlows.getOrPut(limit) { dao.history(limit).map { l -> l.map { it.toSong() } }.shared(emptyList()) }
    suspend fun topPlayed(limit: Int = 20): List<Song> = dao.topPlayed(limit).map { it.toSong() }
    val playlists: StateFlow<List<PlaylistWithCount>> by lazy { dao.playlists().shared(emptyList()) }
    private val playlistFlows = java.util.concurrent.ConcurrentHashMap<Long, StateFlow<List<Song>>>()
    fun playlistSongs(id: Long): StateFlow<List<Song>> = playlistFlows.getOrPut(id) { dao.playlistSongs(id).map { l -> l.map { it.toSong() } }.shared(emptyList()) }
    val searches: StateFlow<List<String>> by lazy { dao.searches().shared(emptyList()) }
    val downloaded: StateFlow<List<Song>> by lazy { dao.downloadedSongs().map { l -> l.map { it.toSong() } }.shared(emptyList()) }
    internal val daoRef get() = dao

    fun toggleLike(song: Song) = scope.launch {
        if (song.id in likedIds.value) dao.unlike(song.id)
        else { dao.upsert(song.toEntity()); dao.like(LikedEntity(song.id, System.currentTimeMillis())) }
    }

    fun recordPlay(song: Song) = scope.launch {
        if (song.title.isBlank()) return@launch
        dao.upsert(song.toEntity())
        dao.putHistory(HistoryEntity(song.id, System.currentTimeMillis(), (dao.plays(song.id) ?: 0) + 1))
    }
    fun clearHistory() = scope.launch { dao.clearHistory() }

    fun createPlaylist(name: String, first: Song? = null) = scope.launch {
        val id = dao.createPlaylist(PlaylistEntity(name = name, createdAt = System.currentTimeMillis()))
        first?.let { addToPlaylistNow(id, it) }
    }
    fun deletePlaylist(id: Long) = scope.launch { dao.clearPlaylist(id); dao.deletePlaylist(id) }
    fun addToPlaylist(id: Long, song: Song) = scope.launch { addToPlaylistNow(id, song) }
    private suspend fun addToPlaylistNow(id: Long, song: Song) {
        dao.upsert(song.toEntity())
        dao.addToPlaylist(PlaylistSongEntity(id, song.id, dao.nextPos(id)))
    }
    fun removeFromPlaylist(id: Long, song: Song) = scope.launch { dao.removeFromPlaylist(id, song.id) }

    /**
     * Ada gore listeyi bulur (yoksa olusturur), sarkilari ekler; download=true ise cevrimdisi icin indirir.
     * Ornek: buildPlaylist("GYM", listOf(song1, song2), true) -> liste id'si
     */
    suspend fun buildPlaylist(name: String, songs: List<Song>, download: Boolean): Long {
        val id = dao.playlistIdByName(name) ?: dao.createPlaylist(PlaylistEntity(name = name, createdAt = System.currentTimeMillis()))
        songs.forEach { addToPlaylistNow(id, it) }
        if (download) songs.filter { it.id !in downloadedIds.value }.forEach { Downloads.enqueue(appCtx, it) }
        return id
    }

    /** Ada gore listenin sarkilari (yoksa bos). */
    suspend fun playlistByName(name: String): List<Song> =
        dao.playlistIdByName(name)?.let { id -> dao.playlistSongs(id).first().map { it.toSong() } } ?: emptyList()

    private lateinit var appCtx: Context
    fun toggleDownload(song: Song) = scope.launch {
        if (song.id in downloadedIds.value) Downloads.remove(appCtx, song.id) else Downloads.enqueue(appCtx, song)
    }

    fun addSearch(q: String) = scope.launch { if (q.isNotBlank()) dao.putSearch(SearchEntity(q.trim(), System.currentTimeMillis())) }
    fun clearSearches() = scope.launch { dao.clearSearches() }
}
