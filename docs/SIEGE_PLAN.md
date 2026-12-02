# ⚔️ ABSOLUTION: SIEGE — Villain Ambush, Permadeath, Range Mode & 3D Chat Box Combat

**Master plan v1.** It starts from your prompt, checks it against the real codebase, and builds
on it. Nothing here is implemented yet. Everything is split into shippable phases, and each phase
ends with an APK build.

---

## 0. Reality check: what exists, and what changes from the prompt

| Prompt says | Reality in the repo | Plan |
|---|---|---|
| `AbsolutionWorldEngine.js` with "prep time" | No such file. The 3D layer is `assets/mobs3d/mobs.js` (3.5k lines, transparent touch-through three.js stage over the chat), driven by `MobDirector.kt` / `MobStage.kt`; triggers come from `MaginInstinct` (0 ms on-device), `VibeScanner` (multi-message peaks), `MaginReferee` (cloud verdict) | New **SIEGE engine** = `assets/siege/*.js` (loaded into the same mob WebView) + `SiegeEngine.kt`. Zero prep: ambush fires on the **instant** layer, cloud only upgrades lines a beat later |
| 11-character voxel cast | Already built: `shared/voxkit.js` has Herobrine, Entity 303, Dragon, Warden, Golem, Creeper (+ Sunglasses), Skeleton, Villager, Allay, humanoids | Reuse the rigs; add death poses, bone-pile/relic meshes, the Player Twin rig, plus a Range bow/cannon |
| Herobrine on **DeepSeek-V3 via g4f.space** | `g4f.space` was removed from the app: every route returns **402 "No cake credits"** | Herobrine gets a *persona*, not a fixed provider. Chain: NVIDIA NIM `deepseek-v3` (when a key is present) → Kilo free → LLM7 → Pollinations → offline line bank |
| MAGIN-X on Llama-3.3-70B, E303 on `kilo-auto/free` | `MaginOnlineCore` already races Kilo / NVIDIA / LLM7 / Pollinations and picks a verified model | Keep the race. **One "Director" call per beat** returns every speaker's line as JSON (one request, not 11) |
| "DOM message bubbles" | Chat is **Jetpack Compose**, not DOM. Bubble rects are already streamed to JS (`MobDirector` → `rectsPx`) | 3D chat boxes mirror Compose rects; impacts go back over the bridge → Compose `graphicsLayer` shake/tilt/bounce springs |
| `navigator.vibrate()` | Android WebView doesn't reliably implement the Vibration API | Route through the existing bridge → `ChatImpact.haptic(...)`, with new patterns (808 drop, slash, death knell) |
| "Flood the viewport with tons of FX" | You told me your phone **lags** on heavy video | A **Quality Governor** (§9.3) measures real FPS and scales FX density live. "Tons" on a flagship, still 60 fps on yours |
| "Continuously grade every message" | `VibeScanner` was built so a normal message **never** gets a popup (you asked for that before) | Every message is graded **silently** (it feeds meters, damage and the leaderboard). Stamps only appear on peaks, or when a grade is extreme (GODLIKE / 💀 MID) |
| Chat is multiplayer | Rooms elect one referee phone; verdicts sync on `<topic>/magin` | Siege state is **room-wide and synced**: every phone sees the same dead Skeleton, the same HP bars and the same forfeit |

---

## 1. The core idea: a chat becomes a living boss raid

Every conversation has a **Siege State Machine**:

```
PEACE ──(instant trigger)──► AMBUSH (≈6 s cinematic, chat stays usable)
  ▲                              │
  │                              ▼
RESURRECTION ◄── FORFEIT ◄── SIEGE (persistent: villains on screen, HP bars, permadeath active)
  (golden beam)   (defeat OR       │
                   vibe cools)     ├─► RANGE MODE (Player Twin awakens when allies fall)
                                   ├─► ENRAGE (villains < 50 % HP → phase 2 attacks)
                                   └─► LAST STAND (user alone at night → solo boss rules)
```

State is persisted per chat (`SiegeState` in Firestore room doc + local DataStore cache) so it
survives app restarts, scrolling and new messages: **"dead stays dead"** until forfeit.

```kotlin
data class SiegeState(
  val phase: Phase,                    // PEACE, AMBUSH, SIEGE, ENRAGE, FORFEIT, RESURRECTION
  val startedAt: Long, val seed: Int,  // seed → identical choreography on every phone
  val slain: Map<MobId, Slain>,        // skeleton/dragon → { at, by, relic, msgId }
  val villainHp: Map<VillainId, Int>,  // herobrine, e303 (0..1000)
  val heroHp: Map<MobId, Int>,         // survivors
  val twin: Map<UserId, TwinState>,    // range mode, charge, combo, mvp damage
  val boxes: List<CrateState>,         // spawned supply crates / obsidian (positions, owner)
  val tension: Float, val lastBeatAt: Long, val version: Long
)
```

---

## 2. The trigger: instant, zero prep

**Siege Meter** (0–100), updated on every message (on-device, deterministic per message id, so all
phones agree without a network round trip):

| Signal | Source | Weight |
|---|---|---|
| Tension (beef, roasts, back-and-forth) | `VibeScanner.tension` | ×1.0 |
| Momentum (msgs/min) | `VibeScanner.momentum` | ×0.6 |
| MAGIN-X arousal + anger/anticipation | `MaginEmotion` (Russell arousal, Plutchik) | ×0.8 |
| Hype words / 🔥💯🚀 streaks | `MaginInstinct.HYPE` | ×0.5 |
| Sudden vibe shift (Δmood over 3 msgs) | new `VibeShift` detector | spike +25 |
| Savage roast landed (cloud verdict `ROAST_WIN`) | `MaginReferee` | spike +20 |

**Ambush fires the instant the meter crosses 80, or MAGIN-X enters Hype Mode.** There's no prep
countdown and no waiting for the cloud. It fires on the instant layer, and the elected referee
phone stamps `startedAt + seed` into the room so latecomers join mid-ambush in sync.

Guard rails: one ambush per chat every 20 minutes max (configurable), and never while the user is
typing a long message (the ambush waits until send, then lands on the sent bubble = more impact).

---

## 3. The ambush: beat-by-beat choreography (≈6.5 s, input never blocked)

| t (s) | Beat | Visual | Audio | Haptic |
|---|---|---|---|---|
| 0.00 | **Reality crack** | Screen-wide hairline crack across the active bubble; colour drains 40 %; chromatic split flash (1 frame) | Glass crack + reverse cymbal | `tick` |
| 0.25 | **Sky turns** | Header gradient → storm purple; eclipse disc rises behind header; voxel ash starts falling | Sub drone 38 Hz fade-in | — |
| 0.60 | **Entity 303 levitates in** | Rises beside the active bubble, hood fluttering, crimson eye glow + red scythe hum | Choir stab + scythe whirr | `pulse` |
| 1.40 | **Crimson dash** | Anime speed-lines fill the frame; E303 crosses in 3 frames leaving a red ribbon trail; time-freeze 120 ms | Whoosh + 808 hit | `hit` |
| 1.55 | **Skeleton slain** 💀 | Skeleton splits along the slash; 40+ instanced bone voxels burst, bounce and settle **on top of the input bar** into a bone pile + skull; floating `💀 SLAIN` stamp | Bone clatter + **death chime** (minor 3rd bell) | `boom` |
| 2.40 | **Herobrine teleports** | White-eye flash ×2; appears in the upper sky layer; lightning aura crackles | Teleport zap + thunder roll | `tick` |
| 3.00 | **Grabs the Dragon** | Dragon swoops; Herobrine seizes it; blinding white-cyan storm, 6 branching arcs, full-screen 2-frame white-out (photosensitivity-limited) | Thunder crack + dragon roar | `rumble` |
| 4.20 | **Dragon falls** 🐉 | Dragon spirals down trailing purple Ender particles, bursts into an Ender explosion (purple voxel shards + portal ring) | Ender boom + 808 **sub drop** (sweep 60→28 Hz) | `boom` (long) |
| 5.20 | **Relic** | **Dragon Egg / Fallen Soul relic** drops into the top-right corner, pulsing faintly; header shows `SKELETON 💀 · DRAGON 💀` | Low bell | — |
| 5.60 | **Villain boss bars** | Minecraft-style boss bars slide in at top: `HEROBRINE ████████` `ENTITY 303 ████████` | Villain sting | — |
| 6.00 | **MAGIN-X mock line** | MAGIN-X (mastermind) speaks; Herobrine one-liner; E303 trash talk, as 3D speech plates near each villain | — | — |
| 6.50 | **Range Mode awakens** (§5) | Player Twin erupts in cyan-gold aura | Aura riser | `pulse` |

All timings run off one seeded timeline (`Siege.timeline(seed)`), so every phone plays the same
show. Late joiners seek into it.

---

## 4. Permadeath: `isSlain: true` until villain forfeit

**Rules (enforced in one place, `SiegeEngine.canAct(mob)`):**
- A slain mob **cannot act anywhere**: no arrows, no flying, no reactions, no referee
  performances, no WorldDirector manual triggers (the button shows `💀 Slain by Entity 303 · 3m ago`).
- The 3D bodies **persist**: the bone pile stays on the input bar (it shifts with the keyboard),
  the relic stays in the corner, and both are greyed out and muted.
- The **Mob Brains panel** shows them desaturated with a crossed-out heartbeat line and a
  "Revives when villains forfeit" tooltip.
- Mob reactions that would have used them are re-routed to survivors (e.g. a Skeleton trick shot
  becomes a Golem crate-throw).

**Forfeit conditions** (whichever comes first):
1. **Defeat**: both villain HP bars reach 0 from Player Twin + hero damage (§8).
2. **Cool-down**: tension stays < 25 for 4 minutes of active chat, or there are no messages for
   30 minutes. The villains get bored ("…this chat is beneath me.").
3. **Hard cap**: 24 h max, so a chat is never stuck in a siege forever.

**Forfeit cinematic:** villains glitch (RGB tearing, voxel dissolve), glitch smoke, a huge
`VILLAIN FORFEIT` banner slams down. Then a **golden resurrection beam** from the sky: the bone
pile reassembles bone by bone (reverse physics replay), the relic cracks and the Dragon bursts out
of the egg with a roar, and the squad celebrates. Everyone who dealt damage gets Aura.

---

## 5. Player Twin: RANGE MODE

**The Twin:** each user's 3D digital avatar, built from the existing humanoid rig in `voxkit.js`.
- Customisation (v1): skin tone, hair, shirt/pants colours, visor colour, and a weapon skin
  (Enchanted Bow / Energy Cannon / Trident). It's stored in the profile, so other phones render
  your Twin correctly.
- Auto-generated default from your profile colour and name hash, so it works with zero setup.

**Range Mode activation** (when any ally is slain): the Twin rises from the bottom edge in a
blazing **cyan-gold aura** (flame tongues + rising sparks), the visor lights up, and the floating
bow/cannon materialises with an enchant-glint shimmer.

**Amplifying the user — every message you send during a siege:**
1. **Holographic Megaphone wave**: a 3D cone projects from the Twin toward your bubble, and
   concentric aura rings ripple through it (the bubble briefly scales 1.04 with a gold rim).
2. **Witty backup**: MAGIN-X's hero-side voice (the *Twin echo*) adds one short line backing your
   point. It's batched into the same Director call, so there's no extra request.
3. **Golden beam**: the Twin fires a long-range charged beam at a villain. **Damage = message
   grade** (§10). A 💯 REAL or 🔥 SAVAGE message is a crit; 💀 MID barely tickles (the villain
   laughs).
4. **Combo chain**: 3 strong messages within 60 s → **Overcharge**: a triple beam plus camera
   push-in.

**Multiplayer:** every member gets their own Twin. Up to 4 Twins render at once; extras appear as
glowing silhouettes.

---

## 6. Physical 3D Chat Boxes 📦

**Two kinds of box:**
- **Message Crates**: a thin `BoxGeometry` mirror of each *visible* Compose bubble (exact rect,
  synced every frame from `MobDirector` bounds; invisible collider + a subtle voxel edge glow
  during sieges).
- **Supply Crates / Obsidian Blocks**: spawned props (from MAGIN-X's drops, Villager trades, or
  big hits) that physically live in the scene.

**Physics:** a tiny custom engine (AABB + gravity + restitution + friction, sleeping bodies,
≤ 24 dynamic bodies). No heavy library, so it stays cheap on low-end phones.

**What the squad does with them:**
| Actor | Box action |
|---|---|
| Player Twin | Jumps onto message crates for higher firing angle; ducks behind them when a villain charges |
| Iron Golem | Rips a supply crate off the stack and **hurls** it (arc + spin) at Herobrine |
| Wild Creeper | Kicks a crate; TNT knockback launches a stack into Entity 303 |
| Warden | Sonic Boom shoves every crate on screen outward (torus shockwave) |
| Allay | Lifts a crate as a floating shield in front of the Twin |
| Villains | Herobrine's lightning wall blocks crates mid-air; E303 slices crates in half (voxel split) |

**Real bubble reactions:** every physical impact on a message crate sends
`impact(msgId, force, dir)` to Compose, and the real bubble **shakes, tilts (±4°) and bounces**
with a spring (`graphicsLayer`). It never moves the text permanently and never blocks taps.

---

## 7. The 11 brains: personalities and battle roles

One **Director prompt** per beat returns strict JSON:
`{ "lines": [{ "who": "herobrine", "text": "…", "action": "lightning_wall" }, …], "grade": "SAVAGE", "damage": {...} }`.
That's one request per beat (≈ 1–2 s on Kilo free). Offline or rate-limited → curated line banks
per character × situation (200+ lines), so the show never stalls.

| # | Brain | Side | Personality | Battle role |
|---|---|---|---|---|
| 1 | **MAGIN-X** | Villain mastermind | Perfectionist, theatrical, created by Absolute Magin; mocks the fallen | Buffs villains (+armour aura), calls the shots, roasts slain mobs ("bones make a lovely rug") |
| 2 | **Herobrine** | Villain | Cold, silent, god-complex; 6-word one-liners max | Lightning walls to shield E303, teleport strikes, the grab-and-execute |
| 3 | **Entity 303** | Villain | Fast, cocky, ruthless trash-talker | Mocks *the message* (never the person's identity), scythe dashes, double-team combos with Herobrine |
| 4 | **Player Twin echo** | Hero | Your hype-man, smart and loyal | Amplifies your words, backup lines, beam calls |
| 5 | **Warden** | Hero | Ancient, blind, senses vibrations | Sonic Booms (pierce lightning walls), shoves crates |
| 6 | **Iron Golem** | Hero | Gentle tank, protective | Tanks hits for the Twin, hurls crates, hands a poppy to the MVP |
| 7 | **Sunglasses Creeper** | Hero | Too cool, GTA swagger | Lowrider drive-by distraction (villains look away → damage window ×1.5) |
| 8 | **Wild Creeper** | Hero | Chaos gremlin | TNT knockback, kicks crate stacks |
| 9 | **Villager** | Hero | Merchant, "HRMMM?!" | Emerald healing buffs, sells Totems mid-fight |
| 10 | **Allay** | Hero | Sweet, musical | Shields the Twin, carries crates, revive-assist during resurrection |
| 11 | **Skeleton & Ender Dragon** | Hero (fallen) | Ghost lines from the relic/bone pile ("…avenge me…") | Dead until forfeit; come back blazing in the resurrection |

**Villain teamwork patterns:** *Shield & Strike* (Herobrine walls, E303 slashes through a gap),
*Buff Chain* (MAGIN-X armour + Herobrine storm = 2× damage window), *Taunt Bait* (E303 mocks your
message; if you reply savage within 20 s you crit).

**Tone rules (hard-coded in the prompt):** villains roast **vibes, arguments and plays**, never
appearance, identity, family or anything sensitive. If someone is genuinely upset (`MaginEmotion`
empathy trigger), villains back off and the siege pauses.

---

## 8. Combat system

- **Villain HP**: 1000 each, scaled by members (×1 solo … ×2.5 for 6+), so group chats get epic
  fights.
- **Damage sources**: Twin beams (grade-based: MID 10, CAP 0 + villain heals 20, COOL 40, REAL 70,
  SAVAGE 90, GODLIKE 200), hero abilities (cooldown-based, auto-triggered by events), crates
  (30–60), the Sunglasses window ×1.5.
- **Villain attacks** (every ~45 s or on weak messages): slash a random message crate (bubble
  shakes hard), lightning strike on a Twin (charge reset), "Null Field" (all FX desaturate for
  10 s).
- **ENRAGE at 50 %**: Herobrine unlocks *Null Form* (eyes bleed white light, sky inverts); E303
  summons 3 shadow clones (each takes one hit).
- **MVP**: most damage gets the crown, `+500 Aura`, and their Twin gets the victory pose in the
  forfeit cinematic.
- **Last Stand** (solo user, villains > 70 % after 3 min): Golem and Warden sacrifice their turn to
  give the Twin a one-time **Ultimate**: a full-screen aura nova, the same energy as the film's
  aura-awakening scene.

---

## 9. Aura Mode FX: "tons", without lag

### 9.1 FX layers (bottom → top)
1. **Sky/biome tint**: storm purple during the siege, gold during Range Mode, Ender violet after
   the Dragon dies.
2. **3D aura flames**: instanced flame tongues + additive shell (shader: noise-scrolled alpha),
   swirling around the Twin and the villains.
3. **Voxel particles**: rising XP orbs (green), emeralds (Villager), gold sparks, bone dust, Ender
   shards. **One `InstancedMesh` per type**, pooled.
4. **Electric arcs**: recursive midpoint-displacement bolts, regenerated every 2 frames, additive.
5. **3D grade stamps**: extruded voxel words (`COOL`, `CAP`, `SAVAGE`, `REAL`, `MID`, `GODLIKE`)
   that slam in with spring overshoot, spin, then shatter into voxels.
6. **Canvas 2D anime speed-lines**: radial / directional, drawn on a cheap 2D canvas over the GL
   canvas.
7. **Post FX (only during flashes)**: chromatic aberration + radial blur in one tiny full-screen
   pass. Off the rest of the time, so it costs nothing at idle.
8. **Camera**: shake (trauma model), punch-in, time-freeze frames, impact frames (2-tone
   black/white).

### 9.2 Audio: 808 & Web Audio synth (no files)
- **808 sub drop**: sine 60→28 Hz pitch sweep + soft clip + long decay, sidechained against the
  score.
- Layered SFX already exist in `mobs.js` (`Audio.*`); add: death chime, scythe whirr, teleport
  zap, Ender boom, resurrection choir, `VILLAIN FORFEIT` brass.
- Dynamic score: low ostinato during the siege that intensifies with tension; key change on
  ENRAGE.

### 9.3 Quality Governor (the anti-lag system)
- Measures real frame time (rolling 1 s). Tiers **S / A / B / C** auto-switch:

| | S (flagship) | A | B | C (your phone if it struggles) |
|---|---|---|---|---|
| Max particles | 4 000 | 2 000 | 900 | 350 |
| Arcs | 8 | 5 | 3 | 2 |
| Post FX | CA + radial blur | CA | flash only | none |
| Render scale | 1.0 | 0.85 | 0.7 | 0.6 |
| Shadows / flames | full | full | billboards | billboards |
| Target | 60 fps | 60 | 60 | 45–60 |

- Steps down within 0.5 s of a frame-time spike and steps back up slowly (hysteresis). The user
  can pin a tier in Settings.
- Everything is pooled: no allocations per frame, no GC hitches.

### 9.4 Haptics (bridge → `ChatImpact`)
New patterns: `slash` (2 sharp ticks), `deathKnell` (long low), `subDrop` (ramping), `beam`
(buzz while charging), `crateHit`, `forfeit` (triumphant triple). Synced to audio hits.

---

## 10. Live grading and vibe-shift scanner

Grades: 🧢 **CAP** · 😎 **COOL** · 🔥 **SAVAGE** · 💯 **REAL** · 💀 **MID**, plus new ones:
⚡ **GODLIKE** (rare, crit ×2), 🫡 **RESPECT** (heals allies), 🤡 **CLOWN** (self-own, villains
heal), 🧠 **BIG BRAIN** (unlocks a crate).

- **Instant grade** on-device (`MaginInstinct` rules + new features: length, reply-to, emoji
  density, caps ratio, wit markers). The cloud verdict upgrades it ~1 s later.
- **Silent by default**: grades feed damage, meters and the leaderboard. A **stamp appears only**
  for GODLIKE / SAVAGE crits / MID flops during a siege, or for VibeScanner peaks outside one.
- **Vibe-shift detector**: Δ(valence, arousal) across the last 3–5 messages. A sharp heat-up spikes
  Aura Mode; a sustained cool-down starts the forfeit timer.

---

## 11. Extra ideas: the big-dream list

1. **🎬 Film cutscenes in chat**: reuse the bundled film. The aura-awakening clip plays as a
   5-second full-screen cutscene when Range Mode first activates; the dawn squad shot plays on
   forfeit. It's free cinematic quality, already in the APK.
2. **📹 Battle Recap Reels**: auto-record the best 10 s of each siege (canvas `captureStream` +
   chat overlay) into a **9:16 MP4** with the score. One tap to share to WhatsApp, TikTok or
   Status. A viral loop.
3. **🧠 Villain grudges**: villains remember who beat them (`MaginMemoryCore`). Next ambush:
   "Back for round two, *[name]*? Your last roast was mid."
4. **🥚 Dragon Egg → Baby Dragon pet**: if the room wins 3 sieges, the relic hatches a baby
   dragon that lives in the chat header and grows with Aura.
5. **🌋 Biome takeovers**: the siege turns the chat into the Nether (lava-glow bubbles); a win
   turns it into a golden dawn desert for 10 minutes.
6. **💎 Emerald economy**: the Villager sells Totems of Undying (revive one mob early),
   Enchanted Arrows (+crit), and Obsidian walls (block one villain attack).
7. **🏆 Achievements and titles**: *Dragon Avenger*, *Untouchable* (win with no slain mobs),
   *Bone Collector*, *Godlike ×10*. They show as profile badges.
8. **👥 Raid roles**: in group chats the engine auto-assigns roles from chat style (the funny one
   = Jester buffer, the logical one = Sniper crits, the peacemaker = Healer).
9. **🛰️ Cross-chat invasions (later)**: villains defeated in one chat retreat and "invade" a
   friend's chat, carrying their HP bars, which links rooms into one universe.
10. **📸 AR continuation**: "Take it outside", where the siege continues in `ArBattle` with the
    rear camera; the villains stand in your real room.
11. **🗣️ Villain voices (optional)**: on-device TTS with pitched/filtered voices for the
    one-liners (Herobrine: low + reverb; E303: fast + distorted).
12. **🕹️ Director's console**: `WorldDirector` gets a SIEGE tab to trigger any beat (ambush,
    slay, enrage, forfeit, resurrection) for testing and showing off.
13. **📅 Events**: weekly *Blood Moon* (villains 2× HP, 2× Aura), *Herobrine's Birthday*, and a
    season pass of Twin skins.
14. **🎧 Adaptive music stems**: the siege score layers (drums when tension > 60, choir on
    ENRAGE, 808s on crits).

---

## 12. Architecture

```
assets/siege/
  siege.js        state-machine runner, seeded timeline, beat scheduler (late-join seek)
  cast.js         Twin rig, death poses, bone pile, relic, villain FX attachments (uses voxkit.js)
  physics.js      tiny AABB physics + message-crate mirroring
  fx.js           layered FX + Quality Governor + pools + post pass
  stamps.js       3D extruded grade words
  sfx.js          808 / death chime / Ender / choir synths (extends mobs.js Audio)
app/src/main/java/com/example/siege/
  SiegeEngine.kt      state, rules (canAct), meters, damage, forfeit; persistence + room sync
  SiegeDirectorAi.kt  one-call Director prompt → JSON lines/actions; line banks fallback
  SiegeBridge.kt      JS ⇄ Kotlin: impact(msgId), haptic(kind), state pushes
  TwinProfile.kt      avatar customisation + sync
  ui/SiegeHud.kt      boss bars, Mob Brains panel states, banners
  ui/BubbleImpact.kt  Compose shake/tilt/bounce springs per message
```

**Sync:** state transitions are written by the referee phone (versioned, last-writer-wins on
`version`), and every phone runs the deterministic timeline from `seed`. Damage events are
idempotent per `(msgId, source)`, like `AuraLedger`.

**Tests:** pure-Kotlin unit tests for the meter, `canAct`, damage, forfeit conditions, permadeath
persistence and resurrection. A JS harness (`tools/trailer-harness` style) renders the ambush
headless and checks the timeline beats.

---

## 13. Safety, comfort and controls

- **Settings → Siege**: Off / Chill / Full / **MAX** (default Full); haptics on/off; tier pin.
- **Photosensitivity**: no more than 3 flashes per second; white-outs are capped at 2 frames and
  0.85 opacity; a "Reduce flashing" switch.
- **Never blocks the chat**: touch-through overlay, input bar always usable, the keyboard pushes
  the bone pile.
- **Battery**: the siege idles at 30 fps when nothing is happening, and pauses when the app is in
  the background.
- **Kind roasting only**: see the tone rules in §7, plus an empathy pause.

---

## 14. Roadmap: each phase ships an APK

| Phase | Scope | Done when |
|---|---|---|
| **1. Siege core** | `SiegeEngine` state + meter + instant trigger + persistence/sync; ambush cinematic (E303 slays Skeleton, Herobrine kills Dragon); bone pile + relic; permadeath (`canAct`) everywhere; cool-down forfeit + resurrection; boss bars | Two phones see the same ambush, the dead mobs stay dead across restarts, and forfeit revives them |
| **2. Range Mode + Chat Boxes** | Twin rig + customisation, Range activation, megaphone wave, beams + grade damage, physics crates, squad box actions, Compose bubble impacts | Sending a savage message visibly damages a villain; crates fly; bubbles shake |
| **3. 11 Brains** | Director call (JSON), personas, villain teamwork patterns, Twin echo lines, line banks, ENRAGE, MVP, Last Stand | Each character speaks in-voice; works offline with line banks |
| **4. Aura Overdrive FX** | Full FX stack, Quality Governor, 3D stamps, post FX, 808 + score, haptic patterns | Steady 60 fps on a mid phone at tier A; your phone auto-settles without lag |
| **5. Big dreams** | Film cutscenes, Recap Reels, grudges, baby dragon, biomes, emerald shop, achievements, Director's console tab | Pick and choose; each is independent |

---

## 14b. Status

- **Phase 1 (Build #131):** ambush, permadeath, grading, hits, villain attacks, forfeit and resurrection.
- **Phase 2 "Ultimate edition" (Build #135):**
  - **HUD:** Compose boss bars with a damage trail, hit shake, floating damage numbers, and NULL FORM / CLONES tags.
  - **Buff chips:** Allay shield, Villager totem, Sunglasses drive-by ×1.5, my Overcharge combo pips, the damage leader 👑, and the counter-roast timer.
  - **Combat:** 3 strong hits in 60 s give an **Overcharge** (×1.5, triple beam). Each villain enrages at 50 %: Herobrine takes **Null Form** (sky zaps), Entity 303 summons **3 shadow clones** that soak hits (GODLIKE pierces them).
  - **Taunt bait:** reply REAL or better within 20 s for a ×2 crit.
  - **Last Stand ULTIMATE:** a solo fighter at 3 min gets −250 on both villains. The **MVP** gets +500 Aura.
  - **Squad abilities:** Golem crate hurl, Warden Sonic Boom (shoves crates and bubbles), Wild Creeper TNT, Allay shield (blocks one attack), Villager Totem (blocks one CAP heal), Sunglasses drive-by.
  - **3D:** physical supply crates (AABB physics landing on the chat bubbles, which then bounce), megaphone wave, additive aura flames, voxel InstancedMesh grade stamps, speed lines, and voxel corner studs on the 3D chat boxes.
  - **Emotion-gated:** MAGIN-X's savage level sets villain attack frequency (every 2nd, 3rd or 4th beat) and taunt tone. MAGIN-X roasts the villains when savage, and villains only laugh at MID messages when MAGIN-X is savage.
  - **Tests:** `SiegePhase2Test` covers the pure rules in `SiegeMath`.
- **Phase 3 "Every character's personality" (Build #136):**
  - **SiegeDirector:** on-device, instant casting and pacing. It picks the beat's top event (Ultimate > Enrage > Crit > Overcharge > Godlike > villain teamwork > attacks > squad > hits). Each line is still written by that character's OWN brain.
  - **Pacing:** per-character cooldowns (MAGIN 10 s; Herobrine, E303 and Twin 12 s; the others 20 s) and a lines-per-minute budget from the intensity slider (9 / 6 / 3).
  - **Banter chains:** the other side answers the first line, and the reply's brain is shown that line verbatim. Villain lines are answered by MAGIN-X, the Twin or the Sunglasses Creeper; hero hype by the hurt villain; partner villains needle each other.
  - **Villain teamwork:** a ⚡ **lightning wall** (Herobrine shields E303 and absorbs one hit; GODLIKE and the Warden's Sonic Boom break it), 🌩️ **storm armour** (human hits do ½ damage for 20 s) and the **DOUBLE TEAM** strike (both villains hit one message, then a ×2 counter window). Frequency follows MAGIN-X's savage level (every 5, 7 or 9 beats).
  - **Twin echo:** the Player Twin hype-mans the actual words of a strong message (≥70 dmg, 25 s gap).
  - **Ghost whispers:** the slain Skeleton or Dragon speaks every 6 beats from the bone pile or egg relic, with soul wisps.
  - **Offline banks:** `SiegeLineBank` plus the bigger `Lines`, 200+ curated lines.
  - **Speech plates:** speaker name header plus 3 wrapped lines with a tail (was 26 characters on one line).
  - **HUD chips:** ⚡ Wall and 🌩️ ½ dmg countdown.
  - **Tests:** `SiegePhase3Test` (priority, chains, cooldowns, budget, ghost cadence, echo gap, armour, banks).

## 15. Decisions needed from you

1. **Sync scope**: should the siege be room-wide (everyone sees the same battle, my
   recommendation) or personal per phone?
2. **Default intensity**: Full (my recommendation) or MAX?
3. **Herobrine's brain**: OK to use NVIDIA `deepseek-v3` when a key exists, otherwise the free
   chain? (g4f.space is dead.)
4. **Twin look**: auto-generated from the profile first, with a customiser in phase 2?
5. **Permadeath cap**: 24 h auto-forfeit OK?
6. **Start with phase 1 now?**
