package com.pulsewa.crm.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class AuthManager {
    private static final String PREFS = "pulsewa_auth_prefs";
    private static final String KEY_USERS = "users_v2";
    private static final String KEY_TEAMS = "teams_v1";
    private static final String KEY_AUDIT = "audit_v1";
    private static final String KEY_CLEAN_V2 = "clean_seed_v2";
    private static final String KEY_COLLAB_GLOBAL = "team_collab_enabled";
    private static final String KEY_CURRENT_USER = "current_user_id";
    private static final String KEY_CURRENT_TOKEN = "current_server_token";

    public static class Account {
        public String id;
        public String username;
        public String displayName;
        public String role; // "user" | "admin" | "dev"
        public String teamId = "";
        public String address = "";
        public String signatureBase64 = ""; // raw PNG/JPG/WebP base64 or data URL
        public String salt;
        public String passwordHash;
        public boolean active = true;
        public boolean canAutoReply = true;
        public boolean canBroadcast = true;
        public boolean canExport = true;
        public boolean canConnectWA = true;
        public String notes = "";
    }

    public static class TeamNote {
        public String id;
        public String author;
        public String authorRole;
        public String text;
        public boolean pinned;
        public boolean resolved;
        public String createdAt;
    }

    public static class Team {
        public String id;
        public String name;
        public String branch = "";
        public String description = "";
        public boolean collabMode = true;
        public boolean sharedInbox = true;
        public boolean sharedStudents = true;
        public List<TeamNote> notes = new ArrayList<>();
    }

    public static class AuditEntry {
        public String actor;
        public String action;
        public String detail;
        public String createdAt;
    }

    private final SharedPreferences prefs;
    private final List<Account> accounts = new ArrayList<>();
    private final List<Team> teams = new ArrayList<>();
    private final List<AuditEntry> auditLog = new ArrayList<>();

    public AuthManager(Context context) {
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
    }

    public static String normalizeRole(String role) {
        if (role == null) return "user";
        String r = role.trim().toLowerCase(Locale.ROOT);
        if ("dev".equals(r) || "developer".equals(r)) return "dev";
        if ("admin".equals(r) || "administrator".equals(r)) return "admin";
        return "user";
    }

    private static String nowLabel() {
        return new SimpleDateFormat("dd MMM, hh:mm a", Locale.US).format(new Date());
    }

    private static String makeSalt() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return Base64.encodeToString(b, Base64.NO_WRAP);
    }

    private static String hashPassword(String password, String salt) {
        try {
            byte[] saltBytes = Base64.decode(salt, Base64.NO_WRAP);
            javax.crypto.spec.PBEKeySpec spec = new javax.crypto.spec.PBEKeySpec(
                    password.toCharArray(), saltBytes, 10000, 256);
            byte[] digest = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
            return "pbkdf2$" + Base64.encodeToString(digest, Base64.NO_WRAP);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private static boolean verifyPassword(String password, String salt, String expectedHash) {
        if (password == null || salt == null || expectedHash == null) return false;
        if (expectedHash.startsWith("pbkdf2$")) {
            return constantTimeEquals(hashPassword(password, salt), expectedHash);
        }
        // Legacy SHA-256 compatibility for pre-v1.4.0 accounts
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((salt + ":" + password).getBytes(StandardCharsets.UTF_8));
            return constantTimeEquals(Base64.encodeToString(digest, Base64.NO_WRAP), expectedHash);
        } catch (Exception e) {
            return false;
        }
    }

    private static boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null) return false;
        byte[] ba = a.getBytes(StandardCharsets.UTF_8);
        byte[] bb = b.getBytes(StandardCharsets.UTF_8);
        return MessageDigest.isEqual(ba, bb);
    }

    private void seedDefaultTeams() {
        teams.clear();
        Team main = new Team();
        main.id = "team_main";
        main.name = "Main Team";
        main.branch = "";
        main.description = "Shared workspace for co-admins & teachers.";
        main.collabMode = true;
        main.sharedInbox = true;
        main.sharedStudents = true;
        teams.add(main);
        saveTeams();
    }

    private void seedDefaults() {
        accounts.clear();
        Account dev = new Account();
        dev.id = "usr_dev_01";
        dev.username = "dev";
        dev.displayName = "Developer";
        dev.role = "dev";
        dev.teamId = "team_main";
        dev.address = "";
        dev.signatureBase64 = "";
        dev.salt = makeSalt();
        dev.passwordHash = hashPassword("dev123", dev.salt);
        dev.notes = "";
        accounts.add(dev);
        save();
    }

    private void load() {
        teams.clear();
        String rawTeams = prefs.getString(KEY_TEAMS, null);
        if (rawTeams == null) {
            seedDefaultTeams();
        } else {
            try {
                JSONArray arr = new JSONArray(rawTeams);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Team t = new Team();
                    t.id = o.optString("id");
                    t.name = o.optString("name", "Team");
                    t.branch = o.optString("branch", "");
                    t.description = o.optString("description", "");
                    t.collabMode = o.optBoolean("collabMode", true);
                    t.sharedInbox = o.optBoolean("sharedInbox", true);
                    t.sharedStudents = o.optBoolean("sharedStudents", true);
                    JSONArray na = o.optJSONArray("notes");
                    if (na != null) {
                        for (int j = 0; j < na.length(); j++) {
                            JSONObject no = na.getJSONObject(j);
                            TeamNote n = new TeamNote();
                            n.id = no.optString("id");
                            n.author = no.optString("author", "Admin");
                            n.authorRole = normalizeRole(no.optString("authorRole", "admin"));
                            n.text = no.optString("text", "");
                            n.pinned = no.optBoolean("pinned", false);
                            n.resolved = no.optBoolean("resolved", false);
                            n.createdAt = no.optString("createdAt", "");
                            t.notes.add(n);
                        }
                    }
                    teams.add(t);
                }
                if (teams.isEmpty()) seedDefaultTeams();
            } catch (JSONException e) {
                seedDefaultTeams();
            }
        }

        accounts.clear();
        String raw = prefs.getString(KEY_USERS, null);
        if (raw == null) {
            raw = prefs.getString("users_v1", null);
        }
        if (raw == null) {
            seedDefaults();
        } else {
            try {
                JSONArray arr = new JSONArray(raw);
                String fallbackTeam = teams.isEmpty() ? "" : teams.get(0).id;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    Account a = new Account();
                    a.id = o.optString("id");
                    a.username = o.optString("username");
                    a.displayName = o.optString("displayName", a.username);
                    a.role = normalizeRole(o.optString("role", "user"));
                    a.teamId = o.optString("teamId", fallbackTeam);
                    a.address = o.optString("address", "");
                    a.signatureBase64 = o.optString("signatureBase64", "");
                    a.salt = o.optString("salt");
                    a.passwordHash = o.optString("passwordHash");
                    a.active = o.optBoolean("active", true);
                    a.canAutoReply = o.optBoolean("canAutoReply", true);
                    a.canBroadcast = o.optBoolean("canBroadcast", true);
                    a.canExport = o.optBoolean("canExport", true);
                    a.canConnectWA = o.optBoolean("canConnectWA", true);
                    a.notes = o.optString("notes", "");
                    accounts.add(a);
                }
                if (accounts.isEmpty()) {
                    seedDefaults();
                }
            } catch (JSONException e) {
                seedDefaults();
            }
        }

        // One-time v1.6.0 cleanup of pre-seeded sample accounts/notes
        if (!prefs.getBoolean(KEY_CLEAN_V2, false)) {
            for (Team t : teams) {
                if ("HQ · BrightMinds".equals(t.branch)) t.branch = "";
                if ("Main Campus Team".equals(t.name)) t.name = "Main Team";
                t.notes.removeIf(n -> "tnote_1".equals(n.id) || "tnote_2".equals(n.id));
            }
            saveTeams();
            accounts.removeIf(a -> "usr_admin_01".equals(a.id) || "usr_agent_01".equals(a.id));
            if (accounts.isEmpty()) seedDefaults();
            else save();
            prefs.edit().putBoolean(KEY_CLEAN_V2, true).apply();
        }

        auditLog.clear();
        String rawAudit = prefs.getString(KEY_AUDIT, null);
        if (rawAudit != null) {
            try {
                JSONArray arr = new JSONArray(rawAudit);
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.getJSONObject(i);
                    AuditEntry e = new AuditEntry();
                    e.actor = o.optString("actor", "system");
                    e.action = o.optString("action", "update");
                    e.detail = o.optString("detail", "");
                    e.createdAt = o.optString("createdAt", "");
                    auditLog.add(e);
                }
            } catch (JSONException ignored) {}
        }
    }

    private void save() {
        JSONArray arr = new JSONArray();
        for (Account a : accounts) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", a.id);
                o.put("username", a.username);
                o.put("displayName", a.displayName);
                o.put("role", a.role);
                o.put("teamId", a.teamId == null ? "" : a.teamId);
                o.put("address", a.address == null ? "" : a.address);
                o.put("signatureBase64", a.signatureBase64 == null ? "" : a.signatureBase64);
                o.put("salt", a.salt);
                o.put("passwordHash", a.passwordHash);
                o.put("active", a.active);
                o.put("canAutoReply", a.canAutoReply);
                o.put("canBroadcast", a.canBroadcast);
                o.put("canExport", a.canExport);
                o.put("canConnectWA", a.canConnectWA);
                o.put("notes", a.notes);
                arr.put(o);
            } catch (JSONException ignored) {}
        }
        prefs.edit().putString(KEY_USERS, arr.toString()).apply();
    }

    private void saveTeams() {
        JSONArray arr = new JSONArray();
        for (Team t : teams) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", t.id);
                o.put("name", t.name);
                o.put("branch", t.branch);
                o.put("description", t.description);
                o.put("collabMode", t.collabMode);
                o.put("sharedInbox", t.sharedInbox);
                o.put("sharedStudents", t.sharedStudents);
                JSONArray na = new JSONArray();
                for (TeamNote n : t.notes) {
                    JSONObject no = new JSONObject();
                    no.put("id", n.id);
                    no.put("author", n.author);
                    no.put("authorRole", n.authorRole);
                    no.put("text", n.text);
                    no.put("pinned", n.pinned);
                    no.put("resolved", n.resolved);
                    no.put("createdAt", n.createdAt);
                    na.put(no);
                }
                o.put("notes", na);
                arr.put(o);
            } catch (JSONException ignored) {}
        }
        prefs.edit().putString(KEY_TEAMS, arr.toString()).apply();
    }

    public void addAudit(String actor, String action, String detail) {
        AuditEntry e = new AuditEntry();
        e.actor = actor == null ? "system" : actor;
        e.action = action == null ? "update" : action;
        e.detail = detail == null ? "" : detail;
        e.createdAt = nowLabel();
        auditLog.add(0, e);
        if (auditLog.size() > 60) auditLog.subList(60, auditLog.size()).clear();
        JSONArray arr = new JSONArray();
        for (AuditEntry item : auditLog) {
            try {
                JSONObject o = new JSONObject();
                o.put("actor", item.actor);
                o.put("action", item.action);
                o.put("detail", item.detail);
                o.put("createdAt", item.createdAt);
                arr.put(o);
            } catch (JSONException ignored) {}
        }
        prefs.edit().putString(KEY_AUDIT, arr.toString()).apply();
    }

    public List<AuditEntry> listAudit() {
        return new ArrayList<>(auditLog);
    }

    public boolean isTeamCollabEnabled() {
        return prefs.getBoolean(KEY_COLLAB_GLOBAL, true);
    }

    public void setTeamCollabEnabled(boolean enabled) {
        prefs.edit().putBoolean(KEY_COLLAB_GLOBAL, enabled).apply();
        Account me = getCurrentUser();
        addAudit(me == null ? "dev" : me.username, "team_mode",
                "Admin Team Mode " + (enabled ? "enabled" : "paused"));
    }

    public List<Account> listAccounts() {
        return new ArrayList<>(accounts);
    }

    public List<Team> listTeams() {
        return new ArrayList<>(teams);
    }

    public Team findTeam(String id) {
        if (id == null || id.isEmpty()) return null;
        for (Team t : teams) if (t.id.equals(id)) return t;
        return null;
    }

    public String teamName(String teamId) {
        Team t = findTeam(teamId);
        return t == null ? "Unassigned" : t.name;
    }

    public List<Account> membersOfTeam(String teamId) {
        List<Account> out = new ArrayList<>();
        for (Account a : accounts) {
            if (teamId != null && teamId.equals(a.teamId)) out.add(a);
        }
        return out;
    }

    public Account findByUsername(String username) {
        String clean = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        for (Account a : accounts) {
            if (a.username.equalsIgnoreCase(clean)) return a;
        }
        return null;
    }

    private static final String KEY_LAST_ACTIVITY = "last_activity_ms";
    private static final long SESSION_IDLE_TIMEOUT_MS = 15L * 60L * 1000L; // 15 minutes

    public void touchSession() {
        if (prefs.getString(KEY_CURRENT_USER, null) != null) {
            prefs.edit().putLong(KEY_LAST_ACTIVITY, System.currentTimeMillis()).apply();
        }
    }

    public boolean isSessionExpired() {
        if (prefs.getString(KEY_CURRENT_USER, null) == null) return false;
        long last = prefs.getLong(KEY_LAST_ACTIVITY, 0L);
        return last > 0L && (System.currentTimeMillis() - last) > SESSION_IDLE_TIMEOUT_MS;
    }

    public Account getCurrentUser() {
        String id = prefs.getString(KEY_CURRENT_USER, null);
        if (id == null) return null;
        if (isSessionExpired()) {
            logout();
            return null;
        }
        for (Account a : accounts) {
            if (a.id.equals(id) && a.active) return a;
        }
        return null;
    }

    public String getServerToken() {
        String raw = prefs.getString(KEY_CURRENT_TOKEN, "");
        return SecureCrypto.decrypt(raw);
    }

    public void setSession(Account account, String serverToken) {
        String encrypted = SecureCrypto.encrypt(serverToken == null ? "" : serverToken);
        prefs.edit()
                .putString(KEY_CURRENT_USER, account == null ? null : account.id)
                .putString(KEY_CURRENT_TOKEN, encrypted)
                .putLong(KEY_LAST_ACTIVITY, System.currentTimeMillis())
                .apply();
        ApiClient.setAuthToken(serverToken);
    }

    public void logout() {
        String id = prefs.getString(KEY_CURRENT_USER, null);
        if (id != null) {
            for (Account a : accounts) {
                if (a.id.equals(id)) {
                    addAudit(a.username, "logout", "Signed out / locked");
                    break;
                }
            }
        }
        prefs.edit()
                .remove(KEY_CURRENT_USER)
                .remove(KEY_CURRENT_TOKEN)
                .remove(KEY_LAST_ACTIVITY)
                .apply();
        ApiClient.setAuthToken("");
    }

    public boolean isCurrentDev() {
        Account u = getCurrentUser();
        return u != null && "dev".equals(u.role);
    }

    public boolean isCurrentAdmin() {
        Account u = getCurrentUser();
        return u != null && "admin".equals(u.role);
    }

    public boolean isCurrentAdminOrDev() {
        Account u = getCurrentUser();
        return u != null && ("dev".equals(u.role) || "admin".equals(u.role));
    }

    private int failedLoginCount = 0;
    private long lockUntilMs = 0;

    public Account login(String username, String password, boolean requireDev) throws Exception {
        long now = System.currentTimeMillis();
        if (lockUntilMs > now) {
            long waitSec = Math.max(1, (lockUntilMs - now + 999) / 1000);
            throw new Exception("Too many failed attempts. Try again in " + waitSec + "s.");
        }
        Account a = findByUsername(username);
        if (a == null || !verifyPassword(password == null ? "" : password, a.salt, a.passwordHash)) {
            failedLoginCount++;
            if (failedLoginCount >= 5) {
                lockUntilMs = now + 30_000L;
                failedLoginCount = 0;
            }
            throw new Exception(requireDev ? "Invalid developer credentials." : "Invalid username or password.");
        }
        if (requireDev && !"dev".equals(a.role)) {
            throw new Exception("Only Developer accounts can use Developer Login.");
        }
        if (!a.active) {
            throw new Exception("This account has been suspended by a developer.");
        }
        failedLoginCount = 0;
        lockUntilMs = 0;
        // Seamless upgrade from legacy SHA-256 to PBKDF2 on successful login
        if (a.passwordHash != null && !a.passwordHash.startsWith("pbkdf2$")) {
            a.salt = makeSalt();
            a.passwordHash = hashPassword(password, a.salt);
            save();
        }
        setSession(a, "");
        addAudit(a.username, requireDev ? "dev_login" : "login", "Signed in (" + a.role.toUpperCase(Locale.ROOT) + ")");
        return a;
    }

    public void updateOwnProfile(String displayName, String currentPassword, String newPassword) throws Exception {
        updateOwnProfile(displayName, null, null, currentPassword, newPassword);
    }

    public void updateOwnProfile(String displayName, String address, String signatureBase64,
                                 String currentPassword, String newPassword) throws Exception {
        Account me = getCurrentUser();
        if (me == null) throw new Exception("Not signed in.");
        if (displayName != null && !displayName.trim().isEmpty()) {
            me.displayName = displayName.trim();
        }
        if (address != null) {
            me.address = address.trim();
        }
        if (signatureBase64 != null) {
            String trimmed = signatureBase64.trim();
            if (!trimmed.isEmpty()) {
                String raw = trimmed.contains(",") ? trimmed.substring(trimmed.indexOf(',') + 1) : trimmed;
                if (raw.length() > 700_000) {
                    throw new Exception("Signature image is too large (max ~500 KB).");
                }
            }
            me.signatureBase64 = trimmed;
        }
        if (newPassword != null && !newPassword.isEmpty()) {
            if (!verifyPassword(currentPassword == null ? "" : currentPassword, me.salt, me.passwordHash)) {
                throw new Exception("Current password is incorrect.");
            }
            if (newPassword.length() < 4) {
                throw new Exception("New password must be at least 4 characters.");
            }
            me.salt = makeSalt();
            me.passwordHash = hashPassword(newPassword, me.salt);
        }
        save();
        addAudit(me.username, "profile_updated",
                (newPassword != null && !newPassword.isEmpty()) ? "Updated profile & password" : "Updated profile");
    }

    public Account createAccount(String username, String displayName, String password, String role,
                                 String teamId,
                                 boolean canAutoReply, boolean canBroadcast, boolean canExport, boolean canConnectWA,
                                 String notes) throws Exception {
        return createAccount(username, displayName, "", password, role, teamId,
                canAutoReply, canBroadcast, canExport, canConnectWA, notes);
    }

    public Account createAccount(String username, String displayName, String address, String password, String role,
                                 String teamId,
                                 boolean canAutoReply, boolean canBroadcast, boolean canExport, boolean canConnectWA,
                                 String notes) throws Exception {
        String clean = username == null ? "" : username.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "");
        if (clean.length() < 2) throw new Exception("Username must be at least 2 characters.");
        if (findByUsername(clean) != null) throw new Exception("Username already exists.");
        if (password == null || password.length() < 4) throw new Exception("Password must be at least 4 characters.");
        Account a = new Account();
        a.id = "usr_" + UUID.randomUUID().toString().substring(0, 8);
        a.username = clean;
        a.displayName = displayName == null || displayName.trim().isEmpty() ? clean : displayName.trim();
        a.address = address == null ? "" : address.trim();
        a.signatureBase64 = "";
        a.role = normalizeRole(role);
        a.teamId = teamId != null && findTeam(teamId) != null ? teamId : (teams.isEmpty() ? "" : teams.get(0).id);
        a.salt = makeSalt();
        a.passwordHash = hashPassword(password, a.salt);
        a.active = true;
        boolean priv = "dev".equals(a.role) || "admin".equals(a.role);
        a.canAutoReply = priv || canAutoReply;
        a.canBroadcast = priv || canBroadcast;
        a.canExport = priv || canExport;
        a.canConnectWA = priv || canConnectWA;
        a.notes = notes == null ? "" : notes.trim();
        accounts.add(a);
        save();
        Account me = getCurrentUser();
        addAudit(me == null ? "dev" : me.username, "account_created", "Created " + a.role.toUpperCase(Locale.ROOT) + " @" + a.username);
        return a;
    }

    public void setRole(String id, String role) throws Exception {
        Account target = null;
        for (Account a : accounts) if (a.id.equals(id)) target = a;
        if (target == null) throw new Exception("Account not found.");
        String prev = target.role;
        String next = normalizeRole(role);
        updateAccount(target.id, target.username, target.displayName, target.address, null, next, target.teamId, target.active,
                target.canAutoReply, target.canBroadcast, target.canExport, target.canConnectWA, target.notes);
        Account me = getCurrentUser();
        addAudit(me == null ? "dev" : me.username, "role_changed",
                "@" + target.username + ": " + prev.toUpperCase(Locale.ROOT) + " -> " + next.toUpperCase(Locale.ROOT));
    }

    public void assignTeam(String userId, String teamId) throws Exception {
        Account target = null;
        for (Account a : accounts) if (a.id.equals(userId)) target = a;
        if (target == null) throw new Exception("Account not found.");
        target.teamId = (teamId != null && findTeam(teamId) != null) ? teamId : "";
        save();
        Account me = getCurrentUser();
        addAudit(me == null ? "dev" : me.username, "team_member",
                "@" + target.username + " -> " + teamName(target.teamId));
    }

    public void updateAccount(String id, String displayName, String newPassword, String role, String teamId, Boolean active,
                              boolean canAutoReply, boolean canBroadcast, boolean canExport, boolean canConnectWA,
                              String notes) throws Exception {
        updateAccount(id, null, displayName, null, newPassword, role, teamId, active,
                canAutoReply, canBroadcast, canExport, canConnectWA, notes);
    }

    public void updateAccount(String id, String newUsername, String displayName, String newPassword, String role, String teamId, Boolean active,
                              boolean canAutoReply, boolean canBroadcast, boolean canExport, boolean canConnectWA,
                              String notes) throws Exception {
        updateAccount(id, newUsername, displayName, null, newPassword, role, teamId, active,
                canAutoReply, canBroadcast, canExport, canConnectWA, notes);
    }

    public void updateAccount(String id, String newUsername, String displayName, String address, String newPassword, String role, String teamId, Boolean active,
                              boolean canAutoReply, boolean canBroadcast, boolean canExport, boolean canConnectWA,
                              String notes) throws Exception {
        Account target = null;
        for (Account a : accounts) if (a.id.equals(id)) target = a;
        if (target == null) throw new Exception("Account not found.");

        Account me = getCurrentUser();
        boolean nextActive = active == null ? target.active : active;
        String nextRole = role == null ? target.role : normalizeRole(role);
        if (me != null && me.id.equals(target.id) && !nextActive) {
            throw new Exception("You cannot suspend your own account.");
        }
        if ("dev".equals(target.role) && (!"dev".equals(nextRole) || !nextActive)) {
            int otherDevs = 0;
            for (Account x : accounts) {
                if (!x.id.equals(target.id) && "dev".equals(x.role) && x.active) otherDevs++;
            }
            if (otherDevs == 0) throw new Exception("Cannot disable or demote the last active developer account.");
        }

        if (newUsername != null) {
            String cleanUser = newUsername.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "");
            if (cleanUser.length() < 2) throw new Exception("Username must be at least 2 characters.");
            for (Account x : accounts) {
                if (!x.id.equals(target.id) && x.username.equalsIgnoreCase(cleanUser)) {
                    throw new Exception("Username \"" + cleanUser + "\" is already taken.");
                }
            }
            target.username = cleanUser;
        }
        if (displayName != null && !displayName.trim().isEmpty()) target.displayName = displayName.trim();
        if (address != null) target.address = address.trim();
        target.role = nextRole;
        if (teamId != null) {
            target.teamId = findTeam(teamId) != null ? teamId : "";
        }
        target.active = nextActive;
        boolean priv = "dev".equals(nextRole) || "admin".equals(nextRole);
        target.canAutoReply = priv || canAutoReply;
        target.canBroadcast = priv || canBroadcast;
        target.canExport = priv || canExport;
        target.canConnectWA = priv || canConnectWA;
        if (notes != null) target.notes = notes.trim();
        if (newPassword != null && !newPassword.isEmpty()) {
            if (newPassword.length() < 4) throw new Exception("New password must be at least 4 characters.");
            target.salt = makeSalt();
            target.passwordHash = hashPassword(newPassword, target.salt);
        }
        save();
    }

    public void deleteAccount(String id) throws Exception {
        Account target = null;
        for (Account a : accounts) if (a.id.equals(id)) target = a;
        if (target == null) throw new Exception("Account not found.");
        Account me = getCurrentUser();
        if (me != null && me.id.equals(id)) throw new Exception("Cannot delete your own signed-in account.");
        if ("dev".equals(target.role)) {
            int otherDevs = 0;
            for (Account x : accounts) {
                if (!x.id.equals(id) && "dev".equals(x.role) && x.active) otherDevs++;
            }
            if (otherDevs == 0) throw new Exception("Cannot delete the last active developer account.");
        }
        accounts.remove(target);
        save();
        addAudit(me == null ? "dev" : me.username, "account_deleted", "Deleted @" + target.username);
    }

    // Team Collaboration Management
    public Team saveTeam(String id, String name, String branch, String description,
                         boolean collabMode, boolean sharedInbox, boolean sharedStudents) throws Exception {
        String clean = name == null ? "" : name.trim();
        if (clean.isEmpty()) throw new Exception("Team name is required.");
        Team existing = findTeam(id);
        Account me = getCurrentUser();
        if (existing != null) {
            existing.name = clean;
            existing.branch = branch == null ? "" : branch.trim();
            existing.description = description == null ? "" : description.trim();
            existing.collabMode = collabMode;
            existing.sharedInbox = sharedInbox;
            existing.sharedStudents = sharedStudents;
            saveTeams();
            addAudit(me == null ? "admin" : me.username, "team_updated", "Updated team \"" + clean + "\"");
            return existing;
        }
        Team t = new Team();
        t.id = "team_" + UUID.randomUUID().toString().substring(0, 6);
        t.name = clean;
        t.branch = branch == null ? "" : branch.trim();
        t.description = description == null ? "" : description.trim();
        t.collabMode = collabMode;
        t.sharedInbox = sharedInbox;
        t.sharedStudents = sharedStudents;
        teams.add(t);
        saveTeams();
        addAudit(me == null ? "admin" : me.username, "team_created", "Created team \"" + clean + "\"");
        return t;
    }

    public void deleteTeam(String teamId) throws Exception {
        if (teams.size() <= 1) throw new Exception("Keep at least one active team workspace.");
        Team t = findTeam(teamId);
        if (t == null) throw new Exception("Team not found.");
        teams.remove(t);
        String fallback = teams.get(0).id;
        for (Account a : accounts) {
            if (teamId.equals(a.teamId)) a.teamId = fallback;
        }
        saveTeams();
        save();
        Account me = getCurrentUser();
        addAudit(me == null ? "dev" : me.username, "team_deleted", "Deleted team \"" + t.name + "\"");
    }

    public void addTeamNote(String teamId, String text) throws Exception {
        Team t = findTeam(teamId);
        if (t == null) throw new Exception("Team not found.");
        String clean = text == null ? "" : text.trim();
        if (clean.isEmpty()) throw new Exception("Enter a note before posting.");
        Account me = getCurrentUser();
        TeamNote n = new TeamNote();
        n.id = "tnote_" + UUID.randomUUID().toString().substring(0, 6);
        n.author = me == null ? "Admin" : me.displayName;
        n.authorRole = me == null ? "admin" : me.role;
        n.text = clean;
        n.pinned = false;
        n.resolved = false;
        n.createdAt = nowLabel();
        t.notes.add(0, n);
        saveTeams();
    }

    public void toggleNotePin(String teamId, String noteId) {
        Team t = findTeam(teamId);
        if (t == null) return;
        for (TeamNote n : t.notes) {
            if (n.id.equals(noteId)) {
                n.pinned = !n.pinned;
                saveTeams();
                return;
            }
        }
    }

    public void toggleNoteResolved(String teamId, String noteId) {
        Team t = findTeam(teamId);
        if (t == null) return;
        for (TeamNote n : t.notes) {
            if (n.id.equals(noteId)) {
                n.resolved = !n.resolved;
                saveTeams();
                return;
            }
        }
    }

    public void deleteTeamNote(String teamId, String noteId) {
        Team t = findTeam(teamId);
        if (t == null) return;
        t.notes.removeIf(n -> n.id.equals(noteId));
        saveTeams();
    }
}
