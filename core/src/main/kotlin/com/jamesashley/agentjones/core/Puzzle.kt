package com.jamesashley.agentjones.core

/**
 * The puzzle of one job of the hack (chapter 6). Solving it sends the job's sub-agent to work; a slip adds trace. The
 * rules live here so tests can solve each one and autoplay can play the same moves the tests check.
 */
sealed interface Puzzle {
    /**
     * Nested rings round a core, each turned in [steps] notches. Ring i starts [start][i] notches off; the hidden line
     * reads when every ring is at 0. [geared]: turning ring i by one notch turns ring i+1 one notch back.
     */
    data class Rings(val start: List<Int>, val steps: Int = 12, val geared: Boolean = false) : Puzzle

    /**
     * Honeypots (owner, 17 Dec, in place of the Minesweeper doors): a row of doors at the edge of a network, each with
     * its traffic, [traffic][i] = people gone in to people come back out. A trap lets no one out ([traps]: out 0);
     * [bait] (the admin key, shown glowing) is the trap with the most traffic of all. A scout watches a door from
     * outside, safely, and shows its counts.
     * [scouts] > 0: the job is to scout that many doors. [wayIn] >= 0: the job is to open that door (the one people
     * come back out of); opening a trap springs it. The doors scouted in the job before keep their counts.
     */
    data class Lattice(
        val traffic: List<Pair<Int, Int>>, val traps: Set<Int>, val bait: Int,
        val scouts: Int = 0, val wayIn: Int = -1,
    ) : Puzzle {
        val size get() = traffic.size
    }

    /**
     * A route on the globe from [start] to [goal]: the player links place after place; a link not in [safe] crosses a
     * watched region (a slip). Linking [start] straight to [goal] is its own slip.
     */
    data class Route(val places: List<Place>, val safe: List<Pair<String, String>>, val start: String, val goal: String) : Puzzle {
        fun place(id: String) = places.first { it.id == id }
        fun isSafe(a: String, b: String) = safe.any { (p, q) -> (p == a && q == b) || (p == b && q == a) }
    }

    /**
     * The trace walks back along [relays] (ids, from the door's end) one leg every [legS] seconds, toward home. A decoy
     * thrown at the relay it is heading for, in the last [windowShare] of the leg, sends it after a false trail for
     * [holdS] seconds; [need] decoys lose it. A relay reached with no decoy is burned (a slip). Reaching home: caught.
     */
    data class Decoys(val relays: List<String>, val legS: Float = 4f, val windowShare: Float = 0.5f, val holdS: Float = 1.5f, val need: Int = 3) : Puzzle

    /**
     * The trace walks back along [relays] (ids, from the door's end) toward home, one leg every [legS] seconds, a
     * countdown on the light table (owner, 18 Dec, in place of [Decoys]). The table's SEND GHOSTS button sends three
     * false trails and ends it; a player who never finds the button has them sent for them with [lastS] seconds left,
     * so Jones's line about three ghosts holds either way. Nothing here can be lost. The ghosts leave from the relay the
     * trace is about to reach ([Play.heading]); [lastS] is over a leg, so that is always a relay and never home.
     */
    data class Ghosts(val relays: List<String>, val legS: Float = 7f, val lastS: Float = 8f) : Puzzle

    /**
     * Brute force on the back door's password (owner, 18 Dec: a TV spy film's cracker). Every letter of [word] spins;
     * one at a time, in a shuffled order ([seed]), a letter is found and holds for [holdS] seconds; tapping it locks it
     * in. Missed, it spins on and is found again after [findS]. Every letter locked: in.
     * Meanwhile the trace is back on the route (owner, 18 Dec): it walks home along [relays] in [traceS] seconds, on the
     * light table's countdown; with [lastS] left Jones forces the letters still spinning, so it cannot be lost.
     */
    data class Brute(val word: String, val findS: Float = 1.1f, val holdS: Float = 2.8f, val seed: Int = 7,
                     val relays: List<String> = emptyList(), val traceS: Float = 75f, val lastS: Float = 3f) : Puzzle {
        val legS: Float get() = traceS / (relays.size + 1)
        /** The order the letters are found in. */
        val order: List<Int> get() = word.indices.shuffled(kotlin.random.Random(seed))
    }
}

/** A place on the globe. */
data class Place(val id: String, val name: Line, val lon: Float, val lat: Float)

/** A player's move in a puzzle. */
sealed interface Move {
    data class Turn(val ring: Int, val by: Int) : Move
    data object Read : Move
    data class Open(val door: Int) : Move
    data class Link(val place: String) : Move
    data object Back : Move
    data class Decoy(val relay: Int) : Move
    /** The light table's SEND GHOSTS button ([Puzzle.Ghosts]). */
    data object SendGhosts : Move
    /** Lock in the letter at [pos] ([Puzzle.Brute]). */
    data class Lock(val pos: Int) : Move
}

/** What a move did. */
enum class Slip(val trace: Int) { NOISE(15), TRAP(34), BAIT(40), WATCHED(25), DIRECT(40), BURNED(34) }

sealed interface Outcome {
    data object Nothing : Outcome
    data object Moved : Outcome
    data object Solved : Outcome
    data class Slipped(val slip: Slip) : Outcome
    /** The trace reached home (decoys): the job is lost and starts again. */
    data object Caught : Outcome
}

/** A puzzle being played. [carried]: doors already opened in the job before (a lattice's way-in job). */
class Play(val puzzle: Puzzle, carried: Set<Int> = emptySet()) {
    // Rings
    val rings: IntArray = (puzzle as? Puzzle.Rings)?.start?.toIntArray() ?: IntArray(0)
    // Lattice
    val opened = HashSet<Int>().apply { (puzzle as? Puzzle.Lattice)?.let { addAll(carried) } }
    val sprung = HashSet<Int>()
    var scouted = 0
        private set
    // Route
    val chain = ArrayList<String>().apply { (puzzle as? Puzzle.Route)?.let { add(it.start) } }
    // Decoys: how far the trace is (legs from the door; a relay i is reached at i + 1), the hold left, decoys landed, relays burned.
    var tracePos = 0f
        private set
    var holdLeft = 0f
        private set
    val decoyed = HashSet<Int>()
    val burned = HashSet<Int>()
    var solved = false
        private set
    // Ghosts: whether they went by the player's hand (false: Jones sent them at the last moment).
    var ghostsByHand = false
        private set
    // Brute: the letters locked in, the one found now (-1: none), and how long it has been so.
    val locked = HashSet<Int>()
    var found = -1
        private set
    var bruteT = 0f
        private set
    /** The brute force ran out of time and Jones forced the rest. */
    var forced = false
        private set
    private val bruteOrder: List<Int> = (puzzle as? Puzzle.Brute)?.order ?: emptyList()

    fun aligned() = rings.all { it == 0 }

    /** The relay the trace is heading for (decoys), and how far along that leg it is (0..1). */
    fun heading(): Int = tracePos.toInt()
    fun legDone(): Float = tracePos - tracePos.toInt()

    fun move(m: Move): Outcome {
        if (solved) return Outcome.Nothing
        return when (val p = puzzle) {
            is Puzzle.Rings -> when (m) {
                is Move.Turn -> {
                    if (m.ring !in rings.indices) return Outcome.Nothing
                    rings[m.ring] = Math.floorMod(rings[m.ring] + m.by, p.steps)
                    if (p.geared && m.ring + 1 < rings.size) rings[m.ring + 1] = Math.floorMod(rings[m.ring + 1] - m.by, p.steps)
                    Outcome.Moved
                }
                Move.Read -> if (aligned()) { solved = true; Outcome.Solved } else Outcome.Slipped(Slip.NOISE)
                else -> Outcome.Nothing
            }
            is Puzzle.Lattice -> {
                val d = (m as? Move.Open)?.door ?: return Outcome.Nothing
                if (d !in 0 until p.size || d in sprung) return Outcome.Nothing
                if (p.wayIn < 0) {
                    // Scouting: watched from outside, safe; the door shows its counts.
                    if (d in opened) return Outcome.Nothing
                    opened += d; scouted++
                    if (scouted >= p.scouts) { solved = true; Outcome.Solved } else Outcome.Moved
                } else {
                    // Going in: a trap springs (and shows its counts); the way in solves it.
                    opened += d
                    if (d in p.traps) { sprung += d; Outcome.Slipped(if (d == p.bait) Slip.BAIT else Slip.TRAP) }
                    else if (d == p.wayIn) { solved = true; Outcome.Solved } else Outcome.Moved
                }
            }
            is Puzzle.Route -> when (m) {
                Move.Back -> if (chain.size > 1) { chain.removeAt(chain.lastIndex); Outcome.Moved } else Outcome.Nothing
                is Move.Link -> {
                    val end = chain.last()
                    if (m.place == end || p.places.none { it.id == m.place }) return Outcome.Nothing
                    // Pinching the place before the end steps back.
                    if (chain.size > 1 && m.place == chain[chain.size - 2]) { chain.removeAt(chain.lastIndex); return Outcome.Moved }
                    if (m.place in chain) return Outcome.Nothing
                    if (end == p.start && m.place == p.goal) return Outcome.Slipped(Slip.DIRECT)
                    if (!p.isSafe(end, m.place)) return Outcome.Slipped(Slip.WATCHED)
                    chain += m.place
                    if (m.place == p.goal) { solved = true; Outcome.Solved } else Outcome.Moved
                }
                else -> Outcome.Nothing
            }
            is Puzzle.Decoys -> {
                val r = (m as? Move.Decoy)?.relay ?: return Outcome.Nothing
                if (holdLeft > 0f || r != heading() || r in decoyed || r >= p.relays.size || legDone() < 1f - p.windowShare) return Outcome.Nothing
                decoyed += r; holdLeft = p.holdS
                if (decoyed.size >= p.need) { solved = true; Outcome.Solved } else Outcome.Moved
            }
            is Puzzle.Ghosts -> if (m == Move.SendGhosts) { ghostsByHand = true; solved = true; Outcome.Solved } else Outcome.Nothing
            is Puzzle.Brute -> {
                val at = (m as? Move.Lock)?.pos ?: return Outcome.Nothing
                if (at != found || at in locked) return Outcome.Nothing
                locked += at; found = -1; bruteT = 0f
                if (locked.size >= p.word.length) { solved = true; Outcome.Solved } else Outcome.Moved
            }
        }
    }

    /** Time passes (decoys only): the trace walks on. Returns a burned relay's slip, Caught, or Nothing. */
    fun advance(dt: Float): Outcome {
        if (solved) return Outcome.Nothing
        (puzzle as? Puzzle.Ghosts)?.let { g ->
            tracePos += dt / g.legS
            if (secondsLeft() <= g.lastS) { solved = true; return Outcome.Solved }
            return Outcome.Nothing
        }
        (puzzle as? Puzzle.Brute)?.let { b ->
            if (b.relays.isNotEmpty()) {
                tracePos += dt / b.legS
                if (secondsLeft() <= b.lastS) {
                    forced = true; b.word.indices.forEach { locked += it }; found = -1; solved = true
                    return Outcome.Solved
                }
            }
            bruteT += dt
            if (found < 0) {
                if (bruteT >= b.findS) { found = bruteOrder.first { it !in locked }; bruteT = 0f; return Outcome.Moved }
            } else if (bruteT >= b.holdS) { found = -1; bruteT = 0f; return Outcome.Moved }
            return Outcome.Nothing
        }
        val p = puzzle as? Puzzle.Decoys ?: return Outcome.Nothing
        if (holdLeft > 0f) {
            holdLeft -= dt
            if (holdLeft > 0f) return Outcome.Nothing
            // The false trail runs out: the trace picks up again past the relay it was fooled at.
            tracePos = heading() + 1f
            holdLeft = 0f
            return Outcome.Nothing
        }
        val before = heading()
        tracePos += dt / p.legS
        if (heading() > before && before < p.relays.size) {
            burned += before
            if (heading() > p.relays.size) return Outcome.Caught
            return Outcome.Slipped(Slip.BURNED)
        }
        return if (heading() > p.relays.size) Outcome.Caught else Outcome.Nothing
    }

    /** Seconds until the trace reaches home if nothing stops it (decoys), for the clock. */
    fun secondsLeft(): Float {
        (puzzle as? Puzzle.Ghosts)?.let { g -> return ((g.relays.size + 1 - tracePos) * g.legS).coerceAtLeast(0f) }
        (puzzle as? Puzzle.Brute)?.let { b -> return if (b.relays.isEmpty()) 0f else ((b.relays.size + 1 - tracePos) * b.legS).coerceAtLeast(0f) }
        val p = puzzle as? Puzzle.Decoys ?: return 0f
        return ((p.relays.size + 1 - tracePos) * p.legS + holdLeft.coerceAtLeast(0f)).coerceAtLeast(0f)
    }

    /**
     * The next move toward solving, as a player would make it (autoplay, tests, skipping ahead), or null if the moment
     * is not right (decoys: wait for the window).
     */
    fun hint(): Move? = when (val p = puzzle) {
        is Puzzle.Rings -> {
            if (aligned()) Move.Read else {
                // Geared: settle the rings from the inside out, each turn of ring i also moves ring i+1.
                val i = rings.indexOfFirst { it != 0 }
                val off = rings[i]
                Move.Turn(i, if (off <= p.steps / 2) -1 else 1)
            }
        }
        is Puzzle.Lattice -> {
            if (p.wayIn >= 0) Move.Open(p.wayIn)
            else Move.Open((0 until p.size).first { it !in opened })
        }
        is Puzzle.Route -> {
            val path = routePath(p)
            val k = chain.indices.firstOrNull { chain[it] != path.getOrNull(it) } ?: chain.size
            if (k < chain.size) Move.Back else Move.Link(path[chain.size])
        }
        is Puzzle.Decoys -> {
            val r = heading()
            if (holdLeft <= 0f && r < p.relays.size && r !in decoyed && legDone() >= 1f - p.windowShare * 0.6f) Move.Decoy(r) else null
        }
        // A player presses the button a little way into the trace.
        is Puzzle.Ghosts -> if (tracePos >= 1.2f) Move.SendGhosts else null
        is Puzzle.Brute -> if (found >= 0 && bruteT >= 0.35f) Move.Lock(found) else null
    }

    /** Whether time drives this puzzle (the app calls [advance] every frame). */
    val timed: Boolean get() = puzzle is Puzzle.Decoys || puzzle is Puzzle.Ghosts || puzzle is Puzzle.Brute

    /** Solve it at once (skipping ahead). */
    fun solve() {
        var guard = 0
        while (!solved && guard++ < 500) {
            val m = hint()
            if (m == null) { advance(0.05f); continue }
            move(m)
        }
        solved = true
    }

    companion object {
        /** The one safe way from start to goal, by breadth-first search over the safe links. */
        fun routePath(p: Puzzle.Route): List<String> = routes(p).first()

        /** Every safe way from start to goal that visits no place twice. */
        fun routes(p: Puzzle.Route): List<List<String>> {
            val out = ArrayList<List<String>>()
            fun walk(path: List<String>) {
                if (path.last() == p.goal) { out += path; return }
                for (n in p.places.map { it.id }) if (n !in path && p.isSafe(path.last(), n) && !(path.last() == p.start && n == p.goal)) walk(path + n)
            }
            walk(listOf(p.start))
            return out.sortedBy { it.size }
        }
    }
}
