package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        SubscribedChannel::class,
        WatchHistoryItem::class,
        WatchLaterItem::class,
        SavedPlaylistItem::class,
        CustomPlaylistEntity::class,
        CustomPlaylistItemEntity::class,
        DownloadedItemEntity::class,
        DownloadedPlaylistEntity::class,
        OfflineCustomPlaylistEntity::class,
        OfflineCustomPlaylistItemEntity::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun subscriptionDao(): SubscriptionDao
    abstract fun libraryDao(): LibraryDao
    abstract fun downloadDao(): DownloadDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE subscribed_channels ADD COLUMN notificationsEnabled INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE subscribed_channels ADD COLUMN lastNotifiedVideoUrl TEXT")
                db.execSQL("ALTER TABLE subscribed_channels ADD COLUMN lastNotifiedShortUrl TEXT")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_history` (
                        `videoUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `views` TEXT NOT NULL,
                        `duration` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `avatarUrl` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `isShort` INTEGER NOT NULL,
                        `isMusic` INTEGER NOT NULL,
                        `watchedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`videoUrl`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `watch_later` (
                        `videoUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `views` TEXT NOT NULL,
                        `duration` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `avatarUrl` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `isShort` INTEGER NOT NULL,
                        `isMusic` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`videoUrl`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_playlists` (
                        `playlistUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `avatarUrl` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `videoCount` INTEGER NOT NULL,
                        `savedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistUrl`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_items` (
                        `downloadId` TEXT NOT NULL,
                        `videoUrl` TEXT NOT NULL,
                        `playlistId` TEXT,
                        `playlistOrderIndex` INTEGER NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `subscriberCount` INTEGER NOT NULL,
                        `viewCount` INTEGER NOT NULL,
                        `likeCount` INTEGER NOT NULL,
                        `duration` TEXT NOT NULL,
                        `uploadDate` TEXT NOT NULL,
                        `uploadTime` TEXT NOT NULL,
                        `description` TEXT NOT NULL,
                        `tagsJson` TEXT NOT NULL,
                        `isShort` INTEGER NOT NULL,
                        `isAudioOnly` INTEGER NOT NULL,
                        `videoQualityLabel` TEXT NOT NULL,
                        `audioQualityLabel` TEXT NOT NULL,
                        `dubbingLabel` TEXT NOT NULL,
                        `videoUri` TEXT,
                        `audioUri` TEXT,
                        `thumbnailUri` TEXT,
                        `avatarUri` TEXT,
                        `commentsJson` TEXT NOT NULL,
                        `subtitlesJson` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `progress` REAL NOT NULL,
                        `bytesDownloaded` INTEGER NOT NULL,
                        `totalBytes` INTEGER NOT NULL,
                        `errorMessage` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`downloadId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `downloaded_playlists` (
                        `playlistUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `thumbnailUri` TEXT,
                        `avatarUri` TEXT,
                        `totalCount` INTEGER NOT NULL,
                        `completedCount` INTEGER NOT NULL,
                        `isAudioOnly` INTEGER NOT NULL,
                        `targetVideoQuality` TEXT NOT NULL,
                        `targetAudioQuality` TEXT NOT NULL,
                        `preferredDubbing` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `progress` REAL NOT NULL,
                        `errorMessage` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistUrl`)
                    )
                    """.trimIndent()
                )
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_playlists` (
                        `playlistId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `custom_playlist_items` (
                        `playlistId` TEXT NOT NULL,
                        `videoUrl` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `author` TEXT NOT NULL,
                        `views` TEXT NOT NULL,
                        `duration` TEXT NOT NULL,
                        `thumbnailUrl` TEXT NOT NULL,
                        `avatarUrl` TEXT NOT NULL,
                        `channelUrl` TEXT NOT NULL,
                        `isShort` INTEGER NOT NULL,
                        `isMusic` INTEGER NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`, `videoUrl`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_custom_playlist_items_playlistId` ON `custom_playlist_items` (`playlistId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `offline_custom_playlists` (
                        `playlistId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `thumbnailUri` TEXT,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `offline_custom_playlist_items` (
                        `playlistId` TEXT NOT NULL,
                        `downloadId` TEXT NOT NULL,
                        `orderIndex` INTEGER NOT NULL,
                        `addedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`playlistId`, `downloadId`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_offline_custom_playlist_items_playlistId` ON `offline_custom_playlist_items` (`playlistId`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_offline_custom_playlist_items_downloadId` ON `offline_custom_playlist_items` (`downloadId`)"
                )
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE `custom_playlists` ADD COLUMN `youtubePlaylistId` TEXT NOT NULL DEFAULT ''"
                )
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "neontube_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
