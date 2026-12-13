package com.william.lector;

import android.app.Activity;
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
    private static final String AYUDA = "Para usar el lector, tocá el botón azul que dice Activar. Después buscá Lector William y activalo. Cuando esté activo, vas a ver un botón redondo con un parlante. Tocalo una vez y después tocá lo que querés escuchar. Si lo dejás apretado, te lee toda la pantalla. Si lo tocás mientras habla, se calla. Y lo podés arrastrar para moverlo. El botón naranja con el signo de pregunta es el ayudante para programar. Tocalo y después tocá la línea del error. Si lo dejás apretado, busca el error en toda la pantalla.";

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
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
                hablar();
            }
        });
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
