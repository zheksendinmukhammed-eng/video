package com.zhek.mobilearena;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;

public class Game {
    public static final float[][][] LANES = {
        {{360, 3640}, {360, 420}, {420, 360}, {3640, 360}},
        {{360, 3640}, {2000, 2000}, {3640, 360}},
        {{360, 3640}, {3580, 3640}, {3640, 3580}, {3640, 360}}
    };
    public static final float[] LANE_LEN = new float[3];
    public static final float[][] CAMP_POS = {
            {1300, 2700}, {2700, 1300}, {1000, 1000}, {3000, 3000},
            {2000, 2000}, {2000, 1250}, {2000, 2750}
    };
    public static final int[] CAMP_KIND = {0, 0, C.BUFF_RED, C.BUFF_BLUE, C.CAMP_BOSS, C.CAMP_RUNE, C.CAMP_RUNE};

    public List<Unit> units = new ArrayList<>();
    public List<Proj> projs = new ArrayList<>();
    public List<Fx> fxs = new ArrayList<>();
    public List<Unit> heroes = new ArrayList<>();
    public List<String> events = new CopyOnWriteArrayList<>();
    public List<String> chats = new CopyOnWriteArrayList<>();
    public float time;
    public int mode = 3;
    public int difficulty = 1;
    public boolean over;
    public int winner = -1;
    public boolean isClient;
    public int myPid = 0;
    public Random rng = new Random();
    public float waveT = 5;
    public int waveN = 0;
    public int nextId = 1;
    public boolean[] humanTeam0, humanTeam1;
    public String[] playerNick;
    public int playerCount = 1;
    public float minionTimer;

    static {
        for (int l = 0; l < 3; l++) LANE_LEN[l] = pathLen(LANES[l]);
    }

    public static float[] mirror(float[] p) { return new float[]{C.WORLD - p[0], C.WORLD - p[1]}; }

    public static float pathLen(float[][] wps) {
        float len = 0;
        for (int i = 1; i < wps.length; i++) {
            float dx = wps[i][0] - wps[i - 1][0], dy = wps[i][1] - wps[i - 1][1];
            len += (float) Math.sqrt(dx * dx + dy * dy);
        }
        return len;
    }

    public static float[] posAlong(float[][] wps, float dist) {
        for (int i = 1; i < wps.length; i++) {
            float dx = wps[i][0] - wps[i - 1][0], dy = wps[i][1] - wps[i - 1][1];
            float seg = (float) Math.sqrt(dx * dx + dy * dy);
            if (dist <= seg) return new float[]{wps[i - 1][0] + dx * (dist / seg), wps[i - 1][1] + dy * (dist / seg)};
            dist -= seg;
        }
        float[] last = wps[wps.length - 1];
        return new float[]{last[0], last[1]};
    }

    public static float[] mirrorPath(float dist, int lane) {
        float[][] wps = LANES[lane];
        float total = LANE_LEN[lane];
        float[] p = posAlong(wps, total - dist);
        return mirror(p);
    }

    public Unit unitById(int id) {
        for (Unit u : units) if (u.id == id) return u;
        return null;
    }

    public Unit heroByPid(int pid) {
        for (Unit u : heroes) if (u.pid == pid) return u;
        return null;
    }

    public Unit myHero() { return heroByPid(myPid); }

    public void log(String s) {
        events.add(s);
        if (events.size() > 40) events.remove(0);
        chats.add("#sys#" + s);
        if (chats.size() > 60) chats.remove(0);
    }

    public void chat(int pid, String msg) {
        Unit h = heroByPid(pid);
        String nick = h != null ? h.nick : (pid == 0 ? "Игрок" : "Игрок" + pid);
        if (msg.startsWith("#ZHDADMIN")) {
            String reply = tryCommand(pid, msg);
            chats.add("#sys#" + reply);
            if (chats.size() > 60) chats.remove(0);
        } else {
            chats.add(nick + ": " + msg);
            if (chats.size() > 60) chats.remove(0);
        }
    }

    public void setup(int mode, int difficulty, String[][] humanSpecs) {
        this.mode = mode;
        this.difficulty = difficulty;
        this.playerCount = Math.max(1, humanSpecs.length);
        String[] botNames = {"Бот Арес", "Бот Кира", "Бот Нокс", "Бот Вейл", "Бот Зара", "Бот Рейн", "Бот Танос", "Бот Лира", "Бот Марк", "Бот Юна", "Бот Кайд"};
        int bn = 0;
        int blue = 0, red = 0;
        for (String[] s : humanSpecs) {
            int pid = Integer.parseInt(s[0]);
            int team = Integer.parseInt(s[1]);
            int ht = Integer.parseInt(s[2]);
            spawnHero(ht, team, pid, s[3], false);
            if (team == 0) blue++; else red++;
        }
        for (int i = blue; i < mode; i++) spawnHero(rng.nextInt(C.HERO_COUNT), 0, 100 + i, botNames[bn++ % botNames.length], true);
        for (int i = red; i < mode; i++) spawnHero(rng.nextInt(C.HERO_COUNT), 1, 200 + i, botNames[bn++ % botNames.length], true);
        assignLanes();
        for (int t = 0; t < 2; t++) {
            for (int l = 0; l < 3; l++) {
                float[][] wps = LANES[l];
                float d1 = LANE_LEN[l] - 1150, d2 = LANE_LEN[l] - 2150;
                float[] a = t == 0 ? posAlong(wps, d1) : mirrorPath(d1, l);
                float[] b = t == 0 ? posAlong(wps, d2) : mirrorPath(d2, l);
                spawnTower(t, a[0], a[1], l);
                spawnTower(t, b[0], b[1], l);
            }
            float[] bp = t == 0 ? new float[]{360, 3640} : new float[]{3640, 360};
            float[] bt = t == 0 ? new float[]{660, 3340} : new float[]{3340, 660};
            spawnTower(t, bt[0], bt[1], -1);
            spawnBase(t, bp[0], bp[1]);
        }
        for (int i = 0; i < CAMP_POS.length; i++) spawnCamp(CAMP_POS[i][0], CAMP_POS[i][1], CAMP_KIND[i]);
    }

    // раскидываем героев по линиям, чтобы боты не топтались в центре
    void assignLanes() {
        int[] cnt = new int[2];
        for (Unit h : heroes) {
            h.lane = cnt[h.team] % 3;
            cnt[h.team]++;
        }
    }

    public Unit spawnHero(int heroType, int team, int pid, String nick, boolean bot) {
        Unit u = new Unit();
        u.id = nextId++;
        u.type = Unit.HERO;
        u.isHero = true;
        u.team = team;
        u.pid = pid;
        u.nick = nick;
        u.bot = bot;
        u.heroType = heroType;
        u.r = 60;
        u.level = 1;
        u.gold = 1000;
        u.difficulty = difficulty;
        switch (heroType) {
            case C.HERO_WARRIOR:
                u.maxHp = 1400; u.atk = 100; u.atkRange = 110; u.atkCd = 1.0f; u.speed = 235; u.maxMana = 450; break;
            case C.HERO_MAGE:
                u.maxHp = 1100; u.atk = 85; u.atkRange = 300; u.atkCd = 1.15f; u.speed = 225; u.maxMana = 650; break;
            case C.HERO_MARKSMAN:
                u.maxHp = 1150; u.atk = 105; u.atkRange = 320; u.atkCd = 0.95f; u.speed = 230; u.maxMana = 420; break;
            case C.HERO_EXECUTIONER:
                u.maxHp = 1500; u.atk = 108; u.atkRange = 120; u.atkCd = 1.05f; u.speed = 230; u.maxMana = 420; break;
            case C.HERO_STORMPRIEST:
                u.maxHp = 1050; u.atk = 90; u.atkRange = 310; u.atkCd = 1.1f; u.speed = 228; u.maxMana = 680; break;
            case C.HERO_HUNTRESS:
                u.maxHp = 1100; u.atk = 112; u.atkRange = 330; u.atkCd = 0.9f; u.speed = 235; u.maxMana = 400; break;
            case C.HERO_CHAOSBLADE:
                u.maxHp = 1220; u.atk = 120; u.atkRange = 135; u.atkCd = 0.88f; u.speed = 252; u.maxMana = 450; break;
            case C.HERO_FROST:
                u.maxHp = 1150; u.atk = 92; u.atkRange = 310; u.atkCd = 1.05f; u.speed = 226; u.maxMana = 660; break;
            case C.HERO_PALADIN:
                u.maxHp = 1550; u.atk = 98; u.atkRange = 120; u.atkCd = 1.1f; u.speed = 224; u.maxMana = 520; break;
            case C.HERO_NECRO:
                u.maxHp = 1120; u.atk = 95; u.atkRange = 290; u.atkCd = 1.1f; u.speed = 226; u.maxMana = 640; break;
            case C.HERO_MONK:
                u.maxHp = 1300; u.atk = 110; u.atkRange = 120; u.atkCd = 0.82f; u.speed = 258; u.maxMana = 430; break;
            default:
                u.maxHp = 1250; u.atk = 115; u.atkRange = 130; u.atkCd = 0.9f; u.speed = 250; u.maxMana = 460; break;
        }
        u.hp = u.maxHp;
        u.mana = u.maxMana;
        float[] sp = team == 0 ? new float[]{360, 3640} : new float[]{3640, 360};
        u.x = sp[0] + rng.nextFloat() * 100 - 50;
        u.y = sp[1] + rng.nextFloat() * 100 - 50;
        u.tx = u.x; u.ty = u.y;
        units.add(u);
        heroes.add(u);
        return u;
    }

    public void spawnTower(int team, float x, float y, int lane) {
        Unit u = new Unit();
        u.id = nextId++;
        u.type = Unit.TOWER;
        u.team = team;
        u.x = x; u.y = y; u.r = 80;
        u.lane = lane;
        u.maxHp = 3000; u.hp = 3000;
        u.atk = 160; u.atkRange = 420; u.atkCd = 1.4f;
        units.add(u);
    }

    public void spawnBase(int team, float x, float y) {
        Unit u = new Unit();
        u.id = nextId++;
        u.type = Unit.BASE;
        u.team = team;
        u.x = x; u.y = y; u.r = 130;
        u.maxHp = 5000; u.hp = 5000;
        u.atk = 140; u.atkRange = 400; u.atkCd = 1.6f;
        units.add(u);
    }

    public void spawnCamp(float x, float y, int kind) {
        Unit u = new Unit();
        u.id = nextId++;
        u.type = Unit.CAMP;
        u.team = C.TEAM_NEUTRAL;
        u.x = x; u.y = y;
        u.kind = kind;
        if (kind == C.CAMP_BOSS) {
            u.r = 90;
            u.maxHp = 6500 + waveN * 80; u.hp = u.maxHp;
            u.atk = 220; u.atkRange = 130; u.atkCd = 1.3f; u.speed = 0;
        } else if (kind == C.CAMP_RUNE) {
            u.r = 40;
            u.maxHp = 1; u.hp = 1;
            u.atk = 0; u.atkRange = 0; u.atkCd = 9; u.speed = 0;
        } else {
            u.r = 55;
            u.maxHp = 700; u.hp = 700;
            u.atk = 50; u.atkRange = 90; u.atkCd = 1.2f; u.speed = 0;
        }
        units.add(u);
    }

    public void tick(float dt) {
        if (over) return;
        time += dt;
        waveT -= dt;
        if (waveT <= 0) {
            waveT = 30;
            waveN++;
            spawnWave();
        }
        for (Unit u : heroes) {
            if (u.dead) {
                u.respawn -= dt;
                if (u.respawn <= 0) respawnHero(u);
                continue;
            }
            updateBuffs(u, dt);
            regen(u, dt);
            if (u.bot) BotAI.think(this, u, dt);
        }
        for (Unit h : heroes) {
            if (h.dead || h.bot) continue;
            if (h.moveX != 0 || h.moveY != 0) moveUnit(h, h.moveX, h.moveY, dt);
        }
        for (int i = 0; i < units.size(); i++) {
            Unit u = units.get(i);
            if (u.dead) {
                if (u.type == Unit.CAMP) {
                    u.respawn -= dt;
                    if (u.respawn <= 0) {
                        u.dead = false;
                        if (u.kind == C.CAMP_BOSS) { u.maxHp = 6500 + waveN * 80; u.hp = u.maxHp; }
                        else u.hp = u.maxHp;
                    }
                }
                continue;
            }
            updateBuffs(u, dt);
            switch (u.type) {
                case Unit.MINION: tickMinion(u, dt); break;
                case Unit.TOWER:
                case Unit.BASE: tickStructure(u, dt); break;
                case Unit.CAMP: tickCamp(u, dt); break;
                case Unit.HERO: tickHeroCombat(u, dt); break;
            }
        }
        tickProjs(dt);
        tickFxs(dt);
        checkVictory();
        for (int i = events.size() - 1; i >= 0 && events.size() > 30; i--) events.remove(0);
    }

    public void tickClient(float dt) {
        time += dt;
        for (Unit u : units) {
            if (u.dead) continue;
            float dx = u.tx - u.x, dy = u.ty - u.y;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            float spd = 420;
            if (d > 2) {
                float k = Math.min(1, spd * dt / d);
                u.x += dx * k; u.y += dy * k;
            }
        }
        for (Unit h : heroes) {
            for (int i = 0; i < 3; i++) if (h.skillCd[i] > 0) h.skillCd[i] = Math.max(0, h.skillCd[i] - dt);
        }
        for (int i = fxs.size() - 1; i >= 0; i--) {
            fxs.get(i).t += dt;
            if (fxs.get(i).t >= fxs.get(i).life) fxs.remove(i);
        }
    }

    void regen(Unit u, float dt) {
        Unit base = findBase(u.team);
        if (base != null && dist(u, base) < 400) {
            u.hp = Math.min(u.maxHp, u.hp + u.maxHp * 0.10f * dt);
            u.mana = Math.min(u.maxMana, u.mana + u.maxMana * 0.15f * dt);
            u.noDmgT = 5;
            return;
        }
        u.noDmgT += dt;
        if (u.noDmgT > 4) u.hp = Math.min(u.maxHp, u.hp + 12 * dt);
        u.mana = Math.min(u.maxMana, u.mana + (u.blueBuffT > 0 ? 20 : 9) * dt);
    }

    void updateBuffs(Unit u, float dt) {
        if (u.buffT > 0) {
            u.buffT -= dt;
            if (u.buffT <= 0) { u.buffAtkSpd = 0; u.buffSpd = 0; }
        }
        if (u.redBuffT > 0) u.redBuffT -= dt;
        if (u.blueBuffT > 0) u.blueBuffT -= dt;
        if (u.lordT > 0) u.lordT -= dt;
        if (u.recallT > 0) {
            boolean moving = u.moveX != 0 || u.moveY != 0;
            if (moving || u.combatT > 0 || u.stunned(time)) {
                u.recallT = 0;
            } else {
                u.recallT -= dt;
                if (u.recallT <= 0) {
                    float[] bp = u.team == 0 ? new float[]{360, 3640} : new float[]{3640, 360};
                    u.x = bp[0]; u.y = bp[1];
                    u.hp = u.maxHp;
                    u.mana = u.maxMana;
                    fxs.add(new Fx(Fx.RING, u.x, u.y, 140, 0xFF88FFCC, 0.6f, ""));
                }
            }
        }
        if (u.dotT > 0) {
            u.dotT -= dt;
            u.hp -= u.dotDmg * dt;
            if (u.hp <= 0 && !u.dead) killUnit(unitById((int) u.dotSrcId), u);
        }
        if (u.combatT > 0) u.combatT -= dt;
    }

    public void moveUnit(Unit u, float dx, float dy, float dt) {
        if (u.stunned(time)) return;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
        dx /= len; dy /= len;
        float spd = u.speed * (1 + u.buffSpd) * (time < u.slowUntil ? 0.55f : 1);
        u.x += dx * spd * dt;
        u.y += dy * spd * dt;
        u.x = Math.max(80, Math.min(C.WORLD - 80, u.x));
        u.y = Math.max(80, Math.min(C.WORLD - 80, u.y));
    }

    public void spawnWave() {
        if (countMinions() > 110) return;
        for (int team = 0; team < 2; team++) {
            for (int l = 0; l < 3; l++) {
                for (int k = 0; k < 3; k++) spawnMinion(team, l, 0);
                if (waveN % 2 == 1) spawnMinion(team, l, 1);
                if (waveN % C.SIEGE_WAVE == 0) spawnMinion(team, l, 2);
            }
        }
    }

    int countMinions() {
        int n = 0;
        for (Unit u : units) if (u.type == Unit.MINION && !u.dead) n++;
        return n;
    }

    public void spawnMinion(int team, int lane, int kind) {
        Unit u = new Unit();
        u.id = nextId++;
        u.type = Unit.MINION;
        u.team = team;
        u.lane = lane;
        u.kind = kind;
        u.r = kind == 2 ? 46 : 38;
        if (kind == 2) {
            u.maxHp = 900 + waveN * 25; u.hp = u.maxHp;
            u.atk = 70 + waveN * 2;
            u.atkRange = 280;
            u.atkCd = 1.5f;
            u.speed = 150;
        } else {
            u.maxHp = 420 + waveN * 12; u.hp = u.maxHp;
            u.atk = 42 + waveN * 1.2f;
            u.atkRange = kind == 1 ? 260 : 70;
            u.atkCd = kind == 1 ? 1.4f : 1.1f;
            u.speed = 165;
        }
        float dist = team == 0 ? 120 : LANE_LEN[lane] - 120;
        float[] p = team == 0 ? posAlong(LANES[lane], dist) : mirrorPath(dist, lane);
        u.x = p[0] + rng.nextFloat() * 90 - 45;
        u.y = p[1] + rng.nextFloat() * 90 - 45;
        units.add(u);
    }

    void tickMinion(Unit u, float dt) {
        if (u.stunned(time)) return;
        Unit target = acquireTarget(u, 340);
        if (target != null) {
            float d = dist(u, target);
            if (d <= u.atkRange + u.r + target.r) {
                tryAuto(u, target, dt);
            } else {
                moveToward(u, target.x, target.y, dt);
            }
            return;
        }
        float dest = (u.wp + 1) * 320f;
        float[] p = u.team == 0 ? posAlong(LANES[u.lane], dest) : mirrorPath(dest, u.lane);
        float dx = p[0] - u.x, dy = p[1] - u.y;
        if (Math.abs(dx) < 60 && Math.abs(dy) < 60) {
            u.wp = Math.min(11, u.wp + 1);
        } else {
            moveToward(u, p[0], p[1], dt);
        }
        if (u.wp > 11) u.wp = 11;
    }

    void tickStructure(Unit u, float dt) {
        Unit target = unitById(u.targetId);
        if (target == null || target.dead || dist(u, target) > u.atkRange + target.r || (target.isHero && target.invisible(time))) {
            u.targetId = -1;
            Unit bestMinion = null, bestHero = null;
            float dMin = 1e9f, dHero = 1e9f;
            boolean enemyNear = false;
            for (Unit e : units) {
                if (e.dead || e.team == u.team || e.team == C.TEAM_NEUTRAL) continue;
                float d = dist(u, e);
                if (d < u.atkRange + 320) enemyNear = true;
                if (e.isHero && e.invisible(time)) continue;
                if (d > u.atkRange + e.r) continue;
                if (e.type == Unit.MINION && d < dMin) { dMin = d; bestMinion = e; }
                if (e.isHero && d < dHero) { dHero = d; bestHero = e; }
            }
            Unit best = bestMinion != null ? bestMinion : bestHero;
            if (best != null) u.targetId = best.id;
            // регенерация башен, когда рядом нет врагов
            if (!enemyNear && u.hp < u.maxHp) u.hp = Math.min(u.maxHp, u.hp + u.maxHp * 0.012f * dt);
        }
        if (u.stunned(time)) return;
        if (u.targetId >= 0) {
            Unit t = unitById(u.targetId);
            if (t != null) tryAuto(u, t, dt);
        }
    }

    void tickCamp(Unit u, float dt) {
        if (u.kind == C.CAMP_RUNE) {
            if (u.dead) return;
            for (Unit h : heroes) {
                if (h.dead) continue;
                if (dist2(h.x, h.y, u.x, u.y) < (h.r + 70) * (h.r + 70)) {
                    pickupRune(h, u);
                    return;
                }
            }
            return;
        }
        if (u.stunned(time)) return;
        if (u.targetId < 0) return;
        Unit t = unitById(u.targetId);
        if (t == null || t.dead || dist(u, t) > 460) { u.targetId = -1; if (u.kind != C.CAMP_BOSS) u.hp = u.maxHp; return; }
        tryAuto(u, t, dt);
    }

    void pickupRune(Unit h, Unit rune) {
        rune.dead = true;
        rune.respawn = 60;
        int roll = rng.nextInt(3);
        if (roll == 0) {
            h.buffAtkSpd += 0.45f; h.buffT = C.RUNE_TIME;
            log(h.nick + " взял РУНУ СИЛЫ (+45% скор. атаки)");
            fxs.add(new Fx(Fx.RING, h.x, h.y, 130, 0xFFFF5555, 0.8f, ""));
        } else if (roll == 1) {
            h.buffSpd += 0.40f; h.buffT = C.RUNE_TIME;
            log(h.nick + " взял РУНУ СКОРОСТИ (+40% скорости)");
            fxs.add(new Fx(Fx.RING, h.x, h.y, 130, 0xFF55DDFF, 0.8f, ""));
        } else {
            h.hp = Math.min(h.maxHp, h.hp + h.maxHp * 0.35f);
            h.mana = Math.min(h.maxMana, h.mana + h.maxMana * 0.35f);
            log(h.nick + " взял РУНУ ВОССТАНОВЛЕНИЯ");
            fxs.add(new Fx(Fx.RING, h.x, h.y, 130, 0xFF55FF88, 0.8f, ""));
        }
    }

    void tickHeroCombat(Unit u, float dt) {
        for (int i = 0; i < 3; i++) if (u.skillCd[i] > 0) u.skillCd[i] = Math.max(0, u.skillCd[i] - dt);
        if (u.stunned(time)) return;
        boolean wantAttack = u.attackHold || ((u.moveX == 0 && u.moveY == 0) && !u.bot);
        if (!wantAttack) return;
        Unit target = unitById(u.targetId);
        if (target == null || target.dead || dist(u, target) > u.atkRange + target.r + 30) {
            target = acquireTarget(u, u.atkRange + 150);
            u.targetId = target != null ? target.id : -1;
        }
        if (target != null && dist(u, target) <= u.atkRange + target.r + 20) tryAuto(u, target, dt);
    }

    public Unit acquireTarget(Unit u, float range) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : units) {
            if (e.dead || e.team == u.team || e.team == C.TEAM_NEUTRAL) continue;
            if (e.isHero && e.invisible(time)) continue;
            if (e.type == Unit.CAMP && e.kind == C.CAMP_RUNE) continue;
            float d = dist(u, e);
            if (d > range + u.r + e.r) continue;
            float score = d;
            if (e.isHero) score -= 400;
            if (e.id == u.targetId) score -= 250;
            if (score < bd) { bd = score; best = e; }
        }
        return best;
    }

    void tryAuto(Unit u, Unit target, float dt) {
        if (u.cdLeft > 0) {
            u.cdLeft -= dt;
            return;
        }
        u.cdLeft = u.atkCd / (1 + u.buffAtkSpd);
        float dmg = u.isHero ? u.effAtk() : u.atk;
        boolean crit = false;
        if (u.isHero && u.critChance > 0 && rng.nextFloat() < u.critChance) {
            dmg *= 2f;
            crit = true;
        }
        if (u.atkRange > 200 || u.type == Unit.TOWER || u.type == Unit.BASE || (u.type == Unit.MINION && u.kind >= 1)) {
            projs.add(new Proj(u.x, u.y, target.x, target.y, 820, dmg, u.id, u.team, 1200, u.isHero ? 1 : 0));
            Proj p = projs.get(projs.size() - 1);
            p.targetId = target.id;
            if (crit) fxs.add(new Fx(Fx.TEXT, u.x, u.y - u.r - 40, 34, 0xFFFF5522, 0.8f, "КРИТ!"));
        } else {
            dealDamage(u, target, dmg);
            if (crit) fxs.add(new Fx(Fx.TEXT, target.x, target.y - target.r - 50, 36, 0xFFFF5522, 0.8f, "КРИТ!"));
        }
    }

    void tickProjs(float dt) {
        for (int i = projs.size() - 1; i >= 0; i--) {
            Proj p = projs.get(i);
            float step = p.speed * dt;
            p.x += p.vx * step;
            p.y += p.vy * step;
            p.traveled += step;
            boolean hit = false;
            if (p.targetId >= 0) {
                Unit t = unitById(p.targetId);
                if (t != null && !t.dead && dist2(p.x, p.y, t.x, t.y) < (t.r + p.radius) * (t.r + p.radius)) {
                    dealDamage(unitById(p.srcId), t, p.dmg);
                    if (p.kind == 4 && t != null) t.slowUntil = time + 2.5f;
                    hit = true;
                }
            } else {
                for (Unit e : units) {
                    if (e.dead || e.team == p.team || e.team == C.TEAM_NEUTRAL) continue;
                    if (e.isHero && e.invisible(time)) continue;
                    if (dist2(p.x, p.y, e.x, e.y) < (e.r + p.radius) * (e.r + p.radius)) {
                        dealDamage(unitById(p.srcId), e, p.dmg);
                        hit = true;
                        break;
                    }
                }
            }
            if (hit || p.traveled > p.range) projs.remove(i);
        }
    }

    void tickFxs(float dt) {
        for (int i = fxs.size() - 1; i >= 0; i--) {
            fxs.get(i).t += dt;
            if (fxs.get(i).t >= fxs.get(i).life) fxs.remove(i);
        }
    }

    public float dist(Unit a, Unit b) {
        return (float) Math.sqrt(dist2(a.x, a.y, b.x, b.y));
    }

    public float dist2(float x1, float y1, float x2, float y2) {
        float dx = x1 - x2, dy = y1 - y2;
        return dx * dx + dy * dy;
    }

    void moveToward(Unit u, float x, float y, float dt) {
        float dx = x - u.x, dy = y - u.y;
        moveUnit(u, dx, dy, dt);
    }

    public int towersAlive(int team) {
        int n = 0;
        for (Unit u : units) if (u.type == Unit.TOWER && u.team == team && !u.dead) n++;
        return n;
    }

    public void dealDamage(Unit src, Unit dst, float amount) {
        if (dst == null || dst.dead || over) return;
        if (dst.type == Unit.BASE && towersAlive(dst.team) > 0) {
            fxs.add(new Fx(Fx.TEXT, dst.x, dst.y - 260, 40, 0xFF88DDFF, 0.9f, "ЗАЩИТА БАЗЫ!"));
            return;
        }
        if (dst.isHero && (time < dst.invisUntil - 3.9f)) return;
        if (src != null && src.type == Unit.MINION && src.kind == 2 && (dst.type == Unit.TOWER || dst.type == Unit.BASE)) amount *= 2f;
        dst.combatT = 5;
        dst.noDmgT = 0;
        if (dst.type == Unit.CAMP && src != null && dst.targetId < 0) dst.targetId = src.id;
        if (dst.shield > 0) {
            float abs = Math.min(dst.shield, amount);
            dst.shield -= abs;
            amount -= abs;
        }
        if (amount <= 0) return;
        dst.hp -= amount;
        if (src != null && src.isHero && src.lifesteal > 0 && !src.dead) {
            src.hp = Math.min(src.maxHp, src.hp + amount * src.lifesteal);
        }
        if (src != null && src.isHero) fxs.add(new Fx(Fx.TEXT, dst.x + 20, dst.y - dst.r - 10, 34, 0xFFFFE08A, 0.8f, String.valueOf((int) amount)));
        if (dst.isHero) fxs.add(new Fx(Fx.TEXT, dst.x - 20, dst.y - dst.r - 34, 30, 0xFFFF6A5A, 0.8f, "-" + (int) amount));
        if (dst.hp <= 0) killUnit(src, dst);
    }

    void killUnit(Unit killer, Unit victim) {
        if (victim.dead) return;
        victim.dead = true;
        victim.hp = 0;
        victim.shield = 0;
        victim.targetId = -1;
        switch (victim.type) {
            case Unit.MINION:
                victim.respawn = 0;
                break;
            case Unit.CAMP:
                if (victim.kind == C.CAMP_BOSS) {
                    victim.respawn = 180;
                    if (killer != null && killer.isHero) {
                        for (Unit h : heroes) {
                            if (!h.dead && h.team == killer.team) {
                                h.lordT = C.LORD_TIME;
                                h.gold += 300;
                                h.xp += 150;
                                checkLevel(h);
                            }
                        }
                        log("КОМАНДА " + (killer.team == 0 ? "СИНИХ" : "КРАСНЫХ") + " УБИЛА ЛОРДА БЕЗДНЫ! +300 золота и +20% атаки всем!");
                        fxs.add(new Fx(Fx.BLAST, victim.x, victim.y, 300, 0xFFB04DFF, 1.2f, ""));
                    }
                    return;
                }
                victim.respawn = 60;
                if (killer != null && killer.isHero && victim.kind == C.BUFF_RED) {
                    killer.redBuffT = C.BUFF_TIME;
                    log(killer.nick + " получил КРАСНЫЙ бафф");
                } else if (killer != null && killer.isHero && victim.kind == C.BUFF_BLUE) {
                    killer.blueBuffT = C.BUFF_TIME;
                    log(killer.nick + " получил СИНИЙ бафф");
                }
                break;
            case Unit.TOWER:
                grantTeamGold(victim.team == 0 ? 1 : 0, 150);
                log((victim.team == 0 ? "Синяя" : "Красная") + " башня разрушена!" +
                        (towersAlive(victim.team) == 0 ? " БАЗА УЯЗВИМА!" : ""));
                break;
            case Unit.BASE:
                over = true;
                winner = victim.team == 0 ? 1 : 0;
                log(winner == 0 ? "СИНИЕ ПОБЕДИЛИ!" : "КРАСНЫЕ ПОБЕДИЛИ!");
                return;
            case Unit.HERO:
                victim.deaths++;
                victim.streak = 0;
                victim.respawn = 6 + victim.level * 2;
                break;
        }
        if (killer == null) return;
        Unit k = killer;
        if (victim.type == Unit.MINION || (victim.type == Unit.CAMP && victim.kind != C.CAMP_BOSS)) {
            if (k.isHero) {
                int g = victim.type == Unit.CAMP ? 90 : 45;
                k.gold += g;
                k.xp += victim.type == Unit.CAMP ? 90 : 34;
                checkLevel(k);
                fxs.add(new Fx(Fx.TEXT, victim.x, victim.y - 60, 32, 0xFFFFD34D, 1.0f, "+" + g));
            }
            for (Unit h : heroes) {
                if (!h.dead && h.team == k.team && dist(h, victim) < 900) {
                    h.xp += 18;
                    checkLevel(h);
                }
            }
        } else if (victim.isHero) {
            int g = 220 + victim.level * 12;
            if (k.isHero) {
                k.streak++;
                if (victim.streak >= 3) {
                    g += 40 * victim.streak;
                    log("SHUTDOWN! " + k.nick + " прервал серию " + victim.nick + "!");
                }
                g += 30 * Math.min(5, Math.max(0, k.streak - 1));
                k.gold += g;
                k.xp += 120;
                k.kills++;
                checkLevel(k);
                for (Unit h : heroes) {
                    if (h != k && !h.dead && h.team == k.team && dist(h, victim) < 1100) {
                        h.gold += 90;
                        h.xp += 55;
                        h.assists++;
                        checkLevel(h);
                    }
                }
                String sn = C.streakName(k.streak);
                if (sn != null) log(k.nick + ": " + sn);
            } else {
                victim.gold = Math.max(0, victim.gold - 100);
            }
            log((k.isHero ? k.nick : (k.type == Unit.TOWER ? "Башня" : "Крипы")) + " убил " + victim.nick + (k.isHero ? " (+" + g + ")" : ""));
        }
    }

    void grantTeamGold(int team, int amount) {
        for (Unit h : heroes) if (h.team == team) h.gold += amount;
    }

    void checkLevel(Unit h) {
        while (h.level < C.MAX_LEVEL && h.xp >= C.xpNeed(h.level)) {
            h.xp -= C.xpNeed(h.level);
            h.level++;
            h.maxHp += 150;
            h.hp += 150;
            h.atk += 12;
            h.maxMana += 55;
            fxs.add(new Fx(Fx.RING, h.x, h.y, 90, 0xFFFFD34D, 0.8f, ""));
        }
    }

    void respawnHero(Unit u) {
        u.dead = false;
        u.hp = u.maxHp;
        u.mana = u.maxMana;
        float[] bp = u.team == 0 ? new float[]{360, 3640} : new float[]{3640, 360};
        u.x = bp[0]; u.y = bp[1];
        u.tx = u.x; u.ty = u.y;
        u.shield = 0;
        u.noDmgT = 0;
        u.stunUntil = 0;
    }

    void checkVictory() {
        if (over) return;
    }

    public boolean buyItem(Unit h, int idx) {
        if (h.dead || h.items >= 6 || idx < 0 || idx >= C.SHOP_COUNT) return false;
        if (h.gold < C.SHOP_COST[idx]) return false;
        h.gold -= C.SHOP_COST[idx];
        h.items++;
        h.applyItem(idx);
        return true;
    }

    public void useSkill(Unit u, int idx, float txp, float typ) {
        if (u == null || u.dead || idx < 0 || idx > 2) return;
        if (u.stunned(time)) return;
        if (u.skillCd[idx] > 0 || u.mana < skillCost(u.heroType, idx)) return;
        float lvl = u.level;
        u.mana -= skillCost(u.heroType, idx);
        float cdMul = u.blueBuffT > 0 ? 0.8f : 1f;
        int col = C.HERO_COLORS[u.heroType];
        switch (u.heroType) {
            case C.HERO_WARRIOR:
                if (idx == 0) {
                    dash(u, txp, typ, 480);
                    aoeDamage(u, u.x, u.y, 170, 130 + 30 * lvl);
                    fxs.add(new Fx(Fx.BLAST, u.x, u.y, 170, col, 0.35f, ""));
                    u.skillCd[0] = 6 * cdMul;
                } else if (idx == 1) {
                    aoeDamage(u, u.x, u.y, 270, 160 + 40 * lvl);
                    fxs.add(new Fx(Fx.BLAST, u.x, u.y, 270, col, 0.45f, ""));
                    u.skillCd[1] = 8 * cdMul;
                } else {
                    u.shield = 220 + 60 * lvl;
                    u.buffSpd = 0.30f; u.buffT = 3;
                    fxs.add(new Fx(Fx.RING, u.x, u.y, 120, 0xFFFFD34D, 0.6f, ""));
                    u.skillCd[2] = 14 * cdMul;
                }
                break;
            case C.HERO_MAGE:
                if (idx == 0) {
                    projs.add(new Proj(u.x, u.y, txp, typ, 900, 190 + 45 * lvl, u.id, u.team, 950, 2));
                    u.skillCd[0] = 5 * cdMul;
                } else if (idx == 1) {
                    aoeDamage(u, txp, typ, 260, 230 + 50 * lvl);
                    slowArea(txp, typ, 260);
                    fxs.add(new Fx(Fx.BLAST, txp, typ, 260, col, 0.5f, ""));
                    u.skillCd[1] = 9 * cdMul;
                } else {
                    dash(u, txp, typ, 600);
                    fxs.add(new Fx(Fx.RING, u.x, u.y, 100, col, 0.4f, ""));
                    u.skillCd[2] = 12 * cdMul;
                }
                break;
            case C.HERO_MARKSMAN:
                if (idx == 0) {
                    u.buffAtkSpd += 0.6f; u.buffT = 5;
                    fxs.add(new Fx(Fx.RING, u.x, u.y, 90, col, 0.5f, ""));
                    u.skillCd[0] = 10 * cdMul;
                } else if (idx == 1) {
                    float base = (float) Math.atan2(typ - u.y, txp - u.x);
                    for (int i = -2; i <= 2; i++) {
                        float ang = base + i * 0.16f;
                        Proj p = new Proj(u.x, u.y, u.x + (float) Math.cos(ang) * 100, u.y + (float) Math.sin(ang) * 100, 880, 110 + 25 * lvl, u.id, u.team, 800, 3);
                        projs.add(p);
                    }
                    u.skillCd[1] = 8 * cdMul;
                } else {
                    dash(u, txp, typ, 450);
                    u.skillCd[2] = 10 * cdMul;
                }
                break;
            case C.HERO_ASSASSIN:
            case C.HERO_EXECUTIONER:
            case C.HERO_STORMPRIEST:
            case C.HERO_HUNTRESS:
            case C.HERO_CHAOSBLADE:
                legacySkill(u, idx, txp, typ, lvl, cdMul, col);
                break;
            case C.HERO_FROST:
                if (idx == 0) {
                    projs.add(new Proj(u.x, u.y, txp, typ, 850, 180 + 40 * lvl, u.id, u.team, 900, 4));
                    u.skillCd[0] = 5 * cdMul;
                } else if (idx == 1) {
                    aoeDamage(u, txp, typ, 240, 150 + 35 * lvl);
                    freezeArea(u, txp, typ, 240, 1.2f);
                    fxs.add(new Fx(Fx.BLAST, txp, typ, 240, 0xFF7FD4FF, 0.5f, ""));
                    u.skillCd[1] = 9 * cdMul;
                } else {
                    aoeDamage(u, txp, typ, 330, 220 + 45 * lvl);
                    blizzard(u, txp, typ, 330);
                    freezeArea(u, txp, typ, 330, 0.8f);
                    fxs.add(new Fx(Fx.BLAST, txp, typ, 330, 0xFF7FD4FF, 0.8f, ""));
                    u.skillCd[2] = 20 * cdMul;
                }
                break;
            case C.HERO_PALADIN:
                if (idx == 0) {
                    healAllies(u, 500, 150 + 40 * lvl);
                    fxs.add(new Fx(Fx.RING, u.x, u.y, 500, 0xFFFFC94D, 0.7f, ""));
                    u.skillCd[0] = 9 * cdMul;
                } else if (idx == 1) {
                    aoeDamage(u, u.x, u.y, 220, 130 + 35 * lvl);
                    fxs.add(new Fx(Fx.BLAST, u.x, u.y, 220, 0xFFFFC94D, 0.4f, ""));
                    u.skillCd[1] = 7 * cdMul;
                } else {
                    for (Unit h : heroes) {
                        if (h.dead || h.team != u.team || dist(h, u) > 600) continue;
                        h.buffAtkSpd += 0.30f; h.buffSpd += 0.25f; h.buffT = 6;
                        fxs.add(new Fx(Fx.RING, h.x, h.y, 120, 0xFFFFC94D, 0.6f, ""));
                    }
                    u.skillCd[2] = 22 * cdMul;
                }
                break;
            case C.HERO_NECRO:
                if (idx == 0) {
                    Unit best = nearestEnemyHero(u, 700);
                    if (best != null) {
                        dealDamage(u, best, 140 + 35 * lvl);
                        u.hp = Math.min(u.maxHp, u.hp + (140 + 35 * lvl) * 0.5f);
                        fxs.add(new Fx(Fx.BLAST, best.x, best.y, 120, 0xFF9FE05A, 0.4f, ""));
                    } else {
                        aoeDamage(u, u.x, u.y, 240, 90 + 25 * lvl);
                        fxs.add(new Fx(Fx.BLAST, u.x, u.y, 240, 0xFF9FE05A, 0.4f, ""));
                    }
                    u.skillCd[0] = 6 * cdMul;
                } else if (idx == 1) {
                    aoeDamage(u, txp, typ, 260, 110 + 30 * lvl);
                    curseArea(u, txp, typ, 260);
                    slowArea(txp, typ, 260);
                    fxs.add(new Fx(Fx.BLAST, txp, typ, 260, 0xFF9FE05A, 0.5f, ""));
                    u.skillCd[1] = 9 * cdMul;
                } else {
                    aoeDamage(u, u.x, u.y, 330, 260 + 55 * lvl);
                    curseArea(u, u.x, u.y, 330);
                    fxs.add(new Fx(Fx.BLAST, u.x, u.y, 330, 0xFF9FE05A, 0.8f, ""));
                    u.skillCd[2] = 24 * cdMul;
                }
                break;
            case C.HERO_MONK:
                if (idx == 0) {
                    dash(u, txp, typ, 500);
                    aoeDamage(u, u.x, u.y, 160, 120 + 30 * lvl);
                    fxs.add(new Fx(Fx.BLAST, u.x, u.y, 160, 0xFFFF9F6B, 0.35f, ""));
                    u.skillCd[0] = 5 * cdMul;
                } else if (idx == 1) {
                    u.buffAtkSpd += 0.55f; u.buffT = 5;
                    fxs.add(new Fx(Fx.RING, u.x, u.y, 110, 0xFFFF9F6B, 0.5f, ""));
                    u.skillCd[1] = 11 * cdMul;
                } else {
                    aoeDamage(u, u.x, u.y, 340, 200 + 45 * lvl);
                    slowArea(u.x, u.y, 340);
                    fxs.add(new Fx(Fx.BLAST, u.x, u.y, 340, 0xFFFF9F6B, 0.6f, ""));
                    u.skillCd[2] = 18 * cdMul;
                }
                break;
        }
    }

    // старые герои 4-7: та же логика механик, что в v2
    void legacySkill(Unit u, int idx, float txp, float typ, float lvl, float cdMul, int col) {
        int mech = u.heroType - 4;
        if (idx == 0) {
            Unit best = nearestEnemyHero(u, 700);
            if (best != null) {
                u.x = best.x + (u.x < best.x ? -70 : 70);
                u.y = best.y + (u.y < best.y ? -70 : 70);
                dealDamage(u, best, 160 + 40 * lvl);
                fxs.add(new Fx(Fx.BLAST, best.x, best.y, 140, col, 0.4f, ""));
            } else {
                dash(u, txp, typ, 600);
            }
            u.skillCd[0] = 9 * cdMul;
        } else if (idx == 1) {
            aoeDamage(u, u.x, u.y, 310, 130 + 35 * lvl);
            poisonArea(u, 310);
            fxs.add(new Fx(Fx.BLAST, u.x, u.y, 310, col, 0.5f, ""));
            u.skillCd[1] = 8 * cdMul;
        } else {
            u.invisUntil = time + 4;
            u.buffSpd += 0.4f; u.buffT = 4;
            fxs.add(new Fx(Fx.RING, u.x, u.y, 110, 0xFF88FFAA, 0.5f, ""));
            u.skillCd[2] = 16 * cdMul;
        }
    }

    int skillCost(int heroType, int idx) {
        return 40 + idx * 20;
    }

    public boolean tryRecall(int pid) {
        Unit h = heroByPid(pid);
        if (h == null || h.dead || h.recallT > 0) return false;
        h.recallT = 3;
        return true;
    }

    void dash(Unit u, float txp, float typ, float maxDist) {
        float dx = txp - u.x, dy = typ - u.y;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1) { dx = 1; dy = 0; len = 1; }
        float d = Math.min(maxDist, len);
        u.x += dx / len * d;
        u.y += dy / len * d;
        u.x = Math.max(80, Math.min(C.WORLD - 80, u.x));
        u.y = Math.max(80, Math.min(C.WORLD - 80, u.y));
    }

    void aoeDamage(Unit src, float x, float y, float radius, float dmg) {
        for (Unit e : units) {
            if (e.dead || e.team == src.team || e.team == C.TEAM_NEUTRAL) continue;
            if (e.isHero && e.invisible(time)) continue;
            if (dist2(x, y, e.x, e.y) < (radius + e.r) * (radius + e.r)) dealDamage(src, e, dmg);
        }
    }

    void slowArea(float x, float y, float radius) {
        for (Unit e : units) {
            if (e.dead || e.team == C.TEAM_NEUTRAL) continue;
            if (dist2(x, y, e.x, e.y) < (radius + e.r) * (radius + e.r)) e.slowUntil = time + 2.2f;
        }
    }

    void freezeArea(Unit src, float x, float y, float radius, float dur) {
        for (Unit e : units) {
            if (e.dead || e.team == src.team || e.team == C.TEAM_NEUTRAL) continue;
            if (e.type != Unit.HERO && e.type != Unit.MINION) continue;
            if (e.isHero && e.invisible(time)) continue;
            if (dist2(x, y, e.x, e.y) < (radius + e.r) * (radius + e.r)) {
                e.stunUntil = Math.max(e.stunUntil, time + dur);
                e.slowUntil = time + dur + 1f;
            }
        }
    }

    void blizzard(Unit src, float x, float y, float radius) {
        for (Unit e : units) {
            if (e.dead || e.team == src.team || e.team == C.TEAM_NEUTRAL) continue;
            if (dist2(x, y, e.x, e.y) < (radius + e.r) * (radius + e.r)) {
                e.dotT = 3;
                e.dotDmg = 60;
                e.dotSrcId = src.id;
            }
        }
    }

    void curseArea(Unit src, float x, float y, float radius) {
        for (Unit e : units) {
            if (e.dead || e.team == src.team || e.team == C.TEAM_NEUTRAL) continue;
            if (dist2(x, y, e.x, e.y) < (radius + e.r) * (radius + e.r)) {
                e.dotT = 3;
                e.dotDmg = 55;
                e.dotSrcId = src.id;
            }
        }
    }

    void healAllies(Unit src, float radius, float amount) {
        for (Unit h : heroes) {
            if (h.dead || h.team != src.team) continue;
            if (dist2(src.x, src.y, h.x, h.y) > (radius + h.r) * (radius + h.r)) continue;
            h.hp = Math.min(h.maxHp, h.hp + amount);
            fxs.add(new Fx(Fx.TEXT, h.x, h.y - h.r - 10, 34, 0xFF7FE07F, 0.8f, "+" + (int) amount));
        }
    }

    void poisonArea(Unit src, float radius) {
        for (Unit e : units) {
            if (e.dead || e.team == src.team || e.team == C.TEAM_NEUTRAL) continue;
            if (dist2(src.x, src.y, e.x, e.y) < (radius + e.r) * (radius + e.r)) {
                e.dotT = 3;
                e.dotDmg = 45;
                e.dotSrcId = src.id;
            }
        }
    }

    Unit nearestEnemyHero(Unit u, float range) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : heroes) {
            if (e.dead || e.team == u.team || e.invisible(time)) continue;
            float d = dist(u, e);
            if (d < range && d < bd) { bd = d; best = e; }
        }
        return best;
    }

    public String tryCommand(int pid, String text) {
        Unit me = heroByPid(pid);
        if (me == null) return "Ошибка: герой не найден";
        String low = text.trim().toLowerCase();
        String[] parts = low.split("\\s+");
        if (parts.length < 2) return "Команды: #ZHDADMIN help";
        String cmd = parts[1];
        String arg = parts.length > 2 ? parts[2] : "";
        switch (cmd) {
            case "help": case "помощь":
                return "Команды: money/деньги N, level/уровень N, drain/слить НИК, win/победа, lose/поражение, heal/лечить [НИК], kill/убить НИК, freeze/заморозить НИК, buff/усилить";
            case "money": case "деньги": {
                int n = parseInt(arg, 0);
                me.gold += n;
                log(me.nick + " получил " + n + " золота (консоль)");
                return "+" + n + " золота. Баланс: " + me.gold;
            }
            case "level": case "уровень": {
                int n = parseInt(arg, 1);
                int target = Math.max(1, Math.min(C.MAX_LEVEL, n));
                while (me.level < target) { me.xp += (int) C.xpNeed(me.level); checkLevel(me); }
                me.level = target;
                return "Уровень установлен: " + me.level;
            }
            case "drain": case "слить": {
                Unit v = findHeroByNick(arg);
                if (v == null) return "Игрок не найден: " + arg;
                if (v == me) return "Нельзя слить золото у себя";
                int amount = v.gold;
                v.gold = 0;
                me.gold += amount;
                log(me.nick + " слил " + amount + " золота у " + v.nick + " (консоль)");
                return "Слито " + amount + " золота у " + v.nick;
            }
            case "win": case "победа": {
                Unit base = findBase(me.team == 0 ? 1 : 0);
                if (base != null) {
                    while (towersAlive(base.team) > 0) {
                        for (Unit u : units) if (u.type == Unit.TOWER && u.team == base.team && !u.dead) { u.hp = 0; killUnit(me, u); }
                    }
                    base.hp = 0;
                    killUnit(me, base);
                }
                return "Победа активирована!";
            }
            case "lose": case "поражение": {
                Unit base = findBase(me.team);
                if (base != null) {
                    while (towersAlive(base.team) > 0) {
                        for (Unit u : units) if (u.type == Unit.TOWER && u.team == base.team && !u.dead) { u.hp = 0; killUnit(me, u); }
                    }
                    base.hp = 0;
                    killUnit(me, base);
                }
                return "Поражение активировано";
            }
            case "heal": case "лечить": {
                Unit v = arg.isEmpty() || arg.equals("me") || arg.equals("я") ? me : findHeroByNick(arg);
                if (v == null) return "Игрок не найден";
                v.hp = v.maxHp; v.mana = v.maxMana; v.dotT = 0; v.stunUntil = 0;
                return v.nick + " полностью восстановлен";
            }
            case "kill": case "убить": {
                Unit v = findHeroByNick(arg);
                if (v == null) return "Игрок не найден: " + arg;
                dealDamage(me, v, v.hp);
                return v.nick + " убит (консоль)";
            }
            case "freeze": case "заморозить": {
                Unit v = findHeroByNick(arg);
                if (v == null) return "Игрок не найден: " + arg;
                v.stunUntil = time + 3;
                fxs.add(new Fx(Fx.RING, v.x, v.y, 120, 0xFF7FD4FF, 0.8f, ""));
                return v.nick + " заморожен на 3 сек";
            }
            case "buff": case "усилить": {
                me.buffAtkSpd += 0.5f; me.buffSpd += 0.4f; me.buffT = 30;
                me.lordT = C.LORD_TIME;
                return "Усиление активно 30 сек";
            }
            default:
                return "Неизвестная команда. #ZHDADMIN help";
        }
    }

    int parseInt(String s, int def) {
        try { return Integer.parseInt(s.replaceAll("[^0-9-]", "")); } catch (Exception e) { return def; }
    }

    Unit findHeroByNick(String nick) {
        if (nick == null || nick.isEmpty()) return null;
        String n = nick.toLowerCase();
        for (Unit h : heroes) if (h.nick.toLowerCase().contains(n) || n.contains(h.nick.toLowerCase())) return h;
        return null;
    }

    Unit findBase(int team) {
        for (Unit u : units) if (u.type == Unit.BASE && u.team == team) return u;
        return null;
    }
}
