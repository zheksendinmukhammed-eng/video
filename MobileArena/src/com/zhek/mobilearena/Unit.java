package com.zhek.mobilearena;

public class Unit {
    public static final int HERO = 0, MINION = 1, TOWER = 2, BASE = 3, CAMP = 4;

    public int id, type, team;
    public float x, y, r;
    public float hp, maxHp;
    public boolean dead;

    public float atk, atkRange, atkCd, cdLeft;
    public float mana, maxMana;
    public float speed;
    public int targetId = -1;
    public float combatT;

    public int lane = -1, wp = 0;
    public int kind = 0;

    public boolean isHero;
    public String nick = "";
    public int pid = -1;
    public boolean bot;
    public int heroType;
    public int level = 1, xp = 0, gold = 0;
    public int kills, deaths, assists, streak;
    public float[] skillCd = new float[3];
    public float respawn;
    public int items;
    public float buffAtkSpd, buffSpd, buffT;
    public float shield, invisUntil, slowUntil, dotT, dotDmg, dotSrcId = -1;
    public float stunUntil;
    public float noDmgT;
    public float redBuffT, blueBuffT, lordT, recallT;
    public float critChance, lifesteal;
    public int difficulty = 1;

    public float tx, ty;
    public float thinkT, respawnT, moveX, moveY;
    public boolean attackHold;

    public void applyItem(int idx) {
        switch (idx) {
            case 0: atk += 30; break;
            case 1: maxHp += 400; hp += 400; break;
            case 2: speed += 40; break;
            case 3: buffAtkSpd += 0.20f; break;
            case 4: maxHp += 150; hp += 150; atk += 15; break;
            case 5: atk += 50; maxHp += 200; hp += 200; break;
            case 6: atk += 25; buffAtkSpd += 0.10f; break;
            case 7: maxHp += 250; hp += 250; maxMana += 150; mana += 150; break;
            case 8: speed += 25; maxHp += 150; hp += 150; break;
            case 9: atk += 40; maxHp += 300; hp += 300; break;
            case 10: atk += 25; lifesteal += 0.12f; break;
            case 11: atk += 30; critChance += 0.20f; break;
            case 12: atk += 40; maxHp += 250; hp += 250; break;
            case 13: maxMana += 300; mana += 300; atk += 20; break;
            case 14: maxHp += 600; hp += 600; break;
            case 15: speed += 80; break;
            case 16: buffAtkSpd += 0.35f; break;
            case 17: atk += 60; maxHp += 400; hp += 400; critChance += 0.10f; break;
        }
    }

    public float effAtk() {
        float m = 1f;
        if (redBuffT > 0) m *= 1.25f;
        if (lordT > 0) m *= 1.20f;
        return atk * m;
    }

    public boolean invisible(float now) { return now < invisUntil; }
    public boolean stunned(float now) { return now < stunUntil; }
}
