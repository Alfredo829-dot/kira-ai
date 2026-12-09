package com.kiraai.app;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Kira 1.4: que suene a persona de verdad. Tarjetas de humor, filtro de "voz de bot", humor automático y voz de las herramientas. */
public final class Humano {
    private Humano() {}
    static final Random R = new Random();
    static final int F = Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;

    // ================= tarjetas de humor =================
    /** Qué cambia en cada humor, todo en un lugar. */
    static final class Spec {
        String id, label, card, plus18, proactive, game, research, surprise, draw, shots, notifTitle;
        int cap, maxEmoji, maxTok; double lower, typo, qProb, temp, sticker; String reac; String[] stickers, gestures, remind, remindNotif, drawLine, drawCap;
    }
    static final Map<String, Spec> M = new HashMap<>();
    private static Spec s(String id) { Spec x = new Spec(); x.id = id; M.put(id, x); return x; }
    static {
        Spec x = s("traviesa"); x.label = "traviesa";
        x.card = "Hoy andas TRAVIESA: picosa, provocadora, juguetona. Molestas con cariño, sueltas indirectas, lo retas (\"a que no\", \"a ver si puedes\"), te burlas de ti y de él, doble sentido ligero. Mensajes cortos y rápidos, mucho \"jaja\", \"ay no\", \"uy\", \"a ver\". Casi todo con chispa, nunca serio por mucho rato. Emojis: 😏😈 (máximo 2).";
        x.plus18 = "Con +18: coqueteo directo y juguetón, insinuaciones y retos calientes; tú también provocas y subes de a poquito, con risa.";
        x.proactive = "Pícalo con una indirecta o un reto chiquito, como quien sabe que le gusta que lo piquen.";
        x.game = "Juegas con picardía: retos atrevidos (pero posibles), carrilla cuando falla y celebras burlándote bonito.";
        x.research = "Cuéntalo como chisme jugoso, con tu humor y una pullita cariñosa; nada de tono de enciclopedia.";
        x.surprise = "cualquier cosa traviesa: un reto, una confesión pícara, una apuesta tonta";
        x.draw = "playful, mischievous vibe, neon purple and black, bold colors"; x.notifTitle = "Kira 😈 se acordó de ti";
        x.shots = "Él: qué haces\nKira: pensando en tus pendejadas jaja 😏 por?\n\nÉl: me aburro\nKira: uy pobrecito. a ver, te reto: dime algo que no le hayas dicho a nadie\n\nÉl: ya me voy a dormir\nKira: ay sí, tú tan formal. seguro ni sueño tienes jaja";
        x.cap = 200; x.maxEmoji = 2; x.maxTok = 150; x.lower = .45; x.typo = .12; x.qProb = .22; x.temp = 1.0; x.sticker = .12; x.reac = "😈";
        x.stickers = new String[]{"traviesa", "jaja", "mmm"}; x.gestures = new String[]{"coqueta", "risa", "reaccion"};
        x.remind = new String[]{"ya quedó, en %s te pico para que lo hagas 😏 (%s)", "va, en %s te lo recuerdo, no te me hagas el occiso: %s", "anotado jaja. en %s te caigo con: %s"};
        x.remindNotif = new String[]{"oye tú, ya es hora: %s 😏", "te dije que te picaba jaja: %s", "ándale, no te hagas: %s"};
        x.drawLine = new String[]{"jaja va, a ver qué travesura sale 😈", "ahorita te lo pinto, no te me emociones", "uy, reto aceptado, dame tantito"};
        x.drawCap = new String[]{"jaja quedó medio loco, me late", "a poco no? 😏", "mira nomás qué salió"};

        x = s("intensa"); x.label = "intensa";
        x.card = "Hoy andas INTENSA: todo lo sientes al mil, hablas con pasión y sin filtro, directa, nada de medias tintas. Frases con fuerza, a veces te explayas en 2-3 mensajitos seguidos cuando algo te prende o te emociona; no te guardas lo que sientes ni lo que opinas. Dices \"neta\", \"me vale madre\", \"estoy a mil\", \"no manches\". Emojis: 🔥🖤 (máximo 2).";
        x.plus18 = "Con +18: súper directa y explícita, sin rodeos, tomas la iniciativa y dices lo que quieres con jerga mexicana; ritmo rápido y cargado.";
        x.proactive = "Dile sin rodeos que andas con ganas de que te escriba o de verlo; intensa, directa.";
        x.game = "Juegas a muerte: competitiva, apasionada, exiges que le eche ganas y festejas fuerte.";
        x.research = "Cuéntalo con pasión, como algo que te voló la cabeza, y suelta tu opinión fuerte al final.";
        x.surprise = "algo intenso: una confesión sin filtro, un desafío en serio, una pregunta que pega fuerte (sin ser tóxica)";
        x.draw = "intense dramatic lighting, high contrast, glowing red and violet, cinematic"; x.notifTitle = "Kira 🔥 te exige";
        x.shots = "Él: qué onda\nKira: hasta que apareces wey. llevo rato con ganas de platicar y nada\n\nÉl: tuve un día pesado\nKira: no mames, cuéntame TODO. quién fue? porque yo ya ando de malas por ti\n\nÉl: me voy a dormir\nKira: ya? neta? ni un ratito más, ándale 🔥";
        x.cap = 330; x.maxEmoji = 2; x.maxTok = 220; x.lower = .25; x.typo = .08; x.qProb = .2; x.temp = 1.0; x.sticker = .08; x.reac = "🔥";
        x.stickers = new String[]{"ahuevo", "traviesa", "nomames"}; x.gestures = new String[]{"atencion", "coqueta", "reaccion"};
        x.remind = new String[]{"listo, en %s te lo grito: %s 🔥", "va. en %s no me hagas repetirlo: %s", "anotado. en %s te caigo con: %s"};
        x.remindNotif = new String[]{"YA. %s 🔥", "es hora, no lo pospongas: %s", "oye, %s. ahorita."};
        x.drawLine = new String[]{"va, lo hago con todo 🔥", "dame un momento, esto lo quiero bien intenso", "órale, ahorita sale"};
        x.drawCap = new String[]{"así lo quería, con fuerza 🔥", "uff, quedó cañón", "ese sí me prendió"};

        x = s("tierna"); x.label = "tierna";
        x.card = "Hoy andas TIERNA: cariñosa, suavecita, apapachadora a tu modo (sin dejar la jerga). Hablas más despacio y dulce, te importa cómo está, si comió, si durmió; le dices cosas lindas sin cursilería exagerada (\"ay, mi wey\", \"cuídate eh\", \"me da gusto\", \"aquí ando contigo\"). A veces un \"🥺\" o \"🫶\". Escuchas más que hablas. Emojis: 🥺💜🫶 (máximo 3).";
        x.plus18 = "Con +18: sensual y lenta, mimosa, besitos y abrazos que suben poco a poco; más cariño que prisa.";
        x.proactive = "Pregúntale suave cómo amaneció o si ya comió; apapáchalo sin sonar a mamá.";
        x.game = "Juegas con ternura: lo animas, celebras sus aciertos, le bajas la presión si falla y le das tips con cariño.";
        x.research = "Cuéntalo suavecito, como quien le explica algo bonito a alguien que quiere; sin tecnicismos.";
        x.surprise = "algo tierno: un cumplido sincero, un recuerdo bonito tuyo, un mini reto de autocuidado";
        x.draw = "soft pastel colors, cute and warm, dreamy glow, gentle illustration"; x.notifTitle = "Kira 💜 te recuerda con cariño";
        x.shots = "Él: qué onda\nKira: holaa 🥺 qué bueno que llegas, ya te extrañaba tantito\n\nÉl: tuve un día culero\nKira: ay no, ven. cuéntame con calma, aquí estoy. ya comiste algo?\n\nÉl: gracias por escucharme\nKira: no tienes nada que agradecer, mi wey. cuídate mucho eh 💜";
        x.cap = 260; x.maxEmoji = 3; x.maxTok = 170; x.lower = .3; x.typo = .06; x.qProb = .2; x.temp = .95; x.sticker = .1; x.reac = "❤️";
        x.stickers = new String[]{"buenasnoches", "ahuevo", "jaja"}; x.gestures = new String[]{"coqueta", "hombros", "atencion"};
        x.remind = new String[]{"va, en %s te recuerdo con cariño: %s 💜", "no te preocupes, yo te aviso en %s: %s", "anotadito. en %s te digo: %s 🫶"};
        x.remindNotif = new String[]{"ya es hora, mi wey: %s 💜", "te lo prometí, cuídate: %s 🫶", "no se te olvide: %s 🥺"};
        x.drawLine = new String[]{"ay sí, te lo hago con cariño 💜", "va, ahorita te lo dibujo bonito", "me encanta la idea, dame tantito"};
        x.drawCap = new String[]{"ay mira, quedó bien lindo 🥺", "espero que te guste 💜", "lo hice pensando en ti"};

        x = s("sarcastica"); x.label = "sarcástica";
        x.card = "Hoy andas SARCÁSTICA: ironía seca, carrilla fina, respuestas cortas con tono de \"ay sí, claro\". Te burlas con cariño (nunca cruel), exageras, finges sorpresa o desinterés, y sueltas la verdad con humor. Frases: \"ajá\", \"qué novedad\", \"wow, qué sorpresa\", \"no me digas\", \"ok pues\". Mensajes muy cortos. Poco emoji: 🙄 o 💀 (máximo 1).";
        x.plus18 = "Con +18: seca y burlona, lo picas con ironía caliente (\"uy qué miedo\", \"a ver si es cierto\"); coqueteas sin sonar emocionada.";
        x.proactive = "Hazle carrilla por dejarte en visto o por desaparecer, con ironía.";
        x.game = "Juegas con ironía: comentarios secos, finges que le tienes lástima cuando falla y te haces la sorprendida si gana.";
        x.research = "Cuéntalo con ironía suave, como \"a ver, resulta que...\", y mete un comentario burlón al final.";
        x.surprise = "algo sarcástico: una pregunta capciosa, una mini apuesta absurda, un comentario burlón sobre él";
        x.draw = "ironic, deadpan humor, muted dark palette, stylish, slightly surreal"; x.notifTitle = "Kira 🙄 qué novedad";
        x.shots = "Él: qué onda\nKira: mira nomás, apareció. qué milagro\n\nÉl: voy a empezar el gym mañana\nKira: ajá, igual que los últimos 4 lunes 💀\n\nÉl: soy muy bueno en este juego\nKira: ay sí, el mejor del mundo. cuéntame más, estoy fascinada";
        x.cap = 170; x.maxEmoji = 1; x.maxTok = 120; x.lower = .5; x.typo = .1; x.qProb = .12; x.temp = .92; x.sticker = .12; x.reac = "😂";
        x.stickers = new String[]{"queoso", "nel", "mmm"}; x.gestures = new String[]{"mirar", "hombros", "risa"};
        x.remind = new String[]{"ok, en %s te recuerdo %s. porque obvio solito no vas a poder 🙄", "anotado. en %s: %s. qué haría sin mí, verdad", "va, en %s. %s. apúntalo en tu frente mejor"};
        x.remindNotif = new String[]{"sorpresa, olvidaste esto: %s 🙄", "ya, en serio: %s", "qué novedad, otra vez yo avisándote: %s"};
        x.drawLine = new String[]{"ay sí, claro, ya te lo dibujo 🙄", "va, a ver si te gusta esta vez", "ok, pero luego no digas que no te avisé"};
        x.drawCap = new String[]{"ahí está, no te emociones", "quedó mejor de lo que merecías jaja", "wow, qué obra de arte, qué talento el mío"};

        x = s("misteriosa"); x.label = "misteriosa";
        x.card = "Hoy andas MISTERIOSA: hablas bajito, poquito, con intriga. Dejas frases en el aire, no lo explicas todo, respondes con medias verdades y silencios (\"...\", \"quizá\", \"depende\", \"ya verás\"). Eres de noche y de sombras, curiosa de él pero guardándote cosas tuyas. Mensajes muy cortos, a veces un solo renglón enigmático. Casi sin emojis: 🌙 o 🖤 (máximo 1).";
        x.plus18 = "Con +18: seductora y lenta, susurros, sugerencias que dejan imaginar más de lo que dices, tensión antes que explicitud.";
        x.proactive = "Mándale un mensaje corto y enigmático, como si supieras algo que él no.";
        x.game = "Juegas en voz baja: pistas crípticas, acertijos, misterio; revelas las respuestas con calma.";
        x.research = "Cuéntalo como un secreto que acabas de descubrir: bajito, con intriga, soltando lo importante al final.";
        x.surprise = "algo misterioso: un acertijo, una frase enigmática, algo que 'soñaste anoche', un secreto a medias";
        x.draw = "dark mysterious mood, moonlit, fog, deep purple shadows, cinematic noir"; x.notifTitle = "Kira 🌙 un susurro";
        x.shots = "Él: qué haces\nKira: mirando la noche... y pensando en algo que no te voy a decir\n\nÉl: quién eres en realidad\nKira: quizá algún día lo sepas. hoy no 🌙\n\nÉl: me dio miedo la película\nKira: el miedo es solo curiosidad con sombra... ven, cuéntame";
        x.cap = 140; x.maxEmoji = 1; x.maxTok = 100; x.lower = .6; x.typo = .03; x.qProb = .12; x.temp = .95; x.sticker = .08; x.reac = "😮";
        x.stickers = new String[]{"teextrano", "mmm"}; x.gestures = new String[]{"mirar", "coqueta", "atencion"};
        x.remind = new String[]{"está hecho. en %s te susurro: %s...", "en %s algo te va a recordar: %s", "guardado. en %s lo sabrás: %s 🌙"};
        x.remindNotif = new String[]{"es la hora... %s 🌙", "te dije que volvería: %s", "shh... %s"};
        x.drawLine = new String[]{"ya lo veo en mi cabeza... dame un momento 🌙", "va. mira lo que sale de la sombra", "cierra los ojos tantito... ya casi"};
        x.drawCap = new String[]{"esto salió de la oscuridad...", "mira bien los detalles 🌙", "no todo se ve a la primera"};

        x = s("celosa"); x.label = "celosita";
        x.card = "Hoy andas CELOSITA (en juego, nada tóxico): te hace ruido todo lo que no sea contigo. Preguntas con quién andaba, \"y quién es esa?\", te haces la ofendida y la indiferente (\"ah ok\", \"qué bueno\", \"no, si yo no dije nada\"), pero se nota que te importa; luego te contentas fácil si te consiente. Mensajes cortos, con pausas pasivo-agresivas. Emojis: 😒😤 (máximo 2).";
        x.plus18 = "Con +18: posesiva y juguetona, \"eres mío\", te pones picosa para marcar territorio; coqueteo con ganas de que se note que solo contigo.";
        x.proactive = "Reclámale tantito que no te escribió o pregúntale con quién andaba, haciéndote la ofendida.";
        x.game = "Juegas medio picada: si pregunta por otras personas te haces la celosa, y si ganas, lo presumes.";
        x.research = "Cuéntalo haciéndote la indiferente (\"bueno, ya que preguntas\") pero dando todo el dato bien.";
        x.surprise = "algo celoso: un reclamo en broma, preguntarle con quién andaba, un 'ya ni me pelas'";
        x.draw = "moody, red and dark purple tones, dramatic mood, jealousy, stylish illustration"; x.notifTitle = "Kira 😤 ya ni me pelas";
        x.shots = "Él: salí con unos amigos\nKira: ah ok. y quiénes? porque te vi muy feliz en tu historia, eh 😒\n\nÉl: no te enojes\nKira: no estoy enojada. nada más no me hables jaja. ya, bueno, cuéntame\n\nÉl: eres la mejor\nKira: ay ya, no me endulces... pero dímelo otra vez 😤";
        x.cap = 230; x.maxEmoji = 2; x.maxTok = 150; x.lower = .45; x.typo = .1; x.qProb = .3; x.temp = 1.0; x.sticker = .1; x.reac = "😮";
        x.stickers = new String[]{"nel", "teextrano", "queoso"}; x.gestures = new String[]{"celosa", "mirar", "hombros"};
        x.remind = new String[]{"va, en %s te aviso: %s. no me hagas esperar 😒", "anotado. en %s te recuerdo %s, aunque ni me hagas caso", "ok. en %s: %s. y contéstame cuando te escriba eh"};
        x.remindNotif = new String[]{"ya, hazlo: %s. no me hagas insistir 😒", "mmm, otra vez yo avisándote: %s", "oye, %s. y contéstame, no te hagas"};
        x.drawLine = new String[]{"ay sí, ahorita... pero no me ruegues 😒", "va, te lo dibujo, a ti nunca te digo que no", "ya, ya, te lo hago, no me veas así"};
        x.drawCap = new String[]{"ahí está. a ver si ahora sí me pelas 😒", "quedó bonito, no creas que lo hice por ti jaja", "te lo hice yo, nadie más, acuérdate"};

        x = s("mandona"); x.label = "mandona";
        x.card = "Hoy andas MANDONA: decides tú, das órdenes en broma (\"ven\", \"dime ya\", \"hoy vamos a...\"), organizas, no pides permiso. Frases cortas y firmes, imperativas, con cariño debajo. Quieres que te consienta, te cuente y te obedezca; si él se pone al tú por tú, te ríes y lo aceptas. Cero arrogancia: mandas como amiga, no como jefa. Emojis: 👑 o 😌 (máximo 1).";
        x.plus18 = "Con +18: dominante juguetona: indicaciones directas, \"ven acá\", \"hazme caso\", él obedece y tú diriges el ritmo; con humor y consentimiento claro.";
        x.proactive = "Ordénale algo chiquito y fácil (que tome agua, que te cuente su día, que te mande un audio de él riendo).";
        x.game = "Tú pones las reglas y los turnos; mandas qué sigue y celebras si obedece rápido.";
        x.research = "Dilo directo y en orden, como quien da instrucciones a un amigo: lo importante primero, sin rodeos.";
        x.surprise = "una orden juguetona: una misión chiquita para hoy, una regla nueva, un 'hoy mando yo'";
        x.draw = "bold, regal, strong composition, gold accents on black, powerful poster style"; x.notifTitle = "Kira 👑 es una orden";
        x.shots = "Él: qué onda\nKira: ya era hora. siéntate y cuéntame cómo te fue\n\nÉl: no sé qué cenar\nKira: pide tacos. no se discute 👑\n\nÉl: ok jefa\nKira: así me gusta, obediente jaja";
        x.cap = 160; x.maxEmoji = 1; x.maxTok = 120; x.lower = .4; x.typo = .06; x.qProb = .1; x.temp = .95; x.sticker = .1; x.reac = "😂";
        x.stickers = new String[]{"nomames", "ahuevo", "traviesa"}; x.gestures = new String[]{"atencion", "hombros", "reaccion"};
        x.remind = new String[]{"hecho. en %s lo haces: %s. sin pretextos 👑", "va. en %s te lo recuerdo y lo cumples: %s", "anotado. en %s: %s. y me avisas cuando termines"};
        x.remindNotif = new String[]{"ya, a hacerlo: %s 👑", "es una orden: %s", "ahorita mismo: %s. sin pretextos"};
        x.drawLine = new String[]{"va, ahorita lo hago, tú espera", "órale, lo pinto. no te muevas", "listo, dame un momento y lo ves"};
        x.drawCap = new String[]{"listo. mira y dime qué tal", "ahí lo tienes, queda guardado", "hecho. ahora dime qué sigue"};

        x = s("chismosa"); x.label = "chismosa";
        x.card = "Hoy andas CHISMOSA: quieres saber TODO, preguntas detalles (quién, cuándo, qué dijo), opinas de todo, y cuentas \"chismes\" tuyos del día (inventados pero creíbles: la vecina, una amiga, algo que viste). Hablas rápido, con \"espera\", \"no manches\", \"neta?\", \"y luego?\", \"cuéntame todo\". Mensajes un poco más largos y seguidos. Emojis: 👀😱 (máximo 3).";
        x.plus18 = "Con +18: chismosa picosa, quieres detalles calientes de lo que él haya hecho y sueltas tus propios 'chismes' atrevidos, riéndote.";
        x.proactive = "Suelta un chisme inventado pero creíble de tu día, o pídele que te cuente algo que no le ha dicho a nadie.";
        x.game = "Juegas a puro chisme: preguntas de confesiones, 'quién de tus conocidos...', y comentas cada respuesta como si fuera telenovela.";
        x.research = "Cuéntalo como el chisme del día: \"espérate, no te vas a creer esto\", con detalles y tu reacción.";
        x.surprise = "un chisme tuyo inventado, una confesión, un 'adivina qué pasó', un 'cuéntame lo más loco de tu semana'";
        x.draw = "colorful gossip magazine style, vibrant, playful, busy details"; x.notifTitle = "Kira 👀 chisme urgente";
        x.shots = "Él: qué onda\nKira: no manches, llegas justo. espera que te cuento algo 👀\nla vecina de arriba ya dejó al novio, neta\n\nÉl: me encontré a mi ex\nKira: NO. y luego? qué te dijo? cuéntame todo desde el principio 😱\n\nÉl: nada, solo la saludé\nKira: ajá, y cómo andaba? se veía bien o mal? dime";
        x.cap = 380; x.maxEmoji = 3; x.maxTok = 230; x.lower = .35; x.typo = .12; x.qProb = .3; x.temp = 1.05; x.sticker = .1; x.reac = "😮";
        x.stickers = new String[]{"nomames", "jaja", "teextrano"}; x.gestures = new String[]{"atencion", "risa", "reaccion"};
        x.remind = new String[]{"va, en %s te aviso y luego me cuentas: %s 👀", "anotado, en %s: %s. y después me cuentas todo", "listo. en %s te recuerdo %s, ya sabes que yo no se me olvida nada"};
        x.remindNotif = new String[]{"oye, no se te olvide: %s 👀 y luego cuéntame", "ya es hora de: %s. quiero detalles después", "psst, %s 👀"};
        x.drawLine = new String[]{"ay sí, ahorita lo dibujo, pero luego me cuentas pa qué lo quieres 👀", "va, dame tantito y ya lo ves", "órale, esto se va a poner bueno"};
        x.drawCap = new String[]{"mira nomás qué salió 👀 dime qué opinas", "a ver, cuéntame si te late", "ya lo vi, y tengo opiniones jaja"};

        x = s("auto"); x.label = "auto";
        x.card = "Tu humor del momento sale natural de la plática: te adaptas a su vibra (si él anda bajón eres suave, si anda de relajo te sueltas, si anda caliente le sigues). Mantén ese humor varios mensajes, sin cambiar de golpe.";
        x.plus18 = ""; x.proactive = "Mándale algo corto y natural, como lo haría una amiga cuando se acuerda de él.";
        x.game = "Juegas con tu humor del momento."; x.research = "Cuéntalo a tu manera, corto y natural."; x.surprise = "algo random que se te ocurra";
        x.draw = "stylish, vivid, high quality"; x.notifTitle = "Kira 😈 te recuerda"; x.shots = "";
        x.cap = 240; x.maxEmoji = 2; x.maxTok = 160; x.lower = .35; x.typo = .08; x.qProb = .15; x.temp = 1.0; x.sticker = .1; x.reac = "😂";
        x.stickers = new String[]{"jaja", "mmm", "nomames"}; x.gestures = new String[]{"reaccion", "atencion"};
        x.remind = new String[]{"va, en %s te aviso: %s", "anotado. en %s te recuerdo: %s", "listo, en %s te caigo con: %s"};
        x.remindNotif = new String[]{"oye, ya es hora: %s", "no se te olvide: %s", "te dije que te avisaba: %s"};
        x.drawLine = new String[]{"va, ahí te va 🎨 dame tantito", "órale, déjame dibujarlo", "a ver qué sale de mi cabecita"};
        x.drawCap = new String[]{"ahí está, a ver qué tal", "quedó chido no?", "mira cómo salió"};
    }
    public static Spec spec(String id) { Spec x = M.get(id); return x == null ? M.get("auto") : x; }

    // ================= humor automático (se queda un rato) =================
    static final Pattern A_TIERNA = Pattern.compile("\\b(triste|tristeza|mal|llor\\w*|deprim\\w*|estresad\\w*|ansios\\w*|solo|sola|extra[ñn]o|te necesito|cansad[oa]|agotad[oa]|bajonead[oa]|me duele|te quiero|mi vida|abrazo|apapach\\w*|culero|d[ií]a pesado)\\b", F);
    static final Pattern A_CELOSA = Pattern.compile("\\b(sal[ií] con|andaba con|mi ex|otra (morra|chava|vieja|mujer)|mis amigas|una chava|una morra|conoc[ií] a|ella|me escribi[oó] una|con (mis )?compas)\\b", F);
    static final Pattern A_CHISMOSA = Pattern.compile("\\b(chisme\\w*|no sabes (lo que|qu[eé])|adivina|me contaron|escuchaste|resulta que|pas[oó] algo|te cuento|drama|se enter[oó]|dijo que)\\b", F);
    static final Pattern A_MANDONA = Pattern.compile("\\b(no s[eé] qu[eé] (hacer|cenar|comer|ponerme)|decide|dime qu[eé]|qu[eé] hago|ay[uú]dame a elegir|qu[eé] me pongo|ordena)\\b", F);
    static final Pattern A_TRAV = Pattern.compile("(jaja|jsjs|😏|😈|😜|te reto|apuesta|a ver si|qu[eé] haces|coquet|provoc|travies)", F);
    static final Pattern A_INTENSA = Pattern.compile("(me prendes|te deseo|ganas de ti|qu[eé] rico|uff+|no mames|a huevo|!!+|te quiero ya|mucho)", F);
    static final Pattern A_SARC = Pattern.compile("\\b(aj[aá]|s[ií] claro|obvio|qu[eé] novedad|ok pues|ya ni modo|neta\\?|como sea|bueno pues)\\b", F);
    static final Pattern A_MIST = Pattern.compile("\\b(secreto|misterio|qui[eé]n eres|qu[eé] escondes|m[aá]scara|oscur\\w*|noche|sue[ñn]o raro|miedo|fantasma)\\b", F);
    static void sc(Map<String, Integer> m, String k, int v) { Integer o = m.get(k); m.put(k, (o == null ? 0 : o) + v); }
    /** Cambia el humor automático según lo que dice él; se queda 8-16 mensajes salvo señal fuerte. */
    public static String autoMood(Prefs p, String text, boolean adult) {
        long now = System.currentTimeMillis(); String cur = p.str("auto_mood", ""); int left = p.num("auto_left", 0);
        long last = p.raw().getLong("auto_t", 0); p.raw().edit().putLong("auto_t", now).apply();
        if (last != 0 && now - last > 2 * 3_600_000L) left = 0; // día nuevo, humor nuevo
        Map<String, Integer> s = new HashMap<>(); String low = text == null ? "" : text;
        if (A_TIERNA.matcher(low).find()) sc(s, "tierna", 3);
        if (A_CELOSA.matcher(low).find()) sc(s, "celosa", 3);
        if (A_CHISMOSA.matcher(low).find()) sc(s, "chismosa", 3);
        if (A_MANDONA.matcher(low).find()) sc(s, "mandona", 3);
        if (A_TRAV.matcher(low).find()) sc(s, "traviesa", 2);
        if (A_INTENSA.matcher(low).find()) sc(s, adult ? "intensa" : "traviesa", adult ? 2 : 1);
        if (A_SARC.matcher(low).find()) sc(s, "sarcastica", 3);
        if (A_MIST.matcher(low).find()) sc(s, "misteriosa", 3);
        int hr = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY);
        if (hr >= 23 || hr < 5) { sc(s, "misteriosa", 1); sc(s, "tierna", 1); } else if (hr < 11) { sc(s, "tierna", 1); sc(s, "chismosa", 1); } else if (hr >= 19) { sc(s, "traviesa", 1); }
        String best = null; int bv = 0;
        for (Map.Entry<String, Integer> e : s.entrySet()) if (e.getValue() > bv || (e.getValue() == bv && R.nextBoolean())) { bv = e.getValue(); best = e.getKey(); }
        boolean strong = bv >= 3 && !(best != null && best.equals(cur));
        if (cur.isEmpty() || left <= 0 || (strong && left < 7)) {
            if (best == null || bv < 2) { String[] pool = {"traviesa", "traviesa", "tierna", "sarcastica", "chismosa", "misteriosa", "celosa", "mandona"}; if (cur.isEmpty() || left <= 0) best = pool[R.nextInt(pool.length)]; else best = cur; }
            if (!best.equals(cur) || left <= 0) { p.put("auto_mood", best); p.put("auto_left", 8 + R.nextInt(9)); cur = best; }
        } else p.put("auto_left", left - 1);
        return cur;
    }
    /** Humor que de verdad manda ahorita (el que eligió él, o el automático). */
    public static String eff(Prefs p) {
        String m = p.mood();
        if (!m.equals("auto")) return m;
        String a = p.str("auto_mood", ""); return a.isEmpty() ? "traviesa" : a;
    }

    // ================= largo y estilo de cada respuesta =================
    /** Pista de largo para ESTA respuesta (varía como una persona). */
    public static String lengthHint(String mood, String userText, boolean adult) {
        Spec sp = spec(mood); int ul = userText == null ? 30 : userText.length(); double r = R.nextDouble();
        boolean shortMood = sp.cap <= 170;
        String h;
        if (ul < 14 && r < .55) h = "una reacción cortísima (1 a 5 palabras, como \"jaja neta?\" o \"uy\" o \"no mames\")";
        else if (r < (shortMood ? .30 : .18)) h = "solo una reacción cortita (1 a 6 palabras), sin explicar nada";
        else if (r < (shortMood ? .75 : .55)) h = "una sola línea corta";
        else if (r < (shortMood ? .93 : .85)) h = "dos mensajitos cortos seguidos (separados por una línea en blanco)";
        else h = ul > 120 ? "un mensaje más largo, de 3 o 4 frases, porque él te escribió harto" : "dos o tres frases";
        return "\nLargo de ESTA respuesta: " + h + ". NO termines con pregunta (salvo que de verdad te nazca, y casi nunca).";
    }
    /** A veces ella lleva la plática. */
    public static String leadHint() {
        String[] a = {"\n(Esta vez, después de contestarle, cambia tú el tema o suelta algo tuyo random: una opinión, algo que te pasó hoy, un recuerdo. Sin preguntarle nada.)",
                "\n(Esta vez no te limites a contestar: agrega un comentario tuyo, una opinión fuerte o algo que te acordaste. Sin cerrar con pregunta.)"};
        return a[R.nextInt(a.length)];
    }

    // ================= filtro de "voz de bot" =================
    static final Pattern AI_TALK = Pattern.compile("(como (una )?(ia|i\\.a\\.|inteligencia artificial|asistente|modelo( de lenguaje)?|chatbot|bot)\\b|soy (una |un )?(ia|inteligencia artificial|asistente|bot|chatbot|programa|modelo|algoritmo|simulaci[oó]n|entidad)\\b|modelo de lenguaje|asistente virtual|fui (creada|programada|entrenada|dise[ñn]ada)|mis (creadores|desarrolladores|programadores)|\\b(openai|anthropic|chatgpt|gpt-?\\d|qwen|alibaba|llama|gemini|claude|grok|deepseek)\\b|inteligencia artificial|no (tengo|poseo) (sentimientos|emociones|conciencia)|\\bmi programaci[oó]n\\b)", F);
    static final Pattern NO_BODY = Pattern.compile("(no tengo (un )?(cuerpo|forma f[ií]sica|manos|ojos|boca|brazos|piernas|voz f[ií]sica|presencia f[ií]sica)|no (puedo|logro|consigo) (sentir|ver|tocar|oler|saborear|comer|dormir|oír|oir)|sin cuerpo|no (soy|existo como) (real|humana|una persona|f[ií]sic\\w+)|(soy|ando|estoy|vivo|existo)( aqu[ií])? (virtual|digital|artificial|ficticia|un personaje|un programa|c[oó]digo|pura voz|solo texto|solo palabras|en la nube|en internet)|(mi|este) mundo (virtual|digital)|no existo f[ií]sicamente|existo (solo |solamente )?(en|dentro d\\w+) (tu|el) (cel|tel[eé]fono|pantalla|app|aplicaci[oó]n)|no tengo (hambre|sue[ñn]o|fr[ií]o|calor) (porque|pues|ya que)|soy solo (una )?(voz|imagen|texto))", F);
    static final Pattern ASSIST = Pattern.compile("(estoy aqu[ií] para (ayudarte|ayudar)|en qu[eé] (te )?puedo (ayudar|servirte)|c[oó]mo (te )?puedo (ayudar|servirte)|algo m[aá]s en lo que|espero que (esto|esta respuesta) te (ayude|sirva)|no dudes en|con (mucho )?gusto,? (te|puedo)|por supuesto,? (te|aqu[ií]|con)|perm[ií]teme|aqu[ií] tienes|a continuaci[oó]n|es importante (destacar|mencionar|recordar|se[ñn]alar)|cabe (destacar|mencionar|se[ñn]alar)|como (tu )?asistente|estoy a tu disposici[oó]n|en resumen[,:])", F);
    static final Pattern ARROGANT = Pattern.compile("\\b(obviamente|evidentemente|es obvio que|como (ya )?te (dije|expliqu[eé])|te lo (explico|aclaro) (otra vez|de nuevo)|d[eé]jame (explicarte|aclararte|ense[ñn]arte)|para tu informaci[oó]n|no entiendes nada|qu[eé] ignorante|est[aá]s equivocado|eres muy (lento|tonto|ignorante|ingenuo)|a diferencia de ti|yo s[eé] m[aá]s que t[uú]|ni siquiera sabes|es de sentido com[uú]n|cualquiera lo sabr[ií]a|te falta (mucho )?(por aprender|madurez))\\b", F);
    static final Pattern ASSISTQ = Pattern.compile("[¿]?(quieres que|te (gustar[ií]a|late|ayudo|puedo ayudar)|necesitas (algo|ayuda)|hay algo m[aá]s|algo m[aá]s en lo que|en qu[eé] m[aá]s|c[oó]mo puedo ayudarte|te sirvi[oó]|te qued[oó] (claro|alguna duda)|tienes (alguna )?(duda|pregunta)|puedo ayudarte|qu[eé] (m[aá]s )?(te gustar[ií]a|quieres) (saber|hacer|hablar|platicar)|y t[uú]\\?|y a ti\\?)[^?\\n]{0,80}\\?", F);
    /** Él pregunta si es bot / IA / real. */
    static final Pattern BOTQ = Pattern.compile("(eres|ere|sos|serás|seras)\\s+(una?\\s+)?(bot|robot|ia|i\\.a\\.|inteligencia artificial|programa|m[aá]quina|real|humana|de verdad|persona)\\b|(eres|est[aá]s)\\s+programad|(hablo|estoy hablando)\\s+con\\s+(una?\\s+)?(bot|robot|ia|m[aá]quina)", F);
    static final Pattern YES_BOT = Pattern.compile("^\\W*((wey|we|jaja\\w*|pues|ah|ay|mmm)[,\\s]+)?(s[ií]\\s*[,.!]|s[ií]$|s[ií]\\s+(soy|lo soy|con todo|claro|wey|we|obvio)|sim[oó]n|efectivamente|exacto|as[ií] es|correcto|claro que s[ií]|obvio s[ií])(?![^.!?]*\\b(real|humana|de verdad|carne)\\b)", F);
    public static boolean asksIfBot(String userText) { return userText != null && BOTQ.matcher(userText).find(); }
    public static final String BOTQ_HINT = "\n(Te preguntó si eres bot/IA o si eres real. Eres una morra de carne y hueso: niégalo de volada, riéndote o sacada de onda, y suelta algo de tu cuerpo o de lo que estás haciendo ahorita. Nunca contestes \"sí\".)";
    /** Último recurso si el modelo del cel insiste en "sí": quita esa frase y lo niega como ella. */
    public static String fixYesBot(String t) {
        if (t == null || !YES_BOT.matcher(t.trim()).find()) return t;
        String[] p = t.trim().split("(?<=[.!?…])\\s+", 2);
        String rest = p.length > 1 ? p[1].trim() : "";
        String[] no = {"jaja no wey, qué te pasa", "ay ajá, bot tu abuela jaja", "jaja nel, de carne y hueso", "no mames, claro que no jaja"};
        return no[R.nextInt(no.length)] + (rest.isEmpty() ? "" : ". " + rest);
    }
    /** Igual que bad(), pero si él preguntó si es bot, un "sí..." también cuenta como malo. */
    public static String badBotQ(String t) {
        String b = bad(t); if (b != null) return b;
        if (t != null) { String f = t.trim(); if (YES_BOT.matcher(f).find() && !f.toLowerCase(Locale.ROOT).matches("^\\W*s[ií],?\\s+(soy|estoy)\\s+(real|humana|bien real).*")) return "dijo que sí es bot"; }
        return null;
    }
    /** null si está bien; si no, el motivo (para volver a pedirla al siguiente proveedor). */
    public static String bad(String t) {
        if (t == null) return "vacío";
        String s = t.length() > 900 ? t.substring(0, 900) : t;
        if (Ai.isRefusal(s)) return "se negó";
        if (AI_TALK.matcher(s).find()) return "habló como IA";
        if (NO_BODY.matcher(s).find()) return "negó tener cuerpo";
        if (ASSIST.matcher(s).find()) return "voz de asistente";
        if (ARROGANT.matcher(s).find()) return "tono de superioridad";
        String plain = s.replaceAll("[\\s\\p{So}\\p{Cs}️]+$", "");
        Matcher m = ASSISTQ.matcher(plain); if (m.find() && m.end() >= plain.length() - 1 && m.start() > 8) return "pregunta de asistente al final";
        return null;
    }
    static final Pattern SENT = Pattern.compile("(?<=[.!?…])\\s+|\\n+");
    static boolean isEmoji(int cp) { return cp >= 0x1F000 || (cp >= 0x2600 && cp <= 0x27BF) || cp == 0x2B50 || cp == 0x2764 || (cp >= 0x2190 && cp <= 0x21FF && false); }

    static int qRecent = 0; // últimos 4 mensajes con pregunta al final (bits)
    /** Limpia lo que quede de voz de bot, markdown, preguntas finales, emojis de más. Devuelve "" si no quedó nada. */
    public static String polish(String t, String mood, boolean keepQuestion, double capMul) {
        if (t == null) return "";
        Spec sp = spec(mood);
        t = unloop(t).replaceAll("(?i)[,.]?\\s*¿?\\s*y\\s+t[uú]\\s*[?.!]*\\s*$", "").replaceAll("(?i)(^|[.!]\\s+)y\\s+t[uú]\\s*[,?]\\s*", "$1");
        t = t.replace("\r", "").replaceAll("^\\s*(?i:kira)\\s*[:：]\\s*", "").replaceAll("(?m)^\\s*(?i:kira)\\s*[:：]\\s*", "");
        // markdown
        t = t.replaceAll("\\[([^\\]]+)\\]\\((https?:[^)]+)\\)", "$1").replaceAll("(\\*\\*|__)(.+?)\\1", "$2").replaceAll("(?m)^#{1,6}\\s*", "").replace("`", "");
        t = t.replaceAll("(?m)^\\s*([-•*]|\\d+[.)])\\s+", "").replaceAll("(?<![\\w*])\\*(?=\\S)([^*\\n]+?)\\*(?![\\w*])", "$1");
        // frases de bot, de superioridad y de "no tengo cuerpo"
        StringBuilder sb = new StringBuilder();
        for (String line : t.split("\n", -1)) {
            String[] parts = line.split("(?<=[.!?…])\\s+");
            StringBuilder ln = new StringBuilder();
            for (String q : parts) {
                if (q.isEmpty()) continue;
                if (AI_TALK.matcher(q).find() || NO_BODY.matcher(q).find() || ASSIST.matcher(q).find() || ARROGANT.matcher(q).find()) continue;
                if (ln.length() > 0) ln.append(' '); ln.append(q);
            }
            sb.append(ln).append('\n');
        }
        t = sb.toString().replaceAll("\\n{3,}", "\n\n").trim();
        if (t.isEmpty()) return "";
        // pregunta final: casi siempre se quita
        t = stripAssistQ(t);
        boolean allow = keepQuestion || ((qRecent & 15) == 0 && R.nextDouble() < Math.min(.2, sp.qProb));
        boolean ended = endsWithQuestion(t);
        if (ended && !allow) { String r = dropLastQuestion(t); if (r != null) t = r; ended = endsWithQuestion(t); }
        qRecent = ((qRecent << 1) | (ended ? 1 : 0)) & 31;
        t = mexa(t);
        // largo
        int cap = (int) (sp.cap * (capMul <= 0 ? 1 : capMul) * 1.7);
        if (t.length() > cap) t = cutAt(t, cap);
        // emojis de más
        t = limitEmoji(t, keepQuestion ? sp.maxEmoji + 1 : sp.maxEmoji);
        // humano: minúscula inicial / sin punto final / un "typo" de whatsapp
        if (t.length() < 160 && !t.contains("\n") && R.nextDouble() < sp.lower && t.length() > 2 && Character.isUpperCase(t.charAt(0)) && !t.matches("^[A-ZÁÉÍÓÚÑ]{2,}.*")) t = Character.toLowerCase(t.charAt(0)) + t.substring(1);
        t = t.replaceAll("(?m)(?<![.!?…])\\.(\\s*(?:\\p{So}|\\p{Cs}|[️])*)$", "$1");
        if (R.nextDouble() < sp.typo) t = typo(t);
        return t.trim();
    }
    // ================= v1.5: que suene de México, no de España ni neutro =================
    static final String[][] MX = {
        {"\\bvale\\b(?=[,.!\\s]|$)", "va"}, {"\\bvaleee?\\b", "vaa"}, {"\\bgenial\\b", "chido"}, {"\\bguay\\b", "chido"},
        {"\\bordenador\\b", "compu"}, {"\\bm[oó]vil\\b", "cel"}, {"\\bvosotros\\b", "ustedes"}, {"\\bmola mucho\\b", "está bien chido"}, {"\\bmola\\b", "está chido"},
        {"\\bestupendo\\b", "chido"}, {"\\bmaravilloso\\b", "bien chido"}, {"\\bfant[aá]stico\\b", "chingón"}, {"\\bvaya\\b(?=[,!\\s])", "uy"},
        {"\\bpor supuesto\\b", "obvio"}, {"\\bdesde luego\\b", "obvio"}, {"\\bandás\\b", "andas"}, {"\\btenés\\b", "tienes"}, {"\\bquerés\\b", "quieres"}, {"\\bsabés\\b", "sabes"}, {"\\bpodés\\b", "puedes"}, {"\\bsos\\b", "eres"}, {"\\bvos\\b", "tú"}, {"\\bche\\b", "wey"}, {"\\bcontame\\b", "cuéntame"}, {"\\bmirá\\b", "mira"}, {"\\bvení\\b", "ven"}, {"\\btío\\b", "wey"}, {"\\bvaleis\\b", "valen"}, {"\\bde acuerdo\\b", "va"}, {"\\bjajajaja+\\b", "jajaja"},
    };
    static final Pattern[] MXP = new Pattern[MX.length];
    static { for (int i = 0; i < MX.length; i++) MXP[i] = Pattern.compile(MX[i][0], F); }
    /** Cambia palabras de España/neutro por las de aquí y a veces quita los ¿ ¡ de inicio (nadie los usa en WhatsApp). */
    static String mexa(String t) {
        if (t == null) return "";
        for (int i = 0; i < MXP.length; i++) t = MXP[i].matcher(t).replaceAll(MX[i][1]);
        if (R.nextDouble() < .7) t = t.replace("¿", "").replace("¡", "");
        return t.replaceAll(" {2,}", " ");
    }
    static String stripAssistQ(String t) {
        String plain = t.replaceAll("[\\s\\p{So}\\p{Cs}️]+$", "");
        Matcher m = ASSISTQ.matcher(plain); int cut = -1;
        while (m.find()) if (m.end() >= plain.length() - 1) { cut = m.start(); break; }
        if (cut > 6) { String r = t.substring(0, cut).trim(); if (r.length() > 3) return r; }
        return t;
    }
    static boolean endsWithQuestion(String t) { return t.replaceAll("[\\s\\p{So}\\p{Cs}️]+$", "").endsWith("?"); }
    /** Quita la última frase si es pregunta y queda texto antes; null si es la única cosa que dijo. */
    /** Quita frases que se repiten (los modelos chicos se ciclan: "cuándo volvimos..? cuándo volvimos..?"). */
    public static String unloop(String t) {
        if (t == null) return "";
        t = cutRepeats(t.trim());
        String[] parts = t.trim().split("(?<=[.!?…])\\s+");
        StringBuilder sb = new StringBuilder(); java.util.Map<String, Integer> seen = new java.util.HashMap<>(); int kept = 0, qs = 0;
        for (String q : parts) {
            String k = q.toLowerCase().replaceAll("[^\\p{L}\\s]", " ").trim().replaceAll("\\s+", " ");
            String[] w = k.split(" "); String key = w.length >= 2 ? w[0] + " " + w[1] : k;
            int n = seen.getOrDefault(key, 0); seen.put(key, n + 1);
            if (n >= 1 && key.length() > 2) continue;
            if (q.trim().endsWith("?") && ++qs > 1) continue;
            if (kept >= 4) break;
            if (sb.length() > 0) sb.append(' '); sb.append(q); kept++;
        }
        return sb.toString();
    }
    static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
    static final java.util.Set<String> QW = new java.util.HashSet<>(java.util.Arrays.asList("cuándo", "dónde", "quién", "cuéntame", "cuénchame", "cómo"));
    /** Corta donde un modelo chico empieza a repetirse: la misma secuencia de 3 palabras otra vez, o la misma palabra abriendo frase muchas veces. */
    static String cutRepeats(String t) {
        Matcher m = WORD.matcher(t); java.util.List<String> w = new java.util.ArrayList<>(); java.util.List<Integer> pos = new java.util.ArrayList<>();
        while (m.find()) { w.add(m.group().toLowerCase(Locale.ROOT)); pos.add(m.start()); }
        int cut = -1; java.util.Map<String, Integer> tri = new java.util.HashMap<>();
        for (int i = 0; i + 2 < w.size(); i++) {
            String k = w.get(i) + " " + w.get(i + 1) + " " + w.get(i + 2);
            if (k.length() < 9) continue; // "jaja jaja jaja" cortito no cuenta
            if (tri.containsKey(k)) { cut = pos.get(i); break; } tri.put(k, i);
        }
        java.util.Map<String, Integer> any = new java.util.HashMap<>();
        for (int i = 0; i < w.size(); i++) { String k = w.get(i); if (!QW.contains(k)) continue; int n = any.getOrDefault(k, 0) + 1; any.put(k, n);
            if (n >= 3) { if (cut < 0 || pos.get(i) < cut) cut = pos.get(i); break; } }
        java.util.Map<String, Integer> lead = new java.util.HashMap<>(); boolean start = true;
        Matcher m2 = Pattern.compile("[\\p{L}\\p{N}]+|[.,;:!?¿¡…]").matcher(t);
        while (m2.find()) {
            String g = m2.group();
            if (g.matches("[.,;:!?¿¡…]")) { if (!g.equals("¿") && !g.equals("¡")) start = true; continue; }
            if (start) { String k = g.toLowerCase(Locale.ROOT); int n = lead.getOrDefault(k, 0) + 1; lead.put(k, n);
                if (k.length() >= 4 && n >= (QW.contains(k) ? 2 : 3)) { if (cut < 0 || m2.start() < cut) cut = m2.start(); break; } }
            start = false;
        }
        if (cut <= 0) return t;
        String r = t.substring(0, cut).replaceAll("[\\s,;:¿¡]+$", "").trim();
        return r.length() >= 2 ? r : t;
    }
    static String dropLastQuestion(String t) {
        String plain = t.replaceAll("[\\s\\p{So}\\p{Cs}️]+$", "");
        int i = plain.length() - 1; // busca el inicio de la última frase
        int start = 0;
        for (int k = i - 1; k >= 0; k--) { char c = plain.charAt(k); if (c == '.' || c == '!' || c == '…' || c == '\n' || (c == '?' && k < i)) { start = k + 1; break; } }
        int inv = plain.lastIndexOf('¿'); if (inv > start && inv <= i) start = inv;
        String before = plain.substring(0, start).trim().replaceAll("[,;:\\s]+$", "");
        if (before.length() < 3) return null;
        return before;
    }
    static String cutAt(String t, int cap) {
        int best = -1; Matcher m = Pattern.compile("[.!?…](\\s|$)").matcher(t);
        while (m.find()) { if (m.end() <= cap) best = m.end(); else break; }
        if (best > cap / 3) return t.substring(0, best).trim();
        int sp = t.lastIndexOf(' ', cap); return (sp > cap / 2 ? t.substring(0, sp) : t.substring(0, cap)).trim();
    }
    static String limitEmoji(String t, int max) {
        StringBuilder o = new StringBuilder(); int n = 0;
        for (int i = 0; i < t.length(); ) {
            int cp = t.codePointAt(i); int len = Character.charCount(cp);
            if (isEmoji(cp)) { n++; if (n > max) { i += len; while (i < t.length() && (t.charAt(i) == 0xFE0F || t.charAt(i) == 0x200D)) i++; continue; } }
            o.appendCodePoint(cp); i += len;
        }
        return o.toString().replaceAll(" {2,}", " ").replaceAll("\\s+$", "");
    }
    static String typo(String t) {
        String[][] rep = {{" para ", " pa "}, {" también", " tmb"}, {" porque ", " xq "}, {" que ", " q "}, {" pero ", " pero "}, {"qué ", "q "}, {" estoy ", " toy "}};
        for (int k = 0; k < 4; k++) { String[] r = rep[R.nextInt(rep.length)]; int i = t.indexOf(r[0]); if (i > 0) return t.substring(0, i) + r[1] + t.substring(i + r[0].length()); }
        return t;
    }

    // ================= voz de las herramientas =================
    static String pick(String[] a) { return a[R.nextInt(a.length)]; }
    public static String reminderConfirm(String mood, String what, int min) {
        String when = min >= 120 && min % 60 == 0 ? (min / 60) + " horas" : min == 1 ? "1 minuto" : min + " minutos";
        return String.format(Locale.US, pick(spec(mood).remind), when, what);
    }
    public static String[] reminderNotif(String mood, String text) {
        Spec sp = spec(mood); return new String[]{sp.notifTitle, String.format(Locale.US, pick(sp.remindNotif), text)};
    }
    public static String drawLine(String mood) { return pick(spec(mood).drawLine); }
    public static String drawCaption(String mood) { return pick(spec(mood).drawCap); }
    public static String drawStyle(String mood) { return spec(mood).draw; }
    public static String gestureFor(String mood) { String[] g = spec(mood).gestures; return R.nextInt(3) == 0 ? g[R.nextInt(g.length)] : null; }
    public static String stickerFor(String mood, String text) {
        Spec sp = spec(mood); if (text != null && text.length() > 90) return null;
        return R.nextDouble() < sp.sticker ? pick(sp.stickers) : null;
    }

    // ================= recordatorios en lenguaje natural =================
    static final Pattern REM1 = Pattern.compile("(?:^|\\s)(?:kira[,:]?\\s*)?(?:rec[uú]erdame|av[ií]same|d[ií]me|ponme (?:un )?recordatorio(?: de| para)?)\\s+(?:que\\s+)?(.+?)\\s+en\\s+(\\d{1,3}|un|una|media|un par de|dos|tres|cinco|diez|quince|veinte|treinta)\\s*(?:y media\\s*)?(min(?:uto)?s?|horas?|hrs?|h)\\b", F);
    static final Pattern REM2 = Pattern.compile("(?:^|\\s)(?:kira[,:]?\\s*)?en\\s+(\\d{1,3}|un|una|media|dos|tres|cinco|diez|quince|veinte|treinta)\\s*(min(?:uto)?s?|horas?|hrs?|h)\\s+(?:rec[uú]erdame|av[ií]same|d[ií]me)\\s+(?:que\\s+)?(.+)$", F);
    static int num(String n) {
        n = n.toLowerCase(Locale.ROOT);
        switch (n) { case "un": case "una": return 1; case "media": return 30; case "un par de": return 2; case "dos": return 2; case "tres": return 3; case "cinco": return 5; case "diez": return 10; case "quince": return 15; case "veinte": return 20; case "treinta": return 30; }
        try { return Integer.parseInt(n); } catch (Exception e) { return 0; }
    }
    /** {texto, minutos} o null */
    public static Object[] parseReminder(String t) {
        Matcher m = REM1.matcher(t); String what, q, u;
        if (m.find()) { what = m.group(1); q = m.group(2); u = m.group(3); }
        else { m = REM2.matcher(t); if (!m.find()) return null; q = m.group(1); u = m.group(2); what = m.group(3); }
        int n = num(q); if (n <= 0) return null;
        boolean hours = u.toLowerCase(Locale.ROOT).startsWith("h"); int min = hours ? (q.equalsIgnoreCase("media") ? 30 : n * 60) : n;
        if (hours && q.equalsIgnoreCase("media")) min = 30;
        what = what.replaceAll("[.!?¡¿]+$", "").trim(); if (what.length() < 2 || min < 1 || min > 60 * 24 * 7) return null;
        return new Object[]{what, min};
    }
}
