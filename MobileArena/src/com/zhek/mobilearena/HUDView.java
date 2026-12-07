package com.zhek.mobilearena;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.MotionEvent;
import android.view.View;

public class HUDView extends View {
    public interface Bridge {
        void moveInput(float dx, float dy);
        void setAttack(boolean on);
        void castSkill(int idx, float wx, float wy);
        void buyItem(int idx);
        void openChat();
        void onExitToMenu();
        void requestRecall();
    }

    Bridge bridge;
    Game game;
    GameGL gl;

    Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    Paint pText = new Paint(Paint.ANTI_ALIAS_FLAG);

    int joyPid = -1;
    float joyBaseX, joyBaseY, joyDx, joyDy;
    boolean attackHeld;
    boolean shopOpen;
    boolean chatOpen;
    boolean scoreOpen;
    long overShownAt;
    int lastEventCount;

    public HUDView(Context ctx, Game g, GameGL renderer, Bridge b) {
        super(ctx);
        game = g;
        gl = renderer;
        bridge = b;
        pText.setTextAlign(Paint.Align.CENTER);
    }

    public void frame() {
        if (game.events.size() > lastEventCount) {
            for (int i = lastEventCount; i < game.events.size(); i++) {
                String e = game.events.get(i);
                if (e.contains("убил") || e.contains("УБИЛ")) SoundUtil.kill();
            }
            lastEventCount = game.events.size();
        }
        if (game.over && overShownAt == 0) {
            overShownAt = System.currentTimeMillis();
            Unit me = game.myHero();
            if (me != null && game.winner == me.team) SoundUtil.win();
            else SoundUtil.lose();
        }
        postInvalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth(), h = getHeight();
        drawUnitBars(c);
        drawMinimap(c);
        drawKillfeed(c);
        drawJoystick(c);
        drawButtons(c, w, h);
        if (shopOpen) drawShop(c, w, h);
        if (chatOpen) drawChat(c);
        if (scoreOpen) drawScoreboard(c, w, h);
        drawStatus(c, w, h);
    }

    float[] pr = new float[3];

    void drawUnitBars(Canvas c) {
        synchronized (game.units) {
            for (Unit u : game.units) {
                if (u.dead || u.isHero) continue;
                float[] s = gl.project(u.x, u.y, u.type == Unit.BASE ? 500 : (u.type == Unit.TOWER ? 560 : (u.type == Unit.MINION ? 170 : 140)));
                if (s[3] == 0) continue;
                float sc = 1300f / Math.max(400, s[2]);
                if (u.type == Unit.MINION) {
                    bar(c, s[0] - 24 * sc, s[1], 48 * sc, 7 * sc, u.hp / u.maxHp, 0xFF7BC97B);
                } else if (u.type == Unit.CAMP) {
                    if (u.kind == C.CAMP_RUNE) continue;
                    bar(c, s[0] - 34 * sc, s[1], 68 * sc, 8 * sc, u.hp / u.maxHp, 0xFFD9C25A);
                } else {
                    float bw = u.type == Unit.BASE ? 220 * sc : 140 * sc;
                    bar(c, s[0] - bw / 2, s[1], bw, 12 * sc, u.hp / u.maxHp, 0xFF7BC97B);
                }
            }
        }
        synchronized (game.heroes) {
            for (Unit u : game.heroes) {
                if (u.dead) continue;
                boolean my = u.pid == game.myPid;
                if (u.invisible(game.time) && !my) continue;
                float[] s = gl.project(u.x, u.y, 330);
                if (s[3] == 0) continue;
                float sc = 1300f / Math.max(400, s[2]);
                bar(c, s[0] - 80 * sc, s[1], 160 * sc, 14 * sc, u.hp / u.maxHp, 0xFF7BC97B);
                bar(c, s[0] - 80 * sc, s[1] + 16 * sc, 160 * sc, 9 * sc, u.mana / u.maxMana, 0xFF5A7BFF);
                pText.setTextAlign(Paint.Align.CENTER);
                pText.setTextSize(24 * sc);
                pText.setColor(my ? 0xFFFFD34D : 0xFFE8ECF2);
                c.drawText(u.nick + " ур." + u.level, s[0], s[1] - 10 * sc, pText);
                float bx = s[0] - 96 * sc;
                int icon = 0;
                if (u.redBuffT > 0) {
                    p.setColor(0xFFE05555);
                    c.drawCircle(bx, s[1] + 40 * sc, 11 * sc, p);
                    pText.setTextSize(16 * sc);
                    pText.setColor(0xFFFFFFFF);
                    c.drawText("К", bx, s[1] + 46 * sc, pText);
                    icon++;
                }
                if (u.blueBuffT > 0) {
                    p.setColor(0xFF4A90E2);
                    c.drawCircle(bx + 28 * sc, s[1] + 40 * sc, 11 * sc, p);
                    pText.setTextSize(16 * sc);
                    pText.setColor(0xFFFFFFFF);
                    c.drawText("С", bx + 28 * sc, s[1] + 46 * sc, pText);
                    icon++;
                }
                if (u.lordT > 0) {
                    p.setColor(0xFFB04DFF);
                    c.drawCircle(bx + 28 * icon, s[1] + 40 * sc, 11 * sc, p);
                    pText.setTextSize(16 * sc);
                    pText.setColor(0xFFFFFFFF);
                    c.drawText("Л", bx + 28 * icon, s[1] + 46 * sc, pText);
                }
                if (u.stunned(game.time)) {
                    pText.setTextSize(28 * sc);
                    pText.setColor(0xFF7FD4FF);
                    c.drawText("❄ ОГЛУШЕНИЕ", s[0], s[1] + 66 * sc, pText);
                }
            }
        }
        synchronized (game.fxs) {
            for (Fx f : game.fxs) {
                if (f.kind != Fx.TEXT) continue;
                float k = f.t / f.life;
                float[] s = gl.project(f.x, f.y, 200 + k * 120);
                if (s[3] == 0) continue;
                float sc = 1300f / Math.max(400, s[2]);
                pText.setColor(f.color);
                pText.setTextSize(f.size * sc);
                pText.setAlpha((int) (255 * (1 - k)));
                pText.setTextAlign(Paint.Align.CENTER);
                c.drawText(f.text, s[0], s[1], pText);
                pText.setAlpha(255);
            }
        }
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

    void drawMinimap(Canvas c) {
        float size = 250;
        float pad = 16;
        float k = size / C.WORLD;
        p.setColor(0x99000000);
        c.drawRect(pad - 4, pad - 4, pad + size + 4, pad + size + 4, p);
        p.setColor(0xFF15251A);
        c.drawRect(pad, pad, pad + size, pad + size, p);
        for (float[][] wps : Game.LANES) {
            p.setColor(0x55374A2B);
            p.setStrokeWidth(14);
            for (int i = 1; i < wps.length; i++) {
                c.drawLine(pad + wps[i - 1][0] * k, pad + wps[i - 1][1] * k, pad + wps[i][0] * k, pad + wps[i][1] * k, p);
            }
        }
        synchronized (game.units) {
            for (Unit u : game.units) {
                if (u.dead) continue;
                if (u.isHero && u.invisible(game.time) && u.pid != game.myPid) continue;
                float mx = pad + u.x * k, my = pad + u.y * k;
                if (u.type == Unit.CAMP && u.kind == C.CAMP_BOSS) {
                    p.setColor(0xFFB04DFF);
                    c.drawCircle(mx, my, 8, p);
                    pText.setTextSize(13);
                    pText.setColor(0xFFFFFFFF);
                    pText.setTextAlign(Paint.Align.CENTER);
                    c.drawText("Л", mx, my + 4, pText);
                    continue;
                }
                if (u.type == Unit.CAMP && u.kind == C.CAMP_RUNE) {
                    p.setColor(0xFF55DDFF);
                    c.drawCircle(mx, my, 5, p);
                    continue;
                }
                p.setColor(u.pid == game.myPid ? 0xFFFFD34D : C.teamColor(u.team));
                float rr = u.isHero ? 7 : (u.type == Unit.MINION ? 3 : 6);
                if (u.type == Unit.TOWER || u.type == Unit.BASE) {
                    c.drawRect(mx - rr, my - rr, mx + rr, my + rr, p);
                } else {
                    c.drawCircle(mx, my, rr, p);
                }
            }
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
            pText.setColor(e.contains("!") ? 0xFFFFD34D : 0xFFE8ECF2);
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

    void drawButtons(Canvas c, int w, int h) {
        Unit me = game.myHero();
        float ax = w - 150, ay = h - 150;
        p.setColor(attackHeld ? 0x66FF5555 : 0x55FF5555);
        c.drawCircle(ax, ay, 95, p);
        pText.setTextSize(42);
        pText.setColor(0xFFFFFFFF);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText("АТАКА", ax, ay + 14, pText);

        p.setColor(0x883B9F6F);
        c.drawCircle(w - 120, h - 400, 48, p);
        pText.setTextSize(24);
        c.drawText("БАЗА", w - 120, h - 392, pText);

        float[][] sk = {{w - 330, h - 100}, {w - 395, h - 260}, {w - 240, h - 350}};
        for (int i = 0; i < 3; i++) {
            float bx = sk[i][0], by = sk[i][1];
            boolean ready = me != null && !me.dead && me.skillCd[i] <= 0 && me.mana >= 40;
            p.setColor(ready ? 0x883B6FFF : 0x552A3350);
            c.drawCircle(bx, by, 72, p);
            pText.setTextSize(24);
            pText.setColor(0xFFFFFFFF);
            String name = C.SKILL_NAMES[me != null ? me.heroType : 0][i];
            c.drawText(name, bx, by + 10, pText);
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
            if (me.recallT > 0) {
                pText.setColor(0xFF88FFCC);
                c.drawText("Возврат: " + (int) Math.ceil(me.recallT), 460, h - 52, pText);
            }
            if (me.streak >= 2) {
                pText.setColor(0xFFFF6A3D);
                c.drawText("СЕРИЯ x" + me.streak, 24, h - 84, pText);
            }
            if (me.stunned(game.time)) {
                pText.setColor(0xFF7FD4FF);
                c.drawText("ОГЛУШЕНИЕ!", 24, h - 116, pText);
            }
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
        pText.setTextSize(22);
        pText.setColor(0xFFFFFFFF);
        pText.setTextAlign(Paint.Align.CENTER);
        c.drawText("МАГАЗ", w - 60, 148, pText);
        p.setColor(0x883B9F6F);
        c.drawCircle(w - 170, 140, 44, p);
        c.drawText("ЧАТ", w - 170, 148, pText);
        p.setColor(0x886F3B8F);
        c.drawCircle(w - 280, 140, 44, p);
        c.drawText("СЧЁТ", w - 280, 148, pText);
    }

    void drawShop(Canvas c, int w, int h) {
        p.setColor(0xEE10141E);
        float pw = 900;
        float px = w / 2f - pw / 2, py = Math.max(20, h / 2f - 360);
        c.drawRect(px, py, px + pw, py + 700, p);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(40);
        pText.setColor(0xFFFFD34D);
        c.drawText("МАГАЗИН — 18 ПРЕДМЕТОВ", w / 2f, py + 56, pText);
        Unit me = game.myHero();
        int cols = 3;
        float cellW = (pw - 40) / cols;
        for (int i = 0; i < C.SHOP_COUNT; i++) {
            int col = i % cols, row = i / cols;
            float bx = px + 20 + col * cellW, by = py + 90 + row * 100;
            boolean can = me != null && me.gold >= C.SHOP_COST[i] && me.items < 6 && !me.dead;
            p.setColor(can ? 0xFF2A3350 : 0xFF1A1E28);
            c.drawRect(bx, by, bx + cellW - 10, by + 90, p);
            pText.setTextAlign(Paint.Align.LEFT);
            pText.setTextSize(24);
            pText.setColor(0xFFFFFFFF);
            c.drawText(C.SHOP_NAMES[i], bx + 12, by + 30, pText);
            pText.setTextSize(18);
            pText.setColor(0xFFB9C4CF);
            c.drawText(C.SHOP_DESC[i], bx + 12, by + 58, pText);
            pText.setColor(0xFFFFD34D);
            c.drawText(C.SHOP_COST[i] + " з.", bx + 12, by + 84, pText);
        }
        if (me != null) {
            pText.setTextAlign(Paint.Align.CENTER);
            pText.setTextSize(24);
            pText.setColor(0xFFE8ECF2);
            c.drawText("Золото: " + me.gold + "   Куплено: " + me.items + "/6   (вне окна — закрыть)", w / 2f, py + 690, pText);
        }
    }

    void drawScoreboard(Canvas c, int w, int h) {
        p.setColor(0xEE10141E);
        float pw = Math.min(940, w * 0.94f);
        float px = w / 2f - pw / 2, py = h / 2f - 300;
        float ph = 600;
        c.drawRect(px, py, px + pw, py + ph, p);
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(36);
        pText.setColor(0xFFFFD34D);
        c.drawText("ТАБЛО МАТЧА", w / 2f, py + 50, pText);
        pText.setTextSize(24);
        int n = Math.min(10, game.heroes.size());
        for (int i = 0; i < n; i++) {
            Unit hu = game.heroes.get(i);
            float ry = py + 100 + i * 48;
            boolean my = hu.pid == game.myPid;
            p.setColor(my ? 0x33355B90 : 0x22FFFFFF);
            c.drawRect(px + 20, ry - 30, px + pw - 20, ry + 8, p);
            pText.setTextAlign(Paint.Align.LEFT);
            pText.setColor(my ? 0xFFFFD34D : 0xFFE8ECF2);
            c.drawText((hu.team == 0 ? "🔵 " : "🔴 ") + hu.nick + "  " + C.HERO_NAMES[hu.heroType], px + 32, ry, pText);
            pText.setTextAlign(Paint.Align.RIGHT);
            pText.setColor(0xFFB9C4CF);
            c.drawText("ур." + hu.level + "  " + hu.kills + "/" + hu.deaths + "/" + hu.assists + "  " + hu.gold + " з." + (hu.dead ? "  (мёртв)" : ""), px + pw - 32, ry, pText);
        }
        pText.setTextAlign(Paint.Align.CENTER);
        pText.setTextSize(22);
        pText.setColor(0xFF8A93A5);
        c.drawText("Время матча: " + String.format("%02d:%02d", (int) game.time / 60, (int) game.time % 60) + "   (тап вне окна — закрыть)", w / 2f, py + ph - 16, pText);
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
        c.drawText("#ZHDADMIN help — команды консоли", px + 12, py + ph - 10, pText);
    }

    void drawStatus(Canvas c, int w, int h) {
        Unit me = game.myHero();
        if (me != null && me.dead) {
            p.setColor(0x88000000);
            c.drawRect(0, 0, w, h, p);
            pText.setTextSize(56);
            pText.setColor(0xFFFF6A5A);
            pText.setTextAlign(Paint.Align.CENTER);
            c.drawText("ВОЗРОЖДЕНИЕ: " + (int) Math.ceil(me.respawn), w / 2f, h / 2f, pText);
        }
        if (game.over) {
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
                if (scoreOpen) {
                    scoreOpen = false;
                    return true;
                }
                if (shopOpen) {
                    float pw = 900;
                    float px = w / 2f - pw / 2, py = Math.max(20, h / 2f - 360);
                    if (x > px && x < px + pw && y > py && y < py + 700) {
                        int cols = 3;
                        float cellW = (pw - 40) / cols;
                        int col = (int) ((x - (px + 20)) / cellW);
                        int row = (int) ((y - (py + 90)) / 100);
                        if (col >= 0 && col < cols && row >= 0 && row < 6) {
                            bridge.buyItem(row * cols + col);
                            SoundUtil.click();
                        }
                    } else shopOpen = false;
                    return true;
                }
                if (hit(x, y, w - 60, 140, 44)) {
                    shopOpen = true;
                    SoundUtil.click();
                    return true;
                }
                if (hit(x, y, w - 170, 140, 44)) {
                    chatOpen = !chatOpen;
                    bridge.openChat();
                    return true;
                }
                if (hit(x, y, w - 280, 140, 44)) {
                    scoreOpen = !scoreOpen;
                    SoundUtil.click();
                    return true;
                }
                if (hit(x, y, w - 120, h - 400, 48)) {
                    bridge.requestRecall();
                    SoundUtil.click();
                    return true;
                }
                float[][] sk = {{w - 330, h - 100}, {w - 395, h - 260}, {w - 240, h - 350}};
                for (int i = 0; i < 3; i++) {
                    if (hit(x, y, sk[i][0], sk[i][1], 72)) {
                        float[] g = gl.groundAt(x, y);
                        bridge.castSkill(i, g != null ? g[0] : gl.camX, g != null ? g[1] : gl.camY);
                        SoundUtil.skill();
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
