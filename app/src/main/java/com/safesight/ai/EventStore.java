package com.safesight.ai;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

public class EventStore extends SQLiteOpenHelper {
    private static final String DATABASE_NAME = "safesight_events.db";

    public EventStore(Context context) {
        super(context, DATABASE_NAME, null, 1);
    }

    @Override
    public void onCreate(SQLiteDatabase database) {
        database.execSQL("CREATE TABLE events (id INTEGER PRIMARY KEY AUTOINCREMENT, timestamp INTEGER NOT NULL, risk_level TEXT NOT NULL, risk_score INTEGER NOT NULL, zone TEXT NOT NULL, object_id INTEGER NOT NULL, dwell_seconds INTEGER NOT NULL, direction TEXT NOT NULL, reason TEXT NOT NULL, snapshot_path TEXT)");
    }

    @Override
    public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
    }

    public void add(EventRecord event) {
        SQLiteDatabase database = getWritableDatabase();
        database.execSQL("INSERT INTO events(timestamp,risk_level,risk_score,zone,object_id,dwell_seconds,direction,reason,snapshot_path) VALUES(?,?,?,?,?,?,?,?,?)",
                new Object[]{event.timestamp, event.riskLevel, event.riskScore, event.zone, event.objectId,
                        event.dwellSeconds, event.direction, event.reason, event.snapshotPath});
    }

    public List<String> pruneAndGetRemovedSnapshots() {
        SQLiteDatabase database = getWritableDatabase();
        List<String> paths = new ArrayList<>();
        Cursor cursor = database.rawQuery("SELECT snapshot_path FROM events WHERE id NOT IN (SELECT id FROM events ORDER BY timestamp DESC LIMIT 200)", null);
        while (cursor.moveToNext()) {
            String path = cursor.getString(0);
            if (path != null) paths.add(path);
        }
        cursor.close();
        database.execSQL("DELETE FROM events WHERE id NOT IN (SELECT id FROM events ORDER BY timestamp DESC LIMIT 200)");
        return paths;
    }

    public List<EventRecord> getRecent() {
        List<EventRecord> events = new ArrayList<>();
        Cursor cursor = getReadableDatabase().rawQuery("SELECT timestamp,risk_level,risk_score,zone,object_id,dwell_seconds,direction,reason,snapshot_path FROM events ORDER BY timestamp DESC LIMIT 100", null);
        while (cursor.moveToNext()) {
            events.add(new EventRecord(cursor.getLong(0), cursor.getString(1), cursor.getInt(2), cursor.getString(3),
                    cursor.getInt(4), cursor.getLong(5), cursor.getString(6), cursor.getString(7), cursor.getString(8)));
        }
        cursor.close();
        return events;
    }
}
