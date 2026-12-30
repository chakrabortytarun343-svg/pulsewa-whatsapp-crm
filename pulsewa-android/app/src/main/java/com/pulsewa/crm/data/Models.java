package com.pulsewa.crm.data;

import java.util.ArrayList;
import java.util.List;

public class Models {
    public static final String[] STAGE_KEYS = {"new", "qualified", "proposal", "followup", "won", "lost"};
    public static final String[] STAGE_LABELS = {"New Lead", "Qualified", "Proposal Sent", "Follow-up", "Won / Closed", "Lost"};
    public static final int[] STAGE_COLORS = {0xFF0284C7, 0xFF0D9488, 0xFFD97706, 0xFFEA580C, 0xFF16A34A, 0xFF64748B};
    public static final String[] ALL_TAGS = {"VIP", "Hot Lead", "Quote Sent", "Catalog", "Support", "Follow-up", "Wholesale", "Repeat"};

    public static String stageLabel(String key) {
        for (int i = 0; i < STAGE_KEYS.length; i++) {
            if (STAGE_KEYS[i].equals(key)) return STAGE_LABELS[i];
        }
        return "New Lead";
    }

    public static int stageColor(String key) {
        for (int i = 0; i < STAGE_KEYS.length; i++) {
            if (STAGE_KEYS[i].equals(key)) return STAGE_COLORS[i];
        }
        return 0xFF64748B;
    }

    public static int stageIndex(String key) {
        for (int i = 0; i < STAGE_KEYS.length; i++) {
            if (STAGE_KEYS[i].equals(key)) return i;
        }
        return 0;
    }

    public static class Message {
        public String id;
        public boolean fromMe;
        public String text;
        public long timestampMs;
        public String status; // sent | delivered | read | received

        public Message(String id, boolean fromMe, String text, long timestampMs, String status) {
            this.id = id;
            this.fromMe = fromMe;
            this.text = text;
            this.timestampMs = timestampMs;
            this.status = status;
        }
    }

    public static class Note {
        public String id;
        public String text;
        public String author;
        public long createdAtMs;

        public Note(String id, String text, String author, long createdAtMs) {
            this.id = id;
            this.text = text;
            this.author = author;
            this.createdAtMs = createdAtMs;
        }
    }

    public static class Conversation {
        public String id;
        public String name;
        public String phone;
        public String company;
        public String stage;
        public long dealValue;
        public String owner;
        public boolean starred;
        public int unreadCount;
        public String lastMessageText;
        public long lastMessageAtMs;
        public boolean lastMessageFromMe;
        public List<String> tags = new ArrayList<>();
        public List<Message> messages = new ArrayList<>();
        public List<Note> notes = new ArrayList<>();
    }

    public static class Template {
        public String id;
        public String name;
        public String category;
        public String body;
        public int usageCount;

        public Template(String id, String name, String category, String body, int usageCount) {
            this.id = id;
            this.name = name;
            this.category = category;
            this.body = body;
            this.usageCount = usageCount;
        }
    }

    public static class DailyPoint {
        public String label;
        public int inbound;
        public int outbound;

        public DailyPoint(String label, int inbound, int outbound) {
            this.label = label;
            this.inbound = inbound;
            this.outbound = outbound;
        }
    }

    public static class StageStat {
        public String key;
        public String label;
        public int color;
        public int count;
        public long value;
        public int sharePct;
    }

    public static class AnalyticsSummary {
        public int rangeDays;
        public int totalConversations;
        public int unreadConversations;
        public int needsReplyCount;
        public int totalMessages;
        public int inboundMessages;
        public int outboundMessages;
        public double avgResponseMin;
        public int under5MinPct;
        public long pipelineValue;
        public long wonValue;
        public int conversionRate;
        public List<DailyPoint> daily = new ArrayList<>();
        public int[][] heatmap = new int[7][24];
        public List<StageStat> stages = new ArrayList<>();
    }

    public static class WaStatus {
        public String state = "idle"; // idle | connecting | qr_ready | connected | reconnecting | logged_out | error
        public String qrDataUrl;
        public String userName;
        public String userPhone;
        public String lastError;
        public int syncedChats;
        public int syncedMessages;
    }

    public static class AutoReplyRule {
        public String id;
        public String name;
        public String matchType; // contains | exact | starts_with | any
        public String keyword;
        public String reply;
        public boolean enabled;
        public boolean skipGroups;
        public int cooldownMin;
        public int hitCount;

        public AutoReplyRule(String id, String name, String matchType, String keyword, String reply,
                             boolean enabled, boolean skipGroups, int cooldownMin, int hitCount) {
            this.id = id;
            this.name = name;
            this.matchType = matchType;
            this.keyword = keyword;
            this.reply = reply;
            this.enabled = enabled;
            this.skipGroups = skipGroups;
            this.cooldownMin = cooldownMin;
            this.hitCount = hitCount;
        }
    }
}
