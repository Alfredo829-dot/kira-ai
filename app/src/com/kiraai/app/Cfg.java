package com.kiraai.app;

/**
 * TODA la configuración de build en un solo lugar.
 * build.sh cambia DEMO / DEMO_MIN / DEMO_SALT / TEST según la variante (no edites a mano para la demo: usa DEMO=1 DEMO_MIN=30 ./build.sh).
 */
final class Cfg {
    /** Build de prueba (solo emulador): deja meter llaves y mensajes por adb. */
    static boolean TEST = false;
    /** true = "Kira AI Demo" (se apaga a los DEMO_MIN minutos de uso real). */
    static boolean DEMO = false;
    /** Minutos de uso de la demo (cámbialo con DEMO_MIN=45 ./build.sh). */
    static long DEMO_MIN = 30;
    /** Contador de la demo en la nube (gratis, sin cuenta). Se guarda bajo /DEMO_DB + idHash. */
    static String DEMO_DB = "https://textdb.dev/api/data/";
    /** Sal para el id anónimo de la demo (build.sh la mete desde ~/.keystores/kira-demo-salt; no va en el repo). */
    static String DEMO_SALT = "kira-demo";
    /** Enlace de imágenes de Alfredo (GET ?prompt=&w=&h=&seed= con header X-App-Token). Vacío = usa la app de Gemini para las fotos.
     *  También se puede pegar en Ajustes → "Enlace de imágenes" (eso manda sobre este valor). */
    static String IMG_URL = "";
    static String IMG_TOKEN = "";
}
