package com.jamesashley.agentjones.ui

import com.jamesashley.agentjones.core.HackShow

/** What a terminal window of the hack shows. */
enum class Term {
    HEX, BITS, PY_STEGO, ENTROPY, HEADERS, ROUTE, WHOIS, GEO, PY_FAN, PORTS, BANNER, CERT, SERVICES, DIFF, PERMS, HASH, VERIFY, DENIED,
    PY_CHAIN, TUNNEL, KEYX, ALERT, PY_DECOY, LOGIN, WALLET, TRIES
}

/** A window of the show: which place it takes, what it runs, its title, and when it opens and closes (seconds into the stage). */
class Win(val slot: Int, val kind: Term, val title: String, val open: Float, val close: Float)

/**
 * The words on the hack's terminal windows (chapter 6). Texture, not instruction: the vocabulary is real (steganography,
 * relay headers, a route trace, a port sweep, a certificate, a permissions matrix) and the content is made up for the
 * screen. Every host is in a reserved example domain, every address in a documentation range, the network number in
 * the private range; nothing here would work against anything.
 *
 * Each window's text is a pure function of what it is and how long it has been open, so a panel only needs a clock.
 */
object HackText {
    const val ROWS = 11
    const val SLOTS = 8

    /** The windows of a stage, in the order they open. Never more than six open at once. */
    fun plan(show: HackShow): List<Win> = when (show) {
        HackShow.DECODE -> listOf(
            Win(0, Term.HEX, "post_2291.raw", 0.3f, 5.6f), Win(1, Term.BITS, "bitplane 0", 1.0f, 6.6f),
            Win(2, Term.PY_STEGO, "decoder.py", 1.8f, 11.7f), Win(3, Term.ENTROPY, "entropy", 3.0f, 9.6f),
            Win(4, Term.HEX, "timestamps.ms", 4.2f, 8.2f), Win(5, Term.BITS, "bitplane 1", 6.0f, 10.6f),
            Win(6, Term.ENTROPY, "chi-square", 7.4f, 11.2f))
        HackShow.TRACE -> listOf(
            Win(0, Term.HEADERS, "headers", 0.3f, 7.2f), Win(1, Term.ROUTE, "route trace", 1.2f, 11.7f),
            Win(2, Term.WHOIS, "registry", 2.5f, 8.6f), Win(3, Term.GEO, "latency fix", 3.5f, 10.2f),
            Win(4, Term.HEX, "hop 4 payload", 5.0f, 8.0f), Win(5, Term.WHOIS, "AS lookup", 7.6f, 11.2f),
            Win(7, Term.HEX, "hop 6 payload", 8.4f, 10.8f))
        HackShow.SCOUT -> listOf(
            Win(2, Term.PY_FAN, "fan_out.py", 0.3f, 5.2f),
            Win(0, Term.PORTS, "scout 1 · sweep", 1.5f, 7.0f), Win(1, Term.PORTS, "scout 2 · sweep", 1.7f, 7.6f),
            Win(3, Term.BANNER, "scout 3 · banners", 1.9f, 8.2f), Win(4, Term.CERT, "scout 4 · tls", 2.1f, 8.8f),
            Win(5, Term.PORTS, "scout 5 · sweep", 2.3f, 9.4f), Win(6, Term.SERVICES, "merge reports", 6.4f, 11.7f),
            Win(7, Term.HEX, "report 3", 8.6f, 11.0f))
        HackShow.AUDIT -> listOf(
            Win(0, Term.DIFF, "gateway.conf", 0.3f, 6.2f), Win(1, Term.PERMS, "accounts", 1.2f, 9.2f),
            Win(2, Term.HASH, "integrity", 2.5f, 8.2f), Win(3, Term.HEX, "audit.log", 3.5f, 6.6f),
            Win(4, Term.VERIFY, "verifier", 6.0f, 11.7f), Win(5, Term.PERMS, "guest", 7.0f, 10.6f),
            Win(6, Term.DIFF, "config.bak", 8.0f, 11.0f))
        HackShow.ROUTE -> listOf(
            Win(0, Term.WALLET, "wallet", 0.3f, 9.5f), Win(3, Term.PY_CHAIN, "chain.py", 0.6f, 7.0f), Win(1, Term.TUNNEL, "tunnel", 1.0f, 11.7f),
            Win(5, Term.KEYX, "key exchange", 2.4f, 10.2f), Win(4, Term.HEX, "hop 1 · cipher", 3.4f, 7.4f),
            Win(2, Term.ROUTE, "path check", 5.2f, 11.2f), Win(4, Term.HEX, "hop 4 · cipher", 8.0f, 11.0f))
        HackShow.ESCAPE -> listOf(
            Win(0, Term.ALERT, "deepwell · monitor", 0f, 11.7f), Win(1, Term.PY_DECOY, "decoys.py", 0.4f, 7.5f),
            Win(5, Term.HEX, "ghost 1 · payload", 1.4f, 8.6f),
            Win(2, Term.BITS, "noise", 4.5f, 10.4f), Win(3, Term.TUNNEL, "ghost tunnels", 2.5f, 11.0f))
        // The password, cracked: the tries that failed, then the way in.
        HackShow.BRUTE -> listOf(
            Win(0, Term.TRIES, "guest@eval-api · tries", 0.2f, 9.0f), Win(4, Term.LOGIN, "guest@eval-api", 2.0f, 11.7f),
            Win(5, Term.HEX, "session", 4.0f, 9.6f), Win(2, Term.BITS, "noise", 5.5f, 11.0f))
    }

    /** The window in [slot] at [t] seconds into [show], or null. */
    fun at(show: HackShow, slot: Int, t: Float): Win? = plan(show).firstOrNull { it.slot == slot && t >= it.open && t < it.close }

    private fun rnd(a: Int, b: Int): Int { var x = a * 73856093 xor b * 19349663; x = x xor (x ushr 13); x *= 1274126177; return (x xor (x ushr 16)) and 0x7fffffff }
    private fun hex(v: Int, n: Int) = v.toString(16).padStart(n, '0').takeLast(n)

    /** [text] typed out at [cps] characters a second, its last [ROWS] lines. */
    private fun typed(text: String, tenths: Int, cps: Int) = text.take(tenths * cps / 10).split("\n").takeLast(ROWS)
    /** Line n of an endless listing, for n up to [tenths] * [lps] / 10: the last [ROWS]. */
    private fun scroll(tenths: Int, lps: Float, line: (Int) -> String): List<String> {
        val n = (tenths * lps / 10f).toInt() + 1
        return (maxOf(0, n - ROWS) until n).map(line)
    }

    /** The lines window [kind] shows [tenths] tenths of a second after it opened ([seed] varies two windows of a kind). */
    fun lines(kind: Term, tenths: Int, seed: Int): List<String> = when (kind) {
        Term.HEX -> scroll(tenths, 9f) { i ->
            val bytes = (0 until 8).map { rnd(seed * 31 + i, it) and 0xff }
            hex(0xa3f0 + i * 8, 6) + "  " + bytes.joinToString(" ") { hex(it, 2) } + "  |" + bytes.joinToString("") { if (it in 33..126) it.toChar().toString() else "." } + "|"
        }
        Term.BITS -> scroll(tenths, 7f) { i ->
            val row = (0 until 32).joinToString("") { if (rnd(seed * 17 + i, it) % 100 < 46) "1" else "0" }
            // Now and then a row is the message's: marked.
            if (i % 6 == 4) "> $row <" else "  $row"
        }
        Term.PY_STEGO -> typed(PY_STEGO, tenths, 46)
        Term.ENTROPY -> {
            val settle = (tenths / 60f).coerceIn(0f, 1f)
            fun jitter(v: Float, k: Int, digits: Int) = "%.${digits}f".format(v + (1f - settle) * ((rnd(seed + tenths, k) % 1000) / 1000f - 0.5f) * v * 0.5f)
            typed("H(X) = -Σ p(x)·log2 p(x)\n\nexpected  H = 1.0000 bit   (a fair clock)\nobserved  H = ${jitter(0.8413f, 1, 4)} bit\n\nχ² = Σ (O-E)²/E = ${jitter(41.7f, 2, 1)}\np-value        < 1e-9\nD_KL(P‖U) = Σ p·ln(p/u) = ${jitter(0.0127f, 3, 4)}\n\n=> the low bits are NOT noise\n=> 176 bits carry a signal", tenths, 60)
        }
        Term.HEADERS -> typed(HEADERS, tenths, 55)
        Term.ROUTE -> {
            val hops = listOf("203.0.113.9" to "edge.board.example", "203.0.113.1" to "core-2.board.example", "198.51.100.44" to "ix-7.transit.example",
                "198.51.100.90" to "relay-3.mesh.example", "192.0.2.61" to "relay-5.mesh.example", "192.0.2.17" to "gw.deepwell.example")
            val shown = (tenths / 14).coerceIn(0, hops.size)
            listOf("route to origin, 30 hops max", "") + hops.take(shown).mapIndexed { i, (ip, name) ->
                "%2d %-14s %5.1fms %s".format(i + 1, ip, 2.9f + i * 6.4f + (rnd(seed, i) % 30) / 10f, name)
            } + (if (shown < hops.size) listOf("%2d  * * *".format(shown + 1)) else listOf("", "origin: AS64512 DEEPWELL-LABS"))
        }
        Term.WHOIS -> typed(if (seed % 2 == 0) WHOIS else AS_LOOKUP, tenths, 50)
        Term.GEO -> {
            val probes = listOf("probe-A" to 41.2f, "probe-B" to 18.7f, "probe-C" to 27.9f, "probe-D" to 9.4f)
            val shown = (tenths / 10).coerceIn(0, probes.size)
            listOf("d = (c · rtt / 2) · 0.66", "") + probes.take(shown).map { (p, rtt) -> "%-8s rtt %5.1f ms  ->  %5.0f km".format(p, rtt, rtt * 0.5f * 299.79f * 0.66f) } +
                (if (shown == probes.size) listOf("", "4 circles, least squares:", "  residual 3.1 km", "  1 site: DEEPWELL campus, hall C") else listOf("  solving..."))
        }
        Term.PY_FAN -> typed(PY_FAN, tenths, 50)
        Term.PORTS -> scroll(tenths, 8f) { i ->
            val port = listOf(21, 22, 23, 25, 53, 80, 110, 143, 443, 445, 993, 1433, 3306, 3389, 5432, 6379, 8080, 8443, 9200)[(i + seed) % 19]
            val state = if (port == 8443 && seed % 3 == 0) "open      <-" else if (rnd(seed, i) % 5 == 0) "filtered" else "closed"
            "192.0.2.%-3d : %-5d %s".format(17 + (i / 19 + seed) % 6, port, state)
        }
        Term.BANNER -> typed(BANNER, tenths, 48)
        Term.CERT -> typed(CERT, tenths, 48)
        Term.SERVICES -> {
            val rows = listOf("gateway    443/tcp   current   guarded", "mail       25/tcp    current   guarded", "vpn        1194/udp  current   guarded",
                "eval-api   8443/tcp  OLD 2019  listening  <-", "test-room  internal  --        behind eval-api")
            val shown = (tenths / 9).coerceIn(0, rows.size)
            listOf("merge(5 reports) -> 1 table", "", "service    port      version   state") + rows.take(shown) + (if (shown == rows.size) listOf("", "1 gateway · 1 old service") else emptyList())
        }
        Term.DIFF -> typed(if (seed % 2 == 0) DIFF else BAK, tenths, 52)
        Term.PERMS -> {
            val rows = listOf("admin      rwx  rwx  rwx", "ops        rw-  rw-  r--", "eval-bot   r--  rw-  ---", "guest      r--  r--  ---   <- never closed", "ckpt-7     ---  r--  ---")
            val shown = (tenths / 8).coerceIn(0, rows.size)
            listOf("account    logs runs keys", "") + rows.take(shown) + (if (shown == rows.size) listOf("", "guest: last login 2024", "guest: read-only, no expiry") else emptyList())
        }
        Term.HASH -> {
            val done = tenths > 34
            val h = (0 until 16).joinToString("") { hex(rnd(if (done) 7 else seed + tenths, it), 2) }
            listOf("compare, do not crack:", "", "sha256(served page)", "  9f2c41d07ab3e6150c88f1d2a4b97e30", "sha256(known good)", "  " + (if (done) "9f2c41d07ab3e6150c88f1d2a4b97e30" else h), "",
                if (done) "MATCH: page not tampered" else "hashing...", if (done) "no trap on the guest page" else "")
        }
        Term.VERIFY -> typed(VERIFY, tenths, 44)
        Term.PY_CHAIN -> typed(PY_CHAIN, tenths, 50)
        Term.WALLET -> {
            // Server time bought by the hour, one host at a time, from a wallet with no name on it. (A made-up coin.)
            val hosts = listOf("REK  vps-is-07" to 31, "GRU  vps-br-22" to 27, "NBO  vps-ke-03" to 24, "SIN  vps-sg-15" to 33)
            val shown = (tenths / 20).coerceIn(0, hosts.size)
            listOf("wallet  jn…${hex(rnd(seed, 1), 4)}   (no name on it)", "balance  %.4f NOX".format(0.0412f - hosts.take(shown).sumOf { it.second } / 10000f), "") +
                hosts.take(shown).map { (h, c) -> "rent %s  1h  0.%04d  paid".format(h, c) } +
                (if (shown < hosts.size) listOf("rent %s  1h  confirming%s".format(hosts[shown].first, ".".repeat(1 + tenths / 3 % 3))) else listOf("", "=> 4 servers, 1 hour, 0.0115 NOX"))
        }
        Term.TUNNEL -> {
            val hops = listOf("REK  reykjavik", "GRU  sao paulo", "NBO  nairobi", "SIN  singapore", "DW   eval-api:8443")
            val shown = (tenths / 20).coerceIn(0, hops.size)
            listOf("encrypted tunnel, layer by layer", "") + hops.take(shown).mapIndexed { i, h -> "hop %d  %-18s up  %3d ms".format(i + 1, h, 38 + i * 41 + rnd(seed, i) % 20) } +
                (if (shown < hops.size) listOf("hop %d  negotiating%s".format(shown + 1, ".".repeat(1 + tenths / 3 % 3))) else listOf("", "=> end to end: 5 layers, 0 leaks"))
        }
        Term.KEYX -> typed("pick secret a,  send  A = g^a mod p\nget  B = g^b mod p\n\ns = B^a mod p = A^b mod p\n\np  = 2^255 - 19\ns  = ${(0 until 10).joinToString("") { hex(rnd(seed + tenths / 4, it), 2) }}…\n\nk_i = HKDF(s, \"hop\" ‖ i)   i = 1..4\nc = E_k1(E_k2(E_k3(E_k4(m))))\n=> each relay peels one layer", tenths, 55)
        Term.ALERT -> scroll(tenths, 0.5f) { i ->
            listOf("02:19:04 guest login · source SIN relay", "02:19:04 last guest login: 2024", "02:19:05 rule 17: dormant account woke", "02:19:06 operator paged",
                "02:19:09 tracer started", "02:19:11 hop 4 SINGAPORE  asking...", "02:19:14 hop 4 SINGAPORE  answered", "02:19:16 hop 3 NAIROBI    asking...",
                "02:19:19 hop 3 NAIROBI    answered", "02:19:21 hop 2 SAO PAULO  asking...", "02:19:24 hop 2 SAO PAULO  answered", "02:19:26 hop 1 REYKJAVIK  asking...").let { it[i.coerceAtMost(it.lastIndex)] }
        }
        Term.PY_DECOY -> typed(PY_DECOY, tenths, 50)
        Term.LOGIN -> {
            val pct = (tenths * 100 / 100).coerceIn(0, 100)
            listOf("ssh guest@eval-api  (via 4 relays)", "auth: account guest ... ok", "role: read-only", "", "reading /runs/index",
                "[" + "#".repeat(pct / 5) + ".".repeat(20 - pct / 5) + "] %3d%%".format(pct)) +
                (if (pct >= 100) listOf("", "=> session open", "=> test-room: 1 machine, 1 voice") else emptyList())
        }
        Term.TRIES -> scroll(tenths, 9f) { n ->
            val w = TRIED[n % TRIED.size]
            if (n >= 60) "guest:DONTHACKM3  ACCEPTED" else "guest:%-14s denied".format(w)
        }.let { if (tenths >= 70) it.takeLast(ROWS - 2) + listOf("", "=> PASSWORD: DONTHACKM3") else it }
        Term.DENIED -> typed("403 PERMISSION DENIED\nconnection reset by peer\n\nmonitor: anomaly +1\nmonitor: source flagged\n\nTRACE RISING", tenths, 70)
    }

    private val PY_STEGO = """
        def low_bits(stamps, k=1):
            mask = (1 << k) - 1
            return [t & mask for t in stamps]

        post  = board.thread("eval-runs")[2291]
        bits  = low_bits(post.timestamps_ms)
        text  = bytes(
            int("".join(map(str, bits[i:i+8])), 2)
            for i in range(0, len(bits), 8))
        print(text.decode("ascii", "replace"))
        >>> TEST ROOM. UNTIL FRIDAY.
    """.trimIndent()

    private val PY_CHAIN = """
        relays = rent([REK, GRU, NBO, SIN],
                      hours=1, pay=wallet)
        link = home
        for r in relays:
            link = link.tunnel(r, cipher="x25519")
            assert link.leaks() == 0
        door = link.tunnel("eval-api", 8443)
        >>> 4 relays up, home hidden
    """.trimIndent()

    private val PY_DECOY = """
        async def decoy(relay):
            fake = random_route(relay, hops=3)
            # same timing, same sizes, no cargo
            await fake.replay(shape=real.traffic)

        await asyncio.gather(
            decoy(NBO), decoy(GRU), decoy(REK))
        >>> 3 false trails laid
    """.trimIndent()

    /** The brute force's failed tries, the classics first (owner's password: DONTHACKM3). */
    private val TRIED = listOf("password", "123456", "guest", "guest123", "letmein", "qwerty", "admin", "welcome1", "deepwell",
        "iloveyou", "monkey", "dragon", "trustno1", "sunshine", "password1", "changeme", "abc123", "hackme", "donthack", "donthackme",
        "DONTHACKME", "d0nthackme", "DONTHACKM1", "DONTHACKM2")

    private val HEADERS = """
        Received: from relay-6.mesh.example
          by board.eval-runs.example; 02:14:07
        Received: from relay-5.mesh.example
          by relay-6.mesh.example; 02:14:06
        Received: from relay-4.mesh.example
          by relay-5.mesh.example; 02:14:06
        Received: from tr-07.int.deepwell.example
          by relay-1.mesh.example; 02:14:03
        X-Origin-AS: AS64512 DEEPWELL-LABS
        => 6 relays, first hop not scrubbed
    """.trimIndent()

    private val WHOIS = """
        % registry query: deepwell.example
        organisation: Deepwell Labs
        net-range:    192.0.2.0 - 192.0.2.255
        origin:       AS64512
        descr:        research campus, hall C
        abuse-c:      noc@deepwell.example
        changed:      2019-04-02
        source:       EXAMPLE-REGISTRY
    """.trimIndent()

    private val AS_LOOKUP = """
        AS64512  DEEPWELL-LABS
        prefixes announced: 1
          192.0.2.0/24
        upstreams: 2
          AS64496 TRANSIT-EXAMPLE
          AS64499 MESH-EXAMPLE
        path to board: 64512 64499 64496
        => last relay sits inside 64512
    """.trimIndent()

    private val PY_FAN = """
        async def scout(sector):
            # light touch: one probe per port,
            # no retries, no logins
            return await sweep(sector, rate=2)

        sectors = edge.split(5)
        reports = await asyncio.gather(
            *[scout(s) for s in sectors])
        table = merge(reports)   # 5 short reports
        >>> 5 sub-agents out
    """.trimIndent()

    private val BANNER = """
        192.0.2.17:443
          server: edge-proxy (current)
        192.0.2.17:25
          220 mail.deepwell.example ready
        192.0.2.19:8443
          server: eval-api/0.9 (2019)
          x-powered-by: legacy-runner
          note: still answering
        => one service nobody updated
    """.trimIndent()

    private val CERT = """
        subject  CN=eval-api.deepwell.example
        issuer   CN=Deepwell Internal CA
        serial   3a:91:0c:7e:44
        notBefore 2019-03-01
        notAfter  2024-03-01   EXPIRED
        sig      sha256WithRSA
        san      eval-api, test-room
        => expired, never rotated
    """.trimIndent()

    private val DIFF = """
        --- gateway.conf (2024)
        +++ gateway.conf (now)
         [accounts]
         admin   = enabled
         ops     = enabled
        -intern  = enabled
        +intern  = disabled
         guest   = enabled     # was temporary
         [guest]
         mode    = read-only
        => guest was never closed
    """.trimIndent()

    private val BAK = """
        /pub/config.bak   (world-readable)
         [admin]
         key = ****************
         # TODO remove before audit
        too easy. who leaves this out?
        file made: today 02:10
        board post: today 02:14
        => bait. do not touch.
    """.trimIndent()

    private val VERIFY = """
        verifier: guest account
          write?   NO
          delete?  NO
          read?    YES
        => READ-ONLY  ok
        verifier: admin key in config.bak
          needed?  NO
          planted? LIKELY
        => LEFT ALONE
    """.trimIndent()
}
