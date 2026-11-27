package com.example.data.model

data class CatalogChapter(
    val chapterNumber: Int,
    val title: String,
    val content: String,
    val durationSeconds: Long
)

data class CatalogBook(
    val catalogId: String,
    val title: String,
    val author: String,
    val category: String,
    val tags: List<String> = emptyList(),
    val synopsis: String,
    val coverKey: String,
    val language: String,
    val chapters: List<CatalogChapter>
) {
    val totalDurationSeconds: Long get() = chapters.sumOf { it.durationSeconds }

    fun matches(query: String, selectedCategory: String? = null): Boolean =
        BookSearchHelper.matchesBook(
            title = title,
            author = author,
            synopsis = synopsis,
            category = category,
            tags = tags,
            query = query,
            selectedCategory = selectedCategory
        )
}

object PublicDomainCatalog {
    val books: List<CatalogBook> = listOf(
        CatalogBook(
            catalogId = "platero_y_yo",
            title = "Platero y yo",
            author = "Juan Ramón Jiménez",
            category = "Prosa poética",
            tags = listOf("clásico", "andalucía", "poesía"),
            synopsis = "Elegía andaluza que narra la tierna amistad entre un poeta y su inseparable borrico Platero por los caminos de Moguer.",
            coverKey = "classic",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "I. Platero",
                    durationSeconds = 95,
                    content = """
                        Platero es pequeño, peludo, suave; tan blando por fuera, que se diría todo de algodón, que no lleva huesos. Sólo los espejos de azabache de sus ojos son duros cual dos escarabajos de cristal negro.

                        Lo dejo suelto y se va al prado, y acaricia tibiamente con su hocico, rozándolas apenas, las florecillas rosas, celestes y gualdas. Lo llamo dulcemente: ¿Platero?, y viene a mí con un trotecillo alegre que parece que se ríe, en no sé qué cascabeleo ideal.

                        Come cuanto le doy. Le gustan las naranjas mandarinas, las uvas moscateles, todas de ámbar; los higos morados, con su cristalina gotita de miel. Es tierno y mimoso igual que un niño, que una niña; pero fuerte y seco por dentro, como de piedra.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 2,
                    title = "II. Mariposas blancas",
                    durationSeconds = 85,
                    content = """
                        La noche cae, brumosa ya y morada. Vagas claridades malvas y verdes perduran tras la torre de la iglesia. El camino sube, lleno de sombras, de campanillas, de fragancia de hierba, de canciones, de cansancio y de anhelo.

                        De pronto, un hombre oscuro, con una gorra y un pincho, roja un instante la cara fea por la luz del cigarro, baja a nosotros de una casucha miserable, perdida entre los sacos de carbón. Platero se amedrenta.

                        Le digo al hombre, mientras paso: Nada, que llevo mariposas blancas. Y Platero vuelve a trotar sereno bajo la brisa templada de la tarde, escuchando el murmullo lejano del campo dormido.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 3,
                    title = "III. El eclipse",
                    durationSeconds = 90,
                    content = """
                        Nos echamos todos la mano al bolsillo, como si alguien hubiera dado una voz de alerta. El sol iba perdiendo su fuerza sobre los tejados blancos del pueblo, y una sombra dorada y extraña cubría los naranjos del patio.

                        Las gallinas se fueron recogiendo una a una en su corral, asustadas por aquel anochecer repentino en mitad de la mañana. Los gorriones callaron entre las ramas del pino grande.

                        Platero, quieto junto a la cancela, miraba hacia el cielo azul oscurecido con sus grandes ojos atentos, esperando el regreso luminoso de la tarde.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "cuentos_de_la_selva",
            title = "Cuentos de la selva",
            author = "Horacio Quiroga",
            category = "Aventuras y naturaleza",
            tags = listOf("selva", "animales", "aventura"),
            synopsis = "Relatos vibrantes ambientados en la selva misionera, donde animales valientes aprenden sobre la solidaridad y el ingenio.",
            coverKey = "nature",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "La tortuga gigante",
                    durationSeconds = 115,
                    content = """
                        Había una vez un hombre que vivía en Buenos Aires y estaba muy contento porque era un hombre sano y trabajador. Pero un día se enfermó, y los médicos le dijeron que solamente yéndose al campo podría curarse.

                        Un amigo suyo le ofreció su chacra en el monte, cerca de la selva. Allí el hombre vivía solo, cazando en el bosque y respirando aire puro, hasta que una mañana encontró a una enorme tortuga herida a la orilla de una laguna.

                        Con paciencia y cuidado, el hombre le vendó las heridas y la alimentó durante días. Tiempo después, cuando el hombre cayó muy enfermo sin fuerzas para caminar, aquella misma tortuga lo cargó sobre su caparazón a través de selvas y ríos hasta llevarlo de vuelta a la ciudad para salvarle la vida.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 2,
                    title = "Las medias de los flamencos",
                    durationSeconds = 110,
                    content = """
                        Cierta vez las víboras dieron un gran baile. Invitaron a las ranas y a los sapos, a los flamencos, y a los yacarés y a los pescados. Todos fueron adornados con sus mejores colores junto a la orilla del gran río.

                        Sólo los flamencos estaban tristes porque, como tienen muy poca inteligencia, no habían sabido cómo adornarse. Envidiaban el traje de todos, y sobre todo las polleras de gasa de las víboras de coral.

                        Entonces decidieron buscar medias coloradas, blancas y negras en las tiendas del pueblo, sin imaginar que aquella aventura por lucir elegantes les enseñaría por qué hasta hoy viven con las patas sumergidas en el agua fresca.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "don_quijote_seleccion",
            title = "Don Quijote de la Mancha (Selección)",
            author = "Miguel de Cervantes",
            category = "Clásico universal",
            tags = listOf("clásico", "novela", "aventura"),
            synopsis = "Episodios inmortales del ingenioso hidalgo Alonso Quijano y su fiel escudero Sancho Panza por los campos de La Mancha.",
            coverKey = "classic",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "Capítulo I. De la condición y ejercicio del famoso hidalgo",
                    durationSeconds = 120,
                    content = """
                        En un lugar de la Mancha, de cuyo nombre no quiero acordarme, no ha mucho tiempo que vivía un hidalgo de los de lanza en astillero, adarga antigua, rocín flaco y galgo corredor.

                        Frisaba la edad de nuestro hidalgo con los cincuenta años; era de complexión recia, seco de carnes, enjuto de rostro, gran madrugador y amigo de la caza.

                        Es, pues, de saber que este sobredicho hidalgo, los ratos que estaba ocioso, que eran los más del año, se daba a leer libros de caballerías con tanta afición y gusto, que olvidó casi de todo punto el ejercicio de la caza, y aun la administración de su hacienda.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 2,
                    title = "Capítulo VIII. La aventura de los molinos de viento",
                    durationSeconds = 125,
                    content = """
                        En esto, descubrieron treinta o cuarenta molinos de viento que hay en aquel campo, y así como don Quijote los vio, dijo a su escudero: La ventura va guiando nuestras cosas mejor de lo que acertáramos a desear; porque ves allí, amigo Sancho Panza, donde se descubren treinta o pocos más desaforados gigantes.

                        ¿Qué gigantes?, dijo Sancho Panza. Aquellos que allí ves, respondió su amo, de los brazos largos, que los suelen tener algunos de casi dos leguas.

                        Mire vuestra merced, respondió Sancho, que aquellos que allí se parecen no son gigantes, sino molinos de viento, y lo que en ellos parecen brazos son las aspas, que, volteadas del viento, hacen andar la piedra del molino.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "rimas_y_leyendas",
            title = "Rimas y Leyendas",
            author = "Gustavo Adolfo Bécquer",
            category = "Poesía y misterio",
            tags = listOf("poesía", "misterio", "romanticismo"),
            synopsis = "Selección sonora de las rimas más íntimas y relatos románticos cargados de música, luna y nostalgia.",
            coverKey = "poetry",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "Rima IV y Rima XXI",
                    durationSeconds = 85,
                    content = """
                        No digáis que agotado su tesoro, de asuntos falta, enmudeció la lira. Podrá no haber poetas; pero siempre habrá poesía.

                        Mientras las ondas de la luz al beso palpiten encendidas; mientras el sol las desgarradas nubes de fuego y oro vista; mientras el aire en su regazo lleve perfumes y armonías; mientras haya en el mundo primavera, habrá poesía.

                        ¿Qué es poesía?, dices mientras clavas en mi pupila tu pupila azul. ¿Qué es poesía? ¿Y tú me lo preguntas? Poesía eres tú.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 2,
                    title = "El rayo de luna",
                    durationSeconds = 105,
                    content = """
                        Manrique amaba la soledad, y la amaba de tal modo, que algunas veces hubiera deseado no tener sombra, porque su sombra no le siguiese a todas partes.

                        Una noche serena de verano, paseando entre las ruinas silenciosas de un antiguo claustro junto al río Duero, creyó divisar entre las arcadas una figura blanca que se deslizaba suavemente bajo el claror de la luna.

                        Corrió tras aquella visión luminosa por senderos cubiertos de hiedra y puentes de piedra, descubriendo al amanecer que la belleza perseguida no era sino un fugaz rayo de luna quebrándose entre los álamos del viento.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "fabulas_de_esopo",
            title = "Fábulas de Esopo",
            author = "Esopo",
            category = "Sabiduría clásica",
            tags = listOf("fábulas", "moraleja", "infantil"),
            synopsis = "Breves relatos narrados con moralejas atemporales ideales para escuchar en cualquier momento del día.",
            coverKey = "nature",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "La liebre y la tortuga",
                    durationSeconds = 75,
                    content = """
                        En el mundo de los animales vivía una liebre muy orgullosa y vanidosa, que no cesaba de pregonar que ella era el animal más veloz del bosque, y que se pasaba el día burlándose de la lentitud de la tortuga.

                        Un día, la tortuga, cansada de las burlas, le propuso hacer una carrera a través del sendero del valle. La liebre aceptó riendo, segura de que ganaría sin esfuerzo.

                        Cuando comenzó la carrera, la liebre tomó gran ventaja y se echó a dormir bajo la sombra de un roble. Mientras descansaba confiada, la tortuga avanzó paso a paso sin detenerse jamás, cruzando la meta entre los aplausos de todo el bosque.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 2,
                    title = "El león y el ratón",
                    durationSeconds = 75,
                    content = """
                        Dormía tranquilamente un león cuando un pequeño ratón comenzó a juguetear sobre su melena. Despertó el león furioso y atrapó al ratoncillo entre sus garras.

                        Por favor, rey de la selva, perdóname la vida, suplicó el ratón. Tal vez algún día yo pueda devolverte el favor. El león sonrió ante aquella promesa y lo dejó marchar libre.

                        Días más tarde, el león cayó en la red de unos cazadores. Al escuchar sus rugidos, el ratón acudió veloz y royó las cuerdas gruesas con sus pequeños dientes hasta liberar al gigante, demostrando que ningún acto de bondad es jamás demasiado pequeño.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "veinte_mil_leguas",
            title = "Veinte mil leguas de viaje submarino",
            author = "Julio Verne",
            category = "Ciencia ficción y aventura",
            tags = listOf("aventura", "submarino", "ciencia ficción"),
            synopsis = "La fascinante expedición del profesor Aronnax y el enigmático capitán Nemo a bordo del Nautilus por los océanos del mundo.",
            coverKey = "nature",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "Un escollo fugaz",
                    durationSeconds = 110,
                    content = """
                        El año de 1866 estuvo marcado por un acontecimiento extraño, por un fenómeno inexplicable e inexplicado que nadie habrá olvidado. Desde hacía algún tiempo, varios navíos habían encontrado en alta mar una masa alargada, fusiforme, a veces fosforescente y mucho más grande y rápida que una ballena.

                        En las grandes ciudades de Europa y América se discutía con ardor sobre aquel misterioso habitante de las aguas. Los hombres de ciencia debatían si se trataba de un monstruo desconocido de las profundidades o de una prodigiosa máquina submarina.

                        Así comenzó la gran travesía marítima que conduciría al profesor Pedro Aronnax, al fiel Consejo y al arponero Ned Land hacia el encuentro con el capitán Nemo y su asombroso Nautilus.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 2,
                    title = "Un paseo por el fondo del mar",
                    durationSeconds = 100,
                    content = """
                        Las puertas del salón submarino se abrieron lentamente ante un paisaje silencioso iluminado por lámparas eléctricas de suave resplandor. Peces multicolores cruzaban detrás de los gruesos cristales mientras bosques de coral brillaban sobre la arena blanca.

                        A diez metros bajo la superficie, la luz del sol descendía en haces serenos y dorados, transformando cada roca y cada alga en una galería viviente que ningún ojo humano había contemplado antes con tanta nitidez.

                        El capitán Nemo señaló el horizonte azul profundo y dijo con voz serena: El mar es todo en la naturaleza; allí reinan el silencio, la libertad y una paz inmensa lejos del ruido de la tierra.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "narraciones_poe",
            title = "Cuentos de misterio y suspenso",
            author = "Edgar Allan Poe",
            category = "Misterio y suspenso",
            tags = listOf("misterio", "suspenso", "clásico"),
            synopsis = "Relatos inolvidables del maestro del suspenso psicológico, escritos con ritmo envolvente para escuchar en voz alta.",
            coverKey = "poetry",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "La carta robada",
                    durationSeconds = 105,
                    content = """
                        En París, durante una apacible noche de otoño, descansaba yo junto a mi amigo Augusto Dupin en su pequeña biblioteca, escuchando cómo la brisa recorría las calles silenciosas.

                        De pronto llegó el prefecto de policía con un enigma que desafiaba toda lógica: un documento valioso había sido escondido en una estancia registrada milímetro a milímetro con microscopios y sondas, sin que nadie lograra hallarlo.

                        Dupin sonrió serenamente y explicó que aquello que resulta demasiado evidente suele escapar a la vista de quienes buscan en los rincones más complicados, revelando dónde se ocultaba el secreto a plena luz.
                    """.trimIndent()
                ),
                CatalogChapter(
                    chapterNumber = 2,
                    title = "El retrato oval",
                    durationSeconds = 95,
                    content = """
                        El antiguo castillo en el que había buscado refugio aquella noche guardaba paredes cubiertas de tapices y marcos dorados que brillaban con la luz tenue del candelabro.

                        Sobre una repisa olvidada descubrí el pequeño retrato de una joven de mirada tan viva y natural que parecía respirar entre las sombras de la habitación.

                        Al leer el antiguo volumen de historias junto a la almohada, comprendí que el pintor había dedicado cada atardecer a capturar la luz de aquellos ojos, entregando su arte entero en cada pincelada silenciosa.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "alicia_maravillas",
            title = "Alicia en el país de las maravillas",
            author = "Lewis Carroll",
            category = "Infantil y fantasía",
            tags = listOf("infantil", "fantasía", "aventura"),
            synopsis = "El clásico viaje de Alicia tras el Conejo Blanco por un mundo lleno de acertijos, jardines y personajes inolvidables.",
            coverKey = "classic",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "En la madriguera del Conejo",
                    durationSeconds = 100,
                    content = """
                        Alicia empezaba a cansarse de estar sentada con su hermana a la orilla del río sin tener nada que hacer. Una o dos veces se había asomado al libro que leía su hermana, pero no tenía dibujos ni diálogos.

                        De repente, pasó corriendo cerca de ella un Conejo Blanco con ojos rosados, que sacó un reloj del bolsillo de su chaleco y murmuró preocupado que llegaba muy tarde.

                        Movida por la curiosidad, Alicia corrió tras él por el prado y descendió suavemente por una madriguera llena de estantes, mapas y frascos asombrosos que abrían la puerta a un mundo extraordinario.
                    """.trimIndent()
                )
            )
        ),
        CatalogBook(
            catalogId = "meditaciones_marco_aurelio",
            title = "Meditaciones (Selección)",
            author = "Marco Aurelio",
            category = "Filosofía y bienestar",
            tags = listOf("filosofía", "calma", "sabiduría"),
            synopsis = "Reflexiones serenas del emperador filósofo sobre la tranquilidad interior, la gratitud y la claridad mental.",
            coverKey = "classic",
            language = "es",
            chapters = listOf(
                CatalogChapter(
                    chapterNumber = 1,
                    title = "Sobre la serenidad de cada mañana",
                    durationSeconds = 90,
                    content = """
                        Al despuntar el alba, recuerda qué precioso privilegio es estar vivo, respirar, pensar, disfrutar y amar con un espíritu sereno y agradecido.

                        Tienes poder sobre tu propia mente, no sobre los acontecimientos externos. Comprende esto con calma, y hallarás en tu interior una fortaleza tranquila e inquebrantable.

                        La felicidad de la vida depende de la calidad de nuestros pensamientos. Camina hoy sin prisa excesiva, trata a cada persona con amabilidad y haz cada tarea como si fuera la única.
                    """.trimIndent()
                )
            )
        )
    )

    val starterCatalogIds: List<String> = listOf("platero_y_yo", "cuentos_de_la_selva")
}
