package com.william.lector;

import android.accessibilityservice.AccessibilityService;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import com.google.mlkit.vision.text.TextRecognizer;
import java.util.List;
import java.util.function.Consumer;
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
    private View menu;
    private TextRecognizer reconocedor;
    private SharedPreferences memoria;
    private boolean guardado = false;
    private SharedPreferences.OnSharedPreferenceChangeListener cambios;
    private final Handler reloj = new Handler(Looper.getMainLooper());
    private final Runnable esconder = () -> esconderBoton();
    private View panel;
    private boolean modoError = false;

    @Override
    protected void onServiceConnected() {
        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) {
                if (tts.setLanguage(new Locale("es", "AR")) < 0) tts.setLanguage(new Locale("es"));
                aplicarVoz();
                listo = true;
                hablar("Lector activado", false);
            }
        }, "com.google.android.tts");
        wm = (WindowManager) getSystemService(WINDOW_SERVICE);
        memoria = getSharedPreferences("boton", MODE_PRIVATE);
        // El lector de imagenes queda listo desde el principio, para que no demore
        reconocedor = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        reconocedor.process(InputImage.fromBitmap(Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888), 0));
        crearBoton();
        // Aplica al momento lo que cambies en la app
        cambios = (p, clave) -> {
            if ("voz".equals(clave) || "velocidad".equals(clave)) {
                if (listo) aplicarVoz();
            } else if ("tamano".equals(clave) && !guardado) {
                sacarBoton();
            }
        };
        memoria.registerOnSharedPreferenceChangeListener(cambios);
    }

    private void aplicarVoz() {
        tts.setSpeechRate(memoria.getFloat("velocidad", 1f));
        String elegida = memoria.getString("voz", "");
        try {
            for (Voice v : tts.getVoices()) {
                if (v.getName().equals(elegida)) {
                    tts.setVoice(v);
                    return;
                }
            }
        } catch (Exception ignored) {
        }
        elegirVoz();
    }

    private int lado() {
        return dp(memoria.getInt("tamano", 40));
    }

    // Deja el boton entero dentro de la pantalla, lejos de las esquinas
    private void acomodar(int ancho, int alto) {
        int altoPantalla = getResources().getDisplayMetrics().heightPixels;
        bp.x = Math.max(dp(6), Math.min(bp.x, anchoPantalla() - ancho - dp(6)));
        bp.y = Math.max(dp(36), Math.min(bp.y, altoPantalla - alto - dp(36)));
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

    private int anchoPantalla() {
        return getResources().getDisplayMetrics().widthPixels;
    }

    private void crearBoton() {
        boton = new ImageView(this);
        fondo = new GradientDrawable();
        boton.setBackground(fondo);

        bp = new WindowManager.LayoutParams(lado(), lado(),
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT);
        bp.gravity = Gravity.TOP | Gravity.START;
        bp.x = memoria.getInt("x", 0);
        bp.y = memoria.getInt("y", dp(250));

        boton.setOnTouchListener(new View.OnTouchListener() {
            float ix, iy;
            int sx, sy;
            boolean movio, largoHecho;
            final Runnable largo = () -> {
                if (!movio) {
                    largoHecho = true;
                    abrirMenu();
                }
            };

            @Override
            public boolean onTouch(View v, MotionEvent e) {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        if (!guardado) despertar();
                        ix = e.getRawX();
                        iy = e.getRawY();
                        sx = bp.x;
                        sy = bp.y;
                        movio = false;
                        largoHecho = false;
                        if (!guardado) v.postDelayed(largo, 500);
                        return true;
                    case MotionEvent.ACTION_MOVE:
                        if (guardado) return true;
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
                        if (guardado) {
                            sacarBoton();
                            return true;
                        }
                        if (movio) {
                            despertar();
                            memoria.edit().putInt("x", bp.x).putInt("y", bp.y).apply();
                        } else if (!largoHecho) {
                            tocarBoton();
                        }
                        programarEscondite();
                        return true;
                    case MotionEvent.ACTION_CANCEL:
                        v.removeCallbacks(largo);
                        programarEscondite();
                        return true;
                }
                return false;
            }
        });
        wm.addView(boton, bp);
        if (memoria.getBoolean("guardado", false)) guardarBoton();
        else sacarBoton();
    }

    private void programarEscondite() {
        reloj.removeCallbacks(esconder);
        reloj.postDelayed(esconder, 2500);
    }

    // Vuelve a verse entero
    private void despertar() {
        reloj.removeCallbacks(esconder);
        boton.setAlpha(1f);
        acomodar(lado(), lado());
        wm.updateViewLayout(boton, bp);
    }

    // Solo se pone transparente: no se mueve de donde lo dejaste
    private void esconderBoton() {
        if (guardado || capa != null) return;
        boton.setAlpha(0.35f);
    }

    // Queda como una rayita en el borde
    private void guardarBoton() {
        reloj.removeCallbacks(esconder);
        guardado = true;
        memoria.edit().putBoolean("guardado", true).apply();
        boton.setImageDrawable(null);
        boton.setPadding(0, 0, 0, 0);
        fondo.setShape(GradientDrawable.RECTANGLE);
        fondo.setCornerRadius(dp(4));
        fondo.setColor(0x88888888);
        boton.setAlpha(0.6f);
        bp.width = dp(10);
        bp.height = dp(48);
        bp.x = bp.x < anchoPantalla() / 2 ? 0 : anchoPantalla() - dp(10);
        bp.y = Math.max(dp(36), bp.y);
        wm.updateViewLayout(boton, bp);
    }

    private void sacarBoton() {
        guardado = false;
        memoria.edit().putBoolean("guardado", false).apply();
        boton.setImageResource(android.R.drawable.ic_lock_silent_mode_off);
        boton.setColorFilter(Color.WHITE);
        int borde = lado() * 9 / 40;
        boton.setPadding(borde, borde, borde, borde);
        fondo.setShape(GradientDrawable.OVAL);
        fondo.setColor(NORMAL);
        bp.width = lado();
        bp.height = lado();
        despertar();
        programarEscondite();
    }

    private void abrirMenu() {
        if (tts != null) tts.stop();
        quitarPanel();
        quitarCapa();
        cerrarMenu();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(0xF2000000);
        l.setPadding(dp(12), dp(12), dp(12), dp(12));
        opcion(l, "Leer toda la pantalla", () -> leerPantalla());
        opcion(l, "Qué falla en una línea", () -> tocarAyuda());
        opcion(l, "Buscar error en la pantalla", () -> buscarErrores());
        opcion(l, "Guardar botón", () -> guardarBoton());
        opcion(l, "Cerrar", () -> programarEscondite());

        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                dp(280), WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.CENTER;
        menu = l;
        wm.addView(menu, p);
    }

    private void opcion(LinearLayout l, String texto, Runnable accion) {
        Button b = new Button(this);
        b.setText(texto);
        b.setTextSize(18);
        b.setOnClickListener(v -> {
            cerrarMenu();
            // Espera a que el menu desaparezca antes de mirar la pantalla
            reloj.postDelayed(accion, 200);
            programarEscondite();
        });
        l.addView(b);
    }

    private void cerrarMenu() {
        if (menu != null) {
            try {
                wm.removeView(menu);
            } catch (Exception ignored) {
            }
            menu = null;
        }
    }

    private void tocarBoton() {
        if (tts != null && tts.isSpeaking()) {
            tts.stop();
            return;
        }
        modoError = false;
        if (capa != null) {
            quitarCapa();
            return;
        }
        mostrarCapa();
    }

    private void mostrarCapa() {
        capa = new View(this);
        capa.setBackgroundColor(0x00000000);
        if (!modoError) fondo.setColor(VERDE);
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
                if (modoError) errorEn(x, y);
                else leerEn(x, y);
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
        if (fondo != null && !guardado) {
            fondo.setColor(NORMAL);
            programarEscondite();
        }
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
            hablar("No encontré texto ahí", false);
            return;
        }
        capturar(t -> hablar(t == null ? "No pude leer la imagen" : elegirTexto(t, x, y), false));
    }

    private String elegirTexto(Text t, int x, int y) {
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
        long lim = dp(80);
        if (mejor != null && mejorDist <= lim * lim) return mejor.getText().replace("\n", " ");
        return "No encontré texto ahí";
    }

    // ---------- Ayudante de programacion ----------

    private void tocarAyuda() {
        if (tts != null) tts.stop();
        quitarPanel();
        quitarCapa();
        modoError = true;
        hablar("Tocá la línea del error", false);
        mostrarCapa();
    }

    // Saca una foto de la pantalla y lee el texto. Si no puede, entrega null.
    private void capturar(Consumer<Text> listoTexto) {
        if (Build.VERSION.SDK_INT < 30) {
            listoTexto.accept(null);
            return;
        }
        takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
            @Override
            public void onSuccess(ScreenshotResult res) {
                HardwareBuffer hb = res.getHardwareBuffer();
                Bitmap hw = Bitmap.wrapHardwareBuffer(hb, res.getColorSpace());
                if (hw == null) {
                    hb.close();
                    listoTexto.accept(null);
                    return;
                }
                Bitmap bmp = hw.copy(Bitmap.Config.ARGB_8888, false);
                hw.recycle();
                hb.close();
                reconocedor.process(InputImage.fromBitmap(bmp, 0))
                        .addOnSuccessListener(t -> listoTexto.accept(t))
                        .addOnFailureListener(e -> listoTexto.accept(null));
            }

            @Override
            public void onFailure(int code) {
                listoTexto.accept(null);
            }
        });
    }

    private List<Text.Line> lineas(Text t) {
        List<Text.Line> l = new ArrayList<>();
        if (t == null) return l;
        for (Text.TextBlock b : t.getTextBlocks()) l.addAll(b.getLines());
        l.sort((a, b) -> {
            Rect ra = a.getBoundingBox();
            Rect rb = b.getBoundingBox();
            if (ra == null || rb == null) return 0;
            return ra.top != rb.top ? ra.top - rb.top : ra.left - rb.left;
        });
        return l;
    }

    // Explica la linea tocada (y las 3 que siguen, por el contexto).
    private void errorEn(int x, int y) {
        capturar(t -> {
            List<Text.Line> l = lineas(t);
            int mejor = -1;
            long mejorDist = Long.MAX_VALUE;
            for (int i = 0; i < l.size(); i++) {
                Rect r = l.get(i).getBoundingBox();
                if (r == null) continue;
                long dx = Math.max(0, Math.max(r.left - x, x - r.right));
                long dy = Math.max(0, Math.max(r.top - y, y - r.bottom));
                long d = dx * dx + 4 * dy * dy;
                if (d < mejorDist) {
                    mejorDist = d;
                    mejor = i;
                }
            }
            if (mejor < 0) {
                hablar("No pude leer esa línea", false);
                return;
            }
            List<String> tocadas = new ArrayList<>();
            for (int i = mejor; i < Math.min(l.size(), mejor + 4); i++) tocadas.add(l.get(i).getText());
            mostrarPanel(Ayudante.analizar(tocadas), String.join("\n", tocadas));
        });
    }

    // Busca el error en toda la pantalla.
    private void buscarErrores() {
        if (tts != null) tts.stop();
        quitarPanel();
        quitarCapa();
        capturar(t -> {
            List<String> todo = new ArrayList<>();
            for (Text.Line li : lineas(t)) todo.add(li.getText());
            if (todo.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                juntar(getRootInActiveWindow(), sb);
                if (sb.length() > 0) todo.add(sb.toString());
            }
            if (todo.isEmpty()) {
                hablar("No encontré texto en la pantalla", false);
                return;
            }
            mostrarPanel(Ayudante.analizar(todo), String.join("\n", todo));
        });
    }

    private void mostrarPanel(String explicacion, String error) {
        quitarPanel();
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackgroundColor(0xF2000000);
        l.setPadding(dp(16), dp(16), dp(16), dp(16));

        TextView t = new TextView(this);
        t.setText(explicacion);
        t.setTextSize(20);
        t.setTextColor(Color.WHITE);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        l.addView(sv, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(180)));

        Button otra = new Button(this);
        otra.setText("Escuchar de nuevo");
        otra.setOnClickListener(v -> hablar(explicacion, false));
        l.addView(otra);

        Button claude = new Button(this);
        claude.setText("Preguntarle a Claude");
        claude.setOnClickListener(v -> {
            if (tts != null) tts.stop();
            quitarPanel();
            Ayudante.preguntar(this, error);
        });
        l.addView(claude);

        Button cerrar = new Button(this);
        cerrar.setText("Cerrar");
        cerrar.setOnClickListener(v -> {
            if (tts != null) tts.stop();
            quitarPanel();
        });
        l.addView(cerrar);

        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM;
        panel = l;
        wm.addView(panel, p);
        hablar(explicacion, false);
    }

    private void quitarPanel() {
        if (panel != null) {
            try {
                wm.removeView(panel);
            } catch (Exception ignored) {
            }
            panel = null;
        }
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
        int n = 0;
        for (String frase : s.split("(?<=[.!?;:\\n])\\s+")) {
            for (int i = 0; i < frase.length(); i += max) {
                tts.speak(frase.substring(i, Math.min(frase.length(), i + max)), modo, null, "l" + (n++));
                modo = TextToSpeech.QUEUE_ADD;
            }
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
        quitarPanel();
        cerrarMenu();
        reloj.removeCallbacksAndMessages(null);
        if (reconocedor != null) reconocedor.close();
        if (cambios != null) memoria.unregisterOnSharedPreferenceChangeListener(cambios);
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
