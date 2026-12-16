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
import android.widget.TextView;
import java.util.Locale;

public class MainActivity extends Activity {
    private TextToSpeech tts;
    private static final String AYUDA = "Para usar el lector, tocá el botón azul que dice Activar. Después buscá Lector William y activalo. Cuando esté activo, vas a ver un botón redondo con un parlante. Tocalo una vez y después tocá lo que querés escuchar. Si lo dejás apretado, te lee toda la pantalla. Si lo tocás mientras habla, se calla. Y lo podés arrastrar para moverlo.";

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

        Subtitulos.agregarInterruptor(this, l);
        setContentView(l);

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
