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
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class AuthManager {
    private static final String PREFS = "pulsewa_auth_prefs";
    private static final String KEY_USERS = "users_v1";
    private static final String KEY_CURRENT_USER = "current_user_id";
    private static final String KEY_CURRENT_TOKEN = "current_server_token";

    public static class Account {
        public String id;
        public String username;
        public String displayName;
        public String role; // "user" | "dev"
        public String salt;
        public String passwordHash;
        public boolean active = true;
        public boolean canAutoReply = true;
        public boolean canBroadcast = true;
        public boolean canExport = true;
        public boolean canConnectWA = true;
        public String notes = "";
    }

    private final SharedPreferences prefs;
    private final List<Account> accounts = new ArrayList<>();

    public AuthManager(Context context) {
        this.prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        load();
    }

    private static String makeSalt() {
        byte[] b = new byte[16];
        new SecureRandom().nextBytes(b);
        return Base64.encodeToString(b, Base64.NO_WRAP);
    }

    private static String hashPassword(String password, String salt) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest((salt + ":" + password).getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(digest, Base64.NO_WRAP);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    private void seedDefaults() {
        accounts.clear();
        Account dev = new Account();
        dev.id = "usr_dev_01";
        dev.username = "dev";
        dev.displayName = "Developer Admin";
        dev.role = "dev";
        dev.salt = makeSalt();
        dev.passwordHash = hashPassword("dev123", dev.salt);
        dev.notes = "Default developer account";
        accounts.add(dev);

        Account agent = new Account();
        agent.id = "usr_agent_01";
        agent.username = "agent";
        agent.displayName = "Aarav (Agent)";
        agent.role = "user";
        agent.salt = makeSalt();
        agent.passwordHash = hashPassword("user123", agent.salt);
        agent.notes = "Default normal sales account";
        accounts.add(agent);
        save();
    }

    private void load() {
        accounts.clear();
        String raw = prefs.getString(KEY_USERS, null);
        if (raw == null) {
            seedDefaults();
            return;
        }
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Account a = new Account();
                a.id = o.optString("id");
                a.username = o.optString("username");
                a.displayName = o.optString("displayName", a.username);
                a.role = "dev".equals(o.optString("role")) ? "dev" : "user";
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
            if (accounts.isEmpty()) seedDefaults();
        } catch (JSONException e) {
            seedDefaults();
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

    public List<Account> listAccounts() {
        return new ArrayList<>(accounts);
    }

    public Account findByUsername(String username) {
        String clean = username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
        for (Account a : accounts) {
            if (a.username.equalsIgnoreCase(clean)) return a;
        }
        return null;
    }

    public Account getCurrentUser() {
        String id = prefs.getString(KEY_CURRENT_USER, null);
        if (id == null) return null;
        for (Account a : accounts) {
            if (a.id.equals(id) && a.active) return a;
        }
        return null;
    }

    public String getServerToken() {
        return prefs.getString(KEY_CURRENT_TOKEN, "");
    }

    public void setSession(Account account, String serverToken) {
        prefs.edit()
                .putString(KEY_CURRENT_USER, account == null ? null : account.id)
                .putString(KEY_CURRENT_TOKEN, serverToken == null ? "" : serverToken)
                .apply();
        ApiClient.setAuthToken(serverToken);
    }

    public void logout() {
        prefs.edit().remove(KEY_CURRENT_USER).remove(KEY_CURRENT_TOKEN).apply();
        ApiClient.setAuthToken("");
    }

    public boolean isCurrentDev() {
        Account u = getCurrentUser();
        return u != null && "dev".equals(u.role);
    }

    public Account login(String username, String password, boolean requireDev) throws Exception {
        Account a = findByUsername(username);
        if (a == null || !hashPassword(password == null ? "" : password, a.salt).equals(a.passwordHash)) {
            throw new Exception(requireDev ? "Invalid developer credentials." : "Invalid username or password.");
        }
        if (requireDev && !"dev".equals(a.role)) {
            throw new Exception("Normal accounts cannot sign into Developer Login.");
        }
        if (!a.active) {
            throw new Exception("This account has been suspended by a developer.");
        }
        setSession(a, "");
        return a;
    }

    public Account createAccount(String username, String displayName, String password, String role,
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
        a.role = "dev".equals(role) ? "dev" : "user";
        a.salt = makeSalt();
        a.passwordHash = hashPassword(password, a.salt);
        a.active = true;
        a.canAutoReply = "dev".equals(a.role) || canAutoReply;
        a.canBroadcast = "dev".equals(a.role) || canBroadcast;
        a.canExport = "dev".equals(a.role) || canExport;
        a.canConnectWA = "dev".equals(a.role) || canConnectWA;
        a.notes = notes == null ? "" : notes.trim();
        accounts.add(a);
        save();
        return a;
    }

    public void updateAccount(String id, String displayName, String newPassword, String role, Boolean active,
                              boolean canAutoReply, boolean canBroadcast, boolean canExport, boolean canConnectWA,
                              String notes) throws Exception {
        Account target = null;
        for (Account a : accounts) if (a.id.equals(id)) target = a;
        if (target == null) throw new Exception("Account not found.");

        Account me = getCurrentUser();
        boolean nextActive = active == null ? target.active : active;
        String nextRole = role == null ? target.role : ("dev".equals(role) ? "dev" : "user");
        if (me != null && me.id.equals(target.id) && !nextActive) {
            throw new Exception("You cannot suspend your own account.");
        }
        if ("dev".equals(target.role) && (!"dev".equals(nextRole) || !nextActive)) {
            int otherDevs = 0;
            for (Account x : accounts) {
                if (!x.id.equals(target.id) && "dev".equals(x.role) && x.active) otherDevs++;
            }
            if (otherDevs == 0) throw new Exception("Cannot disable the last active developer account.");
        }

        if (displayName != null && !displayName.trim().isEmpty()) target.displayName = displayName.trim();
        target.role = nextRole;
        target.active = nextActive;
        target.canAutoReply = "dev".equals(nextRole) || canAutoReply;
        target.canBroadcast = "dev".equals(nextRole) || canBroadcast;
        target.canExport = "dev".equals(nextRole) || canExport;
        target.canConnectWA = "dev".equals(nextRole) || canConnectWA;
        if (notes != null) target.notes = notes.trim();
        if (newPassword != null && !newPassword.isEmpty()) {
            if (newPassword.length() < 4) throw new Exception("Password must be at least 4 characters.");
            target.salt = makeSalt();
            target.passwordHash = hashPassword(newPassword, target.salt);
        }
        save();
    }

    public void deleteAccount(String id) throws Exception {
        Account me = getCurrentUser();
        if (me != null && me.id.equals(id)) throw new Exception("Cannot delete your own account.");
        Account target = null;
        for (Account a : accounts) if (a.id.equals(id)) target = a;
        if (target == null) return;
        if ("dev".equals(target.role)) {
            int otherDevs = 0;
            for (Account x : accounts) {
                if (!x.id.equals(target.id) && "dev".equals(x.role) && x.active) otherDevs++;
            }
            if (otherDevs == 0) throw new Exception("Cannot delete the last developer account.");
        }
        accounts.remove(target);
        save();
    }
}
