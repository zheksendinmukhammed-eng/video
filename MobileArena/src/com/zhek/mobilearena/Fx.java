package com.zhek.mobilearena;

public class Fx {
    public static final int TEXT = 0, RING = 1, BLAST = 2;
    public float x, y, t, life;
    public int kind, color;
    public float size;
    public String text;

    public Fx(int kind, float x, float y, float size, int color, float life, String text) {
        this.kind = kind; this.x = x; this.y = y; this.size = size; this.color = color; this.life = life; this.t = 0; this.text = text;
    }
}
