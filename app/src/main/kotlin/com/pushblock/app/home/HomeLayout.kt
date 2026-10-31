package com.pushblock.app.home

/** Anneau d'une page de l'Accueil. */
enum class HomeRing { DAILY, WEEKLY }

/** Tuiles disponibles. L'ordre de l'enum est celui du catalogue (écran « Modifier l'accueil »). */
enum class HomeTileId { SCREEN_TODAY, BLOCKED_APP, JOKERS, AVERAGE_SCREEN, CHALLENGES_TODAY, WEEK_PUSHUPS, STREAK, BEST_STREAK }

/** Type de page : un anneau + 3 tuiles empilées, ou une grille de 6 tuiles (2 colonnes × 3 lignes) sans anneau. */
enum class PageType(val slots: Int) { RING_TILES(3), GRID(6) }

/**
 * Une page. [tiles] a toujours exactement [PageType.slots] emplacements ; null = emplacement vide (tuile retirée sans
 * remplacement). [ring] : null = anneau retiré (page RING_TILES) ; toujours null sur une GRID.
 */
data class HomePage(val type: PageType, val ring: HomeRing?, val tiles: List<HomeTileId?>) {
    companion object {
        fun ringPage(ring: HomeRing?, vararg tiles: HomeTileId?) = HomePage(PageType.RING_TILES, ring, tiles.toList()).padded()
        fun grid(vararg tiles: HomeTileId?) = HomePage(PageType.GRID, null, tiles.toList()).padded()
        fun empty(type: PageType, ring: HomeRing? = null) =
            HomePage(type, ring, List(type.slots) { null }).padded()
    }

    /** Page sans anneau ni tuile : la seule qu'on peut supprimer depuis l'écran d'édition. */
    val isBlank: Boolean get() = ring == null && tiles.all { it == null }

    /** Complète avec des emplacements vides ou tronque à la taille du type. */
    internal fun padded(): HomePage =
        HomePage(type, if (type == PageType.GRID) null else ring, (tiles + List(type.slots) { null }).take(type.slots))
}

/**
 * Pages de l'Accueil, dans l'ordre d'affichage. Logique pure : toute modification renvoie une disposition valide
 * (1..[MAX_PAGES] pages, emplacements fixes par type de page, une tuile n'apparaît qu'une fois sur tout l'Accueil).
 */
data class HomeLayout(val pages: List<HomePage>) {
    /** Tuiles déjà placées, toutes pages confondues. */
    val used: Set<HomeTileId> get() = pages.flatMap { it.tiles }.filterNotNull().toSet()

    /** Tuiles du catalogue qu'on peut encore placer. */
    val available: List<HomeTileId> get() = HomeTileId.entries.filter { it !in used }

    /** Anneaux déjà placés, et ceux qu'on peut encore placer. */
    val usedRings: Set<HomeRing> get() = pages.mapNotNull { it.ring }.toSet()
    val availableRings: List<HomeRing> get() = HomeRing.entries.filter { it !in usedRings }

    val canAddPage: Boolean get() = pages.size < MAX_PAGES
    val canRemovePage: Boolean get() = pages.size > MIN_PAGES

    private fun withPage(page: Int, new: HomePage): HomeLayout =
        HomeLayout(pages.toMutableList().also { it[page] = new.padded() })

    /** Place [tile] dans l'emplacement [slot] (remplace son occupant). Ignoré si la tuile est ailleurs ou l'emplacement inconnu. */
    fun setTile(page: Int, slot: Int, tile: HomeTileId): HomeLayout {
        val p = pages.getOrNull(page) ?: return this
        if (slot !in p.tiles.indices) return this
        if (tile in used && p.tiles[slot] != tile) return this
        return withPage(page, p.copy(tiles = p.tiles.toMutableList().also { it[slot] = tile }))
    }

    /** Place [tile] dans le premier emplacement vide de la page [page] (ignoré si pleine ou si la tuile est déjà placée). */
    fun addTile(page: Int, tile: HomeTileId): HomeLayout {
        val slot = pages.getOrNull(page)?.tiles?.indexOf(null) ?: return this
        return if (slot < 0) this else setTile(page, slot, tile)
    }

    /** Vide l'emplacement [slot] : il reste en place, sans tuile. */
    fun clearTile(page: Int, slot: Int): HomeLayout {
        val p = pages.getOrNull(page) ?: return this
        if (slot !in p.tiles.indices) return this
        return withPage(page, p.copy(tiles = p.tiles.toMutableList().also { it[slot] = null }))
    }

    /** Échange deux emplacements d'une même page (l'un des deux peut être vide). */
    fun swapTiles(page: Int, a: Int, b: Int): HomeLayout {
        val p = pages.getOrNull(page) ?: return this
        if (a !in p.tiles.indices || b !in p.tiles.indices) return this
        val list = p.tiles.toMutableList()
        list[a] = p.tiles[b]; list[b] = p.tiles[a]
        return withPage(page, p.copy(tiles = list))
    }

    /**
     * Change l'anneau d'une page RING_TILES ; null le retire (emplacement vide). Sans effet sur une GRID, ni si l'anneau est
     * déjà placé sur une autre page.
     */
    fun setRing(page: Int, ring: HomeRing?): HomeLayout {
        val p = pages.getOrNull(page) ?: return this
        if (p.type == PageType.GRID) return this
        if (ring != null && ring in usedRings && p.ring != ring) return this
        return withPage(page, p.copy(ring = ring))
    }

    /** Place [ring] sur la page [page] si elle a un emplacement d'anneau libre (RING_TILES sans anneau) et si l'anneau est libre. */
    fun addRing(page: Int, ring: HomeRing): HomeLayout =
        if (pages.getOrNull(page)?.ring != null) this else setRing(page, ring)

    /** Ajoute une page vide en fin de carrousel (sans anneau : les anneaux se placent depuis le catalogue). */
    fun addPage(type: PageType): HomeLayout =
        if (!canAddPage) this else HomeLayout(pages + HomePage.empty(type, null))

    fun removePage(page: Int): HomeLayout =
        if (!canRemovePage || page !in pages.indices) this else HomeLayout(pages.filterIndexed { i, _ -> i != page })

    fun movePage(from: Int, to: Int): HomeLayout {
        if (from !in pages.indices || to !in pages.indices) return this
        return HomeLayout(pages.toMutableList().also { it.add(to, it.removeAt(from)) })
    }

    /** Taille des emplacements, doublons retirés (la première occurrence gagne), au plus [MAX_PAGES] pages, au moins une. */
    fun normalized(): HomeLayout {
        val seen = mutableSetOf<HomeTileId>()
        val seenRings = mutableSetOf<HomeRing>()
        val cleaned = pages.take(MAX_PAGES).map { p ->
            val padded = p.padded()
            padded.copy(
                ring = padded.ring?.takeIf { seenRings.add(it) },
                tiles = padded.tiles.map { t -> if (t != null && seen.add(t)) t else null },
            )
        }
        return if (cleaned.isEmpty()) DEFAULT else HomeLayout(cleaned)
    }

    /**
     * Format de stockage : pages séparées par « ; », « TYPE:ANNEAU:EMPLACEMENTS », vide = « _ »
     * (ex. « RING_TILES:DAILY:SCREEN_TODAY,_,JOKERS;GRID:_:STREAK,_,_,_,_,_ »).
     */
    fun encode(): String = pages.joinToString(";") { p ->
        p.type.name + ":" + (p.ring?.name ?: EMPTY) + ":" + p.tiles.joinToString(",") { it?.name ?: EMPTY }
    }

    companion object {
        const val MIN_PAGES = 1
        const val MAX_PAGES = 4
        private const val EMPTY = "_"
        private const val RETIRED_LEVEL_TILE = "LEVEL"

        /** Disposition d'origine : les deux pages de l'Accueil d'avant la personnalisation. */
        val DEFAULT = HomeLayout(
            listOf(
                HomePage.ringPage(HomeRing.DAILY, HomeTileId.SCREEN_TODAY, HomeTileId.BLOCKED_APP, HomeTileId.JOKERS),
                HomePage.ringPage(HomeRing.WEEKLY, HomeTileId.WEEK_PUSHUPS, HomeTileId.AVERAGE_SCREEN, HomeTileId.CHALLENGES_TODAY),
            ),
        )

        /**
         * Relit un stockage. Une page de type inconnu est ignorée ; une tuile ou un anneau inconnus (retirés d'une version à
         * l'autre) deviennent des emplacements vides ; un texte vide ou sans aucune page lisible redonne [DEFAULT].
         */
        fun decode(raw: String?): HomeLayout {
            if (raw.isNullOrBlank()) return DEFAULT
            val pages = raw.split(';').mapNotNull { part ->
                val f = part.split(':')
                if (f.size != 3) return@mapNotNull null
                val type = PageType.entries.firstOrNull { it.name == f[0] } ?: return@mapNotNull null
                val ring = HomeRing.entries.firstOrNull { it.name == f[1] }
                // Tuile « Niveau » retirée (le niveau vit dans le badge de la rangée du haut) : les suivantes remontent, sans trou.
                val tiles = f[2].split(',').filter { it != RETIRED_LEVEL_TILE }.map { n -> HomeTileId.entries.firstOrNull { it.name == n } }
                HomePage(type, ring, tiles).padded()
            }
            return HomeLayout(pages).normalized()
        }
    }
}
