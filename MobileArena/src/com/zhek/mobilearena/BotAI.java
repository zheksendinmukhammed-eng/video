package com.zhek.mobilearena;

public class BotAI {
    public static void think(Game g, Unit u, float dt) {
        if (u.respawnT > 0) { u.respawnT -= dt; return; }
        if (u.stunned(g.time)) return;
        u.thinkT -= dt;
        if (u.thinkT > 0) {
            applyMove(g, u, dt);
            return;
        }
        float react = u.difficulty >= 2 ? 0.18f : (u.difficulty == 1 ? 0.30f : 0.55f);
        u.thinkT = react + (float) Math.random() * react;

        decide(g, u);
        applyMove(g, u, dt);
    }

    static void applyMove(Game g, Unit u, float dt) {
        if (u.moveX == 0 && u.moveY == 0) return;
        g.moveUnit(u, u.moveX, u.moveY, dt);
    }

    static void decide(Game g, Unit u) {
        float hpFrac = u.hp / u.maxHp;
        Unit myBase = g.findBase(u.team);
        Unit enemyBase = g.findBase(u.team == 0 ? 1 : 0);
        Unit nearestEnemyHero = nearestEnemyHero(g, u, 700);
        Unit threat = nearestEnemyHero(g, u, u.atkRange + 250);

        if (hpFrac < 0.28f) {
            setState(u, myBase.x, myBase.y, -1);
            if (u.skillCd[0] <= 0 && hasEscape(u)) g.useSkill(u, 0, myBase.x, myBase.y);
            else if (u.skillCd[2] <= 0 && hasEscape2(u)) g.useSkill(u, 2, myBase.x, myBase.y);
            autoBuy(g, u);
            return;
        }

        Unit defending = nearestThreatToBase(g, u, myBase, 1500);
        if (defending != null) {
            engage(g, u, defending);
            return;
        }

        Unit allyFight = assistAlly(g, u);
        if (allyFight != null) {
            engage(g, u, allyFight);
            return;
        }

        // лейт-гейм: идём на базу врага
        if (g.time > 720 && hpFrac > 0.5f && enemyBase != null) {
            Unit tgt = bestFarmTarget(g, u);
            if (tgt == null) tgt = nearestStructure(g, u, u.team == 0 ? 1 : 0, 2500);
            u.targetId = tgt != null ? tgt.id : -1;
            if (tgt != null && g.dist(u, tgt) > u.atkRange) setState(u, tgt.x, tgt.y, -1);
            else if (tgt == null) setState(u, enemyBase.x, enemyBase.y, -1);
            else setState(u, u.x, u.y, -1);
            trySkills(g, u, tgt, nearestEnemyHero);
            autoBuy(g, u);
            return;
        }

        // середина игры: командой на Лорда Бездны
        Unit boss = nearestCampOfKind(g, u, C.CAMP_BOSS, 2600);
        if (boss != null && g.time > 420 && hpFrac > 0.65f && u.level >= 9 && alliesNear(g, u, boss) >= 2) {
            u.targetId = boss.id;
            if (g.dist(u, boss) > u.atkRange) setState(u, boss.x, boss.y, -1);
            else setState(u, u.x, u.y, -1);
            trySkills(g, u, boss, null);
            autoBuy(g, u);
            return;
        }

        if (threat != null && hpFrac > 0.45f) {
            engage(g, u, threat);
            return;
        }

        float[] lanePoint = lanePos(g, u);
        if (lanePoint != null) setState(u, lanePoint[0], lanePoint[1], -1);
        else if (enemyBase != null) setState(u, enemyBase.x, enemyBase.y, -1);

        Unit farm = bestFarmTarget(g, u);
        if (farm != null) {
            u.targetId = farm.id;
            if (g.dist(u, farm) > u.atkRange) setState(u, farm.x, farm.y, -1);
            else setState(u, u.x, u.y, -1);
            trySkills(g, u, farm, nearestEnemyHero);
            return;
        }
        Unit enemyTower = nearestStructure(g, u, u.team == 0 ? 1 : 0, 900);
        if (enemyTower != null && hpFrac > 0.5f) {
            u.targetId = enemyTower.id;
            if (g.dist(u, enemyTower) > u.atkRange) setState(u, enemyTower.x, enemyTower.y, -1);
            else setState(u, u.x, u.y, -1);
            return;
        }
        Unit camp = nearestCamp(g, u, 1100);
        if (camp != null && hpFrac > 0.6f) {
            u.targetId = camp.id;
            if (g.dist(u, camp) > u.atkRange) setState(u, camp.x, camp.y, -1);
            else setState(u, u.x, u.y, -1);
            return;
        }
        if (enemyBase != null) setState(u, enemyBase.x, enemyBase.y, -1);
        trySkills(g, u, null, nearestEnemyHero);
        autoBuy(g, u);
    }

    static void engage(Game g, Unit u, Unit enemy) {
        u.targetId = enemy.id;
        float d = g.dist(u, enemy);
        float wantRange = u.atkRange * 0.85f;
        if (u.heroType == C.HERO_MARKSMAN || u.heroType == C.HERO_MAGE || u.heroType == C.HERO_FROST || u.heroType == C.HERO_NECRO) {
            if (d < wantRange * 0.55f) setState(u, u.x - (enemy.x - u.x), u.y - (enemy.y - u.y), -1);
            else if (d > wantRange) setState(u, enemy.x, enemy.y, -1);
            else setState(u, u.x, u.y, -1);
        } else {
            if (d > u.atkRange) setState(u, enemy.x, enemy.y, -1);
            else setState(u, u.x, u.y, -1);
        }
        trySkills(g, u, enemy, enemy);
    }

    static void trySkills(Game g, Unit u, Unit target, Unit heroTarget) {
        if (heroTarget != null && g.dist(u, heroTarget) < 650) {
            if (u.skillCd[0] <= 0 && u.mana > 60 && !hasEscape(u)) g.useSkill(u, 0, heroTarget.x, heroTarget.y);
            else if (u.skillCd[1] <= 0 && u.mana > 80) g.useSkill(u, 1, heroTarget.x, heroTarget.y);
            return;
        }
        if (u.heroType == C.HERO_PALADIN && u.skillCd[0] <= 0 && u.mana > 60 && u.hp < u.maxHp * 0.6f) {
            g.useSkill(u, 0, u.x, u.y);
            return;
        }
        if (target != null && u.skillCd[1] <= 0 && u.mana > 90 && g.dist(u, target) < 350) {
            g.useSkill(u, 1, target.x, target.y);
        }
    }

    static boolean hasEscape(Unit u) {
        return u.heroType == C.HERO_ASSASSIN || u.heroType == C.HERO_MAGE || u.heroType == C.HERO_WARRIOR || u.heroType == C.HERO_MARKSMAN || u.heroType == C.HERO_MONK;
    }

    static boolean hasEscape2(Unit u) {
        return u.heroType == C.HERO_ASSASSIN || u.heroType == C.HERO_MAGE;
    }

    static void autoBuy(Game g, Unit u) {
        int[] order;
        if (u.heroType == C.HERO_MARKSMAN || u.heroType == C.HERO_HUNTRESS) order = new int[]{2, 0, 11, 16, 3, 17};
        else if (u.heroType == C.HERO_MAGE || u.heroType == C.HERO_FROST || u.heroType == C.HERO_NECRO || u.heroType == C.HERO_STORMPRIEST) order = new int[]{2, 13, 0, 4, 5, 17};
        else if (u.heroType == C.HERO_PALADIN) order = new int[]{2, 1, 0, 14, 12, 17};
        else order = new int[]{2, 0, 1, 10, 12, 17};
        for (int idx : order) {
            if (u.items >= 6) break;
            if (u.gold >= C.SHOP_COST[idx]) g.buyItem(u, idx);
        }
    }

    static float[] lanePos(Game g, Unit u) {
        // продвигаемся по своей линии за фронтом крипов
        Unit front = null;
        float bd = 1e9f;
        for (Unit m : g.units) {
            if (m.dead || m.type != Unit.MINION || m.team != u.team) continue;
            float d = g.dist(u, m);
            if (d < bd) { bd = d; front = m; }
        }
        if (front != null && bd < 1800) return new float[]{front.x, front.y};
        if (u.lane >= 0 && u.lane < 3) {
            float frac = u.team == 0 ? 0.72f : 0.28f;
            float[] goal = g.team0 ? null : null; // placeholder
            float[][] wps = Game.LANES[u.lane];
            float[] p = u.team == 0 ? Game.posAlong(wps, Game.LANE_LEN[u.lane] * frac)
                    : Game.mirrorPath(Game.LANE_LEN[u.lane] * frac, u.lane);
            return p;
        }
        return new float[]{2000, 2000};
    }

    static int alliesNear(Game g, Unit u, Unit around) {
        int n = 0;
        for (Unit h : g.heroes) {
            if (h == u || h.dead || h.team != u.team) continue;
            if (g.dist(h, around) < 900) n++;
        }
        return n;
    }

    static Unit nearestEnemyHero(Game g, Unit u, float range) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : g.heroes) {
            if (e.dead || e.team == u.team || e.invisible(g.time)) continue;
            float d = g.dist(u, e);
            if (d < range && d < bd) { bd = d; best = e; }
        }
        return best;
    }

    static Unit bestFarmTarget(Game g, Unit u) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : g.units) {
            if (e.dead || e.team == u.team) continue;
            if (e.team == C.TEAM_NEUTRAL && (e.type != Unit.CAMP || e.kind == C.CAMP_RUNE)) continue;
            if (e.type != Unit.MINION && e.type != Unit.CAMP) continue;
            float d = g.dist(u, e);
            if (d < u.atkRange + 500 && d < bd) { bd = d; best = e; }
        }
        return best;
    }

    static Unit nearestStructure(Game g, Unit u, int team, float range) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : g.units) {
            if (e.dead || e.team != team) continue;
            if (e.type != Unit.TOWER && e.type != Unit.BASE) continue;
            // база неуязвима, пока стоят башни — не тратим время
            if (e.type == Unit.BASE && g.towersAlive(team) > 0) continue;
            float d = g.dist(u, e);
            if (d < range && d < bd) { bd = d; best = e; }
        }
        return best;
    }

    static Unit nearestCamp(Game g, Unit u, float range) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : g.units) {
            if (e.dead || e.type != Unit.CAMP || e.kind == C.CAMP_RUNE) continue;
            if (e.kind == C.CAMP_BOSS) continue;
            float d = g.dist(u, e);
            if (d < range && d < bd) { bd = d; best = e; }
        }
        return best;
    }

    static Unit nearestCampOfKind(Game g, Unit u, int kind, float range) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : g.units) {
            if (e.dead || e.type != Unit.CAMP || e.kind != kind) continue;
            float d = g.dist(u, e);
            if (d < range && d < bd) { bd = d; best = e; }
        }
        return best;
    }

    static Unit assistAlly(Game g, Unit u) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit ally : g.heroes) {
            if (ally == u || ally.dead || ally.team != u.team) continue;
            for (Unit enemy : g.heroes) {
                if (enemy.dead || enemy.team == u.team || enemy.invisible(g.time)) continue;
                if (g.dist(ally, enemy) > 400) continue;
                float d = g.dist(u, enemy);
                if (d < 1300 && d < bd) {
                    bd = d;
                    best = enemy;
                }
            }
        }
        return best;
    }

    static Unit nearestThreatToBase(Game g, Unit u, Unit base, float range) {
        Unit best = null;
        float bd = 1e9f;
        for (Unit e : g.units) {
            if (e.dead || e.team == u.team || e.team == C.TEAM_NEUTRAL) continue;
            float d = g.dist(base, e);
            if (d < range && d < bd) {
                bd = d;
                best = e;
            }
        }
        return best;
    }

    static void setState(Unit u, float x, float y, int targetId) {
        float dx = x - u.x, dy = y - u.y;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 30) {
            u.moveX = 0; u.moveY = 0;
        } else {
            u.moveX = dx / len;
            u.moveY = dy / len;
        }
    }
}
