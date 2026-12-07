package com.zhek.mobilearena;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

public class GameActivity extends Activity implements HUDView.Bridge, Net.Listener {
    public static final String EXTRA_ROLE = "role";
    public static final String EXTRA_MODE = "mode";
    public static final String EXTRA_DIFF = "diff";
    public static final String EXTRA_HERO = "hero";
    public static final String EXTRA_IP = "ip";
    public static final String EXTRA_NICK = "nick";
    public static final String EXTRA_UID = "uid";

    Game game;
    GameGL renderer;
    GLSurfaceView glView;
    HUDView hud;
    Net.Server server;
    Net.Client client;
    Net.Advertiser advertiser;
    Profile profile;
    Handler ui = new Handler(Looper.getMainLooper());
    boolean isHost, solo;
    boolean gameStarted;
    int myPid = 0;
    int mode = 3, diff = 1, myHero = 0;
    String myNick = "Игрок", myUid = "";

    LinearLayout lobbyPanel;
    TextView lobbyStatus;
    StringBuilder chatLog = new StringBuilder();
    float lastDx, lastDy;
    long lastMoveSent;
    long lastSnap;
    int chatSent = 0, evSent = 0;
    boolean overCounted;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        profile = new Profile(this);
        myNick = getIntent().getStringExtra(EXTRA_NICK);
        myUid = getIntent().getStringExtra(EXTRA_UID);
        if (myNick == null || myNick.isEmpty()) myNick = profile.nick;
        mode = getIntent().getIntExtra(EXTRA_MODE, 3);
        diff = getIntent().getIntExtra(EXTRA_DIFF, 1);
        myHero = getIntent().getIntExtra(EXTRA_HERO, 0);
        String role = getIntent().getStringExtra(EXTRA_ROLE);
        FrameLayout root = new FrameLayout(this);
        setContentView(root);
        if ("solo".equals(role)) {
            solo = true;
            isHost = true;
            startSolo();
        } else if ("host".equals(role)) {
            isHost = true;
            startHost();
        } else {
            isHost = false;
            String ip = getIntent().getStringExtra(EXTRA_IP);
            startClient(ip);
        }
    }

    void setContent(Game g) {
        game = g;
        renderer = new GameGL(g);
        glView = new GLSurfaceView(this);
        glView.setEGLContextClientVersion(2);
        glView.setRenderer(renderer);
        glView.setRenderMode(GLSurfaceView.RENDERMODE_CONTINUOUSLY);
        hud = new HUDView(this, g, renderer, this);
        FrameLayout root = (FrameLayout) findViewById(android.R.id.content);
        root.addView(glView, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(hud, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void startSolo() {
        Game g = new Game();
        g.myPid = 0;
        g.setup(mode, diff, new String[][]{{"0", "0", String.valueOf(myHero), myNick}});
        setContent(g);
        gameStarted = true;
    }

    void startHost() {
        Game g = new Game();
        setContent(g);
        showLobby("Создание игры... Ждём подключение. Ваш IP: " + Net.localIp() + "\nРежим: " + mode + "x" + mode + ", сложность ботов: " + diffName(diff));
        try {
            server = new Net.Server();
            server.start(this);
            advertiser = new Net.Advertiser();
            advertiser.start(myNick, 1);
        } catch (Exception e) {
            lobbyStatus.setText("Ошибка сервера: " + e.getMessage() + "\nМожно играть по IP: " + Net.localIp());
        }
    }

    void startClient(String ip) {
        Game g = new Game();
        g.isClient = true;
        setContent(g);
        showLobby("Подключение к " + ip + "...");
        client = new Net.Client();
        try {
            client.connect(ip, this);
            JSONObject hello = new JSONObject();
            hello.put("t", "hello");
            hello.put("nick", myNick);
            hello.put("uid", myUid);
            hello.put("hero", myHero);
            client.send(hello);
            lobbyStatus.postDelayed(() -> {
                if (!gameStarted && lobbyStatus != null)
                    lobbyStatus.setText("Ожидание старта от хоста...\nХост должен нажать СТАРТ в своей игре.");
            }, 800);
        } catch (Exception e) {
            lobbyStatus.setText("Не удалось подключиться: " + e.getMessage());
        }
    }

    void showLobby(String text) {
        lobbyPanel = new LinearLayout(this);
        lobbyPanel.setOrientation(LinearLayout.VERTICAL);
        lobbyPanel.setBackgroundColor(0xEE0B0E1A);
        lobbyPanel.setGravity(Gravity.CENTER);
        lobbyStatus = new TextView(this);
        lobbyStatus.setText(text);
        lobbyStatus.setTextColor(0xFFFFFFFF);
        lobbyStatus.setTextSize(18);
        lobbyStatus.setGravity(Gravity.CENTER);
        lobbyStatus.setPadding(40, 20, 40, 20);
        lobbyPanel.addView(lobbyStatus);
        if (isHost) {
            Button start = new Button(this);
            start.setText("СТАРТ ИГРЫ");
            start.setOnClickListener(v -> launchMatch());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = 30;
            lobbyPanel.addView(start, lp);
        }
        FrameLayout root = (FrameLayout) findViewById(android.R.id.content);
        root.addView(lobbyPanel, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void launchMatch() {
        if (gameStarted) return;
        List<Net.Conn> peers = server != null ? server.clients : new ArrayList<>();
        List<String[]> specs = new ArrayList<>();
        specs.add(new String[]{"0", "0", String.valueOf(myHero), myNick});
        int pid = 1;
        int team = 1;
        for (Net.Conn c : peers) {
            int ht = c.heroType;
            specs.add(new String[]{String.valueOf(pid), String.valueOf(team), String.valueOf(ht), c.nick});
            c.pid = pid;
            team = team == 1 ? 0 : 1;
            pid++;
        }
        game.setup(mode, diff, specs.toArray(new String[0][]));
        myPid = 0;
        game.myPid = 0;
        gameStarted = true;
        ((FrameLayout) findViewById(android.R.id.content)).removeView(lobbyPanel);
        lobbyPanel = null;
        try {
            JSONArray arr = new JSONArray();
            for (String[] s : specs) {
                JSONArray row = new JSONArray();
                for (String v : s) row.put(v);
                arr.put(row);
            }
            for (Net.Conn c : server.clients) {
                JSONObject start = new JSONObject();
                start.put("t", "start");
                start.put("mode", mode);
                start.put("diff", diff);
                start.put("pid", c.pid);
                start.put("specs", arr);
                c.send(start);
            }
        } catch (Exception ignored) {
        }
    }

    String diffName(int d) {
        return d >= 2 ? "сложная" : (d == 1 ? "средняя" : "лёгкая");
    }

    @Override
    public void moveInput(float dx, float dy) {
        lastDx = dx;
        lastDy = dy;
        if (!gameStarted || game == null) return;
        Unit me = game.heroByPid(myPid);
        if (me != null && !isClientSide()) {
            if (me.dead) {
                me.moveX = 0;
                me.moveY = 0;
            } else {
                me.moveX = dx;
                me.moveY = dy;
            }
        } else if (me != null) {
            me.moveX = dx;
            me.moveY = dy;
        }
    }

    boolean isClientSide() {
        return client != null;
    }

    @Override
    public void setAttack(boolean on) {
        if (!gameStarted || game == null) return;
        if (isClientSide()) {
            sendJson(msg("atk", "on", on ? 1 : 0));
        } else {
            Unit me = game.heroByPid(myPid);
            if (me != null) me.attackHold = on;
        }
    }

    @Override
    public void castSkill(int idx, float wx, float wy) {
        if (!gameStarted || game == null) return;
        if (isClientSide()) {
            try {
                JSONObject o = msg("sk", "i", idx);
                o.put("x", wx);
                o.put("y", wy);
                client.send(o);
                Unit me = game.heroByPid(myPid);
                if (me != null) {
                    me.skillCd[idx] = 6;
                    synchronized (game.fxs) {
                        game.fxs.add(new Fx(Fx.RING, me.x, me.y, 90, 0xFF88FFCC, 0.4f, ""));
                    }
                }
            } catch (Exception ignored) {
            }
        } else {
            game.useSkill(game.heroByPid(myPid), idx, wx, wy);
        }
    }

    @Override
    public void requestRecall() {
        if (!gameStarted || game == null) return;
        if (isClientSide()) {
            sendJson(msg("recall", "v", 1));
        } else {
            game.tryRecall(myPid);
        }
    }

    @Override
    public void buyItem(int idx) {
        if (!gameStarted || game == null) return;
        if (isClientSide()) {
            sendJson(msg("buy", "i", idx));
        } else {
            game.buyItem(game.heroByPid(myPid), idx);
        }
    }

    @Override
    public void openChat() {
        if (!gameStarted) return;
        EditText input = new EditText(this);
        input.setHint("Сообщение или #ZHDADMIN help");
        new AlertDialog.Builder(this)
                .setTitle("Чат / Консоль")
                .setView(input)
                .setPositiveButton("Отправить", (d, w) -> {
                    String m = input.getText().toString().trim();
                    if (!m.isEmpty()) sendChat(m);
                })
                .setNegativeButton("Закрыть", null)
                .show();
    }

    void sendChat(String m) {
        if (isClientSide()) {
            sendJson(msg("chat", "m", m));
            game.chats.add(myNick + ": " + m);
        } else {
            game.chat(myPid, m);
        }
    }

    @Override
    public void onExitToMenu() {
        countStats();
        finish();
    }

    void countStats() {
        if (overCounted || game == null || !gameStarted) return;
        overCounted = true;
        Unit me = game.heroByPid(myPid);
        if (me != null) {
            profile.kills += me.kills;
            profile.deaths += me.deaths;
        }
        if (game.over) {
            boolean won = me != null && game.winner == me.team;
            if (won) profile.wins++;
            else profile.losses++;
            profile.applyResult(won);
        }
        profile.matches++;
        profile.saveStats();
    }

    JSONObject msg(String t, String k, int v) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", t);
            o.put(k, v);
            o.put("uid", myUid);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    JSONObject msg(String t, String k, String v) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", t);
            o.put(k, v);
            o.put("uid", myUid);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    void sendJson(JSONObject o) {
        if (client != null) client.send(o);
    }

    @Override
    public void onLine(JSONObject o) {
        String t = o.optString("t");
        if (isHost) handleHost(o, t);
        else handleClient(o, t);
    }

    void handleHost(JSONObject o, String t) {
        switch (t) {
            case "hello": {
                int hero = o.optInt("hero", 0);
                for (Net.Conn c : server.clients) {
                    if (c.uid.equals(o.optString("uid"))) {
                        c.heroType = hero;
                        c.nick = o.optString("nick", c.nick);
                    }
                }
                ui.post(this::refreshLobby);
                break;
            }
            case "mv": {
                Unit h = game.heroByPid(findPidByUid(o.optString("uid")));
                if (h != null) {
                    h.moveX = (float) o.optDouble("dx", 0);
                    h.moveY = (float) o.optDouble("dy", 0);
                }
                break;
            }
            case "atk": {
                Unit h = game.heroByPid(findPidByUid(o.optString("uid")));
                if (h != null) h.attackHold = o.optInt("on", 0) == 1;
                break;
            }
            case "sk": {
                Unit h = game.heroByPid(findPidByUid(o.optString("uid")));
                if (h != null) game.useSkill(h, o.optInt("i", 0), (float) o.optDouble("x"), (float) o.optDouble("y"));
                break;
            }
            case "buy": {
                Unit h = game.heroByPid(findPidByUid(o.optString("uid")));
                if (h != null) game.buyItem(h, o.optInt("i", 0));
                break;
            }
            case "recall": {
                game.tryRecall(findPidByUid(o.optString("uid")));
                break;
            }
            case "chat": {
                Unit h = game.heroByPid(findPidByUid(o.optString("uid")));
                int pid = findPidByUid(o.optString("uid"));
                game.chat(pid, o.optString("m"));
                break;
            }
        }
    }

    int findPidByUid(String uid) {
        if (server == null) return -1;
        for (Net.Conn c : server.clients) if (c.uid.equals(uid)) return c.pid;
        return -1;
    }

    void handleClient(JSONObject o, String t) {
        switch (t) {
            case "start": {
                mode = o.optInt("mode", 3);
                diff = o.optInt("diff", 1);
                myPid = o.optInt("pid", 1);
                List<String[]> specs = new ArrayList<>();
                try {
                    JSONArray arr = o.getJSONArray("specs");
                    for (int i = 0; i < arr.length(); i++) {
                        JSONArray row = arr.getJSONArray(i);
                        specs.add(new String[]{row.getString(0), row.getString(1), row.getString(2), row.getString(3)});
                    }
                } catch (Exception ignored) {
                }
                String[][] sp = specs.toArray(new String[0][]);
                ui.post(() -> {
                    game.setup(mode, diff, sp);
                    game.isClient = true;
                    game.myPid = myPid;
                    gameStarted = true;
                    if (lobbyPanel != null) {
                        ((FrameLayout) findViewById(android.R.id.content)).removeView(lobbyPanel);
                        lobbyPanel = null;
                    }
                });
                break;
            }
            case "s": {
                applySnapshot(o);
                break;
            }
            case "chat": {
                String line = o.optString("m");
                if (!line.isEmpty()) game.chats.add(line);
                break;
            }
        }
    }

    void applySnapshot(JSONObject o) {
        if (!gameStarted) return;
        try {
            synchronized (game.units) {
            JSONArray us = o.getJSONArray("u");
                for (int i = 0; i < us.length(); i++) {
                    JSONArray e = us.getJSONArray(i);
                    int id = e.getInt(0);
                    Unit u = game.unitById(id);
                    if (u == null) {
                        u = new Unit();
                        u.id = id;
                        u.type = e.getInt(1);
                        u.team = e.getInt(2);
                        u.r = u.type == Unit.TOWER ? 80 : (u.type == Unit.BASE ? 130 : (u.type == Unit.CAMP ? 55 : 38));
                        game.units.add(u);
                    }
                    u.tx = (float) e.getDouble(3);
                    u.ty = (float) e.getDouble(4);
                    u.hp = (float) e.getDouble(5);
                    u.dead = e.getInt(7) == 1;
                    if (u.type == Unit.MINION) u.kind = e.getInt(8);
                }
            }
            synchronized (game.heroes) {
            JSONArray hs = o.getJSONArray("h");
            for (int i = 0; i < hs.length(); i++) {
                JSONArray e = hs.getJSONArray(i);
                int id = e.getInt(0);
                Unit h = game.unitById(id);
                if (h == null) {
                    h = new Unit();
                    h.id = id;
                    h.isHero = true;
                    h.r = 60;
                    game.units.add(h);
                    game.heroes.add(h);
                }
                h.pid = e.getInt(1);
                h.team = e.getInt(2);
                h.heroType = e.getInt(3);
                h.nick = e.getString(4);
                h.level = e.getInt(5);
                h.gold = e.getInt(6);
                h.kills = e.getInt(7);
                h.deaths = e.getInt(8);
                h.hp = (float) e.getDouble(9);
                h.maxHp = (float) e.getDouble(10);
                h.mana = (float) e.getDouble(11);
                h.maxMana = (float) e.getDouble(12);
                for (int k = 0; k < 3; k++) h.skillCd[k] = (float) e.getDouble(13 + k);
                h.respawn = (float) e.getDouble(16);
                h.dead = e.getInt(17) == 1;
                h.shield = (float) e.getDouble(18);
                h.invisUntil = (float) e.getDouble(19) > 0 ? game.time + (float) e.getDouble(19) : 0;
                h.tx = (float) e.getDouble(20);
                h.ty = (float) e.getDouble(21);
                if (e.length() > 24) {
                    h.redBuffT = (float) e.getDouble(22);
                    h.blueBuffT = (float) e.getDouble(23);
                    h.recallT = (float) e.getDouble(24);
                }
            }
            }
            JSONArray ps = o.getJSONArray("p");
            synchronized (game.projs) {
                game.projs.clear();
                for (int i = 0; i < ps.length(); i++) {
                    JSONArray e = ps.getJSONArray(i);
                    Proj pr = new Proj((float) e.getDouble(0), (float) e.getDouble(1), (float) e.getDouble(0) + 1, (float) e.getDouble(1), 0, 0, -1, 0, 1e9f, e.getInt(2));
                    game.projs.add(pr);
                }
            }
            JSONArray ev = o.getJSONArray("ev");
            for (int i = evSent; i < ev.length(); i++) game.events.add(ev.getString(i));
            evSent = ev.length();
            JSONArray cs = o.getJSONArray("cs");
            for (int i = chatSent; i < cs.length(); i++) {
                String line = cs.getString(i);
                if (!game.chats.contains(line)) game.chats.add(line);
            }
            chatSent = cs.length();
            if (o.has("ov")) {
                JSONArray ov = o.getJSONArray("ov");
                game.over = ov.getInt(0) == 1;
                game.winner = ov.getInt(1);
            }
        } catch (Exception ignored) {
        }
    }

    void broadcastSnapshot() {
        if (!isHost || !gameStarted || server == null) return;
        try {
            JSONObject o = new JSONObject();
            o.put("t", "s");
            o.put("tm", game.time);
            JSONArray us = new JSONArray();
            for (Unit u : game.units) {
                if (u.isHero) continue;
                JSONArray e = new JSONArray();
                e.put(u.id);
                e.put(u.type);
                e.put(u.team);
                e.put(Math.round(u.x * 10) / 10.0);
                e.put(Math.round(u.y * 10) / 10.0);
                e.put(Math.round(u.hp));
                e.put(Math.round(u.maxHp));
                e.put(u.dead ? 1 : 0);
                e.put(u.kind);
                us.put(e);
            }
            o.put("u", us);
            JSONArray hs = new JSONArray();
            for (Unit h : game.heroes) {
                JSONArray e = new JSONArray();
                e.put(h.id);
                e.put(h.pid);
                e.put(h.team);
                e.put(h.heroType);
                e.put(h.nick);
                e.put(h.level);
                e.put(h.gold);
                e.put(h.kills);
                e.put(h.deaths);
                e.put(Math.round(h.hp));
                e.put(Math.round(h.maxHp));
                e.put(Math.round(h.mana));
                e.put(Math.round(h.maxMana));
                for (int k = 0; k < 3; k++) e.put(Math.round(h.skillCd[k] * 10) / 10.0);
                e.put(Math.round(h.respawn * 10) / 10.0);
                e.put(h.dead ? 1 : 0);
                e.put(Math.round(h.shield));
                e.put(h.invisible(game.time) ? Math.max(0, Math.round((h.invisUntil - game.time) * 10) / 10.0) : 0);
                e.put(Math.round(h.x * 10) / 10.0);
                e.put(Math.round(h.y * 10) / 10.0);
                e.put(Math.round(h.redBuffT));
                e.put(Math.round(h.blueBuffT));
                e.put(Math.round(h.recallT * 10) / 10.0);
                hs.put(e);
            }
            o.put("h", hs);
            JSONArray ps = new JSONArray();
            synchronized (game.projs) {
                for (Proj pr : game.projs) {
                    JSONArray e = new JSONArray();
                    e.put(Math.round(pr.x));
                    e.put(Math.round(pr.y));
                    e.put(pr.kind);
                    ps.put(e);
                }
            }
            o.put("p", ps);
            o.put("ev", new JSONArray(game.events));
            o.put("cs", new JSONArray(game.chats));
            JSONArray ov = new JSONArray();
            ov.put(game.over ? 1 : 0);
            ov.put(game.winner);
            o.put("ov", ov);
            server.broadcast(o);
        } catch (Exception ignored) {
        }
    }

    void refreshLobby() {
        if (lobbyStatus == null || server == null) return;
        StringBuilder sb = new StringBuilder();
        sb.append("ЛОББИ. Ваш IP: ").append(Net.localIp()).append("\n");
        sb.append("Игроки: ").append(1 + server.clients.size()).append(" / ").append(mode).append("\n");
        sb.append(myNick).append(" (вы)\n");
        for (Net.Conn c : server.clients) sb.append(c.nick).append("\n");
        sb.append("\nСвободные места займут боты. Поделитесь IP с другом или ждите авто-поиск в Wi-Fi сети.");
        lobbyStatus.setText(sb.toString());
        if (advertiser != null) {
            advertiser.stop();
            advertiser = new Net.Advertiser();
            advertiser.start(myNick, 1 + server.clients.size());
        }
    }

    @Override
    public void onPeerJoined(int pid, String nick, String uid) {
        profile.rememberPeer(uid, nick, "");
        ui.post(this::refreshLobby);
    }

    @Override
    public void onDisconnected() {
        ui.post(() -> {
            if (lobbyStatus != null && !gameStarted) lobbyStatus.setText("Игрок отключился");
        });
    }

    Runnable hudRunner = new Runnable() {
        @Override
        public void run() {
            if (hud != null) hud.frame();
            ui.postDelayed(this, 16);
        }
    };

    @Override
    protected void onResume() {
        super.onResume();
        ui.postDelayed(snapRunner, 100);
        ui.postDelayed(moveRunner, 100);
        ui.postDelayed(hudRunner, 16);
    }

    Runnable snapRunner = new Runnable() {
        @Override
        public void run() {
            broadcastSnapshot();
            ui.postDelayed(this, 100);
        }
    };

    Runnable moveRunner = new Runnable() {
        @Override
        public void run() {
            if (isClientSide() && gameStarted) {
                sendJson(msg2("mv", "dx", lastDx, "dy", lastDy));
            }
            ui.postDelayed(this, 100);
        }
    };

    JSONObject msg2(String t, String k1, double v1, String k2, double v2) {
        try {
            JSONObject o = new JSONObject();
            o.put("t", t);
            o.put(k1, v1);
            o.put(k2, v2);
            o.put("uid", myUid);
            return o;
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        ui.removeCallbacks(snapRunner);
        ui.removeCallbacks(moveRunner);
        ui.removeCallbacks(hudRunner);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        countStats();
        if (server != null) server.stop();
        if (client != null) client.stop();
        if (advertiser != null) advertiser.stop();
    }

    @Override
    public void onBackPressed() {
        countStats();
        super.onBackPressed();
    }
}
