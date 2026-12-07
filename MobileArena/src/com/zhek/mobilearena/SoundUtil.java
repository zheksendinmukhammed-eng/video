package com.zhek.mobilearena;

import android.media.AudioManager;
import android.media.ToneGenerator;

public class SoundUtil {
    private static ToneGenerator tg;
    private static long lastAt;

    private static ToneGenerator tg() {
        if (tg == null) {
            try {
                tg = new ToneGenerator(AudioManager.STREAM_MUSIC, 70);
            } catch (Exception e) {
                tg = null;
            }
        }
        return tg;
    }

    public static void skill() {
        ToneGenerator g = tg();
        if (g != null) try { g.startTone(ToneGenerator.TONE_PROP_ACK, 120); } catch (Exception ignored) {}
    }

    public static void kill() {
        ToneGenerator g = tg();
        if (g != null) try { g.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 250); } catch (Exception ignored) {}
    }

    public static void win() {
        ToneGenerator g = tg();
        if (g != null) try { g.startTone(ToneGenerator.TONE_CDMA_CONFIRM, 600); } catch (Exception ignored) {}
    }

    public static void lose() {
        ToneGenerator g = tg();
        if (g != null) try { g.startTone(ToneGenerator.TONE_CDMA_ABBR_INTERCEPT, 600); } catch (Exception ignored) {}
    }

    public static void click() {
        long now = System.currentTimeMillis();
        if (now - lastAt < 80) return;
        lastAt = now;
        ToneGenerator g = tg();
        if (g != null) try { g.startTone(ToneGenerator.TONE_PROP_BEEP, 60); } catch (Exception ignored) {}
    }
}
