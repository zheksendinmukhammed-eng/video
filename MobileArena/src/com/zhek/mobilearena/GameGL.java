package com.zhek.mobilearena;

import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.opengl.Matrix;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.ShortBuffer;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

public class GameGL implements GLSurfaceView.Renderer {
    public Game game;
    public int width, height;
    public float camX = 2000, camY = 2000;

    private final float[] proj = new float[16];
    private final float[] view = new float[16];
    private final float[] vp = new float[16];
    private final float[] vpInv = new float[16];
    private final float[] model = new float[16];
    private final float[] mvp = new float[16];

    private int prog;
    private int uMVP, uColor, uDay, aPos, aNormal;

    private Mesh ground, grid, lanes, ring, cube, cyl, heroBody, sphere, disc, projS;

    private static final String VS =
            "uniform mat4 uMVP;\n" +
            "attribute vec3 aPos;\n" +
            "attribute vec3 aNormal;\n" +
            "varying vec3 vN;\n" +
            "void main(){ vN = aNormal; gl_Position = uMVP * vec4(aPos, 1.0); }";
    private static final String FS =
            "precision mediump float;\n" +
            "uniform vec4 uColor;\n" +
            "uniform float uDay;\n" +
            "varying vec3 vN;\n" +
            "void main(){\n" +
            "  vec3 L = normalize(vec3(0.45, 1.0, 0.35));\n" +
            "  float d = max(dot(normalize(vN), L), 0.0);\n" +
            "  float light = (0.45 + 0.6 * d) * (0.78 + 0.22 * uDay);\n" +
            "  gl_FragColor = vec4(uColor.rgb * light, uColor.a);\n" +
            "}";

    static class Mesh {
        FloatBuffer v;
        ShortBuffer i;
        int count;
        boolean lines;
    }

    public GameGL(Game g) {
        game = g;
    }

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        GLES20.glClearColor(0.03f, 0.05f, 0.04f, 1f);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glEnable(GLES20.GL_CULL_FACE);
        GLES20.glCullFace(GLES20.GL_BACK);

        int vs = compile(GLES20.GL_VERTEX_SHADER, VS);
        int fs = compile(GLES20.GL_FRAGMENT_SHADER, FS);
        prog = GLES20.glCreateProgram();
        GLES20.glAttachShader(prog, vs);
        GLES20.glAttachShader(prog, fs);
        GLES20.glLinkProgram(prog);
        uMVP = GLES20.glGetUniformLocation(prog, "uMVP");
        uColor = GLES20.glGetUniformLocation(prog, "uColor");
        uDay = GLES20.glGetUniformLocation(prog, "uDay");
        aPos = GLES20.glGetAttribLocation(prog, "aPos");
        aNormal = GLES20.glGetAttribLocation(prog, "aNormal");

        ground = quad(-100, -100, C.WORLD + 200, C.WORLD + 200);
        grid = gridMesh();
        lanes = lanesMesh();
        ring = discMesh(1f, 48);
        cube = cubeMesh(1f);
        cyl = cylinderMesh(0.5f, 1f, 20);
        sphere = sphereMesh(0.5f, 12, 16);
        disc = discMesh(1f, 32);
        heroBody = heroMesh();
        projS = sphereMesh(0.5f, 6, 8);
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        width = w;
        height = Math.max(1, h);
        GLES20.glViewport(0, 0, w, height);
    }

    int compile(int type, String src) {
        int s = GLES20.glCreateShader(type);
        GLES20.glShaderSource(s, src);
        GLES20.glCompileShader(s);
        return s;
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        long now = System.nanoTime();
        if (lastFrame == 0) lastFrame = now;
        float dt = Math.min(0.05f, (now - lastFrame) / 1e9f);
        lastFrame = now;
        if (!game.over) {
            if (game.isClient) game.tickClient(dt);
            else game.tick(dt);
        }
        followCam(dt);

        float eyeH = 1250, eyeBack = 950;
        Matrix.setLookAtM(view, 0,
                camX, eyeH, camY + eyeBack,
                camX, 0, camY,
                0, 1, 0);
        float aspect = (float) width / height;
        Matrix.perspectiveM(proj, 0, 42, aspect, 10, 12000);
        Matrix.multiplyMM(vp, 0, proj, 0, view, 0);
        Matrix.invertM(vpInv, 0, vp, 0);

        // цикл дня и ночи: 4 минуты на полный круг
        float dayF = 0.5f + 0.5f * (float) Math.sin(game.time * Math.PI * 2 / 240.0);

        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glUseProgram(prog);
        GLES20.glUniform1f(uDay, dayF);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glEnableVertexAttribArray(aNormal);

        draw(ground, 0, 0, 0, 0.11f, 0.19f, 0.12f, 1, false);
        drawLines(grid, 0.24f, 0.36f, 0.24f, 0.35f);
        drawLines(lanes, 0.42f, 0.50f, 0.30f, 0.9f);

        synchronized (game.units) {
            for (Unit u : game.units) {
                if (u.dead || u.isHero) continue;
                switch (u.type) {
                    case Unit.TOWER: drawTower(u); break;
                    case Unit.BASE: drawBase(u); break;
                    case Unit.CAMP: drawCamp(u); break;
                    case Unit.MINION: drawMinion(u); break;
                }
            }
        }
        synchronized (game.units) {
            for (Unit u : game.heroes) {
                if (!u.dead) drawHero(u);
            }
        }
        synchronized (game.projs) {
            for (Proj p : game.projs) {
                int c = p.kind == 2 ? 0xFFB26FFF : (p.kind == 3 ? 0xFFFF8A3D : (p.kind == 4 ? 0xFF7FD4FF : 0xFFFFE08A));
                setColor(c, 1);
                drawAt(projS, p.x, 70, p.y, 44, 44, 44, false);
            }
        }
        synchronized (game.fxs) {
            for (Fx f : game.fxs) {
                float k = f.t / f.life;
                float a = 1 - k;
                int col = f.color;
                float r = ((col >> 16) & 255) / 255f, g2 = ((col >> 8) & 255) / 255f, b = (col & 255) / 255f;
                if (f.kind == Fx.RING) {
                    GLES20.glDepthMask(false);
                    setColorRGBA(r, g2, b, a * 0.8f);
                    drawAt(ring, f.x, 8, f.y, f.size * (0.5f + k) * 2, f.size * (0.5f + k) * 2, 30, false);
                    GLES20.glDepthMask(true);
                } else if (f.kind == Fx.BLAST) {
                    GLES20.glDepthMask(false);
                    setColorRGBA(r, g2, b, a * 0.5f);
                    drawAt(cyl, f.x, 0, f.y, f.size * (0.6f + k * 0.8f) * 2, 220 + k * 250, f.size * (0.6f + k * 0.8f) * 2, false);
                    GLES20.glDepthMask(true);
                }
            }
        }
        GLES20.glDisableVertexAttribArray(aPos);
        GLES20.glDisableVertexAttribArray(aNormal);
    }

    long lastFrame;

    void followCam(float dt) {
        Unit h = game.myHero();
        float tx = h != null && !h.dead ? h.x : 2000;
        float ty = h != null && !h.dead ? h.y : 2000;
        float k = Math.min(1, dt * 6);
        camX += (tx - camX) * k;
        camY += (ty - camY) * k;
    }

    float[] scr = new float[4];

    public float[] project(float wx, float wy, float wz) {
        float[] v = {wx, wz, wy, 1};
        float[] out = new float[4];
        Matrix.multiplyMV(out, 0, vp, 0, v, 0);
        scr[0] = (out[0] / out[3] * 0.5f + 0.5f) * width;
        scr[1] = (1 - (out[1] / out[3] * 0.5f + 0.5f)) * height;
        scr[2] = out[2] / out[3];
        scr[3] = out[3] > 0 ? 1 : 0;
        return scr;
    }

    public float[] groundAt(float px, float py) {
        float[] near = unproject(px, py, 0);
        float[] far = unproject(px, py, 1);
        if (near == null || far == null) return null;
        float dx = far[0] - near[0], dy = far[1] - near[1], dz = far[2] - near[2];
        if (Math.abs(dz) < 1e-6) return null;
        float t = -near[2] / dz;
        if (t < 0) return null;
        float x = near[0] + dx * t;
        float z = near[1] + dy * t;
        return new float[]{x, z};
    }

    float[] unproject(float px, float py, float ndcZ) {
        float nx = px / width * 2 - 1;
        float ny = 1 - py / height * 2;
        float[] v = {nx, ny, ndcZ * 2 - 1, 1};
        float[] out = new float[4];
        Matrix.multiplyMV(out, 0, vpInv, 0, v, 0);
        if (Math.abs(out[3]) < 1e-9) return null;
        return new float[]{out[0] / out[3], out[1] / out[3], out[2] / out[3]};
    }

    void setColor(int argb, float alphaMul) {
        float a = ((argb >> 24) & 255) / 255f * alphaMul;
        float r = ((argb >> 16) & 255) / 255f;
        float g = ((argb >> 8) & 255) / 255f;
        float b = (argb & 255) / 255f;
        GLES20.glUniform4f(uColor, r, g, b, a);
    }

    void setColorRGBA(float r, float g, float b, float a) {
        GLES20.glUniform4f(uColor, r, g, b, a);
    }

    void draw(Mesh m, float x, float y, float z, float sx, float sy, float sz, int color, boolean depthOff) {
        setColor(color, 1);
        drawAt(m, x, y, z, sx, sy, sz, depthOff);
    }

    void drawAt(Mesh m, float x, float y, float z, float sx, float sy, float sz, boolean depthOff) {
        Matrix.setIdentityM(model, 0);
        Matrix.translateM(model, 0, x, y, z);
        Matrix.scaleM(model, 0, sx, sy, sz);
        Matrix.multiplyMM(mvp, 0, vp, 0, model, 0);
        GLES20.glUniformMatrix4fv(uMVP, 1, false, mvp, 0);
        if (depthOff) GLES20.glDepthMask(false);
        m.v.position(0);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, m.v);
        m.v.position(3);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 24, m.v);
        m.v.position(0);
        if (m.lines) {
            GLES20.glDrawElements(GLES20.GL_LINES, m.count, GLES20.GL_UNSIGNED_SHORT, m.i);
        } else {
            GLES20.glDrawElements(GLES20.GL_TRIANGLES, m.count, GLES20.GL_UNSIGNED_SHORT, m.i);
        }
        if (depthOff) GLES20.glDepthMask(true);
    }

    void drawLines(Mesh m, float r, float g, float b, float a) {
        setColorRGBA(r, g, b, a);
        drawAt(m, 0, 0, 0, 1, 1, 1, false);
    }

    void drawTower(Unit u) {
        int tc = C.teamColor(u.team);
        float s = u.r * 2;
        setColor(0xFF5A6472, 1);
        drawAt(cyl, u.x, 0, u.y, s, 420, s, false);
        setColor(tc, 1);
        drawAt(cube, u.x, 420, u.y, s * 0.9f, s * 0.9f, s * 0.9f, false);
        setColor(0xFFFFFFFF, 1);
        drawAt(sphere, u.x, 470, u.y, s * 0.4f, s * 0.4f, s * 0.4f, false);
        setColor(tc, 0.35f);
        GLES20.glDepthMask(false);
        drawAt(ring, u.x, 4, u.y, u.atkRange * 2, u.atkRange * 2, 6, false);
        GLES20.glDepthMask(true);
    }

    void drawBase(Unit u) {
        int tc = C.teamColor(u.team);
        float s = u.r * 2.4f;
        boolean invuln = game.towersAlive(u.team) > 0;
        setColor(invuln ? 0xFF88AACC : tc, 1);
        drawAt(cyl, u.x, 0, u.y, s, 260, s, false);
        setColor(0xFFE8ECF2, 1);
        drawAt(cube, u.x, 330, u.y, 190, 190, 190, false);
        setColor(tc, 0.9f);
        drawAt(cube, u.x, 330, u.y, 130, 130, 130, false);
        if (invuln) {
            setColor(0xFF88DDFF, 0.3f + 0.15f * (float) Math.sin(game.time * 4));
            GLES20.glDepthMask(false);
            drawAt(ring, u.x, 6, u.y, s * 2.2f, s * 2.2f, 14, false);
            GLES20.glDepthMask(true);
        }
    }

    void drawCamp(Unit u) {
        if (u.kind == C.CAMP_RUNE) {
            // парящая руна
            float bob = (float) Math.sin(game.time * 3 + u.x) * 20;
            int rc = 0xFF55DDFF;
            setColor(rc, 0.8f);
            drawAt(sphere, u.x, 90 + bob, u.y, 50, 50, 50, false);
            setColor(rc, 0.4f);
            GLES20.glDepthMask(false);
            float pulse = 1 + 0.2f * (float) Math.sin(game.time * 5);
            drawAt(ring, u.x, 6, u.y, 130 * pulse, 130 * pulse, 16, false);
            GLES20.glDepthMask(true);
            return;
        }
        if (u.kind == C.CAMP_BOSS) {
            // Лорд Бездны
            float s = u.r * 2.2f;
            setColor(0xFF3A2450, 1);
            drawAt(cyl, u.x, 0, u.y, s, 260, s, false);
            setColor(0xFFB04DFF, 1);
            drawAt(sphere, u.x, 300, u.y, s * 1.2f, s * 1.2f, s * 1.2f, false);
            setColor(0xFFFF44AA, 1);
            drawAt(cube, u.x, 520, u.y, 90, 90, 90, false);
            setColor(0xFFB04DFF, 0.3f);
            GLES20.glDepthMask(false);
            drawAt(ring, u.x, 6, u.y, 480, 480, 20, false);
            GLES20.glDepthMask(true);
            return;
        }
        float s = u.r * 2;
        setColor(u.kind == C.BUFF_RED ? 0xFFD9534F : (u.kind == C.BUFF_BLUE ? 0xFF4A90E2 : 0xFFB0A050), 1);
        drawAt(sphere, u.x, 55, u.y, s, s, s, false);
        setColor(0xFF6B5A2A, 1);
        drawAt(cyl, u.x, 0, u.y, s * 0.8f, 30, s * 0.8f, false);
    }

    void drawMinion(Unit u) {
        int tc = C.teamColor(u.team);
        float s = u.r * 1.7f;
        if (u.kind == 2) {
            // осадный крип
            setColor(0xFF7A6A50, 1);
            drawAt(cube, u.x, 0, u.y, s * 1.4f, 110, s * 1.4f, false);
            setColor(tc, 1);
            drawAt(cube, u.x, 130, u.y, s * 0.9f, s * 0.9f, s * 0.9f, false);
            return;
        }
        setColor(0xFF98A4AF, 1);
        drawAt(cyl, u.x, 0, u.y, s * 0.8f, 75, s * 0.8f, false);
        setColor(tc, 1);
        drawAt(sphere, u.x, 100, u.y, s, s, s, false);
    }

    void drawHero(Unit u) {
        boolean my = u.pid == game.myPid;
        boolean invis = u.invisible(game.time);
        boolean stunned = u.stunned(game.time);
        float alpha = invis ? 0.35f : 1f;
        int hc = C.HERO_COLORS[u.heroType];
        int tc = C.teamColor(u.team);
        float s = u.r * 1.9f;

        setColor(0xFF000000, 0.35f * alpha);
        GLES20.glDepthMask(false);
        drawAt(disc, u.x, 3, u.y, s * 1.6f, 10, s * 1.6f, false);
        GLES20.glDepthMask(true);

        setColorRGBA(((tc >> 16) & 255) / 255f, ((tc >> 8) & 255) / 255f, (tc & 255) / 255f, 0.9f * alpha);
        GLES20.glDepthMask(false);
        drawAt(ring, u.x, 5, u.y, s * 2.6f, s * 2.6f, 12, false);
        GLES20.glDepthMask(true);

        float bob = (float) Math.sin(game.time * 6 + u.id) * 6;
        setColorRGBA(((hc >> 16) & 255) / 255f, ((hc >> 8) & 255) / 255f, (hc & 255) / 255f, alpha);
        drawAt(heroBody, u.x, bob, u.y, s, s, s, false);

        if (u.shield > 0) {
            setColor(0xFFFFE07A, 0.4f);
            GLES20.glDepthMask(false);
            drawAt(sphere, u.x, 110, u.y, s * 2.4f, s * 2.4f, s * 2.4f, false);
            GLES20.glDepthMask(true);
        }
        if (stunned) {
            setColor(0xFF7FD4FF, 0.5f);
            GLES20.glDepthMask(false);
            float pulse = 1 + 0.15f * (float) Math.sin(game.time * 8);
            drawAt(ring, u.x, 8, u.y, s * 3f * pulse, s * 3f * pulse, 18, false);
            GLES20.glDepthMask(true);
        }
        if (u.lordT > 0) {
            setColor(0xFFB04DFF, 0.4f);
            GLES20.glDepthMask(false);
            drawAt(ring, u.x, 6, u.y, s * 3.8f, s * 3.8f, 16, false);
            GLES20.glDepthMask(true);
        }
        if (my) {
            setColor(0xFFFFD34D, 0.5f);
            GLES20.glDepthMask(false);
            drawAt(ring, u.x, 4, u.y, s * 3.4f, s * 3.4f, 14, false);
            GLES20.glDepthMask(true);
        }
    }

    static FloatBuffer fb(float[] arr) {
        ByteBuffer bb = ByteBuffer.allocateDirect(arr.length * 4);
        bb.order(ByteOrder.nativeOrder());
        FloatBuffer f = bb.asFloatBuffer();
        f.put(arr);
        f.position(0);
        return f;
    }

    static ShortBuffer sb(short[] arr) {
        ByteBuffer bb = ByteBuffer.allocateDirect(arr.length * 2);
        bb.order(ByteOrder.nativeOrder());
        ShortBuffer s = bb.asShortBuffer();
        s.put(arr);
        s.position(0);
        return s;
    }

    static Mesh mesh(float[] verts, short[] idx, boolean lines) {
        Mesh m = new Mesh();
        m.v = fb(verts);
        m.i = sb(idx);
        m.count = idx.length;
        m.lines = lines;
        return m;
    }

    static Mesh quad(float x0, float z0, float x1, float z1) {
        float[] v = {
                x0, 0, z1, 0, 1, 0,
                x1, 0, z1, 0, 1, 0,
                x1, 0, z0, 0, 1, 0,
                x0, 0, z0, 0, 1, 0};
        short[] i = {0, 1, 2, 0, 2, 3};
        return mesh(v, i, false);
    }

    static Mesh gridMesh() {
        int n = 10;
        float step = C.WORLD / (float) n;
        float[] v = new float[(n + 1) * 2 * 2 * 6];
        short[] idx = new short[(n + 1) * 4];
        int vi = 0, ii = 0;
        for (int k = 0; k <= n; k++) {
            float p = k * step;
            v[vi++] = p; v[vi++] = 0; v[vi++] = 0; v[vi++] = 0; v[vi++] = 1; v[vi++] = 0;
            v[vi++] = p; v[vi++] = 0; v[vi++] = C.WORLD; v[vi++] = 0; v[vi++] = 1; v[vi++] = 0;
            idx[ii++] = (short) (k * 2); idx[ii++] = (short) (k * 2 + 1);
            v[vi++] = 0; v[vi++] = 0; v[vi++] = p; v[vi++] = 0; v[vi++] = 1; v[vi++] = 0;
            v[vi++] = C.WORLD; v[vi++] = 0; v[vi++] = p; v[vi++] = 0; v[vi++] = 1; v[vi++] = 0;
            idx[ii++] = (short) (k * 2); idx[ii++] = (short) (k * 2 + 1);
        }
        return mesh(v, idx, true);
    }

    static Mesh lanesMesh() {
        int segs = 0;
        for (float[][] wps : Game.LANES) segs += wps.length - 1;
        float[] v = new float[segs * 4 * 6];
        short[] idx = new short[segs * 6];
        int vi = 0, ii = 0, base = 0;
        for (float[][] wps : Game.LANES) {
            for (int s = 1; s < wps.length; s++) {
                float ax = wps[s - 1][0], az = wps[s - 1][1];
                float bx = wps[s][0], bz = wps[s][1];
                float dx = bx - ax, dz = bz - az;
                float len = (float) Math.sqrt(dx * dx + dz * dz);
                float nx = -dz / len * 75, nz = dx / len * 75;
                float[] quad = {
                        ax + nx, 2, az + nz, 0, 1, 0,
                        ax - nx, 2, az - nz, 0, 1, 0,
                        bx - nx, 2, bz - nz, 0, 1, 0,
                        bx + nx, 2, bz + nz, 0, 1, 0};
                System.arraycopy(quad, 0, v, vi, 24);
                vi += 24;
                idx[ii++] = (short) base; idx[ii++] = (short) (base + 1); idx[ii++] = (short) (base + 2);
                idx[ii++] = (short) base; idx[ii++] = (short) (base + 2); idx[ii++] = (short) (base + 3);
                base += 4;
            }
        }
        return mesh(v, idx, false);
    }

    static Mesh discMesh(float r, int seg) {
        float[] v = new float[(seg + 2) * 6];
        short[] idx = new short[seg * 3];
        v[0] = 0; v[1] = 0; v[2] = 0; v[3] = 0; v[4] = 1; v[5] = 0;
        for (int k = 0; k <= seg; k++) {
            float a = (float) (k * Math.PI * 2 / seg);
            int o = (k + 1) * 6;
            v[o] = (float) Math.cos(a) * r; v[o + 1] = 0; v[o + 2] = (float) Math.sin(a) * r;
            v[o + 3] = 0; v[o + 4] = 1; v[o + 5] = 0;
        }
        for (int k = 0; k < seg; k++) {
            idx[k * 3] = 0;
            idx[k * 3 + 1] = (short) (k + 1);
            idx[k * 3 + 2] = (short) (k + 2);
        }
        return mesh(v, idx, false);
    }

    static Mesh cylinderMesh(float r, float h, int seg) {
        int side = seg * 2;
        float[] v = new float[(seg * 2 + 2 + seg + 2) * 6];
        short[] idx = new short[side * 3 + seg * 3 + seg * 3];
        int vi = 0, ii = 0;
        for (int k = 0; k <= seg; k++) {
            float a = (float) (k * Math.PI * 2 / seg);
            float cx = (float) Math.cos(a) * r, cz = (float) Math.sin(a) * r;
            float nx = (float) Math.cos(a), nz = (float) Math.sin(a);
            v[vi++] = cx; v[vi++] = 0; v[vi++] = cz; v[vi++] = nx; v[vi++] = 0; v[vi++] = nz;
            v[vi++] = cx; v[vi++] = h; v[vi++] = cz; v[vi++] = nx; v[vi++] = 0; v[vi++] = nz;
        }
        for (int k = 0; k < seg; k++) {
            idx[ii++] = (short) (k * 2); idx[ii++] = (short) (k * 2 + 2); idx[ii++] = (short) (k * 2 + 1);
            idx[ii++] = (short) (k * 2 + 1); idx[ii++] = (short) (k * 2 + 2); idx[ii++] = (short) (k * 2 + 3);
        }
        int topBase = (seg + 1) * 2;
        v[vi++] = 0; v[vi++] = h; v[vi++] = 0; v[vi++] = 0; v[vi++] = 1; v[vi++] = 0;
        for (int k = 0; k <= seg; k++) {
            float a = (float) (k * Math.PI * 2 / seg);
            v[vi++] = (float) Math.cos(a) * r; v[vi++] = h; v[vi++] = (float) Math.sin(a) * r;
            v[vi++] = 0; v[vi++] = 1; v[vi++] = 0;
        }
        for (int k = 0; k < seg; k++) {
            idx[ii++] = (short) topBase; idx[ii++] = (short) (topBase + 1 + k); idx[ii++] = (short) (topBase + 2 + k);
        }
        int botBase = (seg + 1) * 2 + seg + 2;
        v[vi++] = 0; v[vi++] = 0; v[vi++] = 0; v[vi++] = 0; v[vi++] = -1; v[vi++] = 0;
        for (int k = 0; k <= seg; k++) {
            float a = (float) (k * Math.PI * 2 / seg);
            v[vi++] = (float) Math.cos(a) * r; v[vi++] = 0; v[vi++] = (float) Math.sin(a) * r;
            v[vi++] = 0; v[vi++] = -1; v[vi++] = 0;
        }
        for (int k = 0; k < seg; k++) {
            idx[ii++] = (short) botBase; idx[ii++] = (short) (botBase + 2 + k); idx[ii++] = (short) (botBase + 1 + k);
        }
        return mesh(v, idx, false);
    }

    static Mesh cubeMesh(float s) {
        float h = s / 2;
        float[] p = {
                -h, 0, -h, h, 0, -h, h, 0, h, -h, 0, h,
                -h, s, -h, h, s, -h, h, s, h, -h, s, h};
        short[] f = {
                0, 1, 5, 0, 5, 4,
                1, 2, 6, 1, 6, 5,
                2, 3, 7, 2, 7, 6,
                3, 0, 4, 3, 4, 7,
                4, 5, 6, 4, 6, 7,
                3, 2, 1, 3, 1, 0};
        float[] v = new float[f.length * 4];
        short[] idx = new short[f.length];
        int vi = 0, ii = 0;
        float[][] normals = {{0, 0, -1}, {1, 0, 0}, {0, 0, 1}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}};
        for (int q = 0; q < f.length / 6; q++) {
            for (int k = 0; k < 6; k++) {
                int pi = f[q * 6 + k] * 3;
                v[vi++] = p[pi]; v[vi++] = p[pi + 1]; v[vi++] = p[pi + 2];
                v[vi++] = normals[q][0]; v[vi++] = normals[q][1]; v[vi++] = normals[q][2];
                idx[ii++] = (short) (q * 6 + k);
            }
        }
        return mesh(v, idx, false);
    }

    static Mesh sphereMesh(float r, int stacks, int slices) {
        int vc = (stacks + 1) * (slices + 1);
        float[] v = new float[vc * 6];
        short[] idx = new short[stacks * slices * 6];
        int vi = 0, ii = 0;
        for (int st = 0; st <= stacks; st++) {
            float phi = (float) (st * Math.PI / stacks);
            for (int sl = 0; sl <= slices; sl++) {
                float th = (float) (sl * Math.PI * 2 / slices);
                float nx = (float) (Math.sin(phi) * Math.cos(th));
                float ny = (float) Math.cos(phi);
                float nz = (float) (Math.sin(phi) * Math.sin(th));
                v[vi++] = nx * r; v[vi++] = ny * r + r; v[vi++] = nz * r;
                v[vi++] = nx; v[vi++] = ny; v[vi++] = nz;
            }
        }
        for (int st = 0; st < stacks; st++) {
            for (int sl = 0; sl < slices; sl++) {
                int a = st * (slices + 1) + sl;
                int b = a + slices + 1;
                idx[ii++] = (short) a; idx[ii++] = (short) b; idx[ii++] = (short) (a + 1);
                idx[ii++] = (short) (a + 1); idx[ii++] = (short) b; idx[ii++] = (short) (b + 1);
            }
        }
        return mesh(v, idx, false);
    }

    static Mesh heroMesh() {
        Mesh body = cylinderMesh(0.36f, 1.1f, 14);
        Mesh head = sphereMesh(0.26f, 8, 12);
        float[] bv = new float[body.v.capacity() + head.v.capacity()];
        body.v.get(bv, 0, body.v.capacity());
        head.v.get(bv, body.v.capacity(), head.v.capacity());
        body.v.position(0);
        head.v.position(0);
        short[] bi = new short[body.i.capacity() + head.i.capacity()];
        for (int k = 0; k < body.i.capacity(); k++) bi[k] = (short) body.i.get(k);
        int off = body.v.capacity() / 6;
        for (int k = 0; k < head.i.capacity(); k++) bi[body.i.capacity() + k] = (short) (head.i.get(k) + off);
        body.i.position(0);
        head.i.position(0);
        for (int k = 0; k < head.v.capacity(); k += 6) {
            bv[body.v.capacity() + k] *= 0.8f;
            bv[body.v.capacity() + k + 2] *= 0.8f;
            bv[body.v.capacity() + k + 1] = bv[body.v.capacity() + k + 1] * 1f + 1.25f - 0.26f;
        }
        return mesh(bv, bi, false);
    }
}
