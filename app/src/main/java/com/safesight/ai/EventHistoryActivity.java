package com.safesight.ai;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class EventHistoryActivity extends AppCompatActivity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_event_history);
        List<EventRecord> events = new EventStore(this).getRecent();
        TextView empty = findViewById(R.id.emptyHistoryText);
        ListView list = findViewById(R.id.eventHistoryList);
        if (events.isEmpty()) {
            empty.setText("No verified events recorded yet.");
            return;
        }
        List<String> rows = new ArrayList<>();
        SimpleDateFormat format = new SimpleDateFormat("dd MMM HH:mm:ss", Locale.getDefault());
        for (EventRecord event : events) {
            String snapshot = event.snapshotPath == null ? "" : "  Snapshot saved";
            rows.add(format.format(new Date(event.timestamp)) + "\n" + event.riskLevel + " " + event.riskScore
                    + " | " + event.zone + " | Object " + event.objectId + " | " + event.dwellSeconds + "s\n"
                    + event.direction + " | " + event.reason + snapshot);
        }
        list.setAdapter(new ArrayAdapter<>(this, R.layout.item_event, R.id.eventText, rows));
    }
}
