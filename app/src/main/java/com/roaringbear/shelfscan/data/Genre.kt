package com.roaringbear.shelfscan.data

/**
 * The genres the shelf groups by.
 *
 * Catalogue APIs are hopelessly inconsistent here: Google Books returns
 * "Fiction / Mystery & Detective / General", Open Library returns
 * "Detective and mystery stories" and "Mystery fiction", and a hand-added book
 * has nothing at all. Everything is normalised into this fixed set so the
 * library can sort reliably and the grouping stays stable between scans.
 */
enum class Genre(val label: String) {
    CHILDREN("Children & Young Adult"),
    COMICS("Comics & Graphic Novels"),
    MYSTERY("Mystery & Crime"),
    SCIFI_FANTASY("Science Fiction & Fantasy"),
    HORROR("Horror"),
    ROMANCE("Romance"),
    HISTORICAL_FICTION("Historical Fiction"),
    POETRY("Poetry"),
    DRAMA("Drama & Plays"),
    BIOGRAPHY("Biography & Memoir"),
    PHILOSOPHY("Philosophy"),
    RELIGION("Religion & Spirituality"),
    SOCIAL_SCIENCE("Society & Politics"),
    SCIENCE("Science & Nature"),
    TECHNOLOGY("Technology & Computing"),
    BUSINESS("Business & Economics"),
    SELF_HELP("Self-Help"),
    HEALTH("Health & Wellness"),
    COOKING("Food & Cooking"),
    TRAVEL("Travel & Places"),
    ART("Art & Music"),
    REFERENCE("Reference & Education"),
    HISTORY("History"),
    CLASSICS("Classics"),
    FICTION("Fiction"),
    UNCATEGORISED("Uncategorised");

    companion object {
        /** Stored value for a book whose catalogue record had no useful subject. */
        val FALLBACK: Genre = UNCATEGORISED
    }
}

/**
 * Normalises catalogue subject strings into a [Genre].
 *
 * Keywords are checked in the order of [RULES], so a specific genre always wins
 * over a generic one: "Fiction / Mystery & Detective" becomes [Genre.MYSTERY],
 * not [Genre.FICTION], and "Juvenile fiction" becomes [Genre.CHILDREN].
 */
object GenreClassifier {

    private data class Rule(val genre: Genre, val keywords: List<Regex>)

    private fun rule(genre: Genre, vararg keywords: String): Rule =
        Rule(genre, keywords.map { keyword ->
            Regex("\\b" + Regex.escape(keyword).replace("\\ ", "\\s+") + "\\b")
        })

    private val RULES: List<Rule> = listOf(
        rule(Genre.CHILDREN, "juvenile", "children", "children's", "young adult", "picture book", "fairy tale", "nursery rhymes"),
        rule(Genre.COMICS, "comic", "comics", "graphic novel", "graphic novels", "manga", "cartoon", "cartoons"),
        rule(Genre.MYSTERY, "mystery", "detective", "crime", "thriller", "suspense", "spy", "espionage", "police"),
        rule(Genre.SCIFI_FANTASY, "science fiction", "sci-fi", "fantasy", "space opera", "dystopia", "dystopian", "cyberpunk", "speculative fiction"),
        rule(Genre.HORROR, "horror", "ghost stories", "vampire", "vampires", "occult", "supernatural", "zombie", "zombies"),
        rule(Genre.ROMANCE, "romance", "love stories", "romantic"),
        rule(Genre.HISTORICAL_FICTION, "historical fiction", "historical novel", "historical novels"),
        rule(Genre.POETRY, "poetry", "poems", "poem", "verse"),
        rule(Genre.DRAMA, "drama", "plays", "play", "theatre", "theater", "tragedy", "comedy"),
        rule(Genre.BIOGRAPHY, "biography", "biographies", "autobiography", "autobiographies", "memoir", "memoirs", "diaries", "diary", "letters", "correspondence"),
        rule(Genre.PHILOSOPHY, "philosophy", "philosophical", "ethics", "metaphysics", "logic", "epistemology"),
        rule(Genre.RELIGION, "religion", "theology", "christianity", "bible", "biblical", "spirituality", "islam", "judaism", "buddhism", "mythology"),
        rule(Genre.SOCIAL_SCIENCE, "politics", "political", "government", "sociology", "social science", "economics", "law", "anthropology", "feminism"),
        rule(Genre.SCIENCE, "science", "physics", "chemistry", "biology", "astronomy", "mathematics", "math", "geology", "ecology", "nature", "natural history"),
        rule(Genre.TECHNOLOGY, "technology", "computers", "computer", "programming", "software", "engineering", "internet", "artificial intelligence"),
        rule(Genre.BUSINESS, "business", "management", "finance", "marketing", "investing", "entrepreneurship", "leadership"),
        rule(Genre.SELF_HELP, "self-help", "self help", "personal growth", "motivational", "success", "habits"),
        rule(Genre.HEALTH, "health", "fitness", "diet", "nutrition", "medicine", "medical", "psychology", "mental health"),
        rule(Genre.COOKING, "cooking", "cookery", "cookbook", "cookbooks", "recipes", "food", "baking"),
        rule(Genre.TRAVEL, "travel", "travels", "description and travel", "guidebooks", "geography", "voyages"),
        rule(Genre.ART, "art", "arts", "music", "painting", "photography", "architecture", "design", "sculpture"),
        rule(Genre.REFERENCE, "reference", "dictionaries", "dictionary", "encyclopedias", "encyclopedia", "handbooks", "education", "study aids", "language arts"),
        rule(Genre.HISTORY, "history", "historical", "world war", "civil war", "ancient", "medieval", "renaissance", "civilization"),
        rule(Genre.CLASSICS, "classics", "classic literature", "canon"),
        rule(Genre.FICTION, "fiction", "novel", "novels", "short stories", "literature", "literary")
    )

    private val CACHE = java.util.concurrent.ConcurrentHashMap<String, Genre>()

    /** Best-effort genre for one loose subject string. */
    fun classifySubject(subject: String): Genre = CACHE.getOrPut(subject) { classifyUncached(subject) }

    private fun classifyUncached(subject: String): Genre {
        val text = subject.lowercase()
        if (text.isBlank()) return Genre.UNCATEGORISED
        for (rule in RULES) {
            if (rule.keywords.any { it.containsMatchIn(text) }) return rule.genre
        }
        return Genre.UNCATEGORISED
    }

    /**
     * Picks the most specific genre from a catalogue subject list.
     *
     * Rule order is the priority, so the earliest matching rule wins regardless
     * of which subject mentioned it: a list of "Fiction", "Detective and
     * mystery stories" classifies as [Genre.MYSTERY].
     */
    fun classifyAll(subjects: List<String>): Genre {
        if (subjects.isEmpty()) return Genre.UNCATEGORISED
        val lowestPriority = subjects.map { classifySubject(it) }
            .filter { it != Genre.UNCATEGORISED }
        if (lowestPriority.isEmpty()) return Genre.UNCATEGORISED
        return lowestPriority.minByOrNull { RULES.indexOfFirst { rule -> rule.genre == it } }
            ?: Genre.UNCATEGORISED
    }

    /** Enum name for persistence, or null when nothing usable was found. */
    fun storageValue(subjects: List<String>): String? =
        classifyAll(subjects).takeIf { it != Genre.UNCATEGORISED }?.name

    /** Resolves a persisted genre name back to a label; tolerates stale values. */
    fun labelOf(stored: String?, subjects: List<String> = emptyList()): String {
        val genre = stored?.let { name -> Genre.entries.firstOrNull { it.name == name } }
            ?: classifyAll(subjects)
        return genre.label
    }

    /** The genre for a stored book, honouring older records with no genre field. */
    fun of(book: Book): Genre {
        val stored = book.genre?.let { name -> Genre.entries.firstOrNull { it.name == name } }
        if (stored != null && stored != Genre.UNCATEGORISED) return stored
        return classifyAll(book.subjects)
    }
}

/** One genre group in the library list. */
data class GenreSection(val genre: Genre, val books: List<Book>)

/**
 * Builds the sorted, genre-grouped library.
 *
 * Sections are alphabetical with [Genre.UNCATEGORISED] last, and books inside a
 * section are sorted by title so repeated scans do not reshuffle the shelf.
 */
object GenreShelves {

    fun build(books: List<Book>): List<GenreSection> {
        if (books.isEmpty()) return emptyList()
        val byGenre = books.groupBy { GenreClassifier.of(it) }
        val ordered = byGenre.entries.sortedWith(
            compareBy(
                { it.key == Genre.UNCATEGORISED },
                { it.key.label.lowercase() }
            )
        )
        return ordered.map { (genre, group) ->
            GenreSection(
                genre = genre,
                books = group.sortedWith(
                    compareBy<Book> { it.title.lowercase() }.thenBy { it.authorLine.lowercase() }
                )
            )
        }
    }
}
