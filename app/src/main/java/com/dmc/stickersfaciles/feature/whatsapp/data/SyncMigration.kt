package com.dmc.stickersfaciles.feature.whatsapp.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS AuthorizedSource (id TEXT NOT NULL, client TEXT NOT NULL, uri TEXT NOT NULL, name TEXT NOT NULL, access TEXT NOT NULL, persisted INTEGER NOT NULL, automatic INTEGER NOT NULL, linked INTEGER NOT NULL, lastComplete INTEGER, lastAttempt INTEGER, checkpoint TEXT, PRIMARY KEY(id))")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_AuthorizedSource_client ON AuthorizedSource(client)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_AuthorizedSource_uri ON AuthorizedSource(uri)")
        db.execSQL("CREATE TABLE IF NOT EXISTS ImportCandidate (id TEXT NOT NULL, sourceId TEXT NOT NULL, documentId TEXT NOT NULL, uri TEXT NOT NULL, name TEXT NOT NULL, mime TEXT, bytes INTEGER, modified INTEGER, hash TEXT, detected INTEGER NOT NULL, verified INTEGER, state TEXT NOT NULL, animated INTEGER NOT NULL, PRIMARY KEY(id), FOREIGN KEY(sourceId) REFERENCES AuthorizedSource(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_ImportCandidate_sourceId_documentId ON ImportCandidate(sourceId, documentId)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ImportCandidate_hash ON ImportCandidate(hash)")
        db.execSQL("CREATE INDEX IF NOT EXISTS index_ImportCandidate_state ON ImportCandidate(state)")
        db.execSQL("CREATE TABLE IF NOT EXISTS DetectedContent (hash TEXT NOT NULL, decision TEXT NOT NULL, notified INTEGER NOT NULL, PRIMARY KEY(hash))")
        db.execSQL("CREATE TABLE IF NOT EXISTS SyncOptions (id INTEGER NOT NULL, intervalMinutes INTEGER NOT NULL, notifications INTEGER NOT NULL, reviewOnOpen INTEGER NOT NULL, PRIMARY KEY(id))")
        db.execSQL("INSERT OR IGNORE INTO SyncOptions VALUES (0,30,0,1)")
    }
}
