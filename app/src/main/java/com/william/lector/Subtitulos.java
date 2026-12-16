package com.william.lector;

import android.accessibilityservice.AccessibilityService;
import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.hardware.HardwareBuffer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.Display;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.Locale;
import java.util.function.Consumer;

class Subtitulos {
    private final AccessibilityService servicio;
    private final WindowManager wm;
    private final Consumer<String> voz;
    private final SharedPreferences prefs;
    private final SharedPreferences.OnSharedPreferenceChangeListener cambio;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final TextRecognizer ocr = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    private final ArrayList<String> recientes = new ArrayList<>();
    private TextView boton;
    private boolean activo = false;
    private int vuelta = 0;
    private int vacias = 0;

    static void agregarInterruptor(Activity a, LinearLayout l) {
        SharedPreferences p = a.getSharedPreferences("lector", Context.MODE_PRIVATE);
        Switch sw = new Switch(a);
        sw.setText("Subtítulos");
        sw.setTextSize(26);
        sw.setTextColor(Color.WHITE);
        sw.setPadding(0, 60, 0, 0);
        sw.setChecked(p.getBoolean("subs", false));
        sw.setOnCheckedChangeListener((v, si) -> p.edit().putBoolean("subs", si).apply());
        l.addView(sw);
    }

    Subtitulos(AccessibilityService servicio, WindowManager wm, Consumer<String> voz) {
        this.servicio = servicio;
        this.wm = wm;
        this.voz = voz;
        prefs = servicio.getSharedPreferences("lector", Context.MODE_PRIVATE);
        cambio = (p, k) -> actualizar();
        prefs.registerOnSharedPreferenceChangeListener(cambio);
        actualizar();
    }

    private int dp(int v) {
        return (int) (v * servicio.getResources().getDisplayMetrics().density);
    }

    private void actualizar() {
        boolean mostrar = prefs.getBoolean("subs", false);
        if (mostrar && boton == null) {
            boton = new TextView(servicio);
            boton.setText("SUB");
            boton.setTextColor(Color.WHITE);
            boton.setGravity(Gravity.CENTER);
            boton.setBackgroundColor(0x55000000);
            boton.setOnClickListener(v -> alternar());
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(dp(48), dp(40),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.START;
            p.x = dp(4);
            p.y = dp(150);
            wm.addView(boton, p);
        } else if (!mostrar && boton != null) {
            quitar();
        }
    }

    private void alternar() {
        if (Build.VERSION.SDK_INT < 30) {
            voz.accept("Los subtítulos necesitan Android 11 o más");
            return;
        }
        activo = !activo;
        vuelta++;
        h.removeCallbacksAndMessages(null);
        soltarFoco();
        recientes.clear();
        boton.setBackgroundColor(activo ? 0xCC2E7D32 : 0x55000000);
        if (activo) {
            voz.accept("Subtítulos activados.");
            int v = vuelta;
            h.postDelayed(() -> mirar(v), 4000);
        }
    }

    private void seguir(int v) {
        if (activo && v == vuelta) h.postDelayed(() -> mirar(v), 1200);
    }

    private void mirar(int v) {
        if (!activo || v != vuelta) return;
        servicio.takeScreenshot(Display.DEFAULT_DISPLAY, servicio.getMainExecutor(),
                new AccessibilityService.TakeScreenshotCallback() {
            @Override
            public void onSuccess(AccessibilityService.ScreenshotResult res) {
                HardwareBuffer hb = res.getHardwareBuffer();
                Bitmap hw = Bitmap.wrapHardwareBuffer(hb, res.getColorSpace());
                if (hw == null || !activo || v != vuelta) {
                    if (hw != null) hw.recycle();
                    hb.close();
                    seguir(v);
                    return;
                }
                Bitmap bmp = hw.copy(Bitmap.Config.ARGB_8888, false);
                hw.recycle();
                hb.close();
                ocr.process(InputImage.fromBitmap(bmp, 0))
                        .addOnSuccessListener(t -> {
                            if (activo && v == vuelta) procesar(t, bmp.getWidth(), bmp.getHeight());
                        })
                        .addOnCompleteListener(x -> seguir(v));
            }

            @Override
            public void onFailure(int code) {
                seguir(v);
            }
        });
    }

    private void procesar(Text t, int ancho, int alto) {
        StringBuilder nuevo = new StringBuilder();
        boolean hay = false;
        for (Text.TextBlock b : t.getTextBlocks()) {
            for (Text.Line linea : b.getLines()) {
                Rect r = linea.getBoundingBox();
                if (r == null) continue;
                boolean parado = alto > ancho;
                if (r.centerY() < alto * (parado ? 0.2 : 0.6) || (parado && r.centerY() > alto * 0.8)) continue;
                if (r.centerX() < ancho * 0.2 || r.centerX() > ancho * 0.8) continue;
                String s = linea.getText().trim();
                String n = normal(s);
                if (n.length() < 2 || !n.matches(".*\\p{L}.*")) continue;
                hay = true;
                String decir = parteNueva(s, n);
                if (decir.length() > 0) {
                    nuevo.append(decir).append(' ');
                    recientes.add(s);
                    if (recientes.size() > 6) recientes.remove(0);
                }
            }
        }
        vacias = hay ? 0 : vacias + 1;
        if (vacias >= 2) recientes.clear();
        if (nuevo.length() > 0) decir(nuevo.toString().trim());
    }

    private String parteNueva(String s, String n) {
        String resto = s;
        for (String viejo : recientes) {
            String o = normal(viejo);
            if (o.contains(n) || distancia(o, n) <= Math.max(o.length(), n.length()) / 5) return "";
            if (o.length() >= 6 && n.startsWith(o)) {
                String[] palabras = s.split("\\s+");
                StringBuilder sb = new StringBuilder();
                for (int i = viejo.split("\\s+").length; i < palabras.length; i++) sb.append(palabras[i]).append(' ');
                resto = sb.toString().trim();
            }
        }
        return resto;
    }

    private String normal(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private int distancia(String a, String b) {
        int[] d = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) d[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = d[0];
            d[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int arriba = d[j];
                int costo = a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1;
                d[j] = Math.min(Math.min(d[j] + 1, d[j - 1] + 1), diagonal + costo);
                diagonal = arriba;
            }
        }
        return d[b.length()];
    }

    private void quitar() {
        activo = false;
        vuelta++;
        h.removeCallbacksAndMessages(null);
        soltarFoco();
        if (boton != null) {
            wm.removeView(boton);
            boton = null;
        }
    }

    void cerrar() {
        prefs.unregisterOnSharedPreferenceChangeListener(cambio);
        quitar();
        ocr.close();
    }

    private android.media.AudioFocusRequest foco;
    private final Runnable soltar = this::soltarFoco;
    private long finVoz = 0;

    private void decir(String s) {
        if (Build.VERSION.SDK_INT >= 26 && foco == null) {
            foco = new android.media.AudioFocusRequest.Builder(
                    android.media.AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).build();
            audio().requestAudioFocus(foco);
        }
        h.removeCallbacks(soltar);
        finVoz = Math.max(finVoz, android.os.SystemClock.uptimeMillis()) + 500 + s.length() * 75L;
        h.postAtTime(soltar, finVoz);
        voz.accept(s);
    }

    private android.media.AudioManager audio() {
        return (android.media.AudioManager) servicio.getSystemService(Context.AUDIO_SERVICE);
    }

    private void soltarFoco() {
        finVoz = 0;
        if (Build.VERSION.SDK_INT >= 26 && foco != null) {
            audio().abandonAudioFocusRequest(foco);
            foco = null;
        }
    }
}
