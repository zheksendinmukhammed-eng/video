package com.zhek.mobilearena;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;

public class GameView extends SurfaceView implements SurfaceHolder.Callback, Runnable {
    public interface Bridge {
        void moveInput(float dx, float dy);
        void setAttack(boolean on);
        void castSkill(int idx, float wx, float wy);
        void buyItem(int idx);
        void openChat();
        void onExitToMenu();
    }

    Bridge bridge;
    Game game;
    Thread thread;
    volatile boolean running;
    long lastT;
    float camX = 2000, camY = 2000;
    float scale = 1;

    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);
    Paint pBar = new Paint(Paint.ANTI_ALIAS_FLAG);
    RectF rf = new RectF();

    int joyPid = -1;
    float joyBaseX, joyBaseY, joyDx, joyDy;
    boolean attackHeld;
    int skillHeld = -1;
    boolean shopOpen;
    boolean chatOpen;
    boolean overTapped;
    long overShownAt;

    public GameView(GameActivity act, Game g) {
        super(act);
        bridge = act;
        game = g;
        getHolder().addCallback(this);
        setFocusable(true);
        pText.setTextAlign(Paint.Align.CENTER);
    }

    @Override
    public void surfaceCreated(SurfaceHolder holder) {
        running = true;
        lastT = System.nanoTime();
        thread = new Thread(this);
        thread.start();
    }

    @Override
    public void surfaceChanged(SurfaceHolder holder, int format, int w, int h) {
    }

    @Override
    public void surfaceDestroyed(SurfaceHolder holder) {
        running = false;
        try { thread.join(); } catch (Exception ignored) {}
    }

    @Override
    public void run() {
        while (running) {
            long now = System.nanoTime();
            float dt = Math.min(0.05f, (now - lastT) / 1e9f);
            lastT = now;
            if (!game.over) {
                if (game.isClient) game.tickClient(dt);
                else game.tick(dt);
            }
            followCam(dt);
            Canvas c = null;
            try {
                c = getHolder().lockCanvas();
                if (c != null) {
                    synchronized (getHolder()) {
                        drawAll(c);
                    }
                }
            } finally {
                if (c != null) getHolder().unlockCanvasAndPost(c);
            }
            long frame = System.nanoTime() - now;
            long sleep = 16 - frame / 1000000;
            if (sleep > 0) {
                try { Thread.sleep(sleep); } catch (Exception ignored) {}
            }
        }
    }

    void followCam(float dt) {
        Unit h = game.myHero();
        float tx, ty;
        if (h != null) { tx = h.x; ty = h.y; } else { tx = 2000; ty = 2000; }
        float k = Math.min(1, dt * 6);
        camX += (tx - camX) * k;
        camY += (ty - camY) * k;
        float halfW = getWidth() / 2 / scale, halfH = getHeight() / 2 / scale;
        camX = Math.max(halfW - 400, Math.min(C.WORLD - halfW + 400, camX));
        camY = Math.max(halfH - 400, Math.min(C.WORLD - halfH + 400, camY));
    }

    float sx(float wx) { return (wx - camX) * scale + getWidth() / 2f; }
    float sy(float wy) { return (wy - camY) * scale + getHeight() / 2f; }
    float wx(float px) { return (px - getWidth() / 2f) / scale + camX; }
    float wy(float py) { return (py - getHeight() / 2f) / scale + camY; }

    void drawAll(Canvas c) {
        int w = getWidth(), h = getHeight();
        if (scale == 1) scale = h / 1050f * 1.05f;
        c.drawColor(0xFF0D1410);
        drawGround(c);
        for (LanePath lp : lanePaths()) drawLane(c, lp);
        for (Unit u : game.units) {
            if (u.dead) continue;
            if (u.type == Unit.TOWER) drawTower(c, u);
            else if (u.type == Unit.BASE) drawBase(c, u);
            else if (u.type == Unit.CAMP) drawCamp(c, u);
        }
        for (Unit u : game.units) {
            if (u.dead) continue;
            if (u.type == Unit.MINION) drawMinion(c, u);
        }
        synchronized (game.projs) {
            for (Proj pr : game.projs) {
                p.setColor(projColor(pr));
                c.drawCircle(sx(pr.x), sy(pr.y), 9 * scale, p);
            }
        }
        for (Unit u : game.heroes) {
            if (u.dead) continue;
            drawHero(c, u);
        }
        synchronized (game.fxs) {
            for (Fx f : game.fxs) drawFx(c, f);
        }
        drawHud(c);
    }

    int projColor(Proj pr) {
        switch (pr.kind) {
            case 2: return 0xFFB26FFF;
            case 3: return 0xFFFF8A3D;
            case 1: return 0xFFFFE08A;
            default: return 0xFFFF9B9B;
        }
    }

    void drawGround(Canvas c) {
        float s = scale;
        float x0 = sx(0), y0 = sy(0);
        p.setColor(0xFF15251A);
        c.drawRect(sx(0), sy(0), sx(C.WORLD), sy(C.WORLD), p);
        p.setColor(0xFF1A2F20);
        p.setStrokeWidth(2);
        for (int i = 0; i <= 10; i++) {
            c.drawLine(sx(i * 400f), sy(0), sx(i * 400f), sy(C.WORLD), p);
            c.drawLine(sx(0), sy(i * 400f), sx(C.WORLD), sy(i * 400f), p);
        }
        p.setColor(0x33FFD34D);
        c.drawCircle(sx(2000), sy(2000), 170 * s, p);
    }

    static class LanePath {
        float[][] pts;
    }

    java.util.List<LanePath> lanePaths() {
        java.util.List<LanePath> out = new java.util.ArrayList<>();
        for (float[][] wps : Game.LANES) {
            LanePath lp = new LanePath();
            lp.pts = wps;
            out.add(lp);
        }
        return out;
    }

    void drawLane(Canvas c, LanePath lp) {
        p.setColor(0x66374A2B);
        p.setStrokeWidth(150 * scale);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 1; i < lp.pts.length; i++) {
            c.drawLine(sx(lp.pts[i - 1][0]), sy(lp.pts[i - 1][1]), sx(lp.pts[i][0]), sy(lp.pts[i][1]), p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    void bar(Canvas c, float x, float y, float wd, float hgt, float frac, int color) {
        p.setColor(0xFF20242C);
        c.drawRect(x - 2, y - 2, x + wd + 2, y + hgt + 2, p);
        p.setColor(0xFF39404A);
        c.drawRect(x, y, x + wd, y + hgt, p);
        if (frac > 0) {
            p.setColor(color);
            c.drawRect(x, y, x + wd * Math.min(1, frac), y + hgt, p);
        }
    }

    void drawTower(Canvas c, Unit u) {
        float x = sx(u.x), y = sy(u.y), s = scale;
        p.setColor(0xFF3A4250);
        c.drawCircle(x, y, u.r * s, p);
        p.setColor(C.teamColor(u.team));
        c.drawCircle(x, y, u.r * s * 0.62f, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x, y, u.r * s * 0.25f, p);
        bar(c, x - 70 * s, y - u.r * s - 26 * s, 140 * s, 12 * s, u.hp / u.maxHp, 0xFF7BC97B);
    }

    void drawBase(Canvas c, Unit u) {
        float x = sx(u.x), y = sy(u.y), s = scale;
        p.setColor(C.teamColor(u.team));
        p.setAlpha(60);
        c.drawCircle(x, y, u.r * s * 1.5f, p);
        p.setAlpha(255);
        c.drawCircle(x, y, u.r * s, p);
        p.setColor(0xFFFFFFFF);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(40 * s);
        c.drawText(u.team == 0 ? "БАЗА" : "БАЗА", x, y + 14 * s, p);
        bar(c, x - 110 * s, y - u.r * s - 30 * s, 220 * s, 14 * s, u.hp / u.maxHp, 0xFF7BC97B);
    }

    void drawCamp(Canvas c, Unit u) {
        float x = sx(u.x), y = sy(u.y), s = scale;
        p.setColor(0xFF7A6B3A);
        c.drawCircle(x, y, u.r * s, p);
        p.setColor(0xFFB0A050);
        c.drawCircle(x, y, u.r * s * 0.5f, p);
        bar(c, x - 55 * s, y - u.r * s - 20 * s, 110 * s, 9 * s, u.hp / u.maxHp, 0xFFD9C25A);
    }

    void drawMinion(Canvas c, Unit u) {
        float x = sx(u.x), y = sy(u.y), s = scale;
        p.setColor(u.kind == 1 ? 0xFFB9C4CF : 0xFF98A4AF);
        c.drawCircle(x, y, u.r * s * 0.8f, p);
        p.setColor(C.teamColor(u.team));
        c.drawCircle(x, y, u.r * s * 0.45f, p);
        bar(c, x - 34 * s, y - u.r * s - 16 * s, 68 * s, 8 * s, u.hp / u.maxHp, 0xFF7BC97B);
    }

    void drawHero(Canvas c, Unit u) {
        float x = sx(u.x), y = sy(u.y), s = scale;
        boolean my = u.pid == game.myPid;
        boolean invis = u.invisible(game.time);
        if (invis) p.setAlpha(70);
        if (my) {
            p.setColor(0x66FFD34D);
            c.drawCircle(x, y, 92 * s, p);
        }
        p.setColor(0xFF141821);
        c.drawCircle(x, y, u.r * s * 1.18f, p);
        p.setColor(C.HERO_COLORS[u.heroType]);
        c.drawCircle(x, y, u.r * s, p);
        p.setColor(C.teamColor(u.team));
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(9 * s);
        c.drawCircle(x, y, u.r * s * 1.18f, p);
        p.setStyle(Paint.Style.FILL);
        p.setAlpha(255);
        if (u.shield > 0) {
            p.setColor(0x88FFE07A);
            c.drawCircle(x, y, u.r * s * 1.35f, p);
        }
        p.setColor(0xFFFFFFFF);
        pText.setTextSize(26 * s);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setColor(my ? 0xFFFFD34D : 0xFFE8ECF2);
        c.drawText(u.nick, x, y + u.r * s + 42 * s, pText);
        pText.setColor(0xFFB9C4CF);
        c.drawText("ур." + u.level, x, y + u.r * s + 74 * s, pText);
        bar(c, x - 80 * s, y - u.r * s - 40 * s, 160 * s, 13 * s, u.hp / u.maxHp, 0xFF7BC97B);
        bar(c, x - 80 * s, y - u.r * s - 22 * s, 160 * s, 9 * s, u.mana / u.maxMana, 0xFF5A7BFF);
        if (u.dead) {
            p.setAlpha(255);
        }
    }

    void drawFx(Canvas c, Fx f) {
        float k = f.t / f.life;
        if (f.kind == Fx.TEXT) {
            pText.setColor(f.color);
            pText.setTextSize(f.size * scale);
            pText.setAlpha((int) (255 * (1 - k)));
            pText.setTextAlign(Paint.Align.CENTER);
            c.drawText(f.text, sx(f.x), sy(f.y) - k * 60 * scale, pText);
            pText.setAlpha(255);
        } else if (f.kind == Fx.RING) {
            p.setColor(f.color);
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(8 * scale);
            p.setAlpha((int) (255 * (1 - k)));
            c.drawCircle(sx(f.x), sy(f.y), f.size * scale * (0.4f + k), p);
            p.setStyle(Paint.Style.FILL);
            p.setAlpha(255);
        } else {
            p.setColor(f.color);
            p.setAlpha((int) (150 * (1 - k)));
            c.drawCircle(sx(f.x), sy(f.y), f.size * scale * (0.5f + k * 0.6f), p);
            p.setAlpha(255);
        }
    }

    void drawHud(Canvas c) {
        int w = getWidth(), h = getHeight();
        Unit me = game.myHero();
        drawMinimap(c);
        drawKillfeed(c);
        drawJoystick(c);

        float ax = w - 150, ay = h - 150;
        p.setColor(attackHeld ? 0x66FF5555 : 0x55FF5555);
        c.drawCircle(ax, ay, 95, p);
        p.setColor(0xFFFFFFFF);
        pText.setTextSize(46);
        pText.setColor(0xFFFFFFFF);
        c.drawText("АТАКА", ax, ay + 16, pText);

        float[][] sk = {{w - 330, h - 100}, {w - 395, h - 260}, {w - 240, h - 350}};
        for (int i = 0; i < 3; i++) {
            float bx = sk[i][0], by = sk[i][1];
            boolean ready = me != null && !me.dead && me.skillCd[i] <= 0 && me.mana >= 60;
            p.setColor(ready ? 0x883B6FFF : 0x552A3350);
            c.drawCircle(bx, by, 72, p);
            p.setColor(0xFFE8ECF2);
            pText.setTextSize(30);
            pText.setColor(0xFFFFFFFF);
            c.drawText(C.SKILL_NAMES[me != null ? me.heroType : 0][i], bx, by + 10, pText);
            if (me != null && me.skillCd[i] > 0) {
                p.setColor(0xAA000000);
                c.drawCircle(bx, by, 72, p);
                pText.setTextSize(40);
                pText.setColor(0xFFFFD34D);
                c.drawText(String.valueOf((int) Math.ceil(me.skillCd[i])), bx, by + 14, pText);
            }
        }

        if (me != null) {
            bar(c, 20, h - 40, 420, 20, me.hp / me.maxHp, 0xFF7BC97B);
            bar(c, 20, h - 16, 420, 10, me.mana / me.maxMana, 0xFF5A7BFF);
            pText.setTextAlign(Paint.Align.LEFT);
            pText.setTextSize(26);
            pText.setColor(0xFFFFFFFF);
            c.drawText(me.nick + "  ур." + me.level, 24, h - 48, pText);
            pText.setColor(0xFFFFD34D);
            c.drawText(me.gold + " зол.", 460, h - 22, pText);
        }

        pText.setTextAlign(Paint.Align.RIGHT);
        pText.setTextSize(30);
        pText.setColor(0xFFFFFFFF);
        int t = (int) game.time;
        c.drawText(String.format("%02d:%02d", t / 60, t % 60), w - 20, 44, pText);
        if (me != null) {
            pText.setTextSize(24);
            pText.setColor(0xFFB9C4CF);
            c.drawText(me.kills + "/" + me.deaths + "/" + me.assists, w - 20, 78, pText);
        }

        p.setColor(0x883B6FFF);
        c.drawCircle(w - 60, 140, 44, p);
        p.setColor(0xFFFFFFFF);
        pText.setTextSize(22);
        pText.setColor(0xFFFFFFFF);
        c.drawText("МАГАЗ", w - 60, 148, pText);
        p.setColor(0x883B9F6F);
        c.drawCircle(w - 170, 140, 44, p);
        c.drawText("ЧАТ", w - 170, 148, pText);

        if (shopOpen) drawShop(c);
        if (chatOpen) drawChat(c);
        if (me != null && me.dead) {
            p.setColor(0x88000000);
            c.drawRect(0, 0, w, h, p);
            pText.setTextSize(56);
            pText.setColor(0xFFFF6A5A);
            pText.setTextAlign(Paint.Align.CENTER);
            c.drawText("ВОЗРОЖДЕНИЕ: " + (int) Math.ceil(me.respawn), w / 2f, h / 2f, pText);
        }
        if (game.over) {
            if (overShownAt == 0) overShownAt = System.currentTimeMillis();
            p.setColor(0xAA000000);
            c.drawRect(0, 0, w, h, p);
            boolean won = me != null && game.winner == me.team;
            pText.setTextSize(72);
            pText.setColor(won ? 0xFFFFD34D : 0xFFFF6A5A);
            pText.setTextAlign(Paint.Align.CENTER);
            c.drawText(won ? "ПОБЕДА!" : "ПОРАЖЕНИЕ", w / 2f, h / 2f - 40, pText);
            pText.setTextSize(36);
            pText.setColor(0xFFE8ECF2);
            c.drawText("Нажмите, чтобы выйти в меню", w / 2f, h / 2f + 40, pText);
        }
    }

    void drawMinimap(Canvas c) {
        float size = 250;
        float pad = 16;
        float k = size / C.WORLD;
        p.setColor(0x99000000);
        c.drawRect(pad - 4, pad - 4, pad + size + 4, pad + size + 4, p);
        p.setColor(0xFF15251A);
        c.drawRect(pad, pad, pad + size, pad + size, p);
        for (LanePath lp : lanePaths()) {
            p.setColor(0x55374A2B);
            p.setStrokeWidth(14);
            for (int i = 1; i < lp.pts.length; i++) {
                c.drawLine(pad + lp.pts[i - 1][0] * k, pad + lp.pts[i - 1][1] * k, pad + lp.pts[i][0] * k, pad + lp.pts[i][1] * k, p);
            }
        }
        for (Unit u : game.units) {
            if (u.dead) continue;
            if (u.isHero && u.invisible(game.time) && u.pid != game.myPid) continue;
            float mx = pad + u.x * k, my = pad + u.y * k;
            p.setColor(u.pid == game.myPid ? 0xFFFFD34D : C.teamColor(u.team));
            float rr = u.isHero ? 7 : (u.type == Unit.MINION ? 3 : 6);
            c.drawCircle(mx, my, rr, p);
        }
        p.setColor(0xFFFFD34D);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(3);
        Unit me = game.myHero();
        if (me != null && !me.dead) c.drawCircle(pad + me.x * k, pad + me.y * k, 10, p);
        p.setStyle(Paint.Style.FILL);
    }

    void drawKillfeed(Canvas c) {
        int w = getWidth();
        pText.setTextAlign(Paint.Align.RIGHT);
        pText.setTextSize(24);
        int n = Math.min(5, game.events.size());
        for (int i = 0; i < n; i++) {
            String e = game.events.get(game.events.size() - n + i);
            pText.setColor(0xFFE8ECF2);
            c.drawText(e, w - 20, 130 + i * 32, pText);
        }
    }

    void drawJoystick(Canvas c) {
        float bx = joyPid >= 0 ? joyBaseX : 170;
        float by = joyPid >= 0 ? joyBaseY : getHeight() - 170;
        p.setColor(0x44FFFFFF);
        c.drawCircle(bx, by, 140, p);
        p.setColor(0x77FFFFFF);
        c.drawCircle(bx + joyDx * 90, by + joyDy * 90, 62, p);
    }

    void drawShop(Canvas c) {
        int w = getWidth(), h = getHeight();
        p.setColor(0xEE10141E);
        float px = w / 2f - 360, py = h / 2f - 300;
        c.drawRect(px, py, px + 720, py + 600, p);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(40);
        pText.setColor(0xFFFFD34D);
        c.drawText("МАГАЗИН", w / 2f, py + 60, pText);
        Unit me = game.myHero();
        for (int i = 0; i < C.SHOP_COUNT; i++) {
            int col = i % 2, row = i / 2;
            float bx = px + 60 + col * 330, by = py + 110 + row * 150;
            boolean can = me != null && me.gold >= C.SHOP_COST[i] && me.items < 6 && !me.dead;
            p.setColor(can ? 0xFF2A3350 : 0xFF1A1E28);
            c.drawRect(bx, by, bx + 300, by + 120, p);
            pText.setTextSize(30);
            pText.setColor(0xFFFFFFFF);
            pText.setTextAlign(Paint.Align.LEFT);
            c.drawText(C.SHOP_NAMES[i], bx + 16, by + 40, pText);
            pText.setTextSize(22);
            pText.setColor(0xFFB9C4CF);
            c.drawText(C.SHOP_DESC[i], bx + 16, by + 72, pText);
            pText.setColor(0xFFFFD34D);
            c.drawText(C.SHOP_COST[i] + " з.", bx + 16, by + 104, pText);
        }
        if (me != null) {
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(26);
            pText.setColor(0xFFE8ECF2);
            c.drawText("Золото: " + me.gold + "   Куплено: " + me.items + "/6   (нажмите вне окна, чтобы закрыть)", w / 2f, py + 580, pText);
        }
    }

    void drawChat(Canvas c) {
        int w = getWidth(), h = getHeight();
        float px = 16, pw = Math.min(640, w * 0.55f);
        float ph = 320;
        float py = h - ph - 130;
        p.setColor(0xB310141E);
        c.drawRect(px, py, px + pw, py + ph, p);
        pText.setTextAlign(Paint.Align.LEFT);
        pText.setTextSize(22);
        int n = Math.min(10, game.chats.size());
        for (int i = 0; i < n; i++) {
            String s = game.chats.get(game.chats.size() - n + i);
            pText.setColor(s.startsWith("#sys#") ? 0xFFFFD34D : 0xFFE8ECF2);
            if (s.startsWith("#sys#")) s = s.substring(5);
            c.drawText(s, px + 12, py + 34 + i * 30, pText);
        }
        pText.setTextSize(20);
        pText.setColor(0xFF8A93A5);
        c.drawText("Введите #ZHDADMIN help в чате для команд", px + 12, py + ph - 10, pText);
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        int act = ev.getActionMasked();
        int pi = ev.getActionIndex();
        float x = ev.getX(pi), y = ev.getY(pi);
        int w = getWidth(), h = getHeight();
        switch (act) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (game.over) {
                    if (System.currentTimeMillis() - overShownAt > 1200) bridge.onExitToMenu();
                    return true;
                }
                if (shopOpen) {
                    if (x > w / 2f - 360 && x < w / 2f + 360 && y > h / 2f - 300 && y < h / 2f + 300) {
                        int col = (int) ((x - (w / 2f - 360) - 60) / 330);
                        int row = (int) ((y - (h / 2f - 300) - 110) / 150);
                        if (col >= 0 && col < 2 && row >= 0 && row < 3) bridge.buyItem(row * 2 + col);
                    } else shopOpen = false;
                    return true;
                }
                if (hit(x, y, w - 60, 140, 44)) { shopOpen = true; return true; }
                if (hit(x, y, w - 170, 140, 44)) { chatOpen = !chatOpen; bridge.openChat(); return true; }
                float[][] sk = {{w - 330, h - 100}, {w - 395, h - 260}, {w - 240, h - 350}};
                for (int i = 0; i < 3; i++) {
                    if (hit(x, y, sk[i][0], sk[i][1], 72)) {
                        bridge.castSkill(i, wx(x), wy(y));
                        return true;
                    }
                }
                if (hit(x, y, w - 150, h - 150, 95)) {
                    attackHeld = true;
                    bridge.setAttack(true);
                    return true;
                }
                if (x < w * 0.45f && joyPid < 0) {
                    joyPid = ev.getPointerId(pi);
                    joyBaseX = x;
                    joyBaseY = y;
                    joyDx = 0;
                    joyDy = 0;
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_MOVE: {
                if (joyPid >= 0) {
                    int idx = ev.findPointerIndex(joyPid);
                    if (idx >= 0) {
                        float jx = ev.getX(idx) - joyBaseX, jy = ev.getY(idx) - joyBaseY;
                        float len = (float) Math.sqrt(jx * jx + jy * jy);
                        if (len > 140) {
                            jx = jx / len * 140;
                            jy = jy / len * 140;
                        }
                        joyDx = jx / 140;
                        joyDy = jy / 140;
                        bridge.moveInput(joyDx, joyDy);
                    }
                    return true;
                }
                break;
            }
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                if (ev.getPointerId(pi) == joyPid) {
                    joyPid = -1;
                    joyDx = 0;
                    joyDy = 0;
                    bridge.moveInput(0, 0);
                }
                if (attackHeld && hit(x, y, w - 150, h - 150, 95)) {
                    attackHeld = false;
                    bridge.setAttack(false);
                }
                break;
            }
            case MotionEvent.ACTION_CANCEL: {
                joyPid = -1;
                joyDx = 0;
                joyDy = 0;
                bridge.moveInput(0, 0);
                if (attackHeld) {
                    attackHeld = false;
                    bridge.setAttack(false);
                }
                break;
            }
        }
        return true;
    }

    boolean hit(float x, float y, float cx, float cy, float r) {
        float dx = x - cx, dy = y - cy;
        return dx * dx + dy * dy <= r * r;
    }
}
