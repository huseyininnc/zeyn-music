package com.zeynsoft.music.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "songs")
data class SongEntity(@PrimaryKey val id: String, val title: String, val artist: String, val durationSec: Long, val thumbnail: String?) {
    fun toSong() = Song(id, title, artist, durationSec, thumbnail)
}
fun Song.toEntity() = SongEntity(id, title, artist, durationSec, thumbnail)

@Entity(tableName = "liked")
data class LikedEntity(@PrimaryKey val songId: String, val at: Long)

@Entity(tableName = "history", primaryKeys = ["songId"])
data class HistoryEntity(val songId: String, val at: Long, val plays: Int)

@Entity(tableName = "playlists")
data class PlaylistEntity(@PrimaryKey(autoGenerate = true) val id: Long = 0, val name: String, val createdAt: Long)

@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "songId"])
data class PlaylistSongEntity(val playlistId: Long, val songId: String, val pos: Long)

@Entity(tableName = "searches")
data class SearchEntity(@PrimaryKey val query: String, val at: Long)

@Entity(tableName = "downloads")
data class DownloadEntity(@PrimaryKey val songId: String, val path: String, val at: Long, val done: Boolean)

data class PlaylistWithCount(val id: Long, val name: String, val count: Int, val cover: String?)

@Dao
interface MusicDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun upsert(song: SongEntity)

    @Query("SELECT songId FROM liked") fun likedIds(): Flow<List<String>>
    @Query("SELECT s.* FROM songs s JOIN liked l ON l.songId = s.id ORDER BY l.at DESC") fun liked(): Flow<List<SongEntity>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun like(e: LikedEntity)
    @Query("DELETE FROM liked WHERE songId = :id") suspend fun unlike(id: String)

    @Query("SELECT s.* FROM songs s JOIN history h ON h.songId = s.id ORDER BY h.at DESC LIMIT :limit") fun history(limit: Int): Flow<List<SongEntity>>
    @Query("SELECT s.* FROM songs s JOIN history h ON h.songId = s.id ORDER BY h.plays DESC, h.at DESC LIMIT :limit") suspend fun topPlayed(limit: Int): List<SongEntity>
    @Query("SELECT plays FROM history WHERE songId = :id") suspend fun plays(id: String): Int?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putHistory(e: HistoryEntity)
    @Query("DELETE FROM history") suspend fun clearHistory()

    @Query("""SELECT p.id, p.name, COUNT(ps.songId) AS count,
        (SELECT s.thumbnail FROM playlist_songs x JOIN songs s ON s.id = x.songId WHERE x.playlistId = p.id ORDER BY x.pos LIMIT 1) AS cover
        FROM playlists p LEFT JOIN playlist_songs ps ON ps.playlistId = p.id GROUP BY p.id ORDER BY p.createdAt DESC""")
    fun playlists(): Flow<List<PlaylistWithCount>>
    @Insert suspend fun createPlaylist(p: PlaylistEntity): Long
    @Query("SELECT id FROM playlists WHERE name = :name COLLATE NOCASE LIMIT 1") suspend fun playlistIdByName(name: String): Long?
    @Query("DELETE FROM playlists WHERE id = :id") suspend fun deletePlaylist(id: Long)
    @Query("DELETE FROM playlist_songs WHERE playlistId = :id") suspend fun clearPlaylist(id: Long)
    @Query("SELECT s.* FROM songs s JOIN playlist_songs ps ON ps.songId = s.id WHERE ps.playlistId = :id ORDER BY ps.pos") fun playlistSongs(id: Long): Flow<List<SongEntity>>
    @Query("SELECT COALESCE(MAX(pos), 0) + 1 FROM playlist_songs WHERE playlistId = :id") suspend fun nextPos(id: Long): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun addToPlaylist(e: PlaylistSongEntity)
    @Query("DELETE FROM playlist_songs WHERE playlistId = :pid AND songId = :sid") suspend fun removeFromPlaylist(pid: Long, sid: String)

    @Query("SELECT query FROM searches ORDER BY at DESC LIMIT 20") fun searches(): Flow<List<String>>
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putSearch(e: SearchEntity)
    @Query("DELETE FROM searches") suspend fun clearSearches()

    @Query("SELECT * FROM downloads") fun downloads(): Flow<List<DownloadEntity>>
    @Query("SELECT s.* FROM songs s JOIN downloads d ON d.songId = s.id WHERE d.done = 1 ORDER BY d.at DESC") fun downloadedSongs(): Flow<List<SongEntity>>
    @Query("SELECT * FROM downloads WHERE songId = :id") suspend fun download(id: String): DownloadEntity?
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun putDownload(e: DownloadEntity)
    @Query("DELETE FROM downloads WHERE songId = :id") suspend fun removeDownload(id: String)
}

@Database(entities = [SongEntity::class, LikedEntity::class, HistoryEntity::class, PlaylistEntity::class,
    PlaylistSongEntity::class, SearchEntity::class, DownloadEntity::class], version = 1, exportSchema = false)
abstract class MusicDb : RoomDatabase() {
    abstract fun dao(): MusicDao

    companion object {
        @Volatile private var db: MusicDb? = null
        fun get(c: Context): MusicDb = db ?: synchronized(this) {
            db ?: Room.databaseBuilder(c.applicationContext, MusicDb::class.java, "music.db").build().also { db = it }
        }
    }
}
