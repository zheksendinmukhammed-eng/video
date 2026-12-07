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
    public int kills, deaths, assists;
    public float[] skillCd = new float[3];
    public float respawn;
    public int items;
    public float buffAtkSpd, buffSpd, buffT;
    public float shield, invisUntil, slowUntil, dotT, dotDmg, dotSrcId = -1;
    public float noDmgT;
    public float redBuffT, blueBuffT, recallT;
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
        }
    }

    public float effAtk() { return redBuffT > 0 ? atk * 1.25f : atk; }

    public boolean invisible(float now) { return now < invisUntil; }
}
