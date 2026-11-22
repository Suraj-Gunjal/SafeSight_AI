package com.safesight.ai;

import android.content.Context;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class LocalAlertServer {
    private static final int PORT = 8080;
    private static LocalAlertServer instance;
    private final Context context;
    private final ExecutorService executor = Executors.newFixedThreadPool(3);
    private final Map<String, AlertDevice> devices = Collections.synchronizedMap(new HashMap<>());
    private final List<EventRecord> events = Collections.synchronizedList(new ArrayList<>());
    private final Object frameLock = new Object();
    private final Object motionLock = new Object();
    private volatile boolean running;
    private ServerSocket serverSocket;
    private String accessToken;
    private byte[] latestFrame;
    private MotionAlert pendingMotionAlert;

    private LocalAlertServer(Context context) {
        this.context = context.getApplicationContext();
        accessToken = context.getSharedPreferences("alert_access", Context.MODE_PRIVATE).getString("token", null);
        if (accessToken == null) resetAccess();
    }

    public static synchronized LocalAlertServer getInstance(Context context) {
        if (instance == null) instance = new LocalAlertServer(context);
        return instance;
    }

    public synchronized void start() {
        if (running) return;
        running = true;
        executor.execute(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                while (running) {
                    Socket socket = serverSocket.accept();
                    executor.execute(() -> handle(socket));
                }
            } catch (Exception ignored) {
                running = false;
            }
        });
    }

    public synchronized void stop() {
        running = false;
        try {
            if (serverSocket != null) serverSocket.close();
        } catch (Exception ignored) {
        }
    }

    public synchronized void resetAccess() {
        byte[] bytes = new byte[6];
        new SecureRandom().nextBytes(bytes);
        StringBuilder value = new StringBuilder();
        for (byte item : bytes) value.append(String.format(Locale.US, "%02x", item));
        accessToken = value.toString();
        context.getSharedPreferences("alert_access", Context.MODE_PRIVATE).edit().putString("token", accessToken).apply();
        devices.clear();
    }

    public String getAccessUrl() {
        return "http://" + getLocalIpAddress() + ":" + PORT + "/?token=" + accessToken;
    }

    public String getAccessToken() {
        return accessToken;
    }

    public boolean isRunning() {
        return running;
    }

    public List<AlertDevice> getDevices() {
        List<AlertDevice> result;
        synchronized (devices) {
            result = new ArrayList<>(devices.values());
        }
        result.sort(Comparator.comparingLong(device -> -device.lastSeen));
        return result;
    }

    public void publish(EventRecord event) {
        events.add(event);
        while (events.size() > 30) events.remove(0);
    }

    public void publishFrame(android.graphics.Bitmap bitmap) {
        if (bitmap == null) return;
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        if (!bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, output)) return;
        synchronized (frameLock) {
            latestFrame = output.toByteArray();
            frameLock.notifyAll();
        }
    }

    public synchronized void publishMotionAlert(int score, String zone, String reason) {
        if (pendingMotionAlert == null) {
            pendingMotionAlert = new MotionAlert(System.currentTimeMillis(), score, zone, reason);
        }
    }

    public synchronized void resolveMotionAlert(boolean confirmed) {
        if (pendingMotionAlert == null) return;
        MotionAlert alert = pendingMotionAlert;
        pendingMotionAlert = null;
        if (confirmed) {
            publish(new EventRecord(alert.timestamp, "HIGH", alert.score, alert.zone, -1,
                    0, "MOTION", "Hazard motion confirmed by operator", null));
        }
    }

    private void handle(Socket socket) {
        try (Socket ignored = socket;
             BufferedReader reader = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
             BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8))) {
            String request = reader.readLine();
            if (request == null || !request.startsWith("GET ")) return;
            String path = request.split(" ")[1];
            String header;
            while ((header = reader.readLine()) != null && !header.isEmpty()) {
            }
            String query = path.contains("?") ? path.substring(path.indexOf('?') + 1) : "";
            String endpoint = path.contains("?") ? path.substring(0, path.indexOf('?')) : path;
            Map<String, String> params = parseQuery(query);
            if (!accessToken.equals(params.get("token"))) {
                send(writer, 403, "text/plain", "Access denied");
                return;
            }
            if ("/video".equals(endpoint)) {
                streamVideo(socket.getOutputStream());
            } else if ("/api/motion".equals(endpoint)) {
                send(writer, 200, "application/json", motionJson());
            } else if ("/api/resolve".equals(endpoint)) {
                resolveMotionAlert("confirm".equals(params.get("action")));
                send(writer, 200, "application/json", "{\"ok\":true}");
            } else if ("/api/register".equals(endpoint)) {
                String name = params.get("name");
                if (name == null || name.trim().isEmpty()) name = "Browser device";
                String address = socket.getInetAddress().getHostAddress();
                devices.put(address, new AlertDevice(name.trim(), address, System.currentTimeMillis()));
                send(writer, 200, "application/json", "{\"ok\":true}");
            } else if ("/api/events".equals(endpoint)) {
                send(writer, 200, "application/json", eventsJson());
            } else {
                send(writer, 200, "text/html; charset=utf-8", dashboardHtml());
            }
        } catch (Exception ignored) {
        }
    }

    private void streamVideo(OutputStream output) throws Exception {
        BufferedWriter header = new BufferedWriter(new OutputStreamWriter(output, StandardCharsets.UTF_8));
        header.write("HTTP/1.1 200 OK\r\nContent-Type: multipart/x-mixed-replace; boundary=frame\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n");
        header.flush();
        byte[] previous = null;
        while (running) {
            byte[] frame;
            synchronized (frameLock) {
                while (latestFrame == null && running) frameLock.wait(1000L);
                if (!running) return;
                frame = latestFrame;
                if (frame == previous) {
                    frameLock.wait(200L);
                    continue;
                }
            }
            output.write("--frame\r\nContent-Type: image/jpeg\r\nContent-Length: ".getBytes(StandardCharsets.UTF_8));
            output.write(Integer.toString(frame.length).getBytes(StandardCharsets.UTF_8));
            output.write("\r\n\r\n".getBytes(StandardCharsets.UTF_8));
            output.write(frame);
            output.write("\r\n".getBytes(StandardCharsets.UTF_8));
            output.flush();
            previous = frame;
        }
    }

    private void send(BufferedWriter writer, int status, String type, String body) throws Exception {
        writer.write("HTTP/1.1 " + status + " OK\r\nContent-Type: " + type + "\r\nCache-Control: no-store\r\nContent-Length: "
                + body.getBytes(StandardCharsets.UTF_8).length + "\r\n\r\n" + body);
        writer.flush();
    }

    private Map<String, String> parseQuery(String query) throws Exception {
        Map<String, String> values = new HashMap<>();
        for (String part : query.split("&")) {
            String[] pair = part.split("=", 2);
            if (pair.length == 2) values.put(pair[0], URLDecoder.decode(pair[1], "UTF-8"));
        }
        return values;
    }

    private String eventsJson() {
        StringBuilder output = new StringBuilder("[");
        synchronized (events) {
            for (int index = 0; index < events.size(); index++) {
                EventRecord event = events.get(index);
                if (index > 0) output.append(',');
                output.append("{\"time\":").append(event.timestamp).append(",\"level\":\"").append(escape(event.riskLevel))
                        .append("\",\"score\":").append(event.riskScore).append(",\"zone\":\"").append(escape(event.zone))
                        .append("\",\"id\":").append(event.objectId).append(",\"dwell\":").append(event.dwellSeconds)
                        .append(",\"direction\":\"").append(escape(event.direction)).append("\",\"reason\":\"").append(escape(event.reason)).append("\"}");
            }
        }
        return output.append(']').toString();
    }

    private synchronized String motionJson() {
        if (pendingMotionAlert == null) return "{\"pending\":false}";
        return "{\"pending\":true,\"time\":" + pendingMotionAlert.timestamp
                + ",\"score\":" + pendingMotionAlert.score + ",\"zone\":\""
                + escape(pendingMotionAlert.zone) + "\",\"reason\":\""
                + escape(pendingMotionAlert.reason) + "\"}";
    }

    private String escape(String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }

    private String getLocalIpAddress() {
        try {
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (!address.isLoopbackAddress() && address instanceof Inet4Address && address.isSiteLocalAddress()) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return "PHONE-IP";
    }

    private String dashboardHtml() {
        return "<!doctype html><html><head><meta name=viewport content='width=device-width,initial-scale=1'><title>SafeSight Monitor</title>"
                + "<style>body{margin:0;background:#0d1117;color:#e6edf3;font:16px system-ui,Arial;padding:24px}main{max-width:1100px;margin:auto}header{display:flex;justify-content:space-between;align-items:end;border-bottom:1px solid #30363d;padding-bottom:18px}h1{margin:0;color:#39d98a;font-size:32px}.sub{color:#8b949e}.panel{background:#161b22;border:1px solid #30363d;border-radius:12px;padding:18px;margin-top:20px}.video{display:block;width:100%;max-height:620px;min-height:260px;background:#000;border-radius:8px;object-fit:contain}.toolbar{display:flex;gap:12px;align-items:center;flex-wrap:wrap}.button{border:0;border-radius:7px;padding:11px 16px;font-weight:700;cursor:pointer}.sound{background:#2ea043;color:#fff}.confirm{background:#da3633;color:#fff}.dismiss{background:#30363d;color:#e6edf3}.pending{border:2px solid #f85149;background:#35151a}.pending h2{color:#ff7b72;margin-top:0}.event{border-left:5px solid #ff9800;background:#21262d;border-radius:6px;margin:12px 0;padding:14px}.CRITICAL{border-color:#f85149}.HIGH{border-color:#ff9800}.LOW{border-color:#39d98a}#events:empty:after{content:'No verified alerts yet.';color:#8b949e}</style></head><body><main>"
                + "<header><div><h1>SafeSight Monitor</h1><div class=sub>Local safety camera · " + getLocalIpAddress() + "</div></div><div id=status>Connecting...</div></header>"
                + "<section class=panel><img class=video src=\"/video?token=" + accessToken + "\"><div class=toolbar><button class='button sound' onclick='enableSound()'>Enable audible alerts</button><span class=sub>Live camera stream</span></div></section>"
                + "<section id=pending class='panel pending' style='display:none'><h2>Motion detected in HAZARD zone</h2><p id=motionReason></p><div class=toolbar><button class='button confirm' onclick=resolveMotion('confirm')>Confirm hazard</button><button class='button dismiss' onclick=resolveMotion('dismiss')>Dismiss</button></div></section>"
                + "<section class=panel><h2>Verified events</h2><div id=events></div></section>"
                + "<script>const q=new URLSearchParams(location.search),t=q.get('token');let n=localStorage.safesightName||prompt('Device name for alert access','Laptop');localStorage.safesightName=n||'Browser device';fetch('/api/register?token='+encodeURIComponent(t)+'&name='+encodeURIComponent(localStorage.safesightName));let seen=0,ac;function enableSound(){ac=new(window.AudioContext||window.webkitAudioContext)();ac.resume()}function beep(){if(!ac)return;let o=ac.createOscillator(),g=ac.createGain();o.connect(g);g.connect(ac.destination);o.frequency.value=880;g.gain.setValueAtTime(.15,ac.currentTime);g.gain.exponentialRampToValueAtTime(.001,ac.currentTime+.5);o.start();o.stop(ac.currentTime+.5)}async function resolveMotion(a){await fetch('/api/resolve?token='+encodeURIComponent(t)+'&action='+a);poll()}async function poll(){try{let m=await fetch('/api/motion?token='+encodeURIComponent(t)).then(r=>r.json()),p=document.getElementById('pending');p.style.display=m.pending?'block':'none';if(m.pending)document.getElementById('motionReason').textContent=m.reason+' · score '+m.score+'/100';let e=await fetch('/api/events?token='+encodeURIComponent(t)).then(r=>r.json());document.getElementById('status').textContent='LIVE · '+localStorage.safesightName;document.getElementById('events').innerHTML=e.slice().reverse().map(x=>'<div class=\"event '+x.level+'\"><b>'+x.level+' '+x.score+'/100</b><br>'+x.zone+' · Object '+x.id+' · '+x.dwell+'s<br>'+x.direction+'<br><small>'+x.reason+'</small></div>').join('');if(e.length>seen&&seen)beep();seen=e.length}catch(x){document.getElementById('status').textContent='Phone unavailable'}setTimeout(poll,1000)}poll();</script></main></body></html>";
    }

    private static class MotionAlert {
        final long timestamp;
        final int score;
        final String zone;
        final String reason;

        MotionAlert(long timestamp, int score, String zone, String reason) {
            this.timestamp = timestamp;
            this.score = score;
            this.zone = zone;
            this.reason = reason;
        }
    }
}
