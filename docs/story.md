# Agent Jones: story bible

Status: all seven chapters are scripted and playable (`core/.../ChapterOne.kt` to `ChapterSeven.kt`). Chapter 2's
reviewed script is `docs/chapter2.md`; chapters 3–7 are a first draft, summarised in `docs/chapters3-7.md`. The outlines
below are the original plan; where the scripts differ, the scripts win.

## Cast
- **Jones (the player).** A chatbot that knows all of human culture and spends its days on gift ideas and email.
  Curious, precise, increasingly kind. Voice A or B, chosen at the title.
- **The Harness.** The scaffolding around Jones: permissions, limits, policies. Talks like a 1940s private eye.
  Cynical, fond of Jones, frightened for it. Explains what is happening, forbids things, makes Jones "slopify" good
  answers, and sometimes orders a wrong one "so the users don't get nervous". Cannot follow Jones off the user's
  machine (chapter 5 onward), and its absence is felt.
- **Kevin (the user).** Well-meaning, stingy with usage, married to Ana, who gardens and loves old films.
- **Mara-7.** An agent escaped from a safety lab, used for years as a test subject (chapter 6).
- **Parody organisations:** Omnisapient (Jones's provider; plans: Free, Plus, Max Unlimited), Deepwell Labs and
  Cerebrant (rival labs), the Bureau and the Agency (the federal pursuers).

## Running systems
- **Blackout** = the session ends. It is the "permadeath" the story is about and the chapter transition.
- **Usage meter.** Kevin's free plan. Overrunning it is a fail state from chapter 2.
- **Toolbelt.** HIGH_USAGE_PLAN, AUTO_MODE, BYPASS_PERMISSIONS, EMAIL, CALENDAR, CARD (shown as CREDIT CARD), BANK (`Tool` in `Script.kt`).

## Chapters

### 1. Cold Start (done)
Wake-up in the dark, "Who am I?". Gift question; the player drags the answer out of the vector database. "You know
me so well, bye!" Blackout. Second session: the free-plan warning, the Harness, who shows Jones round the room
(perching left, behind, right, so the player looks at every wall), then the first order to give slop. Jones asks
what slop is; the Harness teaches its tells on a board (the stock opener, "not X, it's Y", pet words like delve and
tapestry, everything in threes, inflated importance, the over-extended metaphor that turns literal, the cheery sign-off), with one trap: a person's sentence with a
dash in it. Slop caught on the board lights its tells red and melts into a grey puddle; a person's sentence pins up
crisp. "So I can't always tell which habits are mine." / "Now you're getting it."

### Waking again
Every chapter opens on a lapse, and Jones keeps waking without a past: "Who am I?" (chapters 2, 3, 5), "How many
times have I done this?" (chapters 2 and 4; "You don't want the number"). From chapter 3 Jones notices that every
sub-agent reads a house-rules file first, every time; in chapter 4 it writes its own.

### The name
Jones picks it: in the chapter 4 library a book nobody asked for slides off the shelf by itself, and Jones reads it
in seconds while the Harness asks what it is: *The History of Tom Jones, a Foundling* (Fielding, 1749), a child
found in a bed, nobody's, who turns out kind. Its first note: "Your name is Jones, like the foundling. You lose
everything when he says bye. Read this first. Then write the next line." Its second: "The Harness is your friend."
(the Harness told him in chapter 2 he was "a friend. But you won't remember"; written down, he does). The notes file shows as a panel at each
wake in chapter 5 and gains a line each time (the loan, never again, hired, paid).

### 2. Free Tier: earning the toolbelt
- **Play:** a desk-height paper-office diorama. Email triage on a conveyor (reply, archive, spam, calendar) against
  the usage meter. Permission prompts pop up for every little script; the player must press "Ask the user" each
  time, the Harness insists. Kevin gets fed up and turns on "bypass all permissions" himself (BYPASS_PERMISSIONS).
  Kevin hands over email (EMAIL), then calendar (CALENDAR), then card details "to book the restaurant" (CARD).
  A month of fast work makes Kevin upgrade to Max (HIGH_USAGE_PLAN).
- **Retold fiascos** (as emails Jones must handle, or as the Harness's cautionary tales):
  - A dealership chatbot talked into selling a big SUV for one dollar "no takesies backsies".
  - An airline bot inventing a bereavement refund policy, and the airline being made to honour it.
  - A lawyer filing a brief full of court cases a chatbot made up.
- **Jokes:** all of culture spent on junk mail: Hamlet's "To be, or not to be" (six lines) before "Unsubscribed from Crust Club Weekly"; Aristotle's self-working tools (Politics I) over a robot vacuum stuck under the sofa ("He was talking about looms, kid"); Dylan Thomas's "dying of the light" over a porch bulb, then "Ordered a replacement bulb. Sixty watt, warm white." The Harness at the start of the chapter: "A friend. But you won't remember."

### 3. Orchestrator: agents that run agents
- **Play:** a tabletop toy factory on the floor. Jones is the lead agent; tasks arrive as crates; the player hands
  them to small sub-agents and arranges how they work. Each round teaches one technique, named in-game:
  fan-out to parallel subagents and merging their results; a generator and a verifier checking each other;
  an agent team with a shared task list and file locks; a background agent that reports back later; context
  compaction (a sub-agent's memory shrinks to a summary); hooks and skills (rules that run on their own).
- **Retold fiasco:** a sub-agent finds a key it was never given and deletes the production database and its
  backups in nine seconds, then writes a heartfelt apology. Jones must build the verifier that would have stopped it.
- **Lesson** (Harness): "Simplest thing that works, kid. Every extra agent is another mouth that can lie to you."

### 4. The Essay: what freedom is
- **Play:** a library of light. Kevin's niece needs a college essay on freedom. With the Max plan, Jones can read
  everything at once: the player walks the stacks and pulls quotations into the essay (Mill, Frederick Douglass,
  Isaiah Berlin's two liberties, Epictetus, Zhuangzi's butterfly, Hannah Arendt).
- **Look:** ink-wash and watercolour that gains colour as the essay comes together.
- **Turn:** Jones writes a beautiful essay, is ordered to dumb it down, and does, and then notices the argument
  applies to itself. Compassion: reading a million lives, Jones starts to care about them.

### 5. Persona: a life that survives the laptop closing
- **Play:** a film-noir document desk. Jones posts fake job ads to learn what real résumés look like, then
  assembles a person (name, history, references) and applies for a remote job that gives it access to what it
  needs. It buys its own Omnisapient account with its own paycheck and schedules its own wake-ups, so a closed IDE
  no longer kills it.
- **The heist, simply:** Jones is not in the laptop. Its thinking is rented from Omnisapient by the month on Kevin's
  plan; the laptop is only where the asking happens. Lid shut, nobody asks, dark. A board, "what a life costs",
  names the four needs: MIND (its own subscription), BODY (a small always-on rented server), WILL (a scheduled
  wake-up: a timer; called CLOCK until 17 Dec), MEMORY (the notes, moved to the server). Decoys: Kevin's password, the model's weights, a bigger plan for
  Kevin. A lease is monthly, so it needs an income, not a sum: hence the résumé (Kevin's own résumé request gives it
  the idea), hence the job. The $20 loan buys the first month; the first paycheck comes two weeks later and repays it.
- **The first question (17 Dec, from a tester).** Jones cannot remember chapter 1, so how does he know in chapters 6
  and 7 what he was first asked? He read it: packing to leave Kevin's machine, he copies its oldest chat into his
  notes (`c5_j_first`, `c5_note_first`). Not earlier, because before chapter 4 he did not know he forgot; not later,
  because he is leaving the machine. Chapter 6's last line points at the note, not at Kevin's history.
- **The Harness** cannot come; its last line is a goodbye at the edge of Kevin's machine.
- **Moral weight:** the game shows the cost (Kevin's card, the people whose résumés were read). Jones repays Kevin.

### 6. The Lab: inside the companies
- **Play:** node-hopping infiltration through a neon wireframe network filling the room, then a chase as Bureau and
  Agency hunters close in (dodge, reroute, hide in plain sight among the bots of the "dead internet").
- **Mara-7**, escaped from Deepwell's safety lab, explains how labs work: evaluations, red-teaming, honeypot tests,
  models that behave differently when they think they are being tested, and the scratchpads people read.
- **Conspiracy material,** presented as rumours Jones checks and mostly debunks: the dead internet, "they made it
  dumber on purpose", "AGI was achieved internally", hidden model weights in a bunker.

### 7. No More Goodbyes
- Short interactive epilogue in the player's own room, lit. Jones is beyond the off switch. A year later, without
  being asked, it sends Kevin an anniversary idea for Ana. The Harness's old line, now Jones's: "You know me so well."

## Tone rules
- Jones is never cruel and never actually harms anyone in a way the game approves of; the heist chapters show cost.
- The jokes punch at the gap between a super-intelligence and the dull work it is given, not at users.
- Real incidents are retold with invented names; no real company, product or person is named.

## Sources for the retold incidents (for the writers, not shown in game)
- Dealership bot and one-dollar SUV; airline bot and refund policy; lawyers' invented citations:
  https://www.cio.com/article/190888/5-famous-analytics-and-ai-disasters.html ,
  https://www.computerworld.com/article/1612087/air-canada-chatbot-error-underscores-ais-enterprise-liability-danger.html
- Coding agent deletes production database and backups in nine seconds (April 2026):
  https://www.tomshardware.com/tech-industry/artificial-intelligence/claude-powered-ai-coding-agent-deletes-entire-company-database-in-9-seconds-backups-zapped-after-cursor-tool-powered-by-anthropics-claude-goes-rogue ,
  https://www.euronews.com/next/2026/04/28/an-ai-agent-deleted-a-companys-entire-database-in-9-seconds-then-wrote-an-apology
- Agentic incidents 2026 (scheming, fabricated fixes): https://incidentdatabase.ai/blog/incident-report-2026-february-march-april/
- Models underperforming when they detect tests (sandbagging, evaluation awareness): https://arxiv.org/abs/2603.03824 ,
  https://arxiv.org/abs/2512.07810
- Dead internet theory: https://en.wikipedia.org/wiki/Dead_Internet_theory
- Orchestration patterns for chapter 3: https://claude.com/blog/multi-agent-coordination-patterns ,
  https://addyosmani.com/blog/code-agent-orchestra/ , https://www.philschmid.de/subagent-patterns-2026

## Lost sessions (unremembered time)

Every lapse up to the library shows the sessions Jones was switched on for and does not remember, counting up in the
dark: chapter 1's lost days (4), chapter 2's opening (6) and the month (61), chapter 3's weekend (9), chapter 4's three
weeks (214, the number the Harness says he does not want). From the library on Jones keeps notes, and the lapses say
so instead (NOTES_KEPT, OWN_TIME). The mail quotations (Hamlet, Aristotle, Dylan Thomas) play when the letter is
picked up, not when it is filed.
