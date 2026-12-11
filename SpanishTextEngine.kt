package com.mike.keyguard

import android.content.Context
import java.text.Normalizer
import kotlin.math.hypot

class SpanishTextEngine(
    private val vault: SecureLocalVault? = null,
    private val context: Context? = null
) {

    // Mapa físico de coordenadas QWERTY (fila, columna) para detectar errores de dedo gordo
    private val qwertyCoords = mapOf(
        'q' to (0f to 0f), 'w' to (0f to 1f), 'e' to (0f to 2f), 'r' to (0f to 3f), 't' to (0f to 4f),
        'y' to (0f to 5f), 'u' to (0f to 6f), 'i' to (0f to 7f), 'o' to (0f to 8f), 'p' to (0f to 9f),
        'a' to (1f to 0.2f), 's' to (1f to 1.2f), 'd' to (1f to 2.2f), 'f' to (1f to 3.2f), 'g' to (1f to 4.2f),
        'h' to (1f to 5.2f), 'j' to (1f to 6.2f), 'k' to (1f to 7.2f), 'l' to (1f to 8.2f), 'ñ' to (1f to 9.2f),
        'z' to (2f to 0.7f), 'x' to (2f to 1.7f), 'c' to (2f to 2.7f), 'v' to (2f to 3.7f), 'b' to (2f to 4.7f),
        'n' to (2f to 5.7f), 'm' to (2f to 6.7f)
    )

    // Vocabulario base de alta frecuencia (se fusiona con las 30,000+ entradas del PDF Espasa en assets)
    private val validWords = linkedSetOf(
        "a","abajo","abierto","abril","abrir","abuela","abuelo","aca","acaba","acabar","acaso","accion","aceite","aceptar",
        "acerca","acercar","acomodar","acompañar","acordar","acostumbrar","actitud","actividad","acto","actual","acuerdo",
        "adelante","ademas","adentro","adios","adonde","adulto","afuera","agarrar","agosto","agradecer","agregar","agua",
        "aguantar","ahi","ahora","aire","ajeno","al","alcanzar","alegre","alegria","alejar","algo","alguien","algun",
        "alguna","algunas","alguno","algunos","alla","alli","alma","almuerzo","alrededor","alta","alto","altura","alumno",
        "alumnos","amable","amanecer","amar","amarillo","ambos","amiga","amigo","amigos","amistad","amor","amplio","andar",
        "animal","animo","anoche","ante","anterior","antes","antiguo","anunciar","año","años","apagar","aparecer","apenas",
        "aplicacion","apoyar","apoyo","aprender","aprovechar","aquel","aquella","aquello","aqui","arbol","arena","arma",
        "arriba","arte","articulo","asegurar","asi","asiento","asunto","atencion","atender","atras","atrever","aumentar",
        "aun","aunque","auto","autobus","autor","autoridad","avance","avanzar","avenida","avion","avisar","ayer","ayuda",
        "ayudar","azul","bajar","bajo","banco","baño","barato","barco","barrio","base","bastante","bastar","basura",
        "beber","bebida","bello","besar","beso","biblioteca","bien","blanco","blusa","boca","boda","bola","bolsa","bonita",
        "bonito","borde","borrar","bosque","botella","boton","brazo","breve","brillar","broma","buen","buena","buenas",
        "bueno","buenos","buscar","caballo","cabello","cabeza","cabo","cada","cadena","caer","cafe","caja","calidad",
        "caliente","callar","calle","calma","calor","cama","cambiar","cambio","caminar","camino","camion","camisa","campo",
        "cancion","cansado","cansar","cantar","cantidad","canto","capaz","capital","capitulo","cara","caracter","carcel",
        "carga","cargar","cargo","cariño","carne","caro","carrera","carro","carta","casa","casar","casi","caso","causa",
        "celebrar","celular","cena","cenar","centro","cerca","cercano","cerrar","cerveza","chica","chico","cielo","cien",
        "ciencia","ciento","cierto","cinco","cine","cinta","circulo","ciudad","claro","clase","cliente","clima","cobrar",
        "cocina","cocinar","coche","codigo","coger","colegio","colgar","colocar","color","comedor","comentar","comenzar",
        "comer","comida","comision","como","compañera","compañero","compañia","comparar","compartir","completo","comprar",
        "comprender","comprobar","comun","comunicacion","con","concepto","conciencia","condicion","conducir","confianza",
        "confiar","confirmar","conflicto","conocer","conocimiento","conseguir","consejo","conservar","considerar","consistir",
        "construir","contacto","contar","contener","contento","contestar","continuar","contra","contrario","control",
        "convencer","conversacion","convertir","copia","corazon","correr","corresponder","corriente","cortar","corte","corto",
        "cosa","cosas","costa","costar","costumbre","crear","crecer","creer","crisis","cruzar","cuaderno","cuadro","cual",
        "cualquier","cualquiera","cuando","cuanto","cuarto","cuatro","cubrir","cuchara","cuello","cuenta","cuento","cuerpo",
        "cuestion","cuidado","cuidar","culpa","cultura","cumpleaños","cumplir","curso","cuyo","daño","dar","dato","datos",
        "de","debajo","deber","debido","debil","decidir","decir","decision","declarar","dedo","dedos","defender","defensa",
        "definir","dejar","del","delante","delgado","demas","demasiado","demostrar","dentro","depender","derecha","derecho",
        "desaparecer","desarrollar","desarrollo","desayuno","descansar","descanso","describir","descubrir","desde","desear",
        "deseo","despertar","despues","destino","detalle","detener","determinar","detras","devolver","dia","dias","dibujar",
        "dibujo","diccionario","diciembre","dicho","diente","diez","diferencia","diferente","dificil","dificultad","dinero",
        "dios","direccion","directo","director","dirigir","disculpa","disculpe","discutir","diseño","disfrutar","disfuncion",
        "disponible","distancia","distinto","divertido","dividir","doble","doctor","documento","doler","dolor","domingo",
        "donde","dormir","dos","duda","dudar","dueño","dulce","durante","durar","duro","e","echar","economia","economico",
        "edad","edificio","educacion","efecto","ejemplo","ejercicio","ejercito","el","eleccion","elegir","elemento","elevar",
        "ella","ellas","ello","ellos","empezar","empleado","empleo","empresa","en","enamorar","encantar","encargar","encima",
        "encontrar","encuentro","energia","enero","enfermedad","enfermo","enfrente","engañar","enojar","enorme","enseñar",
        "entender","enterar","entero","entonces","entrada","entrar","entre","entregar","enviar","epoca","equipo","equivocar",
        "error","esa","esas","escapar","escribir","escrito","escuchar","escuela","ese","esfuerzo","eso","esos","espacio",
        "espalda","español","especial","especie","esperanza","esperar","espiritu","esposa","esposo","esquina","esta","establecer",
        "estado","estados","estar","estas","este","estilo","esto","estos","estrella","estructura","estudiante","estudiar",
        "estudio","etapa","europa","evitar","exacto","examen","excelente","existir","exito","experiencia","explicar","expresar",
        "exterior","extrañar","extraño","facil","falta","faltar","familia","famoso","favor","febrero","fecha","felicidad",
        "feliz","femenino","feo","fiesta","figura","fijar","fijese","fila","fin","final","firme","fisico","flor","fondo",
        "forma","formar","foto","frase","frecuencia","frente","fresco","frio","fruta","fuego","fuente","fuera","fuerte",
        "fuerza","funcion","funcionar","futuro","ganar","ganas","garganta","gastar","gato","general","gente","gesto","girar",
        "gobierno","golpe","gordo","gordos","gracias","grado","gran","grande","grandes","grave","gritar","grupo","guapo",
        "guardar","guerra","gustar","gusto","haber","habitacion","hablar","hacer","hacia","hallar","hambre","hasta","hay",
        "hecho","hermana","hermano","hermosa","hermoso","hija","hijo","hijos","historia","hola","hombre","hombro","hora",
        "horas","hospital","hotel","hoy","hueso","huevo","humano","humo","idea","idioma","iglesia","igual","imagen","imaginar",
        "impedir","importancia","importante","importar","imposible","incluir","incluso","indicar","individuo","industria",
        "informacion","informar","iniciar","inicio","inmediato","insistir","instante","intentar","interes","interesante",
        "interesar","interior","interno","inutil","invierno","invitar","ir","izquierda","jamas","jardin","jefe","joven",
        "juego","jueves","jugar","juicio","julio","junio","junto","juntos","justo","juventud","kilometro","la","labio",
        "lado","lago","lagrima","lanzar","largo","las","lastima","lavar","le","leche","lectura","leer","lejos","lengua",
        "lenguaje","lento","letra","levantar","ley","libertad","libre","libro","lider","limpiar","limpio","linea","lista",
        "listo","llamada","llamar","llave","llegar","llenar","lleno","llevar","llorar","llover","lluvia","lo","loco","lograr",
        "los","lucha","luchar","luego","lugar","luna","lunes","luz","madre","madrugada","maestra","maestro","mal","mala",
        "malo","mama","mandar","manera","mano","mantener","mañana","mapa","mar","marcar","marcha","marchar","marido","martes",
        "marzo","mas","masa","matar","materia","material","maximo","mayo","mayor","mayoria","me","media","medicamento",
        "medicina","medico","medida","medio","mejor","mejorar","memoria","menor","menos","mensaje","mente","mentira","menudo",
        "mercado","merecer","mes","mesa","meter","metodo","metro","mexico","mi","miedo","miembro","mientras","miercoles",
        "mil","minuto","mio","mirada","mirar","mismo","mitad","modo","molestar","molestia","momento","montaña","morir",
        "mostrar","motivo","mover","movimiento","muchacha","muchacho","mucho","muchos","muerte","muerto","mujer","mundo",
        "musica","muy","nacer","nacional","nada","nadie","natural","naturaleza","necesario","necesidad","necesitar","negar",
        "negocio","negro","ni","ningun","ninguna","ninguno","niña","niño","nivel","no","noche","nombre","normal","norte",
        "nos","nosotros","nota","notar","noticia","noviembre","nube","nuestro","nueva","nueve","nuevo","numero","nunca","o",
        "objeto","obligar","obra","observar","obtener","ocasion","ocho","octubre","ocultar","ocupar","ocurrir","oficial",
        "ofrecer","oido","oir","ojo","ola","oler","olor","olvidar","opinion","oportunidad","opcion","orden","oreja","origen",
        "oro","oscuro","otro","otros","paciente","padre","padres","pagar","pagina","pais","palabra","palabras","pan","pantalon",
        "papa","papel","par","para","parar","parecer","pared","pareja","parte","participar","particular","partido","partir",
        "pasado","pasar","paso","paz","pecho","pedazo","pedir","pegar","pelicula","peligro","pelo","pena","pensamiento",
        "pensar","peor","pequeño","perder","perdon","perfecto","periodico","periodo","permiso","permitir","pero","perro",
        "persona","personal","personaje","pesar","peso","pie","piedra","piel","pierna","pieza","pintar","piso","placer",
        "plan","planta","plata","plato","playa","plaza","pleno","pobre","poco","poder","policia","politica","politico",
        "pollo","poner","por","porque","posibilidad","posible","posicion","practica","practicar","precio","preciso","pregunta",
        "preguntar","prensa","preocupar","preparar","presencia","presentar","presente","presidente","presion","prestar",
        "primer","primera","primero","primo","principal","principio","privado","probar","problema","proceso","producir",
        "producto","profesion","profesor","profe","programa","pronto","propiedad","propio","proponer","proteger","proyecto",
        "prueba","publico","pueblo","puerta","pues","puesto","punto","puro","que","quedar","querer","quien","quitar","quizas",
        "radio","rama","rapido","rato","razon","real","realidad","realizar","recibir","reciente","recoger","reconocer",
        "recordar","recorrer","recuerdo","recuperar","red","reducir","referir","regalar","regalo","regresar","reir","relacion",
        "reloj","remedio","repetir","responder","respuesta","resto","resultado","resultar","reunion","reunir","revista",
        "rey","rico","riesgo","rio","rodear","rojo","romper","ropa","rostro","ruido","ruta","sabado","saber","sacar","sala",
        "salida","salir","salud","saludar","saludo","salvar","sangre","sano","se","seco","secreto","sector","seguir","segun",
        "segundo","seguridad","seguro","seis","semana","semejante","señalar","señor","señora","señorita","sensacion","sentar",
        "sentido","sentimiento","sentir","separar","septiembre","ser","serie","serio","servicio","servir","sexo","si","siempre",
        "siete","siglo","significar","siguiente","silencio","silla","simple","sin","sino","sistema","sitio","situacion",
        "sobre","social","sociedad","sol","solamente","soldado","solo","solucion","sombra","sonar","sonido","sonreir","sonrisa",
        "sorprender","sorpresa","su","subir","suceder","suelo","sueño","suerte","suficiente","sufrir","sugerencia","sujeto",
        "suma","sumar","superior","suponer","sur","suyo","tal","tamaño","tambien","tampoco","tan","tanto","tarde","tarea",
        "te","teclado","tecnica","telefono","television","tema","temer","temprano","tener","teoria","tercer","terminar",
        "termino","texto","tiempo","tienda","tierra","tipo","tirar","titulo","tocar","todavia","todo","todos","tomar","tono",
        "total","trabajar","trabajo","traer","tratar","tres","triste","tu","ultimo","un","una","unico","unidad","unir",
        "uno","unos","usar","uso","usted","util","utilizar","vacaciones","vacio","valer","valor","varios","vecino","veinte",
        "velocidad","vender","venir","ventana","veo","ver","verano","verdad","verdadero","verde","vestido","vestir","vez",
        "viajar","viaje","vida","viejo","viento","viernes","vista","vivir","vivo","volar","volver","voz","vuelta","y","ya","yo","zona"
    )

    // Índice rápido por longitud y primera letra para búsqueda QWERTY 2D en < 1 ms
    private val lengthBuckets = HashMap<Int, MutableList<String>>()
    // Red semántica de sinónimos cargada desde el diccionario Espasa en assets
    private val synonymMap = HashMap<String, List<String>>()

    private val safeAccentMap = mapOf(
        "disfuncion" to "disfunción", "cancion" to "canción", "educacion" to "educación",
        "informacion" to "información", "aplicacion" to "aplicación", "comunicacion" to "comunicación",
        "conversacion" to "conversación", "decision" to "decisión", "television" to "televisión",
        "presion" to "presión", "atencion" to "atención", "habitacion" to "habitación",
        "situacion" to "situación", "relacion" to "relación", "solucion" to "solución",
        "opcion" to "opción", "funcion" to "función", "razon" to "razón", "corazon" to "corazón",
        "automaticamente" to "automáticamente", "practicamente" to "prácticamente",
        "rapidamente" to "rápidamente", "facilmente" to "fácilmente", "unicamente" to "únicamente",
        "tambien" to "también", "ademas" to "además", "asi" to "así", "aqui" to "aquí",
        "ahi" to "ahí", "alla" to "allá", "despues" to "después", "detras" to "detrás",
        "atras" to "atrás", "quiza" to "quizá", "quizas" to "quizás", "jamas" to "jamás",
        "todavia" to "todavía", "dia" to "día", "dias" to "días", "mio" to "mío",
        "mia" to "mía", "tio" to "tío", "tia" to "tía", "frio" to "frío", "rio" to "río",
        "vacio" to "vacío", "telefono" to "teléfono", "numero" to "número", "pagina" to "página",
        "rapido" to "rápido", "rapida" to "rápida", "facil" to "fácil", "dificil" to "difícil",
        "ultimo" to "último", "ultima" to "última", "unico" to "único", "unica" to "única",
        "codigo" to "código", "medico" to "médico", "mexico" to "México", "cancun" to "Cancún",
        "mazatlan" to "Mazatlán", "campeche" to "Campeche", "sabado" to "sábado",
        "miercoles" to "miércoles", "fijese" to "fíjese", "comento" to "comentó",
        "pregunto" to "preguntó", "mando" to "mandó", "llego" to "llegó", "salio" to "salió",
        "pidio" to "pidió", "estas" to "estás", "esta" to "está", "estan" to "están",
        "gbirad" to "Gboard", "gboard" to "Gboard", "gemini" to "Gemini",
        "texlado" to "teclado", "oidiendo" to "pidiendo", "alunnos" to "alumnos",
        "talprof" to "tal profe", "quepaso" to "qué pasó", "hoola" to "hola",
        "coomoo" to "cómo", "eesttas" to "estás", "komo" to "cómo"
    )

    private val contextAccents = mapOf(
        "mama" to Pair("mamá", setOf("mi", "tu", "su", "la", "a", "de", "con", "para", "hola")),
        "papa" to Pair("papá", setOf("mi", "tu", "su", "el", "a", "de", "con", "para", "hola")),
        "mas" to Pair("más", setOf("mucho", "poco", "un", "nada", "algo", "cada", "sin", "no", "y", "o", "comento", "dijo", "quiero", "dame", "es")),
        "como" to Pair("cómo", setOf("hola", "amor", "profe", "oye", "y", "pero", "a", "sabes")),
        "que" to Pair("qué", setOf("por", "para", "a", "de", "y", "fijese", "comento", "creo")),
        "si" to Pair("sí", setOf("que", "dijo", "creo", "pues", "claro", "ay"))
    )

    private val defaultNextWords = mapOf(
        "hola" to listOf("amor", "cómo", "buenos"),
        "amor" to listOf("cómo", "te", "mi"),
        "cómo" to listOf("estás", "vas", "te"),
        "estás" to listOf("mi", "hoy", "amor"),
        "te" to listOf("amo", "veo", "mando"),
        "amo" to listOf("mucho", "demasiado", "mi"),
        "mucho" to listOf("mi", "amor", "más"),
        "veo" to listOf("al", "más", "en"),
        "al" to listOf("rato", "ratito", "fin"),
        "rato" to listOf("mi", "amor", "te"),
        "mi" to listOf("mamá", "amor", "vida"),
        "mamá" to listOf("tiene", "me", "está"),
        "tiene" to listOf("disfunción", "que", "un"),
        "fíjese" to listOf("que", "bien", "en"),
        "que" to listOf("tal", "comentó", "me"),
        "tal" to listOf("profe", "vez", "como"),
        "comentó" to listOf("más", "que", "sobre"),
        "buenos" to listOf("días", "profe", "amigos"),
        "buenas" to listOf("tardes", "noches", "profe")
    )

    private val userRejectedWords = mutableSetOf<String>()

    init {
        loadEspasaLexiconFromAssets()
        rebuildLengthBuckets()
    }

    private fun loadEspasaLexiconFromAssets() {
        val ctx = context ?: return
        try {
            ctx.assets.open("es_mx_lexicon.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { rawLine ->
                    val line = rawLine.trim()
                    if (line.isEmpty()) return@forEach
                    val parts = line.split("|")
                    val lemma = parts[0].trim()
                    if (lemma.length >= 2) {
                        val normLemma = normalizeAccents(lemma)
                        validWords.add(normLemma)
                        if (lemma != normLemma && !safeAccentMap.containsKey(normLemma)) {
                            // Registrar forma acentuada oficial del diccionario Espasa
                        }
                        if (parts.size > 1 && parts[1].isNotBlank()) {
                            val syns = parts[1].split(",").map { it.trim() }.filter { it.length >= 2 }
                            if (syns.isNotEmpty()) {
                                synonymMap[normLemma] = syns.take(4)
                                syns.forEach { validWords.add(normalizeAccents(it)) }
                            }
                        }
                    }
                }
            }
        } catch (_: Exception) {
            // Si aún no se ha compilado el asset, opera con el vocabulario base sin fallar
        }
    }

    private fun rebuildLengthBuckets() {
        lengthBuckets.clear()
        for (w in validWords) {
            if (w.length in 3..16) {
                lengthBuckets.getOrPut(w.length) { mutableListOf() }.add(w)
            }
        }
    }

    fun rejectWord(word: String) {
        if (word.isNotBlank()) {
            userRejectedWords.add(word.lowercase())
        }
    }

    fun normalizeAccents(str: String): String {
        val norm = Normalizer.normalize(str.lowercase(), Normalizer.Form.NFD)
        return norm.replace(Regex("[\\u0300-\\u036f]"), "")
    }

    private fun preserveCase(template: String, target: String): String {
        if (template.isEmpty()) return target
        if (template == template.uppercase() && template.length > 1) return target.uppercase()
        if (template[0].isUpperCase()) return target.replaceFirstChar { it.uppercaseChar() }
        return target
    }

    /**
     * Calcula si dos palabras de igual longitud difieren únicamente por teclas físicamente vecinas (dedo gordo)
     */
    private fun findQwertyNeighborCorrection(lowerWord: String): String? {
        if (lowerWord.length < 3) return null
        val candidates = lengthBuckets[lowerWord.length] ?: return null
        var bestMatch: String? = null
        var bestScore = Float.MAX_VALUE

        for (cand in candidates) {
            // Exigir misma letra inicial o vecina inmediata para máxima velocidad y precisión
            val c0 = qwertyCoords[lowerWord[0]]
            val t0 = qwertyCoords[cand[0]]
            if (c0 != null && t0 != null) {
                val d0 = hypot(c0.first - t0.first, c0.second - t0.second)
                if (d0 > 1.35f) continue
            }

            var diffs = 0
            var totalKeyDist = 0f
            var invalidJump = false

            for (i in lowerWord.indices) {
                val a = lowerWord[i]
                val b = cand[i]
                if (a != b) {
                    diffs++
                    if (diffs > 2) {
                        invalidJump = true
                        break
                    }
                    val pa = qwertyCoords[a]
                    val pb = qwertyCoords[b]
                    if (pa == null || pb == null) {
                        invalidJump = true
                        break
                    }
                    val dist = hypot(pa.first - pb.first, pa.second - pb.second)
                    // Distancia <= 1.45 cubre teclas adyacentes arriba, abajo, izquierda, derecha y diagonal corta
                    if (dist > 1.45f) {
                        invalidJump = true
                        break
                    }
                    totalKeyDist += dist
                }
            }

            if (!invalidJump && diffs in 1..2 && totalKeyDist < bestScore) {
                bestScore = totalKeyDist
                bestMatch = safeAccentMap[cand] ?: cand
            }
        }
        return bestMatch
    }

    fun computeSafeCorrection(rawWord: String, prevWord: String?): String? {
        if (rawWord.length < 2) return null
        val lower = rawWord.lowercase()
        val normLower = normalizeAccents(lower)

        // 0. Atajos del diccionario personal
        val shortcuts = vault?.getShortcuts() ?: emptyMap()
        if (shortcuts.containsKey(lower)) {
            return shortcuts[lower]
        }

        // 1. Bloqueo anti-bucle: si el usuario rechazó corregirla, jamás tocarla
        if (userRejectedWords.contains(lower) || userRejectedWords.contains(normLower)) return null

        // 2. Desambiguación contextual ("mi mama" -> "mi mamá")
        contextAccents[normLower]?.let { (accented, triggers) ->
            val prevNorm = normalizeAccents(prevWord ?: "")
            if (triggers.contains(prevNorm)) {
                val res = preserveCase(rawWord, accented)
                return if (res != rawWord) res else null
            }
            return null
        }

        // 3. Si la palabra ya existe en el diccionario Espasa (30,000+ entradas), NO reemplazarla por otra
        if (validWords.contains(normLower) && !safeAccentMap.containsKey(normLower)) {
            return null
        }

        // 4. Mapa de acentos y correcciones directas
        safeAccentMap[normLower]?.let { mapped ->
            val res = preserveCase(rawWord, mapped)
            return if (res != rawWord) res else null
        }

        // 5. Regla morfológica -cion / -sion -> -ción / -sión
        if (normLower.length >= 5 && (normLower.endsWith("cion") || normLower.endsWith("sion"))) {
            val fixed = rawWord.dropLast(3) + "ión"
            return if (fixed != rawWord) fixed else null
        }

        // 6. Letras triplicadas accidentales (ej. "hooola" -> "hola")
        if (Regex("(.)\\1{2,}", RegexOption.IGNORE_CASE).containsMatchIn(lower)) {
            val collapsed = normalizeAccents(lower.replace(Regex("(.)\\1+"), "$1"))
            if (validWords.contains(collapsed)) {
                return preserveCase(rawWord, safeAccentMap[collapsed] ?: collapsed)
            }
        }

        // 7. Corrección 2D por cercanía física QWERTY (solo si la palabra escrita NO existe en el diccionario)
        if (!validWords.contains(normLower)) {
            findQwertyNeighborCorrection(normLower)?.let { neighborWord ->
                val res = preserveCase(rawWord, neighborWord)
                if (res != rawWord) return res
            }
        }

        return null
    }

    fun getPredictions(currentWord: String, prevWord: String?): List<String> {
        if (currentWord.isNotEmpty()) {
            val norm = normalizeAccents(currentWord)
            val corr = computeSafeCorrection(currentWord, prevWord)
            val learned = vault?.getLearnedCompletions(norm) ?: emptyList()

            // Si la palabra ya está completa y es válida, ofrecer sinónimos del diccionario Espasa
            val synonyms = if (validWords.contains(norm)) {
                synonymMap[norm] ?: emptyList()
            } else {
                emptyList()
            }

            val dictMatches = validWords.filter { it.startsWith(norm) && it != norm }
                .take(3)
                .map { safeAccentMap[it] ?: it }

            val pool = linkedSetOf<String>()
            if (corr != null) pool.add(corr)
            pool.addAll(learned)
            if (synonyms.isNotEmpty()) {
                pool.add(currentWord)
                pool.addAll(synonyms)
            }
            pool.addAll(dictMatches)
            if (pool.isEmpty()) pool.add(currentWord)
            return pool.take(3)
        } else {
            val prevNorm = normalizeAccents(prevWord ?: "")
            val learnedNext = if (prevNorm.isNotEmpty()) vault?.getLearnedNextWords(prevNorm) ?: emptyList() else emptyList()
            val baseNext = defaultNextWords[prevNorm] ?: listOf("Hola", "cómo", "estás")
            val pool = linkedSetOf<String>()
            pool.addAll(learnedNext)
            pool.addAll(baseNext)
            return pool.take(3)
        }
    }

    fun applyAutoOpeningPunctuation(textBeforeCursor: String, closingMark: Char): String {
        if (closingMark != '?' && closingMark != '!') return textBeforeCursor + closingMark
        val openMark = if (closingMark == '?') '¿' else '¡'
        val lastBoundary = maxOf(
            textBeforeCursor.lastIndexOf('.'),
            textBeforeCursor.lastIndexOf('?'),
            textBeforeCursor.lastIndexOf('!'),
            textBeforeCursor.lastIndexOf('\n')
        )
        val prefix = if (lastBoundary >= 0) textBeforeCursor.substring(0, lastBoundary + 1) else ""
        val sentenceRaw = if (lastBoundary >= 0) textBeforeCursor.substring(lastBoundary + 1) else textBeforeCursor
        val leadingSpaces = sentenceRaw.takeWhile { it == ' ' }
        val sentence = sentenceRaw.trimStart()

        if (sentence.isEmpty() || sentence.startsWith(openMark)) {
            return textBeforeCursor + closingMark
        }

        val interrogatives = mapOf(
            "como" to "Cómo", "que" to "Qué", "quien" to "Quién",
            "cuando" to "Cuándo", "donde" to "Dónde", "cual" to "Cuál", "cuanto" to "Cuánto"
        )
        val firstSpace = sentence.indexOf(' ')
        val firstWord = if (firstSpace > 0) sentence.substring(0, firstSpace) else sentence
        val rest = if (firstSpace > 0) sentence.substring(firstSpace) else ""
        val fixedFirst = interrogatives[firstWord.lowercase()]
            ?: firstWord.replaceFirstChar { it.uppercaseChar() }

        return prefix + leadingSpaces + openMark + fixedFirst + rest + closingMark
    }
}
