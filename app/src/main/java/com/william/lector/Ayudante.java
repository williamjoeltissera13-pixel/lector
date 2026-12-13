package com.william.lector;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Ayudante {
    // Cada regla: que buscar y como explicarlo. Podes agregar las tuyas.
    private static final String[][] REGLAS = {
        {"here-document .*delimited by end-of-file",
         "Falta cerrar un bloque con la palabra E O F. Tiene que estar sola en su línea, sin espacios. Probablemente se pegó el código incompleto."},
        {"cannot find symbol",
         "Java no conoce un nombre. Fijate si está bien escrito, con las mismas mayúsculas, si creaste la variable o la función, o si falta un import arriba."},
        {"';' expected",
         "Falta un punto y coma. Mirá el final de esa línea o de la anterior."},
        {"'\\)' expected",
         "Falta cerrar un paréntesis."},
        {"reached end of file while parsing",
         "Falta cerrar una llave. Contá que cada llave que abre tenga la que cierra."},
        {"class, interface,.*expected",
         "Hay código fuera de la clase. Casi siempre sobra una llave que cierra antes de tiempo."},
        {"unclosed string literal",
         "Falta cerrar las comillas de un texto."},
        {"incompatible types",
         "Estás poniendo un tipo de dato donde va otro, por ejemplo un texto donde va un número."},
        {"might not have been initialized",
         "Usás una variable antes de darle un valor."},
        {"missing return statement",
         "A una función le falta el return en algún camino."},
        {"is already defined",
         "Creaste dos veces algo con el mismo nombre."},
        {"package \\S+ does not exist",
         "Falta una librería o el import está mal escrito. Revisá las dependencias en build punto gradle."},
        {"non-static .*cannot be referenced",
         "Estás usando algo de un objeto desde un lugar estático. Creá primero el objeto, o sacá la palabra static."},
        {"cannot be applied to",
         "Llamás a una función con datos que no coinciden. Revisá cuántos pide y de qué tipo."},
        {"NullPointerException",
         "Estás usando algo que está vacío, o sea null. Revisá que lo hayas creado antes de usarlo."},
        {"AAPT|resource \\S+ .*not found",
         "Falta un recurso o un archivo X M L está mal. Revisá el nombre dentro de la carpeta res."},
        {"Manifest merger failed",
         "Hay un problema en el AndroidManifest."},
        {"SDK location not found",
         "No encuentra el S D K de Android. En el teléfono es normal: compilalo en GitHub."},
        {"Could not (resolve|find) [\\w.\\-]+:",
         "No pudo bajar una librería. Revisá el nombre y la versión en build punto gradle."},
        {"Java heap space|OutOfMemoryError",
         "Se quedó sin memoria. Subí el número de Xmx en gradle punto properties."},
        {"IndentationError|TabError",
         "En Python están mal los espacios del principio de la línea. Usá siempre cuatro espacios."},
        {"SyntaxError",
         "Hay algo mal escrito. Revisá paréntesis, comillas y dos puntos en esa línea y en la anterior."},
        {"ModuleNotFoundError",
         "Falta instalar un módulo de Python. Se instala con pip install y el nombre."},
        {"NameError",
         "Usás un nombre que no existe. Revisá cómo está escrito."},
        {"TypeError",
         "Estás mezclando tipos de datos que no van juntos."},
        {"KeyError",
         "Pedís una clave que no está en el diccionario."},
        {"IndexError|IndexOutOfBounds",
         "Pedís una posición que no existe en la lista. Se cuenta desde cero."},
        {"Cannot read propert",
         "En JavaScript, estás pidiendo algo de una variable vacía."},
        {"ReferenceError|is not defined",
         "Usás un nombre que todavía no creaste."},
        {"Unexpected token",
         "Sobra o falta un símbolo. Revisá llaves, comas y paréntesis."},
        {"command not found",
         "La terminal no conoce ese comando. Revisá cómo está escrito, o instalalo con p k g install."},
        {"Unable to locate package",
         "No encuentra ese paquete. Probá primero con p k g update."},
        {"not a git repository",
         "No estás en la carpeta del proyecto. Escribí c d, espacio, y el nombre de la carpeta."},
        {"nothing to commit",
         "No hay cambios nuevos para guardar. Fijate si el archivo se modificó de verdad."},
        {"failed to push|\\[rejected\\]",
         "GitHub rechazó la subida porque tiene cambios que vos no tenés. Probá git pull y después git push."},
        {"Authentication failed|could not read Username",
         "GitHub no te reconoce. Escribí g h auth login."},
        {"Resource not accessible by integration",
         "A GitHub Actions le faltan permisos. Revisá que diga contents write."},
        {"No such file or directory",
         "No existe ese archivo o carpeta. Revisá el nombre y en qué carpeta estás."},
        {"Permission denied",
         "No tenés permiso para eso."},
        {"BUILD FAILED|What went wrong|Process completed with exit code",
         "La compilación falló, pero esta línea no dice por qué. Buscá más arriba una que diga error. En la terminal escribí: g h run view, guión guión log guión failed."}
    };

    private static final Pattern LUGAR = Pattern.compile("([\\w\\-]+)\\.(java|kt|py|js|xml|gradle|sh):\\s?(\\d+)");
    private static final Pattern LUGAR_PY = Pattern.compile("([\\w\\-]+)\\.(py)\",? line (\\d+)");

    public static String analizar(List<String> lineas) {
        // Las reglas estan en orden de importancia
        for (String[] r : REGLAS) {
            Pattern p = Pattern.compile(r[0], Pattern.CASE_INSENSITIVE);
            for (int i = 0; i < lineas.size(); i++) {
                if (p.matcher(lineas.get(i)).find()) return lugar(lineas, i) + r[1];
            }
        }
        for (int i = 0; i < lineas.size(); i++) {
            String s = lineas.get(i).toLowerCase();
            if (s.contains("error") || s.contains("exception") || s.contains("failed")) {
                return lugar(lineas, i) + "Hay un error que no conozco. Dice: " + lineas.get(i)
                        + ". Tocá Preguntarle a Claude.";
            }
        }
        return "No veo ningún error acá. Si algo anda mal, tocá Preguntarle a Claude.";
    }

    // Busca archivo y numero de linea, en esa linea o cerca
    private static String lugar(List<String> l, int i) {
        for (int k : new int[]{i, i - 1, i + 1}) {
            if (k < 0 || k >= l.size()) continue;
            for (Pattern p : new Pattern[]{LUGAR, LUGAR_PY}) {
                Matcher m = p.matcher(l.get(k));
                if (m.find()) return "En el archivo " + m.group(1) + " punto " + m.group(2)
                        + ", línea " + m.group(3) + ". ";
            }
        }
        return "";
    }

    // Manda el error a la app de Claude (o a la que elijas) y lo copia
    public static void preguntar(Context c, String error) {
        if (error.length() > 3000) error = error.substring(error.length() - 3000);
        String pedido = "Estoy aprendiendo a programar. Decime en palabras simples qué falla y cómo lo arreglo:\n\n" + error;
        ClipboardManager cb = (ClipboardManager) c.getSystemService(Context.CLIPBOARD_SERVICE);
        cb.setPrimaryClip(ClipData.newPlainText("error", pedido));
        Intent i = new Intent(Intent.ACTION_SEND);
        i.setType("text/plain");
        i.putExtra(Intent.EXTRA_TEXT, pedido);
        i.setPackage("com.anthropic.claude");
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
        } catch (Exception sinClaude) {
            i.setPackage(null);
            Intent elegir = Intent.createChooser(i, "Preguntar con");
            elegir.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(elegir);
        }
    }
}
