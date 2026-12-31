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
    private static final String KEY_CHATS = "demo_chats_v1";
    private static final String KEY_TEMPLATES = "templates_v1";
    private static final String KEY_AUTO_REPLIES = "auto_replies_v1";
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
        return prefs.getString(KEY_SHARE_LINK, "https://shop.example/catalog-2026");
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
        c.owner = "Aarav";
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
        c.notes.add(0, new Models.Note("n_" + UUID.randomUUID().toString().substring(0, 8), text.trim(), "Aarav", System.currentTimeMillis()));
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
        addSeed("919820112233@s.whatsapp.net", "Priya Nair", "+91 98201 12233", "Kaveri Studio", "proposal", 48000, "Aarav", true, 2,
                new String[]{"VIP", "Hot Lead", "Quote Sent"},
                new Object[][]{
                        {false, 6, 10, 12, "Hi! Could you share pricing for 120 custom gift hampers?"},
                        {true, 6, 10, 16, "Hi Priya! Corporate tier is ₹400/unit with logo sleeves. Sharing revised quote."},
                        {false, 4, 15, 24, "Can we swap dark chocolate for roasted almonds?"},
                        {true, 4, 15, 31, "Yes, no extra cost above 100 units! Quote ₹48,000 sent."},
                        {false, 0, 9, 44, "Finance approved! Please send the GST invoice link so I can release the advance."}
                },
                "Annual corporate gifting client — strong Q1 reorder potential.");

        addSeed("919811223344@s.whatsapp.net", "Rohan Mehta", "+91 98112 23344", "Mehta Retail Hub", "won", 125000, "Neha", true, 0,
                new String[]{"Wholesale", "VIP", "Repeat"},
                new Object[][]{
                        {false, 12, 11, 5, "Stock low on SKU-204 matte bottles. Need 500 pcs."},
                        {true, 12, 11, 9, "620 pcs ready in Pune warehouse at ₹250 wholesale."},
                        {false, 8, 16, 50, "Received in great condition! Will reorder travel mugs next week."},
                        {true, 8, 16, 58, "Awesome Rohan! Will ping the new mug catalog before Monday."}
                },
                "Same-day NEFT payer. Ask for referral.");

        addSeed("919900445566@s.whatsapp.net", "Ananya Iyer", "+91 99004 45566", "Solace Interiors", "qualified", 32000, "Aarav", false, 1,
                new String[]{"Catalog", "Follow-up"},
                new Object[][]{
                        {false, 9, 12, 40, "Do you offer trade discounts for interior studios?"},
                        {true, 9, 12, 48, "Yes! 18% off curated orders. Sharing 2026 trade brochure."},
                        {false, 1, 11, 28, "Love the terracotta & brushed brass set. Samples available in Bengaluru?"}
                },
                "Offer sample pickup at Indiranagar partner store.");

        addSeed("919765432109@s.whatsapp.net", "Vikram Sharma", "+91 97654 32109", "NorthStar Events", "followup", 74000, "Kabir", true, 0,
                new String[]{"Quote Sent", "Hot Lead"},
                new Object[][]{
                        {false, 11, 16, 8, "Need 250 welcome kits for our January summit."},
                        {true, 11, 16, 20, "Quoted ₹296/unit with notebook, pen, tote & badge."},
                        {true, 2, 10, 5, "Quick check-in Vikram — let us know if you need mockup images!"}
                },
                "Sponsor approval pending; nudge Thursday morning.");

        addSeed("919898123456@s.whatsapp.net", "Arjun Kapoor", "+91 98981 23456", "PeakFit Gyms", "new", 55000, "Kabir", false, 1,
                new String[]{"Hot Lead"},
                new Object[][]{
                        {false, 0, 11, 15, "Got your contact from Rohan Mehta. Looking for branded shaker bottles for 4 gyms."}
                },
                "Warm referral from Rohan Mehta — reply first!");

        addSeed("919845678901@s.whatsapp.net", "Sneha Patel", "+91 98456 78901", "Bloom Wellness", "won", 28500, "Neha", false, 0,
                new String[]{"Repeat", "Catalog"},
                new Object[][]{
                        {false, 10, 9, 50, "Saw your WhatsApp broadcast for the diffuser bundle!"},
                        {true, 10, 9, 54, "Bundle is ₹28,500 for 30 studio units with refills."},
                        {false, 9, 10, 25, "Paid! Thanks for the super fast turnaround."}
                },
                null);

        addSeed("919700987654@s.whatsapp.net", "Meera Reddy", "+91 97009 87654", "Deccan Hospitality", "proposal", 92000, "Aarav", false, 0,
                new String[]{"Wholesale", "Quote Sent"},
                new Object[][]{
                        {false, 5, 14, 30, "Renovating 38 boutique rooms — need trays and dispensers."},
                        {true, 5, 14, 42, "Sent tailored 38-room quote totaling ₹92,000."},
                        {false, 3, 11, 4, "Can we do 45-day net credit after 30% deposit?"},
                        {true, 3, 11, 22, "We usually do 30-day net with 40% advance — checking with finance."}
                },
                "Finance approval pending for credit terms.");

        addSeed("919910223344@s.whatsapp.net", "Siddharth Rao", "+91 99102 23344", "Veranda Coffee Co.", "followup", 36000, "Neha", false, 1,
                new String[]{"Wholesale", "Follow-up"},
                new Object[][]{
                        {false, 4, 13, 5, "Interested in 100 matte olive espresso cups with logo."},
                        {true, 4, 13, 18, "MOQ is 100 at ₹360/cup. Checking kiln lead time!"},
                        {false, 2, 17, 42, "Let me know once you confirm dispatch dates."}
                },
                null);

        sortChats(demoChats);
    }

    private void addSeed(String id, String name, String phone, String company, String stage, long val,
                         String owner, boolean starred, int unread, String[] tags, Object[][] msgs, String note) {
        Models.Conversation c = new Models.Conversation();
        c.id = id;
        c.name = name;
        c.phone = phone;
        c.company = company;
        c.stage = stage;
        c.dealValue = val;
        c.owner = owner;
        c.starred = starred;
        c.unreadCount = unread;
        Collections.addAll(c.tags, tags);
        for (int i = 0; i < msgs.length; i++) {
            Object[] row = msgs[i];
            boolean out = (Boolean) row[0];
            long ts = ago((Integer) row[1], (Integer) row[2], (Integer) row[3]);
            c.messages.add(new Models.Message(id + "_" + i, out, (String) row[4], ts, out ? "read" : "received"));
        }
        if (!c.messages.isEmpty()) {
            Models.Message last = c.messages.get(c.messages.size() - 1);
            c.lastMessageText = last.text;
            c.lastMessageAtMs = last.timestampMs;
            c.lastMessageFromMe = last.fromMe;
        }
        if (note != null) {
            c.notes.add(new Models.Note("note_" + id.hashCode(), note, owner, ago(1, 12, 0)));
        }
        demoChats.add(c);
    }

    private void seedTemplates() {
        templates.add(new Models.Template("tpl_welcome", "Warm Lead Welcome", "Greeting",
                "Hi {{name}}, thanks for connecting! Here is our latest catalog link: {{link}}. Reply with what you need and I will share pricing right away.", 34));
        templates.add(new Models.Template("tpl_followup", "Proposal Follow-up", "Sales",
                "Hi {{name}}, checking in on the proposal we shared for {{company}}. Happy to adjust quantities or hop on a quick call! ({{agent}})", 22));
        templates.add(new Models.Template("tpl_drop", "New Drop Share", "Broadcast",
                "Hey {{name}}! Our new collection is live with wholesale rates: {{link}} — reply YES to reserve a sample kit.", 19));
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
                        o.optString("category", "Sales"), o.getString("body"), o.optInt("usageCount", 0)));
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
        c.owner = o.optString("owner", "Aarav");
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
                        no.optString("author", "Aarav"), no.optLong("ts")));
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
        autoReplies.add(new Models.AutoReplyRule(
                "ar_welcome", "Greeting Reply", "contains", "hi, hello, hey",
                "Hi {{name}}! Thanks for messaging us. Check our quick catalog: {{link}}",
                true, true, 30, 12
        ));
        autoReplies.add(new Models.AutoReplyRule(
                "ar_price", "Pricing & Quote", "contains", "price, pricing, rate, quote",
                "Hi {{name}}! Here is our latest pricing: {{link}}. Reply with quantity for a custom quote!",
                true, true, 15, 8
        ));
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
