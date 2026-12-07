package com.zhek.mobilearena;

public class Proj {
    public float x, y, vx, vy;
    public float speed;
    public float dmg;
    public int srcId, team;
    public float range, traveled;
    public int kind;
    public float radius = 20;
    public int targetId = -1;

    public Proj(float x, float y, float tx, float ty, float speed, float dmg, int srcId, int team, float range, int kind) {
        this.x = x; this.y = y;
        float dx = tx - x, dy = ty - y;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 1) len = 1;
        this.vx = dx / len; this.vy = dy / len;
        this.speed = speed; this.dmg = dmg; this.srcId = srcId; this.team = team;
        this.range = range; this.kind = kind;
    }
}
