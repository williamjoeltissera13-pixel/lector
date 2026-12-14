package com.william.lector;

import android.accessibilityservice.AccessibilityService;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import android.widget.ImageView;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.Locale;

public class LectorService extends AccessibilityService {
    private static final int NORMAL = 0x55000000;
    private static final int VERDE = 0xCC2E7D32;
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
        boton.setImageAlpha(170);
        boton.setPadding(dp(11), dp(11), dp(11), dp(11));
        fondo = new GradientDrawable();
        fondo.setShape(GradientDrawable.OVAL);
        fondo.setColor(NORMAL);
        boton.setBackground(fondo);

        bp = new WindowManager.LayoutParams(dp(48), dp(48),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        bp.x = dp(4);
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
                capa = null;
                boton.postDelayed(() -> leerEn(x, y), 150);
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
        if (fondo != null) fondo.setColor(NORMAL);
    }

    private void leerEn(int x, int y) {
        AccessibilityNodeInfo raiz = null;
        for (AccessibilityWindowInfo w : getWindows()) {
            if (w.getType() == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue;
            Rect r = new Rect();
            w.getBoundsInScreen(r);
            if (r.contains(x, y)) {
                raiz = w.getRoot();
                break;
            }
        }
        if (raiz == null) raiz = getRootInActiveWindow();
        AccessibilityNodeInfo hoja = hojaEn(raiz, x, y);
        if (esImagen(hoja)) {
            leerFoto(x, y);
            return;
        }
        String texto = textoDe(hoja);
        if (texto == null) texto = textoFila(hoja);
        if (texto != null && !esGenerico(texto)) hablar(texto, false);
        else leerFoto(x, y);
    }

    private AccessibilityNodeInfo hojaEn(AccessibilityNodeInfo n, int x, int y) {
        if (n == null) return null;
        Rect r = new Rect();
        n.getBoundsInScreen(r);
        if (!r.contains(x, y)) return null;
        for (int i = n.getChildCount() - 1; i >= 0; i--) {
            AccessibilityNodeInfo h = hojaEn(n.getChild(i), x, y);
            if (h != null) return h;
        }
        return n;
    }

    private boolean esImagen(AccessibilityNodeInfo n) {
        if (n == null) return true;
        CharSequence c = n.getClassName();
        if (c == null) return false;
        String s = c.toString();
        return s.contains("Image") || s.contains("Texture") || s.contains("Surface") || s.contains("Video");
    }

    private String textoDe(AccessibilityNodeInfo n) {
        if (n == null) return null;
        CharSequence t = n.getText();
        if (t == null || t.toString().trim().isEmpty()) t = n.getContentDescription();
        if (t == null || t.toString().trim().isEmpty()) return null;
        return t.toString();
    }

    // Si lo tocado no tiene texto, sube a la "fila" (por ejemplo un comentario) y junta su texto.
    private String textoFila(AccessibilityNodeInfo n) {
        String ultimo = null;
        AccessibilityNodeInfo p = n;
        for (int i = 0; i < 4 && p != null; i++) {
            p = p.getParent();
            if (p == null) break;
            StringBuilder sb = new StringBuilder();
            juntar(p, sb);
            if (sb.length() > 600) break;
            if (sb.length() > 0) ultimo = sb.toString();
            if (ultimo != null && sb.length() > 0) break;
        }
        return ultimo;
    }

    private boolean esGenerico(String s) {
        String b = s.toLowerCase(Locale.ROOT).trim();
        if (b.length() > 25) return false;
        String[] palabras = {"video", "vídeo", "foto", "imagen", "image", "photo", "reproducir", "pausar", "play", "pause"};
        for (String p : palabras) {
            if (b.contains(p)) return true;
        }
        return false;
    }

    private void leerFoto(int x, int y) {
        if (Build.VERSION.SDK_INT < 30) {
            hablar("Este celular no permite leer fotos", false);
            return;
        }
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult res) {
                HardwareBuffer hb = res.getHardwareBuffer();
                Bitmap hw = Bitmap.wrapHardwareBuffer(hb, res.getColorSpace());
                if (hw == null) {
                    hb.close();
                    hablar("No pude sacar la captura", false);
                    return;
                }
                Bitmap bmp = hw.copy(Bitmap.Config.ARGB_8888, false);
                hw.recycle();
                hb.close();
                TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                        .process(InputImage.fromBitmap(bmp, 0))
                        .addOnSuccessListener(t -> hablar(elegirTexto(t, x, y), false))
                        .addOnFailureListener(e -> hablar("No pude leer la imagen", false));
            }

            @Override
            public void onFailure(int code) {
                hablar("No pude sacar la captura", false);
            }
        });
    }

    private String elegirTexto(Text t, int x, int y) {
        if (t.getTextBlocks().isEmpty()) return "No veo letras en la pantalla";
        Text.TextBlock mejor = null;
        long mejorDist = Long.MAX_VALUE;
        for (Text.TextBlock b : t.getTextBlocks()) {
            Rect r = b.getBoundingBox();
            if (r == null) continue;
            if (r.contains(x, y)) return b.getText().replace("\n", " ");
            long dx = Math.max(0, Math.max(r.left - x, x - r.right));
            long dy = Math.max(0, Math.max(r.top - y, y - r.bottom));
            long d = dx * dx + dy * dy;
            if (d < mejorDist) {
                mejorDist = d;
                mejor = b;
            }
        }
        long lim = dp(150);
        if (mejor != null && mejorDist <= lim * lim) return mejor.getText().replace("\n", " ");
        return t.getText().replace("\n", " ");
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

    private String limpiar(String s) {
        s = s.replaceAll("(\\p{L})\\1{2,}", "$1");
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\b\\p{Lu}{2,}\\b").matcher(s);
        StringBuffer sb = new StringBuffer();
        while (m.find()) {
            String w = m.group();
            String r = w.matches(".*[AEIOUÁÉÍÓÚ].*") ? w.toLowerCase(new Locale("es")) : w;
            m.appendReplacement(sb, java.util.regex.Matcher.quoteReplacement(r));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private void hablar(String s, boolean agregar) {
        if (!listo || s == null) return;
        s = limpiar(s);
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
