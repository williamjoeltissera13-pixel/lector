package com.william.lector;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.ImageView;
import java.util.List;
import java.util.Locale;

public class LectorService extends AccessibilityService {
    private static final int AZUL = 0xDD1565C0;
    private static final int VERDE = 0xDD2E7D32;
    private WindowManager wm;
    private ImageView boton;
    private GradientDrawable fondo;
    private View capa;
    private WindowManager.LayoutParams bp;
    private TextToSpeech tts;
    private boolean listo = false;

    @Override
    protected void onServiceConnected() {
        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) {
                if (tts.setLanguage(new Locale("es", "AR")) < 0) tts.setLanguage(new Locale("es"));
                elegirVoz();
                listo = true;
                hablar("Lector activado", false);
            }
        }, "com.google.android.tts");
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        crearBoton();
    }

    private void elegirVoz() {
        try {
            Voice mejor = null;
            for (Voice v : tts.getVoices()) {
                if (!"spa".equals(v.getLocale().getISO3Language())) continue;
                if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                if (mejor == null || v.getQuality() > mejor.getQuality()
                        || (v.getQuality() == mejor.getQuality() && "AR".equals(v.getLocale().getCountry()))) {
                    mejor = v;
                }
            }
            if (mejor != null) tts.setVoice(mejor);
        } catch (Exception ignored) {
        }
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void crearBoton() {
        boton = new ImageView(this);
        boton.setImageResource(android.R.drawable.ic_lock_silent_mode_off);
        boton.setColorFilter(Color.WHITE);
        boton.setPadding(dp(14), dp(14), dp(14), dp(14));
        fondo = new GradientDrawable();
        fondo.setShape(GradientDrawable.OVAL);
        fondo.setColor(AZUL);
        boton.setBackground(fondo);

        bp = new WindowManager.LayoutParams(dp(64), dp(64),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        bp.x = dp(8);
        bp.y = dp(250);

        boton.setOnTouchListener(new View.OnTouchListener() {
            float ix, iy;
            int sx, sy;
            boolean movio, largoHecho;
            final Runnable largo = () -> {
                if (!movio) {
                    largoHecho = true;
                    leerPantalla();
                }
            };

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        ix = e.getRawX();
                        iy = e.getRawY();
                        sx = bp.x;
                        sy = bp.y;
                        movio = false;
                        largoHecho = false;
                        v.postDelayed(largo, 600);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        float dx = e.getRawX() - ix;
                        float dy = e.getRawY() - iy;
                        if (Math.abs(dx) > dp(10) || Math.abs(dy) > dp(10)) movio = true;
                        if (movio) {
                            v.removeCallbacks(largo);
                            bp.x = sx + (int) dx;
                            bp.y = sy + (int) dy;
                            wm.updateViewLayout(boton, bp);
                        }
                        return true;
                    case MotionEvent.ACTION_UP:
                        v.removeCallbacks(largo);
                        if (!movio && !largoHecho) tocarBoton();
                        return true;
                }
                return false;
            }
        });
        wm.addView(boton, bp);
    }

    private void tocarBoton() {
        if (tts != null && tts.isSpeaking()) {
            tts.stop();
            return;
        }
        if (capa != null) {
            quitarCapa();
            return;
        }
        mostrarCapa();
    }

    private void mostrarCapa() {
        capa = new View(this);
        capa.setBackgroundColor(0x00000000);
        fondo.setColor(VERDE);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        capa.setOnTouchListener((v, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                int x = (int) e.getRawX();
                int y = (int) e.getRawY();
                quitarCapa();
                leerEn(x, y);
            }
            return true;
        });
        wm.addView(capa, p);
        final View esta = capa;
        capa.postDelayed(() -> {
            if (capa == esta) quitarCapa();
        }, 10000);
    }

    private void quitarCapa() {
        if (capa != null) {
            try {
                wm.removeView(capa);
            } catch (Exception ignored) {
            }
            capa = null;
        }
        if (fondo != null) fondo.setColor(AZUL);
    }

    private void leerEn(int x, int y) {
        String texto = null;
        List<AccessibilityWindowInfo> ventanas = getWindows();
        for (AccessibilityWindowInfo w : ventanas) {
            if (w.getType() == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue;
            Rect r = new Rect();
            w.getBoundsInScreen(r);
            if (!r.contains(x, y)) continue;
            texto = textoEn(w.getRoot(), x, y);
            if (texto != null) break;
        }
        if (texto == null) texto = textoEn(getRootInActiveWindow(), x, y);
        hablar(texto != null ? texto : "No encontré texto ahí", false);
    }

    private String textoEn(AccessibilityNodeInfo n, int x, int y) {
        if (n == null) return null;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (!r.contains(x, y)) return null;
        for (int i = n.getChildCount() - 1; i >= 0; i--) {
            String t = textoEn(n.getChild(i), x, y);
            if (t != null) return t;
        }
        CharSequence t = n.getText();
        if (t == null || t.toString().trim().isEmpty()) t = n.getContentDescription();
        if (t != null && !t.toString().trim().isEmpty()) return t.toString();
        return null;
    }

    private void leerPantalla() {
        StringBuilder sb = new StringBuilder();
        juntar(getRootInActiveWindow(), sb);
        hablar(sb.length() > 0 ? sb.toString() : "No hay texto en la pantalla", false);
    }

    private void juntar(AccessibilityNodeInfo n, StringBuilder sb) {
        if (n == null) return;
        CharSequence t = n.getText();
        if (t == null || t.length() == 0) t = n.getContentDescription();
        if (t != null && t.toString().trim().length() > 0) sb.append(t).append(". ");
        for (int i = 0; i < n.getChildCount(); i++) juntar(n.getChild(i), sb);
    }

    private void hablar(String s, boolean agregar) {
        if (!listo || s == null) return;
        int max = Math.min(3500, TextToSpeech.getMaxSpeechInputLength());
        int modo = agregar ? TextToSpeech.QUEUE_ADD : TextToSpeech.QUEUE_FLUSH;
        for (int i = 0; i < s.length(); i += max) {
            tts.speak(s.substring(i, Math.min(s.length(), i + max)), modo, null, "l" + i);
            modo = TextToSpeech.QUEUE_ADD;
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
    }

    @Override
    public void onInterrupt() {
        if (tts != null) tts.stop();
    }

    @Override
    public void onDestroy() {
        quitarCapa();
        if (boton != null) {
            try {
                wm.removeView(boton);
            } catch (Exception ignored) {
            }
        }
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
