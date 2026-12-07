package com.zhek.mobilearena;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class Profile {
    private static final String PREFS = "arena_profile";
    SharedPreferences prefs;

    public String nick;
    public String uid;
    public int wins, losses, kills, deaths, matches;
    public int rating = 1000;

    public static class Friend {
        public String nick, uid, ip;
        public long lastSeen;
    }

    public Profile(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        nick = prefs.getString("nick", "");
        uid = prefs.getString("uid", "");
        if (uid.isEmpty()) {
            Random r = new Random();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) sb.append("0123456789ABCDEFGH".charAt(r.nextInt(18)));
            uid = sb.toString();
            prefs.edit().putString("uid", uid).apply();
        }
        if (nick.isEmpty()) nick = "Игрок" + uid.substring(0, 4);
        wins = prefs.getInt("wins", 0);
        losses = prefs.getInt("losses", 0);
        kills = prefs.getInt("kills", 0);
        deaths = prefs.getInt("deaths", 0);
        matches = prefs.getInt("matches", 0);
        rating = prefs.getInt("rating", 1000);
    }

    public void applyResult(boolean won) {
        rating = Math.max(0, rating + (won ? 25 : -18));
    }

    public void setNick(String n) {
        nick = n == null || n.trim().isEmpty() ? nick : n.trim();
        prefs.edit().putString("nick", nick).apply();
    }

    public void saveStats() {
        prefs.edit().putInt("wins", wins).putInt("losses", losses).putInt("kills", kills)
                .putInt("deaths", deaths).putInt("matches", matches).putInt("rating", rating).apply();
    }

    public List<Friend> friends() {
        List<Friend> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString("friends", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                Friend f = new Friend();
                f.nick = o.optString("nick");
                f.uid = o.optString("uid");
                f.ip = o.optString("ip", "");
                f.lastSeen = o.optLong("lastSeen", 0);
                out.add(f);
            }
        } catch (Exception ignored) {
        }
        return out;
    }

    public void saveFriends(List<Friend> list) {
        try {
            JSONArray arr = new JSONArray();
            for (Friend f : list) {
                JSONObject o = new JSONObject();
                o.put("nick", f.nick);
                o.put("uid", f.uid);
                o.put("ip", f.ip);
                o.put("lastSeen", f.lastSeen);
                arr.put(o);
            }
            prefs.edit().putString("friends", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    public boolean addFriend(String nickOrId, String ip) {
        List<Friend> list = friends();
        for (Friend f : list) {
            if (f.uid.equalsIgnoreCase(nickOrId) || f.nick.equalsIgnoreCase(nickOrId)) {
                if (ip != null && !ip.isEmpty()) f.ip = ip;
                f.lastSeen = System.currentTimeMillis();
                saveFriends(list);
                return true;
            }
        }
        Friend f = new Friend();
        f.nick = nickOrId;
        f.uid = nickOrId;
        f.ip = ip == null ? "" : ip;
        f.lastSeen = System.currentTimeMillis();
        list.add(f);
        saveFriends(list);
        return true;
    }

    public boolean removeFriend(String id) {
        List<Friend> list = friends();
        boolean removed = false;
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).uid.equalsIgnoreCase(id) || list.get(i).nick.equalsIgnoreCase(id)) {
                list.remove(i);
                removed = true;
                break;
            }
        }
        saveFriends(list);
        return removed;
    }

    public void rememberPeer(String uid, String nick, String ip) {
        if (uid == null || uid.isEmpty()) return;
        addFriend(nick, ip);
    }
}
