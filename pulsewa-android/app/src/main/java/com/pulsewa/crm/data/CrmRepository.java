package com.pulsewa.crm.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class CrmRepository {
    private static final String PREFS = "pulsewa_crm_prefs";
    private static final String KEY_CHATS = "demo_chats_v2";
    private static final String KEY_TEMPLATES = "templates_v2";
    private static final String KEY_AUTO_REPLIES = "auto_replies_v2";
    private static final String KEY_AR_ENABLED = "auto_reply_enabled";
    private static final String KEY_SERVER_URL = "server_url";
    private static final String KEY_MODE = "workspace_mode"; // demo | live
    private static final String KEY_SHARE_LINK = "default_share_link";

    private final SharedPreferences prefs;
    private final List<Models.Conversation> demoChats = new ArrayList<>();
    private final List<Models.Conversation> liveChats = new ArrayList<>();
    private final List<Models.Template> templates = new ArrayList<>();
    private final List<Models.AutoReplyRule> autoReplies = new ArrayList<>();

    public CrmRepository(Context context) {
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        loadDemo();
        loadTemplates();
        loadAutoReplies();
    }

    public String getServerUrl() {
        return prefs.getString(KEY_SERVER_URL, "http://10.0.2.2:3030");
    }

    public void setServerUrl(String url) {
        String clean = url == null ? "" : url.trim();
        while (clean.endsWith("/")) clean = clean.substring(0, clean.length() - 1);
        prefs.edit().putString(KEY_SERVER_URL, clean).apply();
    }

    public String getMode() {
        return prefs.getString(KEY_MODE, "demo");
    }

    public boolean isLiveMode() {
        return "live".equals(getMode());
    }

    public void setMode(String mode) {
        prefs.edit().putString(KEY_MODE, "live".equals(mode) ? "live" : "demo").apply();
    }

    public String getDefaultShareLink() {
        return prefs.getString(KEY_SHARE_LINK, "");
    }

    public void setDefaultShareLink(String link) {
        prefs.edit().putString(KEY_SHARE_LINK, link == null ? "" : link.trim()).apply();
    }

    public List<Models.Conversation> getActiveChats() {
        return isLiveMode() ? liveChats : demoChats;
    }

    public void replaceLiveChats(List<Models.Conversation> incoming) {
        liveChats.clear();
        liveChats.addAll(incoming);
        sortChats(liveChats);
    }

    public Models.Conversation findChat(String id) {
        for (Models.Conversation c : getActiveChats()) {
            if (c.id.equals(id)) return c;
        }
        return null;
    }

    public List<Models.Conversation> filterChats(String query, String bucket) {
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        List<Models.Conversation> out = new ArrayList<>();
        for (Models.Conversation c : getActiveChats()) {
            if ("unread".equals(bucket) && c.unreadCount <= 0) continue;
            if ("needs_reply".equals(bucket) && (c.lastMessageFromMe || c.messages.isEmpty())) continue;
            if ("starred".equals(bucket) && !c.starred) continue;
            if (!q.isEmpty()) {
                boolean match = c.name.toLowerCase(Locale.ROOT).contains(q)
                        || c.phone.toLowerCase(Locale.ROOT).contains(q)
                        || (c.company != null && c.company.toLowerCase(Locale.ROOT).contains(q))
                        || (c.lastMessageText != null && c.lastMessageText.toLowerCase(Locale.ROOT).contains(q));
                if (!match) continue;
            }
            out.add(c);
        }
        sortChats(out);
        return out;
    }

    public void sortChats(List<Models.Conversation> list) {
        list.sort(Comparator.comparingLong((Models.Conversation c) -> c.lastMessageAtMs).reversed());
    }

    public Models.Conversation addDemoContact(String name, String phone, String company, String stage, long value) {
        String digits = phone.replaceAll("\\D", "");
        if (digits.length() == 10) digits = "91" + digits;
        String id = digits + "@s.whatsapp.net";
        Models.Conversation existing = findChat(id);
        if (existing != null) return existing;

        Models.Conversation c = new Models.Conversation();
        c.id = id;
        c.name = name.trim();
        c.phone = digits.startsWith("91") && digits.length() == 12
                ? "+91 " + digits.substring(2, 7) + " " + digits.substring(7)
                : "+" + digits;
        c.company = company == null ? "" : company.trim();
        c.stage = stage == null || stage.isEmpty() ? "new" : stage;
        c.dealValue = value;
        c.owner = "Teacher";
        c.lastMessageText = "Contact added";
        c.lastMessageAtMs = System.currentTimeMillis();
        c.lastMessageFromMe = true;
        c.tags.add("Hot Lead");
        demoChats.add(0, c);
        saveDemo();
        return c;
    }

    public void addLocalMessage(String chatId, String text, boolean fromMe) {
        Models.Conversation c = findChat(chatId);
        if (c == null) return;
        long now = System.currentTimeMillis();
        Models.Message m = new Models.Message("m_" + UUID.randomUUID().toString().substring(0, 8), fromMe, text, now, fromMe ? "delivered" : "received");
        c.messages.add(m);
        c.lastMessageText = text;
        c.lastMessageAtMs = now;
        c.lastMessageFromMe = fromMe;
        if (fromMe) c.unreadCount = 0;
        sortChats(getActiveChats());
        if (!isLiveMode()) saveDemo();
    }

    public void updateConversationMeta(String chatId, String stage, long dealValue, boolean starred, List<String> tags) {
        Models.Conversation c = findChat(chatId);
        if (c == null) return;
        c.stage = stage;
        c.dealValue = dealValue;
        c.starred = starred;
        c.tags = new ArrayList<>(tags);
        if (!isLiveMode()) saveDemo();
    }

    public void markRead(String chatId) {
        Models.Conversation c = findChat(chatId);
        if (c == null || c.unreadCount == 0) return;
        c.unreadCount = 0;
        if (!isLiveMode()) saveDemo();
    }

    public void addNote(String chatId, String text) {
        Models.Conversation c = findChat(chatId);
        if (c == null) return;
        c.notes.add(0, new Models.Note("n_" + UUID.randomUUID().toString().substring(0, 8), text.trim(), "Teacher", System.currentTimeMillis()));
        if (!isLiveMode()) saveDemo();
    }

    public List<Models.Template> getTemplates() {
        return templates;
    }

    public void addTemplate(String name, String category, String body) {
        templates.add(0, new Models.Template("tpl_" + UUID.randomUUID().toString().substring(0, 8), name.trim(), category.trim(), body.trim(), 0));
        saveTemplates();
    }

    public void incrementTemplateUsage(String id) {
        for (Models.Template t : templates) {
            if (t.id.equals(id)) {
                t.usageCount += 1;
                saveTemplates();
                return;
            }
        }
    }

    public String renderTemplate(String body, Models.Conversation c, String link) {
        String first = (c != null && c.name != null && !c.name.isEmpty()) ? c.name.split("\\s+")[0] : "there";
        String company = (c != null && c.company != null && !c.company.isEmpty()) ? c.company : "your team";
        String owner = (c != null && c.owner != null && !c.owner.isEmpty()) ? c.owner : "Team";
        return (body == null ? "" : body)
                .replace("{{name}}", first)
                .replace("{{company}}", company)
                .replace("{{agent}}", owner)
                .replace("{{link}}", link == null ? getDefaultShareLink() : link);
    }

    public static String buildWaMeUrl(String phoneOrJid, String message) {
        String digits = (phoneOrJid == null ? "" : phoneOrJid).split("@")[0].replaceAll("\\D", "");
        if (digits.length() == 10) digits = "91" + digits;
        String base = "https://wa.me/" + digits;
        if (message == null || message.trim().isEmpty()) return base;
        return base + "?text=" + Uri.encode(message);
    }

    public static String formatINR(long value) {
        NumberFormat nf = NumberFormat.getCurrencyInstance(new Locale("en", "IN"));
        nf.setMaximumFractionDigits(0);
        return nf.format(value);
    }

    public static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase(Locale.ROOT);
        return ("" + parts[0].charAt(0) + parts[parts.length - 1].charAt(0)).toUpperCase(Locale.ROOT);
    }

    public Models.AnalyticsSummary computeAnalytics(int rangeDays) {
        Models.AnalyticsSummary out = new Models.AnalyticsSummary();
        out.rangeDays = rangeDays;
        List<Models.Conversation> chats = getActiveChats();
        out.totalConversations = chats.size();

        Calendar startCal = Calendar.getInstance();
        startCal.set(Calendar.HOUR_OF_DAY, 0);
        startCal.set(Calendar.MINUTE, 0);
        startCal.set(Calendar.SECOND, 0);
        startCal.set(Calendar.MILLISECOND, 0);
        startCal.add(Calendar.DAY_OF_YEAR, -(rangeDays - 1));
        long windowStart = startCal.getTimeInMillis();

        SimpleDateFormat labelFmt = new SimpleDateFormat("d", Locale.getDefault());
        int[] inBins = new int[rangeDays];
        int[] outBins = new int[rangeDays];
        List<Double> responseMins = new ArrayList<>();

        int[] stageCounts = new int[Models.STAGE_KEYS.length];
        long[] stageValues = new long[Models.STAGE_KEYS.length];
        int wonCount = 0;
        int lostCount = 0;

        for (Models.Conversation c : chats) {
            int sIdx = Models.stageIndex(c.stage);
            stageCounts[sIdx]++;
            stageValues[sIdx] += c.dealValue;
            if ("won".equals(c.stage)) {
                wonCount++;
                out.wonValue += c.dealValue;
            } else if ("lost".equals(c.stage)) {
                lostCount++;
            } else {
                out.pipelineValue += c.dealValue;
            }

            if (c.unreadCount > 0) out.unreadConversations++;
            if (!c.lastMessageFromMe && !c.messages.isEmpty()) out.needsReplyCount++;

            Long lastInbound = null;
            for (Models.Message m : c.messages) {
                if (m.timestampMs >= windowStart) {
                    int dayIdx = (int) ((m.timestampMs - windowStart) / 86_400_000L);
                    if (dayIdx >= 0 && dayIdx < rangeDays) {
                        if (m.fromMe) {
                            outBins[dayIdx]++;
                            out.outboundMessages++;
                        } else {
                            inBins[dayIdx]++;
                            out.inboundMessages++;
                            Calendar mc = Calendar.getInstance();
                            mc.setTimeInMillis(m.timestampMs);
                            int dow = (mc.get(Calendar.DAY_OF_WEEK) + 5) % 7; // Mon=0..Sun=6
                            int hr = mc.get(Calendar.HOUR_OF_DAY);
                            out.heatmap[dow][hr]++;
                        }
                    }
                }
                if (!m.fromMe) {
                    if (lastInbound == null) lastInbound = m.timestampMs;
                } else if (lastInbound != null) {
                    double diff = Math.max(1.0, (m.timestampMs - lastInbound) / 60_000.0);
                    if (diff <= 1440.0) responseMins.add(diff);
                    lastInbound = null;
                }
            }
        }

        out.totalMessages = out.inboundMessages + out.outboundMessages;
        if (!responseMins.isEmpty()) {
            double sum = 0;
            int fast = 0;
            for (double v : responseMins) {
                sum += v;
                if (v < 5.0) fast++;
            }
            out.avgResponseMin = Math.round((sum / responseMins.size()) * 10.0) / 10.0;
            out.under5MinPct = (int) Math.round((fast * 100.0) / responseMins.size());
        }

        int closed = wonCount + lostCount;
        out.conversionRate = closed > 0 ? Math.round((wonCount * 100f) / closed) : 0;

        for (int i = 0; i < rangeDays; i++) {
            Calendar dc = (Calendar) startCal.clone();
            dc.add(Calendar.DAY_OF_YEAR, i);
            out.daily.add(new Models.DailyPoint(labelFmt.format(new Date(dc.getTimeInMillis())), inBins[i], outBins[i]));
        }

        for (int i = 0; i < Models.STAGE_KEYS.length; i++) {
            Models.StageStat ss = new Models.StageStat();
            ss.key = Models.STAGE_KEYS[i];
            ss.label = Models.STAGE_LABELS[i];
            ss.color = Models.STAGE_COLORS[i];
            ss.count = stageCounts[i];
            ss.value = stageValues[i];
            ss.sharePct = chats.isEmpty() ? 0 : Math.round((stageCounts[i] * 100f) / chats.size());
            out.stages.add(ss);
        }
        return out;
    }

    private static String safeCsv(String value) {
        String s = value == null ? "" : value;
        if (!s.isEmpty()) {
            char c = s.charAt(0);
            if (c == '=' || c == '+' || c == '-' || c == '@' || c == '\t' || c == '\r') {
                s = "'" + s;
            }
        }
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }
        return s;
    }

    public String exportCsv(int rangeDays) {
        Models.AnalyticsSummary a = computeAnalytics(rangeDays);
        StringBuilder sb = new StringBuilder();
        sb.append("Day,Inbound,Outbound\n");
        for (Models.DailyPoint p : a.daily) {
            sb.append(safeCsv(p.label)).append(',').append(p.inbound).append(',').append(p.outbound).append('\n');
        }
        sb.append("\nMetric,Value\n");
        sb.append("Total Conversations,").append(a.totalConversations).append('\n');
        sb.append("Needs Reply,").append(a.needsReplyCount).append('\n');
        sb.append("Avg Response (min),").append(a.avgResponseMin).append('\n');
        sb.append("Open Pipeline (INR),").append(a.pipelineValue).append('\n');
        sb.append("Won Revenue (INR),").append(a.wonValue).append('\n');
        return sb.toString();
    }

    public void resetDemoData() {
        demoChats.clear();
        seedDemoChats();
        saveDemo();
        templates.clear();
        seedTemplates();
        saveTemplates();
    }

    private long ago(int days, int hour, int minute) {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DAY_OF_YEAR, -days);
        c.set(Calendar.HOUR_OF_DAY, hour);
        c.set(Calendar.MINUTE, minute);
        c.set(Calendar.SECOND, 0);
        return c.getTimeInMillis();
    }

    private void seedDemoChats() {
        demoChats.clear();
    }

    private void seedTemplates() {
        templates.clear();
    }

    private void loadDemo() {
        demoChats.clear();
        String raw = prefs.getString(KEY_CHATS, null);
        if (raw == null) {
            seedDemoChats();
            saveDemo();
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                demoChats.add(fromJson(arr.getJSONObject(i)));
            }
            sortChats(demoChats);
        } catch (JSONException e) {
            seedDemoChats();
            saveDemo();
        }
    }

    private void saveDemo() {
        JSONArray arr = new JSONArray();
        for (Models.Conversation c : demoChats) {
            arr.put(toJson(c));
        }
        prefs.edit().putString(KEY_CHATS, arr.toString()).apply();
    }

    private void loadTemplates() {
        templates.clear();
        String raw = prefs.getString(KEY_TEMPLATES, null);
        if (raw == null) {
            seedTemplates();
            saveTemplates();
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                templates.add(new Models.Template(o.getString("id"), o.getString("name"),
                        o.optString("category", "General"), o.getString("body"), o.optInt("usageCount", 0)));
            }
        } catch (JSONException e) {
            seedTemplates();
            saveTemplates();
        }
    }

    private void saveTemplates() {
        JSONArray arr = new JSONArray();
        for (Models.Template t : templates) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("name", t.name);
                o.put("category", t.category);
                o.put("body", t.body);
                o.put("usageCount", t.usageCount);
                arr.put(o);
            } catch (JSONException ignored) {}
        }
        prefs.edit().putString(KEY_TEMPLATES, arr.toString()).apply();
    }

    private JSONObject toJson(Models.Conversation c) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", c.id);
            o.put("name", c.name);
            o.put("phone", c.phone);
            o.put("company", c.company);
            o.put("stage", c.stage);
            o.put("dealValue", c.dealValue);
            o.put("owner", c.owner);
            o.put("starred", c.starred);
            o.put("unreadCount", c.unreadCount);
            o.put("lastMessageText", c.lastMessageText);
            o.put("lastMessageAtMs", c.lastMessageAtMs);
            o.put("lastMessageFromMe", c.lastMessageFromMe);
            o.put("tags", new JSONArray(c.tags));
            JSONArray ma = new JSONArray();
            for (Models.Message m : c.messages) {
                JSONObject mo = new JSONObject();
                mo.put("id", m.id);
                mo.put("fromMe", m.fromMe);
                mo.put("text", m.text);
                mo.put("ts", m.timestampMs);
                mo.put("status", m.status);
                ma.put(mo);
            }
            o.put("messages", ma);
            JSONArray na = new JSONArray();
            for (Models.Note n : c.notes) {
                JSONObject no = new JSONObject();
                no.put("id", n.id);
                no.put("text", n.text);
                no.put("author", n.author);
                no.put("ts", n.createdAtMs);
                na.put(no);
            }
            o.put("notes", na);
        } catch (JSONException ignored) {}
        return o;
    }

    private Models.Conversation fromJson(JSONObject o) {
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
        c.lastMessageAtMs = o.optLong("lastMessageAtMs", System.currentTimeMillis());
        c.lastMessageFromMe = o.optBoolean("lastMessageFromMe", false);
        JSONArray ta = o.optJSONArray("tags");
        if (ta != null) for (int i = 0; i < ta.length(); i++) c.tags.add(ta.optString(i));
        JSONArray ma = o.optJSONArray("messages");
        if (ma != null) {
            for (int i = 0; i < ma.length(); i++) {
                JSONObject mo = ma.optJSONObject(i);
                if (mo != null) c.messages.add(new Models.Message(mo.optString("id"), mo.optBoolean("fromMe"),
                        mo.optString("text"), mo.optLong("ts"), mo.optString("status", "sent")));
            }
        }
        JSONArray na = o.optJSONArray("notes");
        if (na != null) {
            for (int i = 0; i < na.length(); i++) {
                JSONObject no = na.optJSONObject(i);
                if (no != null) c.notes.add(new Models.Note(no.optString("id"), no.optString("text"),
                        no.optString("author", "Teacher"), no.optLong("ts")));
            }
        }
        return c;
    }

    public boolean isAutoReplyEnabled() {
        return prefs.getBoolean(KEY_AR_ENABLED, true);
    }

    public void setAutoReplyEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_AR_ENABLED, enabled).apply();
    }

    public List<Models.AutoReplyRule> getAutoReplies() {
        return autoReplies;
    }

    public void replaceAutoReplies(List<Models.AutoReplyRule> incoming, boolean enabled) {
        autoReplies.clear();
        if (incoming != null) autoReplies.addAll(incoming);
        setAutoReplyEnabled(enabled);
        saveAutoReplies();
    }

    public Models.AutoReplyRule saveAutoReply(String name, String matchType, String keyword, String reply,
                                              boolean skipGroups, int cooldownMin) {
        String id = "ar_" + UUID.randomUUID().toString().substring(0, 8);
        String cleanName = (name == null || name.trim().isEmpty())
                ? ("any".equals(matchType) ? "Default Auto-Reply" : "Custom Reply")
                : name.trim();
        Models.AutoReplyRule rule = new Models.AutoReplyRule(
                id,
                cleanName,
                matchType == null ? "contains" : matchType,
                "any".equals(matchType) ? "" : (keyword == null ? "" : keyword.trim()),
                reply == null ? "" : reply.trim(),
                true,
                skipGroups,
                Math.max(0, cooldownMin),
                0
        );
        autoReplies.add(0, rule);
        saveAutoReplies();
        return rule;
    }

    public void toggleAutoReply(String id, boolean enabled) {
        for (Models.AutoReplyRule r : autoReplies) {
            if (r.id.equals(id)) {
                r.enabled = enabled;
                saveAutoReplies();
                return;
            }
        }
    }

    public void deleteAutoReply(String id) {
        autoReplies.removeIf(r -> r.id.equals(id));
        saveAutoReplies();
    }

    public Models.AutoReplyRule matchAutoReply(String text) {
        if (!isAutoReplyEnabled() || text == null || text.trim().isEmpty()) return null;
        String clean = text.trim().toLowerCase(Locale.ROOT);
        String[] order = {"exact", "starts_with", "contains", "any"};
        for (String type : order) {
            for (Models.AutoReplyRule r : autoReplies) {
                if (!r.enabled || !type.equals(r.matchType)) continue;
                if ("any".equals(type)) return r;
                for (String term : r.keyword.split(",")) {
                    String t = term.trim().toLowerCase(Locale.ROOT);
                    if (t.isEmpty()) continue;
                    if ("exact".equals(type) && clean.equals(t)) return r;
                    if ("starts_with".equals(type) && clean.startsWith(t)) return r;
                    if ("contains".equals(type) && clean.contains(t)) return r;
                }
            }
        }
        return null;
    }

    private void seedAutoReplies() {
        autoReplies.clear();
    }

    private void loadAutoReplies() {
        autoReplies.clear();
        String raw = prefs.getString(KEY_AUTO_REPLIES, null);
        if (raw == null) {
            seedAutoReplies();
            saveAutoReplies();
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                autoReplies.add(new Models.AutoReplyRule(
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
        } catch (JSONException e) {
            seedAutoReplies();
            saveAutoReplies();
        }
    }

    private void saveAutoReplies() {
        JSONArray arr = new JSONArray();
        for (Models.AutoReplyRule r : autoReplies) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", r.id);
                o.put("name", r.name);
                o.put("matchType", r.matchType);
                o.put("keyword", r.keyword);
                o.put("reply", r.reply);
                o.put("enabled", r.enabled);
                o.put("skipGroups", r.skipGroups);
                o.put("cooldownMin", r.cooldownMin);
                o.put("hitCount", r.hitCount);
                arr.put(o);
            } catch (JSONException ignored) {}
        }
        prefs.edit().putString(KEY_AUTO_REPLIES, arr.toString()).apply();
    }
}
