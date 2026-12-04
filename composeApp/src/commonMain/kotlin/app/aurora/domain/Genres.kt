package app.aurora.domain

import app.aurora.domain.GenreFamily.*

/** Un género concreto ("Merengue") y la familia a la que pertenece ("Tropical"). */
data class Genre(val name: String, val family: GenreFamily)

/** Familias de géneros: lo que suena bien junto. Qué familias se pueden mezclar entre sí lo dice [GenreCatalog.compatible]. */
enum class GenreFamily(val label: String) {
    TROPICAL("Tropical"), URBAN("Urbano"), MEXICAN("Regional mexicano"), POPULAR("Música popular"), BOLERO("Boleros"),
    BALLAD("Baladas"), LATIN_POP("Pop latino"), LATIN_ROCK("Rock en español"), CHRISTIAN("Música cristiana"), POP("Pop"),
    ROCK("Rock"), ALTERNATIVE("Alternativo e indie"), PUNK("Punk"), METAL("Metal"), BLUES("Blues"), JAZZ("Jazz"),
    SOUL("Soul y R&B"), DISCO("Funk y disco"), HIP_HOP("Hip hop"), REGGAE("Reggae"), CARIBBEAN("Afro y caribeña"),
    DANCE("Electrónica"), BASS("Bass"), CHILL("Chill y ambient"), COUNTRY("Country"), FOLK("Folk"), LATIN_FOLK("Folclor latino"),
    TANGO("Tango"), FLAMENCO("Flamenco y rumba"), BRAZIL("Brasil"), CHANSON("Canción europea"), ASIAN_POP("Pop asiático"),
    CLASSICAL("Clásica"), SOUNDTRACK("Bandas sonoras"), WORLD("Músicas del mundo"), KIDS("Infantil"), HOLIDAY("Navidad"),
    SPOKEN("Voz hablada"),
}

/**
 * Base de géneros musicales: más de 400, agrupados en familias, y qué familias combinan en una misma lista.
 * Es fija y va dentro de la app (no necesita internet). Los nombres se comparan sin mayúsculas, tildes ni guiones.
 */
object GenreCatalog {
    /** Por familia: géneros separados por coma; tras "=", otros nombres del mismo género. */
    private val source: Map<GenreFamily, String> = mapOf(
        TROPICAL to """Tropical=música tropical=tropical music, Salsa=salsa music, Salsa romántica, Salsa dura=salsa brava, Salsa choke, Timba,
            Merengue, Merengue típico=perico ripiao, Merengue house=merenhouse, Bachata, Bachata urbana, Cumbia, Cumbia colombiana, Cumbia villera,
            Cumbia sonidera, Cumbia peruana=chicha, Cumbia andina, Cumbia santafesina, Tecnocumbia, Porro, Porro sabanero, Fandango costeño, Mapalé,
            Bullerengue, Gaita colombiana, Vallenato=vallenatos, Vallenato romántico, Paseo vallenato, Puya, Champeta=champeta criolla, Currulao,
            Chirimía, Son cubano=son, Son montuno, Guaracha cubana, Guaguancó, Rumba cubana, Mambo, Chachachá=cha cha cha=cha-cha, Danzón, Pachanga,
            Boogaloo, Descarga, Charanga, Bomba, Plena, Gaita zuliana, Música bailable, Orquesta tropical, Latin jazz=jazz latino, Changüí, Guajira, Conga, Punta""",
        URBAN to """Reggaetón=reguetón=regueton=urbano latino=urbano=latin urban=música urbana=urban latin, Reggaetón romántico, Perreo, Neoperreo, Dembow=dembow dominicano,
            Trap latino=latin trap, RKT, Cumbia 420, Guaracha electrónica=aleteo=zapateo, Reggaetón mexicano, Pop urbano=latin urban pop, Moombahton,
            Corridos tumbados=corrido tumbado=trap corrido, Reparto=cubatón, Turreo, Hip hop latino=latin hip hop=rap en español=latin rap""",
        MEXICAN to """Ranchera=rancheras=ranchero, Regional mexicano=música mexicana=regional mexican=traditional mexicano=mexican traditional=mexicana, Mariachi,
            Norteño=norteña=música norteña, Banda=banda sinaloense, Grupera=grupero=onda grupera, Corrido=corridos, Narcocorrido, Duranguense, Tejano=tex-mex, Sierreño,
            Huapango=son huasteco, Son jarocho, Tierra caliente, Conjunto norteño, Norteño-sax, Trova yucateca, Pasito duranguense, Quebradita, Technobanda, Son jalisciense""",
        POPULAR to """Música popular=popular colombiana=música popular colombiana, Despecho=música de despecho, Carrilera, Guasca, Cantina=música de cantina, Corrido prohibido=corridos prohibidos, Rocolera=música rocolera, Cebolla=música cebolla, Parranda=música parrandera""",
        BOLERO to """Bolero=boleros=baladas y boleros, Bolero ranchero, Bolero son, Filin=feeling, Trío romántico=tríos, Bolero moruno, Vals peruano=vals criollo, Música criolla=criolla, Pasillo=pasillo ecuatoriano""",
        BALLAD to """Balada=baladas=ballad=ballads, Balada romántica=latin ballad=balada en español=romántica=música romántica, Canción melódica=melódica, Power ballad, Love song=love songs, Slow jam, Easy listening=música ligera, Soft rock, Adult contemporary=adulto contemporáneo""",
        LATIN_POP to """Pop latino=latin pop=pop en español=spanish pop, Pop rock latino=latin pop rock, Pop tropical=tropipop, Pop mexicano=mexican pop, Pop colombiano, Pop argentino, Pop español, Cantautor latino=canción de autor=cantautor, Latin alternative=alternativo latino, Nueva ola""",
        LATIN_ROCK to """Rock en español=latin rock=rock latino=rock en tu idioma=spanish rock, Rock nacional=rock argentino, Rock mexicano, Rock chileno, Rock colombiano, Rock urbano, Ska latino, Punk en español, Rock andaluz, Guacarock, Chicano rock""",
        CHRISTIAN to """Música cristiana=christian=cristiana=cristiano=christian music=religiosa=religious, Gospel=góspel=christian gospel=christian & gospel, Adoración=worship=praise & worship=praise=alabanza=alabanza y adoración,
            Cristiana contemporánea=contemporary christian=ccm, Pop cristiano=christian pop, Rock cristiano=christian rock, Rap cristiano=christian hip hop=christian rap, Metal cristiano=christian metal,
            Música católica=católica=catholic, Himnos=hymns, Gospel contemporáneo=contemporary gospel, Southern gospel, Coros=coritos, Reggaetón cristiano, Salsa cristiana, Christian punk, Canto gregoriano litúrgico=litúrgica""",
        POP to """Pop=pop music=international pop=música pop, Pop rock=pop/rock, Dance pop=dance-pop, Electropop, Synth-pop=synthpop=technopop, Teen pop, Indie pop=indiepop, Dream pop, Art pop, Power pop, Europop, Bubblegum pop=bubblegum,
            Hyperpop, Baroque pop, Chamber pop, Sophisti-pop, Pop soul, Boy band, Girl group, Bedroom pop, Vocal=vocal pop, Top 40, Britpop, Jangle pop, Sunshine pop""",
        ROCK to """Rock=rock music=international rock, Rock clásico=classic rock, Rock and roll=rock & roll=rock n roll=rock 'n' roll, Hard rock, Rock progresivo=progressive rock=prog rock=prog, Rock psicodélico=psychedelic rock=psychedelic, Glam rock,
            Arena rock=aor, Southern rock, Blues rock, Folk rock, Country rock, Garage rock, Surf rock=surf, Rockabilly, Heartland rock, Roots rock, Jam band, Krautrock, Space rock, Stoner rock, Art rock, Symphonic rock, Acoustic rock, Instrumental rock, Beat=merseybeat, Yacht rock""",
        ALTERNATIVE to """Alternativo=alternative=rock alternativo=alternative rock=rock y alternativo=alt rock, Indie=indie rock, Grunge, Shoegaze, Post-rock, New wave, Post-punk, Gótico=gothic=gothic rock=darkwave, Emo, Math rock, Noise rock=noise, Slowcore, Lo-fi rock,
            College rock, Madchester, Industrial=industrial rock, Indietronica, Folktronica, Alternative dance, Dance-punk, Post-grunge, Experimental=avantgarde, Coldwave""",
        PUNK to """Punk=punk rock, Pop punk=pop-punk, Hardcore=hardcore punk, Post-hardcore, Ska punk, Skate punk, Oi!=oi, Crust punk, Street punk, Anarcho-punk, Folk punk, Celtic punk, Riot grrrl, Horror punk, Screamo, Melodic hardcore, Psychobilly""",
        METAL to """Metal=heavy metal, Thrash metal=thrash, Death metal, Black metal, Doom metal, Power metal, Progressive metal=metal progresivo, Nu metal=nu-metal, Metalcore, Deathcore, Grindcore, Speed metal, Symphonic metal=metal sinfónico, Gothic metal, Folk metal, Viking metal,
            Industrial metal, Groove metal, Sludge metal, Glam metal=hair metal, Alternative metal, Melodic death metal, Funk metal, Rap metal=rap rock, Djent, Neoclassical metal, Stoner metal, Post-metal""",
        BLUES to """Blues, Delta blues, Chicago blues, Electric blues, Country blues, Texas blues, Soul blues, Boogie-woogie, Jump blues, Piano blues, Harmonica blues, Acoustic blues, Swamp blues""",
        JAZZ to """Jazz, Swing, Big band, Bebop=be-bop, Hard bop, Cool jazz, Smooth jazz, Free jazz, Jazz fusion=fusion, Acid jazz, Vocal jazz=jazz vocal, Dixieland, Gypsy jazz=jazz manouche, Nu jazz, Ragtime, Soul jazz, Modal jazz, Contemporary jazz, Bossa jazz, Cabaret, Lounge, Jazz+funk=jazz-funk, Traditional pop, Crooner""",
        SOUL to """R&B=rnb=rhythm and blues=rhythm & blues=r and b, Soul=r&b/soul=soul music, Neo soul=neo-soul, R&B contemporáneo=contemporary r&b=alternative r&b, Motown, Southern soul, Quiet storm, New jack swing, Doo-wop, Blue-eyed soul, Northern soul, Psychedelic soul""",
        DISCO to """Disco=disco music, Funk=funky, Nu-disco, Italo disco=italo-disco, Boogie, P-funk, Synth-funk, Hi-NRG, Euro-disco, Electro-funk, Space disco, Post-disco, Post-funk""",
        HIP_HOP to """Hip hop=hip-hop=hiphop=hip-hop/rap, Rap, Trap, Gangsta rap=gangsta=g-funk, Boom bap, Old school hip hop, Conscious hip hop=rap conciente=rap consciente, Alternative hip hop, Drill, Cloud rap, Crunk, East coast hip hop, West coast hip hop, Southern hip hop=dirty south, Freestyle rap, Jazz rap, Grime, Phonk, Horrorcore, Emo rap, Pop rap, Hardcore hip hop, Mumble rap, Turntablism""",
        REGGAE to """Reggae=reggae music, Roots reggae, Dub, Ska, Rocksteady, Lovers rock, Reggae en español, Reggae fusion, Two-tone=2 tone, Ragga""",
        CARIBBEAN to """Dancehall, Afrobeats=afrobeat=afropop, Amapiano, Kizomba, Zouk, Soca, Calypso, Kompa=compas, Kuduro, Soukous, Highlife, Coupé-décalé, Semba, Gqom, Afro house=afrohouse, Afro-pop, Reggae-ton en plena=plena panameña, Funaná, Morna, Juju""",
        DANCE to """Electrónica=electronic=electronica=electro music, Dance=dance music, EDM=electronic dance music, House=house music, Deep house, Progressive house, Tech house, Electro house, Tropical house, Future house, Big room, Techno, Minimal techno=minimal, Trance, Psytrance=psychedelic trance=goa=goa trance, Progressive trance, Eurodance=euro-dance,
            Electro, Electroclash, Hardstyle, Hardcore techno=gabber, Acid house, Chicago house, Garage house, Club=club-house, Hands up, Synthwave=retrowave, Melodic techno, Rave, Electro swing, Latin house, Slap house, French house, Euro-techno, Makina, Happy hardcore, Tribal house=tribal, Hard dance, Acid""",
        BASS to """Drum and bass=drum & bass=dnb=drum'n'bass, Dubstep, Jungle, UK garage=2-step, Breakbeat=break beat=big beat, Future bass, Brostep, Liquid funk, Neurofunk, Trap EDM=edm trap, Bassline, Miami bass=bass, Wonky, Glitch hop, Riddim""",
        CHILL to """Ambient=ambient music, Chillout=chill-out=chill, Lo-fi=lofi=lo-fi hip hop=lofi hip hop, Downtempo, Trip hop=trip-hop, New age, Meditación=meditation=relajación=relaxation, Chillwave, Vaporwave, Chillhop, Drone, IDM=intelligent dance music, Dark ambient, Sonidos de la naturaleza=nature sounds, Illbient, Glitch, Space music, Balearic beat, Yoga""",
        COUNTRY to """Country=country music, Bluegrass, Americana, Honky tonk, Country pop, Outlaw country, Alt-country=alternative country, Western=country & western, Western swing, Nashville sound, Bro-country, Contemporary country, Cajun, Zydeco, Red dirt""",
        FOLK to """Folk=folk music, Singer-songwriter=singer/songwriter, Indie folk, Contemporary folk, Acústico=acoustic, Folk pop, Freak folk, Anti-folk, Traditional folk, Psychedelic folk, Chamber folk, Neofolk""",
        LATIN_FOLK to """Folclor=folclore=folklore=folklore latinoamericano=folclórica=música folclórica, Joropo=música llanera=llanera=llanero, Pasaje llanero, Nueva canción, Nueva trova=trova=trova cubana, Andina=música andina=andean, Huayno=huaino, Bambuco, Pasillo colombiano, Guabina, Torbellino, Carranga=música carranguera, Zamba, Chacarera,
            Chamamé, Milonga campera, Cueca, Tonada, Saya=caporales, Sanjuanito, Yaraví, Festejo, Landó, Música afroperuana, Marinera, Candombe, Guarania, Polca paraguaya, Payada, Murga, Punto cubano, Tambores, Canto de vaquería, Diablada, Morenada""",
        TANGO to """Tango, Milonga, Tango nuevo=nuevo tango, Electrotango, Vals porteño=tango vals, Tango canción""",
        FLAMENCO to """Flamenco, Rumba=rumba flamenca, Rumba catalana, Flamenco pop=flamenquito, Nuevo flamenco=new flamenco, Copla=copla española, Sevillanas, Bulerías, Pasodoble, Canción española, Gipsy=gypsy=gitana, Cante jondo""",
        BRAZIL to """Samba, Bossa nova, MPB=música popular brasileira, Jovem guarda, Sertanejo=sertanejo universitário, Pagode, Forró, Axé, Baile funk=funk carioca=funk brasileiro, Tropicália, Choro, Frevo, Brega, Piseiro, Lambada, Arrocha, Baião""",
        CHANSON to """Chanson=chanson française=french pop, Canción italiana=italian pop=música italiana=canzone italiana, Schlager, Fado, Variété=variété française, Yé-yé, Cantautore=cantautori, Canzone napoletana, Laïko, Turbo-folk, Nederpop""",
        ASIAN_POP to """K-pop=kpop=korean pop, J-pop=jpop=japanese pop, J-rock=jrock, C-pop=mandopop=cantopop, Anime=anison, City pop, T-pop, Vocaloid, Enka, K-hip hop, Visual kei, K-ballad, OPM=pinoy pop""",
        CLASSICAL to """Clásica=classical=música clásica=classical music, Barroco=baroque, Ópera=opera, Sinfonía=symphony=sinfónica, Música de cámara=chamber music, Romanticismo=romantic classical, Renacimiento=renaissance, Piano=piano solo, Canto gregoriano=gregorian chant=chant, Coral=choral=choir=chorus, Sonata,
            Minimalismo=minimalism, Contemporánea=contemporary classical=modern classical, Neoclásica=neoclassical, Guitarra clásica=classical guitar, Zarzuela, Opereta=operetta, Lied, Ballet, Música antigua=early music, Impresionismo=impressionism, Crossover clásico=classical crossover""",
        SOUNDTRACK to """Banda sonora=soundtrack=soundtracks=ost=bandas sonoras, Película=film score=score=film music=cine, Videojuegos=video game music=game=vgm, Musical=musicals=show tunes=broadway=musical theatre, Chiptune=8-bit, Instrumental, Series=tv soundtrack, Épica=epic music=trailer, Bollywood=filmi, Disney""",
        WORLD to """Música del mundo=world=world music=worldwide, Celta=celtic, Irlandesa=irish folk, Árabe=arabic=arabic pop, Raï, Klezmer, Balcánica=balkan=balkan brass, India clásica=indian classical=raga, Bhangra, Africana=african, Griega=greek, Turca=turkish, Hawaiana=hawaiian, Gnawa, Qawwali, Polka=polca, Ethnic=étnica, Native american, Flauta de pan, Desert blues""",
        KIDS to """Infantil=children's music=childrens music=children=kids=música infantil, Canciones de cuna=lullaby=lullabies, Rondas infantiles, Educativa=educational""",
        HOLIDAY to """Navidad=christmas=navideña=música navideña=holiday=navidad y año nuevo, Villancico=villancicos=christmas carols, Aguinaldo=aguinaldos, Halloween""",
        SPOKEN to """Pódcast=podcast=podcasts, Audiolibro=audiobook=audiobooks, Spoken word=spoken=speech=voz, Comedia=comedy=humor=humour=stand-up, Poesía=poetry, Radioteatro=radio drama, Prédica=sermón=sermon, Entrevista=interview""",
    )

    /** Parejas de familias que suenan bien en la misma lista. Lo que no está aquí no se mezcla. */
    private val pairs: Set<Pair<GenreFamily, GenreFamily>> = listOf(
        URBAN to HIP_HOP, URBAN to CARIBBEAN, HIP_HOP to CARIBBEAN, REGGAE to CARIBBEAN,
        MEXICAN to POPULAR, MEXICAN to BOLERO, MEXICAN to BALLAD, POPULAR to BOLERO, POPULAR to BALLAD, BOLERO to BALLAD, BOLERO to TANGO,
        BALLAD to LATIN_POP, BALLAD to CHANSON, BALLAD to BRAZIL, LATIN_POP to LATIN_ROCK, LATIN_POP to POP, LATIN_ROCK to ROCK, LATIN_ROCK to ALTERNATIVE,
        POP to DISCO, POP to SOUL, POP to ASIAN_POP, POP to DANCE, POP to ALTERNATIVE, POP to ROCK, DISCO to SOUL, DISCO to DANCE,
        ROCK to ALTERNATIVE, ROCK to BLUES, ROCK to PUNK, ROCK to METAL, ALTERNATIVE to PUNK, PUNK to METAL,
        BLUES to JAZZ, BLUES to SOUL, JAZZ to SOUL, JAZZ to BRAZIL, SOUL to HIP_HOP, DANCE to BASS, COUNTRY to FOLK, COUNTRY to BLUES, FOLK to BLUES,
        LATIN_FOLK to FLAMENCO, LATIN_FOLK to TANGO, CLASSICAL to SOUNDTRACK, CLASSICAL to CHILL, SOUNDTRACK to CHILL, FOLK to WORLD,
    ).flatMap { (a, b) -> listOf(a to b, b to a) }.toSet()

    /** ¿Pueden sonar estas dos familias en la misma lista? */
    fun compatible(a: GenreFamily, b: GenreFamily) = a == b || (a to b) in pairs

    private fun norm(s: String) = s.folded().replace('-', ' ').replace('_', ' ').split(' ').filter { it.isNotEmpty() }.joinToString(" ")

    /** Todos los géneros, en el orden del catálogo. */
    val all: List<Genre>
    private val byName: Map<String, Genre>

    init {
        val list = ArrayList<Genre>()
        val names = HashMap<String, Genre>()
        for ((family, text) in source) for (entry in text.split(',')) {
            val aliases = entry.split('=').map { it.trim() }.filter { it.isNotEmpty() }
            val g = Genre(aliases.firstOrNull() ?: continue, family)
            list += g
            for (a in aliases) { val k = norm(a); if (k !in names) names[k] = g }
        }
        all = list
        byName = names
    }

    /** Dicen de dónde es o son tan amplias que no sirven solas: "Latin Music" vale para una ranchera y para un reggaetón. */
    private val latin = setOf("latin", "latin music", "latino", "latina", "musica latina", "latin america")
    private val broad = setOf("Pop", "Pop rock", "Rock", "Vocal", "Singer-songwriter", "Acústico").mapNotNull { byName[norm(it)] }.toSet()

    /** Etiqueta amplia: cede ante lo que se sepa del artista. */
    fun isBroad(g: Genre) = g in broad

    fun find(name: String): Genre? = byName[norm(name)]

    private fun pieces(text: String): List<String> =
        if (find(text) != null) listOf(text)
        else text.split(';', '/', ',', '\u0000', '|').flatMap { p -> if (find(p) != null) listOf(p) else p.split(" & ", " y ", " and ") }

    /** Géneros concretos de una etiqueta ("Christian & Gospel & Latin Music" → Música cristiana, Gospel). */
    fun specific(text: String?): List<Genre> = text?.let { pieces(it) }.orEmpty().mapNotNull(::find).filterNot(::isBroad)

    /** Lo mejor que se puede decir con una etiqueta amplia: "Pop & Latin Music" → Pop latino; "Latin Music" → nada. */
    fun general(text: String?): Genre? {
        val parts = text?.let { pieces(it) }.orEmpty()
        val found = parts.mapNotNull(::find).firstOrNull() ?: return null
        if (parts.none { norm(it) in latin }) return found
        return find(if (found.family == ROCK) "Rock en español" else "Pop latino")
    }

    /**
     * El género de un artista según sus etiquetas (nombre → votos): gana la familia con más votos y, dentro de ella,
     * la etiqueta más votada. Las amplias solo cuentan si no hay otra.
     */
    fun pick(tags: List<Pair<String, Int>>): Genre? {
        val known = tags.filter { it.second > 0 }.mapNotNull { (n, v) -> find(n)?.let { it to v } }
        val use = known.filterNot { isBroad(it.first) }.ifEmpty { known }
        // En empate gana lo más definido: casi todo artista latino lleva también "latin pop".
        val family = use.groupBy { it.first.family }.entries
            .maxWithOrNull(compareBy({ e -> e.value.sumOf { it.second } }, { e -> if (e.key == LATIN_POP) 0 else 1 }))?.value
        return family?.maxByOrNull { it.second }?.first
    }

    /** Género escrito como en ID3 antiguo: "(17)", "17" o "(17)Rock" → "Rock". */
    fun fromTag(raw: String?): String? {
        val t = raw?.trim().orEmpty()
        val rest = t.replace(Regex("""^(\(\d+\))+"""), "").trim()
        if (rest.isNotEmpty() && !rest.all(Char::isDigit)) return rest
        return Regex("""\d+""").find(t)?.value?.toIntOrNull()?.let { id3.getOrNull(it) }
    }

    /** Géneros numerados de ID3v1 (los 80 originales). */
    private val id3 = ("Blues,Classic Rock,Country,Dance,Disco,Funk,Grunge,Hip-Hop,Jazz,Metal,New Age,Oldies,Other,Pop,R&B,Rap,Reggae,Rock,Techno,Industrial," +
        "Alternative,Ska,Death Metal,Pranks,Soundtrack,Euro-Techno,Ambient,Trip-Hop,Vocal,Jazz+Funk,Fusion,Trance,Classical,Instrumental,Acid,House,Game,Sound Clip,Gospel,Noise," +
        "Alternative Rock,Bass,Soul,Punk,Space,Meditative,Instrumental Pop,Instrumental Rock,Ethnic,Gothic,Darkwave,Techno-Industrial,Electronic,Pop-Folk,Eurodance,Dream,Southern Rock,Comedy,Cult,Gangsta," +
        "Top 40,Christian Rap,Pop/Funk,Jungle,Native American,Cabaret,New Wave,Psychedelic,Rave,Showtunes,Trailer,Lo-Fi,Tribal,Acid Punk,Acid Jazz,Polka,Retro,Musical,Rock & Roll,Hard Rock").split(',')
}

/** [genres]: género de cada pista (por id) que se pudo averiguar. [unknownArtists]: de ellos aún no se sabe nada concreto. */
data class LibraryGenres(val genres: Map<String, Genre> = emptyMap(), val unknownArtists: List<String> = emptyList())

private val collaboration = Regex("""\s+(?:&|feat\.?|ft\.?|con|x|vs\.?)\s+|\s*[,;/]\s*""", RegexOption.IGNORE_CASE)

/** Nombres con los que buscar a un artista: tal cual ("Jesse & Joy") y, si es una colaboración, cada uno de ellos. */
fun artistNames(artist: String): List<String> = (listOf(artist) + artist.split(collaboration)).map { it.trim() }.filter { it.isNotEmpty() }.distinct()

/**
 * Averigua el género de cada canción. En orden: lo que corrigió el usuario ([edited]), la etiqueta del archivo si es
 * concreta, lo que dicen otras canciones del mismo artista (si son una parte clara: un bolero suelto no cuenta), lo que
 * se sabe del artista ([artistGenre]) y, por último, la etiqueta amplia.
 */
fun resolveGenres(tracks: List<Track>, edited: (String) -> Boolean = { false }, artistGenre: (String) -> Genre? = { null }): LibraryGenres {
    val songs = tracks.songs()
    val own = HashMap<String, Genre>()
    val votes = HashMap<String, HashMap<Genre, Int>>()
    val songsBy = HashMap<String, Int>()
    for (t in songs) {
        for (name in artistNames(t.artist)) songsBy.merge(name.folded(), 1, Int::plus)
        val g = GenreCatalog.specific(t.genre).firstOrNull()
        if (g != null) {
            own[t.id] = g
            if (t.artist != UNKNOWN_ARTIST) for (name in artistNames(t.artist)) votes.getOrPut(name.folded()) { HashMap() }.merge(g, 1, Int::plus)
        } else if (edited(t.id)) GenreCatalog.general(t.genre)?.let { own[t.id] = it }
    }
    // Primero la familia con más canciones; dentro de ella, el género más repetido.
    fun fromLibrary(name: String, minShare: Double): Genre? = votes[name.folded()]
        ?.takeIf { v -> v.values.sum() >= minShare * songsBy.getValue(name.folded()) }
        ?.let { v -> GenreCatalog.pick(v.map { it.key.name to it.value }) }

    val known = HashMap<String, Genre?>()
    val result = HashMap<String, Genre>()
    val unknown = LinkedHashSet<String>()
    for (t in songs) {
        val g = own[t.id] ?: if (t.artist == UNKNOWN_ARTIST) null else known.getOrPut(t.artist) {
            val names = artistNames(t.artist)
            names.firstNotNullOfOrNull { fromLibrary(it, .3) } ?: names.firstNotNullOfOrNull(artistGenre)
        }
        if (g == null && t.artist != UNKNOWN_ARTIST) unknown += t.artist
        // Sin nada mejor ("Latin Music" a secas), vale lo poco que digan otras canciones suyas.
        (g ?: GenreCatalog.general(t.genre) ?: artistNames(t.artist).firstNotNullOfOrNull { fromLibrary(it, .0) })?.let { result[t.id] = it }
    }
    return LibraryGenres(result, unknown.toList())
}

/**
 * Familias que pueden ir juntas en una lista que gira alrededor de [anchor]: todas combinan entre sí, no solo con ella.
 * Se añaden por orden de peso ([weight]).
 */
fun familiesAround(anchor: GenreFamily, weight: Map<GenreFamily, Double>): Set<GenreFamily> {
    val crew = linkedSetOf(anchor)
    for (f in weight.entries.sortedWith(compareByDescending<Map.Entry<GenreFamily, Double>> { it.value }.thenBy { it.key.ordinal }))
        if (crew.all { GenreCatalog.compatible(it, f.key) }) crew += f.key
    return crew
}
