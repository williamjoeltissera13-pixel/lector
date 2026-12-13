package com.william.lector;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.List;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.EditText;
import android.widget.ScrollView;
import java.util.Arrays;
import android.widget.TextView;
import java.util.Locale;

public class MainActivity extends Activity {
    private TextToSpeech tts;
    private SharedPreferences memoria;
    private static final String AYUDA = "Para usar el lector, tocá el botón azul que dice Activar. Después buscá Lector William y activalo. Cuando esté activo, vas a ver un botón redondo con un parlante. Tocalo una vez y después tocá lo que querés escuchar. Si lo tocás mientras habla, se calla. Lo podés arrastrar adonde quieras. Si lo dejás apretado, se abre un menú para leer toda la pantalla, buscar errores o guardar el botón. Cuando está guardado queda una rayita en el borde. Tocala para sacarlo.";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        memoria = getSharedPreferences("boton", MODE_PRIVATE);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setGravity(Gravity.CENTER);
        l.setPadding(48, 48, 48, 48);
        l.setBackgroundColor(Color.BLACK);

        TextView t = new TextView(this);
        t.setText("Lector");
        t.setTextSize(40);
        t.setTextColor(Color.WHITE);
        t.setGravity(Gravity.CENTER);
        l.addView(t);

        Button activar = boton("ACTIVAR", 0xFF1565C0);
        activar.setOnClickListener(v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        l.addView(activar);

        Button ayuda = boton("ESCUCHAR AYUDA", 0xFF2E7D32);
        ayuda.setOnClickListener(v -> hablar());
        l.addView(ayuda);

        TextView tamano = new TextView(this);
        tamano.setTextSize(22);
        tamano.setTextColor(Color.WHITE);
        tamano.setGravity(Gravity.CENTER);
        tamano.setPadding(0, 60, 0, 0);
        tamano.setText("Tamaño del botón: " + memoria.getInt("tamano", 40));
        l.addView(tamano);

        Button grande = boton("BOTÓN MÁS GRANDE", 0xFF455A64);
        grande.setOnClickListener(v -> cambiarTamano(8, tamano));
        l.addView(grande);

        Button chico = boton("BOTÓN MÁS CHICO", 0xFF455A64);
        chico.setOnClickListener(v -> cambiarTamano(-8, tamano));
        l.addView(chico);

        Button voz = boton("ELEGIR VOZ", 0xFF6A1B9A);
        voz.setOnClickListener(v -> elegirVoz());
        l.addView(voz);

        Button lenta = boton("VOZ MÁS LENTA", 0xFF455A64);
        lenta.setOnClickListener(v -> cambiarVelocidad(-0.15f));
        l.addView(lenta);

        Button rapida = boton("VOZ MÁS RÁPIDA", 0xFF455A64);
        rapida.setOnClickListener(v -> cambiarVelocidad(0.15f));
        l.addView(rapida);

        EditText caja = new EditText(this);
        caja.setHint("Pegá acá la línea que falla");
        caja.setTextSize(18);
        caja.setTextColor(Color.WHITE);
        caja.setHintTextColor(Color.GRAY);
        caja.setMinLines(3);
        LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cp.topMargin = 60;
        l.addView(caja, cp);

        TextView respuesta = new TextView(this);
        respuesta.setTextSize(20);
        respuesta.setTextColor(Color.WHITE);

        Button falla = boton("¿QUÉ FALLA?", 0xFFE65100);
        falla.setOnClickListener(v -> {
            String s = caja.getText().toString().trim();
            String r = s.isEmpty() ? "Primero pegá o escribí la línea que falla."
                    : Ayudante.analizar(Arrays.asList(s.split("\n")));
            respuesta.setText(r);
            if (tts != null) tts.speak(r, TextToSpeech.QUEUE_FLUSH, null, "error");
        });
        l.addView(falla);
        l.addView(respuesta);

        Button claude = boton("PREGUNTARLE A CLAUDE", 0xFF4E342E);
        claude.setOnClickListener(v -> {
            String s = caja.getText().toString().trim();
            if (!s.isEmpty()) Ayudante.preguntar(this, s);
        });
        l.addView(claude);

        ScrollView sv = new ScrollView(this);
        sv.setBackgroundColor(Color.BLACK);
        sv.setFillViewport(true);
        sv.addView(l);
        setContentView(sv);

        tts = new TextToSpeech(this, s -> {
            if (s == TextToSpeech.SUCCESS) {
                if (tts.setLanguage(new Locale("es", "AR")) < 0) tts.setLanguage(new Locale("es"));
                aplicarVoz();
                hablar();
            }
        }, "com.google.android.tts");
    }

    private void cambiarTamano(int paso, TextView cartel) {
        int t = Math.max(32, Math.min(80, memoria.getInt("tamano", 40) + paso));
        memoria.edit().putInt("tamano", t).apply();
        cartel.setText("Tamaño del botón: " + t);
    }

    private void cambiarVelocidad(float paso) {
        float v = Math.max(0.55f, Math.min(2f, memoria.getFloat("velocidad", 1f) + paso));
        memoria.edit().putFloat("velocidad", v).apply();
        aplicarVoz();
        probar();
    }

    private void aplicarVoz() {
        if (tts == null) return;
        tts.setSpeechRate(memoria.getFloat("velocidad", 1f));
        String elegida = memoria.getString("voz", "");
        for (Voice v : voces()) {
            if (v.getName().equals(elegida)) tts.setVoice(v);
        }
    }

    private void probar() {
        if (tts != null) tts.speak("Hola, así suena esta voz.", TextToSpeech.QUEUE_FLUSH, null, "prueba");
    }

    // Las voces en castellano que hay instaladas, siempre en el mismo orden
    private List<Voice> voces() {
        List<Voice> lista = new ArrayList<>();
        try {
            for (Voice v : tts.getVoices()) {
                if (!"spa".equals(v.getLocale().getISO3Language())) continue;
                if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                lista.add(v);
            }
        } catch (Exception ignored) {
        }
        lista.sort((a, b) -> a.getName().compareTo(b.getName()));
        return lista;
    }

    private void elegirVoz() {
        if (tts == null) return;
        List<Voice> lista = voces();
        if (lista.isEmpty()) {
            tts.speak("No encontré voces instaladas.", TextToSpeech.QUEUE_FLUSH, null, "sin");
            return;
        }
        String[] nombres = new String[lista.size()];
        int marcada = -1;
        for (int i = 0; i < nombres.length; i++) {
            Voice v = lista.get(i);
            nombres[i] = "Voz " + (i + 1) + " - " + v.getLocale().getDisplayCountry(new Locale("es"))
                    + (v.isNetworkConnectionRequired() ? " (internet)" : "");
            if (v.getName().equals(memoria.getString("voz", ""))) marcada = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Tocá una voz para escucharla")
                .setSingleChoiceItems(nombres, marcada, (d, i) -> {
                    memoria.edit().putString("voz", lista.get(i).getName()).apply();
                    aplicarVoz();
                    probar();
                })
                .setPositiveButton("Listo", null)
                .show();
    }

    private Button boton(String texto, int color) {
        Button bt = new Button(this);
        bt.setText(texto);
        bt.setTextSize(26);
        bt.setTextColor(Color.WHITE);
        bt.setBackgroundColor(color);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 260);
        p.topMargin = 60;
        bt.setLayoutParams(p);
        return bt;
    }

    private void hablar() {
        if (tts != null) tts.speak(AYUDA, TextToSpeech.QUEUE_FLUSH, null, "ayuda");
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        super.onDestroy();
    }
}
