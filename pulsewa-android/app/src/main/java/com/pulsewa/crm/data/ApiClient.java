package com.pulsewa.crm.data;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class ApiClient {
    private static String authToken = "";

    public static void setAuthToken(String token) {
        authToken = token == null ? "" : token;
    }

    private static final int MAX_RESPONSE_BYTES = 5 * 1024 * 1024;

    private static String request(String method, String fullUrl, String jsonBody) throws Exception {
        URL url = new URL(fullUrl);
        String scheme = url.getProtocol() == null ? "" : url.getProtocol().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            throw new Exception("Unsupported server URL scheme. Use https:// (or http:// on localhost).");
        }
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setInstanceFollowRedirects(false); // Never leak Bearer token on cross-host redirects
        conn.setRequestMethod(method);
        conn.setConnectTimeout(6000);
        conn.setReadTimeout(10000);
        if (!authToken.isEmpty()) {
            conn.setRequestProperty("Authorization", "Bearer " + authToken);
        }
        if (jsonBody != null) {
            conn.setRequestProperty("Content-Type", "application/json");
            conn.setDoOutput(true);
            try (OutputStream os = conn.getOutputStream()) {
                os.write(jsonBody.getBytes(StandardCharsets.UTF_8));
            }
        }
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        StringBuilder sb = new StringBuilder();
        if (stream != null) {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                char[] buf = new char[4096];
                int n;
                int total = 0;
                while ((n = br.read(buf)) != -1) {
                    total += n;
                    if (total > MAX_RESPONSE_BYTES) {
                        throw new Exception("Server response exceeded safe size limit.");
                    }
                    sb.append(buf, 0, n);
                }
            }
        }
        conn.disconnect();
        if (code < 200 || code >= 300) {
            String msg = sb.toString();
            try {
                JSONObject err = new JSONObject(msg);
                msg = err.optString("error", "HTTP " + code);
            } catch (Exception ignored) {}
            throw new Exception(msg.isEmpty() ? "HTTP " + code : msg);
        }
        return sb.toString();
    }

    private static long parseIso(String iso) {
        if (iso == null || iso.isEmpty()) return System.currentTimeMillis();
        String[] patterns = {"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'"};
        for (String p : patterns) {
            try {
                SimpleDateFormat sdf = new SimpleDateFormat(p, Locale.US);
                sdf.setTimeZone(TimeZone.getTimeZone("UTC"));
                Date d = sdf.parse(iso);
                if (d != null) return d.getTime();
            } catch (Exception ignored) {}
        }
        return System.currentTimeMillis();
    }

    public static Models.WaStatus parseWaStatus(JSONObject o) {
        Models.WaStatus s = new Models.WaStatus();
        s.state = o.optString("state", "idle");
        s.qrDataUrl = o.isNull("qrDataUrl") ? null : o.optString("qrDataUrl", null);
        s.lastError = o.isNull("lastError") ? null : o.optString("lastError", null);
        s.syncedChats = o.optInt("syncedChats", 0);
        s.syncedMessages = o.optInt("syncedMessages", 0);
        JSONObject user = o.optJSONObject("user");
        if (user != null) {
            s.userName = user.optString("name", "");
            s.userPhone = user.optString("phone", "");
        }
        return s;
    }

    public static Models.WaStatus getWaStatus(String baseUrl) throws Exception {
        JSONObject o = new JSONObject(request("GET", baseUrl + "/api/wa/status", null));
        return parseWaStatus(o);
    }

    public static Models.WaStatus connectWa(String baseUrl) throws Exception {
        JSONObject o = new JSONObject(request("POST", baseUrl + "/api/wa/connect", "{}"));
        return parseWaStatus(o);
    }

    public static Models.WaStatus disconnectWa(String baseUrl) throws Exception {
        JSONObject o = new JSONObject(request("POST", baseUrl + "/api/wa/disconnect", "{}"));
        return parseWaStatus(o);
    }

    public static Models.WaStatus logoutWa(String baseUrl) throws Exception {
        JSONObject o = new JSONObject(request("POST", baseUrl + "/api/wa/logout", "{}"));
        return parseWaStatus(o);
    }

    public static List<Models.Conversation> fetchConversations(String baseUrl, String mode) throws Exception {
        String raw = request("GET", baseUrl + "/api/conversations?mode=" + URLEncoder.encode(mode, "UTF-8"), null);
        JSONObject root = new JSONObject(raw);
        JSONArray items = root.optJSONArray("items");
        List<Models.Conversation> list = new ArrayList<>();
        if (items == null) return list;
        for (int i = 0; i < items.length(); i++) {
            JSONObject o = items.getJSONObject(i);
            Models.Conversation c = new Models.Conversation();
            c.id = o.optString("id");
            c.name = o.optString("name");
            c.phone = o.optString("phone");
            c.company = o.optString("company");
            c.stage = o.optString("stage", "new");
            c.dealValue = o.optLong("dealValue", 0);
            c.owner = o.optString("owner", "Teacher");
            c.starred = o.optBoolean("starred", false);
            c.unreadCount = o.optInt("unreadCount", 0);
            c.lastMessageText = o.optString("lastMessageText", "");
            c.lastMessageAtMs = parseIso(o.optString("lastMessageAt"));
            c.lastMessageFromMe = o.optBoolean("lastMessageFromMe", false);
            JSONArray ta = o.optJSONArray("tags");
            if (ta != null) for (int j = 0; j < ta.length(); j++) c.tags.add(ta.optString(j));
            list.add(c);
        }
        return list;
    }

    public static Models.Conversation fetchConversationDetail(String baseUrl, String mode, String chatId) throws Exception {
        String encoded = URLEncoder.encode(chatId, "UTF-8");
        String raw = request("GET", baseUrl + "/api/conversations/" + encoded + "?mode=" + mode, null);
        JSONObject o = new JSONObject(raw);
        Models.Conversation c = new Models.Conversation();
        c.id = o.optString("id");
        c.name = o.optString("name");
        c.phone = o.optString("phone");
        c.company = o.optString("company");
        c.stage = o.optString("stage", "new");
        c.dealValue = o.optLong("dealValue", 0);
        c.owner = o.optString("owner", "Teacher");
        c.starred = o.optBoolean("starred", false);
        c.unreadCount = o.optInt("unreadCount", 0);
        c.lastMessageText = o.optString("lastMessageText", "");
        c.lastMessageAtMs = parseIso(o.optString("lastMessageAt"));
        c.lastMessageFromMe = o.optBoolean("lastMessageFromMe", false);
        JSONArray ta = o.optJSONArray("tags");
        if (ta != null) for (int i = 0; i < ta.length(); i++) c.tags.add(ta.optString(i));
        JSONArray ma = o.optJSONArray("messages");
        if (ma != null) {
            for (int i = 0; i < ma.length(); i++) {
                JSONObject mo = ma.getJSONObject(i);
                c.messages.add(new Models.Message(mo.optString("id"), mo.optBoolean("fromMe"),
                        mo.optString("text"), parseIso(mo.optString("timestamp")), mo.optString("status", "sent")));
            }
        }
        JSONArray na = o.optJSONArray("notes");
        if (na != null) {
            for (int i = 0; i < na.length(); i++) {
                JSONObject no = na.getJSONObject(i);
                c.notes.add(new Models.Note(no.optString("id"), no.optString("text"),
                        no.optString("author", "Team"), parseIso(no.optString("createdAt"))));
            }
        }
        return c;
    }

    public static void sendLiveMessage(String baseUrl, String mode, String chatId, String text) throws Exception {
        String encoded = URLEncoder.encode(chatId, "UTF-8");
        JSONObject body = new JSONObject();
        body.put("mode", mode);
        body.put("text", text);
        request("POST", baseUrl + "/api/conversations/" + encoded + "/messages", body.toString());
    }

    public static void patchConversation(String baseUrl, String mode, Models.Conversation c) throws Exception {
        String encoded = URLEncoder.encode(c.id, "UTF-8");
        JSONObject body = new JSONObject();
        body.put("mode", mode);
        body.put("stage", c.stage);
        body.put("dealValue", c.dealValue);
        body.put("starred", c.starred);
        body.put("tags", new JSONArray(c.tags));
        request("PATCH", baseUrl + "/api/conversations/" + encoded, body.toString());
    }

    public static void addLiveNote(String baseUrl, String mode, String chatId, String text) throws Exception {
        String encoded = URLEncoder.encode(chatId, "UTF-8");
        JSONObject body = new JSONObject();
        body.put("mode", mode);
        body.put("text", text);
        request("POST", baseUrl + "/api/conversations/" + encoded + "/notes", body.toString());
    }

    public static class AutoReplyPayload {
        public boolean enabled;
        public List<Models.AutoReplyRule> items = new ArrayList<>();
    }

    public static AutoReplyPayload fetchAutoReplies(String baseUrl) throws Exception {
        JSONObject root = new JSONObject(request("GET", baseUrl + "/api/auto-replies", null));
        AutoReplyPayload out = new AutoReplyPayload();
        out.enabled = root.optBoolean("enabled", true);
        JSONArray arr = root.optJSONArray("items");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                out.items.add(new Models.AutoReplyRule(
                        o.optString("id"),
                        o.optString("name", "Custom Reply"),
                        o.optString("matchType", "contains"),
                        o.optString("keyword", ""),
                        o.optString("reply", ""),
                        o.optBoolean("enabled", true),
                        o.optBoolean("skipGroups", true),
                        o.optInt("cooldownMin", 15),
                        o.optInt("hitCount", 0)
                ));
            }
        }
        return out;
    }

    public static void setAutoReplyEnabled(String baseUrl, boolean enabled) throws Exception {
        JSONObject body = new JSONObject();
        body.put("autoReplyEnabled", enabled);
        request("PATCH", baseUrl + "/api/settings", body.toString());
    }

    public static void saveAutoReply(String baseUrl, Models.AutoReplyRule rule) throws Exception {
        JSONObject body = new JSONObject();
        if (rule.id != null && !rule.id.isEmpty()) body.put("id", rule.id);
        body.put("name", rule.name);
        body.put("matchType", rule.matchType);
        body.put("keyword", rule.keyword);
        body.put("reply", rule.reply);
        body.put("enabled", rule.enabled);
        body.put("skipGroups", rule.skipGroups);
        body.put("cooldownMin", rule.cooldownMin);
        request("POST", baseUrl + "/api/auto-replies", body.toString());
    }

    public static void toggleAutoReply(String baseUrl, String id, boolean enabled) throws Exception {
        JSONObject body = new JSONObject();
        body.put("enabled", enabled);
        request("PATCH", baseUrl + "/api/auto-replies/" + URLEncoder.encode(id, "UTF-8"), body.toString());
    }

    public static void deleteAutoReply(String baseUrl, String id) throws Exception {
        request("DELETE", baseUrl + "/api/auto-replies/" + URLEncoder.encode(id, "UTF-8"), null);
    }

    public static String serverLogin(String baseUrl, String username, String password, boolean devPortal) throws Exception {
        JSONObject body = new JSONObject();
        body.put("username", username);
        body.put("password", password);
        String endpoint = devPortal ? "/api/auth/dev-login" : "/api/auth/login";
        JSONObject res = new JSONObject(request("POST", baseUrl + endpoint, body.toString()));
        String token = res.optString("token", "");
        setAuthToken(token);
        return token;
    }
}
