// Copyright (c) 2026 Shahid Ansari. All rights reserved.
// Proprietary software. Copying, modification, rebuilding or redistribution
// is not permitted without written permission. See LICENSE.
package com.whiplash.music.data.local
// Developed by Shahid Ansari — github.com/shahidthisside (-SA)

import android.content.Context
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.whiplash.music.data.local.dao.AlbumDao
import com.whiplash.music.data.local.dao.ArtistDao
import com.whiplash.music.data.local.dao.DownloadDao
import com.whiplash.music.data.local.dao.FavoriteDao
import com.whiplash.music.data.local.dao.HistoryDao
import com.whiplash.music.data.local.dao.LocalAlbumDao
import com.whiplash.music.data.local.dao.LocalArtistDao
import com.whiplash.music.data.local.dao.LocalSongDao
import com.whiplash.music.data.local.dao.PinnedDao
import com.whiplash.music.data.local.dao.PlaylistDao
import com.whiplash.music.data.local.dao.ProviderHealthDao
import com.whiplash.music.data.local.dao.SearchCacheDao
import com.whiplash.music.data.local.dao.SearchHistoryDao
import com.whiplash.music.data.local.dao.SongDao
import com.whiplash.music.data.local.dao.ReplayTallyDao
import com.whiplash.music.data.local.entity.AlbumEntity
import com.whiplash.music.data.local.entity.ArtistEntity
import com.whiplash.music.data.local.entity.DownloadEntity
import com.whiplash.music.data.local.entity.FavoriteEntity
import com.whiplash.music.data.local.entity.HistoryEntity
import com.whiplash.music.data.local.entity.LocalAlbumEntity
import com.whiplash.music.data.local.entity.LocalArtistEntity
import com.whiplash.music.data.local.entity.LocalSongEntity
import com.whiplash.music.data.local.entity.PinnedEntity
import com.whiplash.music.data.local.entity.PlaylistEntity
import com.whiplash.music.data.local.entity.PlaylistTrackEntity
import com.whiplash.music.data.local.entity.ProviderHealthEntity
import com.whiplash.music.data.local.entity.SearchCacheEntity
import com.whiplash.music.data.local.entity.SearchHistoryEntity
import com.whiplash.music.data.local.entity.SongEntity
import com.whiplash.music.data.local.entity.ReplayTallyEntity

/**
 * Real Room migrations for [WhiplashDatabase], v1 through v4 — added as
 * part of a UAT audit finding: [androidx.room.RoomDatabase.Builder.fallbackToDestructiveMigration]
 * was previously used unconditionally, silently wiping every user's
 * playlists/favorites/history/downloads/settings on the next version
 * bump with no warning. That was defensible while the app had no real
 * users yet, but the project's own README now advertises a signed
 * release APK on a public Releases page — real installs exist, so a
 * destructive fallback is a real data-loss risk going forward.
 *
 * Each migration below was derived directly from Room's own exported
 * schema JSON files (app/schemas/.../{1,2,3,4}.json, already present
 * in this repo from `exportSchema = true`), not guessed: diffing every
 * version's `createSql` confirmed each version bump ONLY ever added one
 * new table (v1->v2: pinned_speed_dial, v2->v3: search_history,
 * v3->v4: downloads) — every pre-existing table's own CREATE TABLE SQL
 * is byte-identical across all 4 versions, so no column was ever added,
 * renamed, or removed on an existing table. Each migration's SQL below
 * is the literal `createSql` Room generated for that table at the
 * version it was introduced (with the `${TABLE_NAME}` placeholder
 * resolved to the real name), so this is provably correct against the
 * schema Room itself already recorded, not a hand-written guess.
 */
private val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `pinned_speed_dial` (`trackId` TEXT NOT NULL, `source` TEXT NOT NULL, `pinnedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`trackId`, `source`))"
        )
    }
}

private val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `search_history` (`query` TEXT NOT NULL, `searchedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`query`))"
        )
    }
}

private val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `downloads` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `album` TEXT, `artworkPath` TEXT, `durationMs` INTEGER NOT NULL, `filePath` TEXT NOT NULL, `fileSizeBytes` INTEGER NOT NULL, `status` TEXT NOT NULL, `downloadedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`id`))"
        )
    }
}

/**
 * v5 (4.4): pinned playlists. A single nullable column — every existing
 * playlist keeps all of its data and simply starts unpinned.
 */
internal val MIGRATION_4_5 = object : androidx.room.migration.Migration(4, 5) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `playlists` ADD COLUMN `pinnedAtEpochMs` INTEGER")
    }
}

/**
 * v6 (4.7): the Monthly Replay tally. Creates the table, then seeds it from
 * the plays still in `history` (the most recent 200) so the current month's
 * Replay isn't empty on day one. Those older plays never recorded how long
 * they actually played, so each is counted as one full play of the song;
 * everything from now on records real listened time.
 */
internal val MIGRATION_5_6 = object : androidx.room.migration.Migration(5, 6) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `replay_tally` (`monthKey` TEXT NOT NULL, `trackId` TEXT NOT NULL, `source` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artworkUrl` TEXT, `durationMs` INTEGER NOT NULL, `plays` INTEGER NOT NULL, `listenedMs` INTEGER NOT NULL, `lastPlayedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`monthKey`, `trackId`))"
        )
        db.execSQL(
            """
            INSERT OR IGNORE INTO replay_tally
                (monthKey, trackId, source, title, artist, artworkUrl, durationMs, plays, listenedMs, lastPlayedAtEpochMs)
            SELECT strftime('%Y-%m', h.playedAtEpochMs / 1000, 'unixepoch', 'localtime'),
                   h.trackId,
                   CASE WHEN s.id IS NOT NULL THEN 'YOUTUBE' ELSE 'DOWNLOAD' END,
                   COALESCE(s.title, d.title), COALESCE(s.artist, d.artist),
                   COALESCE(s.artworkUrl, d.artworkPath), COALESCE(s.durationMs, d.durationMs),
                   COUNT(*), COUNT(*) * COALESCE(s.durationMs, d.durationMs), MAX(h.playedAtEpochMs)
            FROM history h
            LEFT JOIN songs s ON s.id = h.trackId
            LEFT JOIN downloads d ON d.id = h.trackId
            WHERE h.source IN ('YOUTUBE', 'DOWNLOAD') AND (s.id IS NOT NULL OR d.id IS NOT NULL)
            GROUP BY 1, h.trackId
            """.trimIndent()
        )
    }
}

/** 7: play_events, the skip/completion log the radio learns from. */
internal val MIGRATION_6_7 = object : androidx.room.migration.Migration(6, 7) {
    override fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `play_events` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `trackId` TEXT NOT NULL, `source` TEXT NOT NULL, `title` TEXT NOT NULL, `artist` TEXT NOT NULL, `artistKey` TEXT NOT NULL, `language` TEXT, `origin` TEXT NOT NULL, `radioSeedId` TEXT, `startedAtEpochMs` INTEGER NOT NULL, `playedMs` INTEGER NOT NULL, `durationMs` INTEGER NOT NULL, `endReason` TEXT NOT NULL, `skipped` INTEGER NOT NULL, `completed` INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_events_trackId` ON `play_events` (`trackId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_events_artistKey` ON `play_events` (`artistKey`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_play_events_startedAtEpochMs` ON `play_events` (`startedAtEpochMs`)")
    }
}

/** The schema version; also used to check a backup can be restored. */
const val WHIPLASH_DB_VERSION = 7

/**
 * Whiplash's local-first Room database (section 35, section 63).
 *
 * Holds device-local library data, cached online metadata, playlists,
 * favorites, history, search cache, and provider health — never
 * credentials, cookies, tokens, or stream URLs (section 35/36).
 */
@Database(
    entities = [
        SongEntity::class,
        AlbumEntity::class,
        ArtistEntity::class,
        PlaylistEntity::class,
        PlaylistTrackEntity::class,
        HistoryEntity::class,
        FavoriteEntity::class,
        SearchCacheEntity::class,
        SearchHistoryEntity::class,
        LocalSongEntity::class,
        LocalAlbumEntity::class,
        LocalArtistEntity::class,
        ProviderHealthEntity::class,
        PinnedEntity::class,
        DownloadEntity::class,
        ReplayTallyEntity::class,
        com.whiplash.music.data.local.entity.PlayEventEntity::class,
    ],
    version = WHIPLASH_DB_VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class WhiplashDatabase : RoomDatabase() {

    abstract fun songDao(): SongDao
    abstract fun albumDao(): AlbumDao
    abstract fun artistDao(): ArtistDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun historyDao(): HistoryDao
    abstract fun favoriteDao(): FavoriteDao
    abstract fun searchCacheDao(): SearchCacheDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun localSongDao(): LocalSongDao
    abstract fun localAlbumDao(): LocalAlbumDao
    abstract fun localArtistDao(): LocalArtistDao
    abstract fun providerHealthDao(): ProviderHealthDao
    abstract fun pinnedDao(): PinnedDao
    abstract fun downloadDao(): DownloadDao
    abstract fun replayTallyDao(): ReplayTallyDao
    abstract fun playEventDao(): com.whiplash.music.data.local.dao.PlayEventDao

    companion object {
        private const val DATABASE_NAME = "whiplash.db"

        @Volatile
        private var instance: WhiplashDatabase? = null

        /**
         * Before a schema change, copies the database aside
         * (`whiplash.db.before-v<N>`, the last one only). If an upgrade ever
         * lacks a migration, Room's destructive fallback below would empty the
         * library; this copy is what makes that recoverable.
         */
        private fun keepCopyBeforeUpgrade(context: Context) = runCatching {
            val db = context.getDatabasePath(DATABASE_NAME)
            if (!db.exists()) return@runCatching
            val version = android.database.sqlite.SQLiteDatabase.openDatabase(
                db.path, null, android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
            ).use { it.version }
            if (version == WHIPLASH_DB_VERSION || version <= 0) return@runCatching
            val dir = db.parentFile ?: return@runCatching
            val prefix = "$DATABASE_NAME.before-v$version"
            // Copied under a temporary name first, so a failed copy never
            // leaves no copy at all.
            val staged = listOf("", "-wal", "-shm").mapNotNull { suffix ->
                val from = java.io.File(db.path + suffix)
                if (!from.exists()) return@mapNotNull null
                val tmp = java.io.File(dir, "$prefix$suffix.tmp")
                from.copyTo(tmp, overwrite = true)
                tmp to java.io.File(dir, prefix + suffix)
            }
            dir.listFiles { f -> f.name.startsWith("$DATABASE_NAME.before-v") && !f.name.endsWith(".tmp") }
                ?.forEach { it.delete() }
            staged.forEach { (tmp, final) -> tmp.renameTo(final) }
        }

        fun getInstance(context: Context): WhiplashDatabase =
            instance ?: synchronized(this) {
                instance ?: run {
                    keepCopyBeforeUpgrade(context.applicationContext)
                    androidx.room.Room.databaseBuilder(
                    context.applicationContext,
                    WhiplashDatabase::class.java,
                    DATABASE_NAME,
                )
                    // Real migrations now cover every version bump this
                    // database has ever had (see MIGRATION_1_2/2_3/3_4's
                    // own doc above for how these were derived directly
                    // from Room's exported schema JSON, not guessed).
                    // fallbackToDestructiveMigration() is kept ONLY as a
                    // safety net for a version jump with no matching
                    // Migration object (which would otherwise crash the
                    // app outright on open) — every version this app has
                    // actually shipped is now migrated losslessly, so
                    // this fallback is expected to never actually fire
                    // for a real user's upgrade. It remains a real
                    // data-loss risk if it ever does — the honest fix
                    // going forward is to keep adding a new Migration_
                    // object here every time the schema changes again,
                    // never relying on this fallback for a real release.
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                    .fallbackToDestructiveMigration()
                    .build().also { instance = it } }
            }
    }
}
