package com.agorevski.haymaker.game

import com.agorevski.haymaker.motion.Hand.LEFT
import com.agorevski.haymaker.motion.Hand.RIGHT
import com.agorevski.haymaker.motion.PunchTarget
import com.agorevski.haymaker.motion.PunchType
import com.agorevski.haymaker.pixelart.Accessory
import com.agorevski.haymaker.pixelart.ArenaStyle
import com.agorevski.haymaker.pixelart.BodyType
import com.agorevski.haymaker.pixelart.BoxerLook
import com.agorevski.haymaker.pixelart.FacialHair
import com.agorevski.haymaker.pixelart.HairStyle
import com.agorevski.haymaker.game.Attacks.body
import com.agorevski.haymaker.game.Attacks.hook
import com.agorevski.haymaker.game.Attacks.jab
import com.agorevski.haymaker.game.Attacks.overhead
import com.agorevski.haymaker.game.Attacks.signature
import com.agorevski.haymaker.game.Attacks.straight
import com.agorevski.haymaker.game.Attacks.sweep
import com.agorevski.haymaker.game.Attacks.uppercut

/** League metadata for career mode. */
data class League(val index: Int, val name: String, val beltName: String, val description: String)

/** A roster entry: static profile + its unique behavior. */
data class RosterEntry(val profile: OpponentProfile, val behavior: OpponentBehavior)

/**
 * All original opponents (career order). Every fighter, name, line and gimmick here is original
 * satire created for Haymaker.
 */
object OpponentRoster {

    val leagues: List<League> = listOf(
        League(0, "Rookie Circuit", "Tin Can Belt", "Strip-mall gyms, folding chairs, and a ring that smells like feet."),
        League(1, "Regional Rumble", "Brass Knuckle Belt", "County fairs, carnival tents and the occasional bowling alley."),
        League(2, "National Showdown", "Golden Mouthguard Belt", "Prime time TV, sponsors, and a lot of questionable merchandise."),
        League(3, "World Circuit", "Platinum Planet Belt", "Stadiums, casinos and rooftops on six continents."),
        League(4, "Legends League", "Undisputed Haymaker Crown", "The old guard, the impossible, and the final boss."),
    )

    private fun c(hex: Long) = hex.toInt()

    private fun look(
        body: BodyType, skin: Long, hair: HairStyle, hairColor: Long, facial: FacialHair, trunks: Long, stripe: Long,
        gloves: Long, shoes: Long, acc: Accessory, accColor: Long, eye: Long = 0xFF000000, sig: String = "",
    ) = BoxerLook(body, c(skin), hair, c(hairColor), facial, c(trunks), c(stripe), c(gloves), c(shoes), acc, c(accColor), c(eye), sig)

    private fun pat(id: String, vararg s: String, weight: Int = 1, rounds: IntRange = 1..99, minHealth: Float = 0f,
                    maxHealth: Float = 1f, min: Difficulty = Difficulty.EASY, afterKd: Boolean = false, gap: Long = 250) =
        AttackPattern(id, steps(*s, gap = gap), weight, rounds, minHealth, maxHealth, min, afterKd)

    val entries: List<RosterEntry> = listOf(
        // ======================================================================= LEAGUE 0
        RosterEntry(
            OpponentProfile(
                id = "gus_pemberton", name = "Gus Pemberton", nickname = "The Paperboy",
                hometown = "Dimwick Falls",
                bio = "Gus delivered newspapers for 22 years and never once hit a porch. Now he's decided punching " +
                    "people is 'basically the same motion'. Undefeated in fights he has described to his mom.",
                style = "Slow, honest wind-ups. Throws wide hooks and finishes with a giant overhand when he's rattled.",
                look = look(BodyType.SKINNY, 0xFFF2C6A0, HairStyle.MULLET, 0xFFB5651D, FacialHair.NONE, 0xFF3A7BD5, 0xFFFFFFFF,
                    0xFFE04030, 0xFF8B5A2B, Accessory.HEADBAND, 0xFFFFE066, sig = "newsboy"),
                arena = ArenaStyle.GYM, league = 0, difficultyRating = 1,
                introLine = "Extra! Extra! Read all about your defeat!",
                taunts = listOf("Hot off the press: you're slow!", "I've been bitten by scarier dogs.", "This'll be on page one... of the obituaries!", "Delivery for: YOUR FACE."),
                victoryLine = "Stop the presses! Gus wins one!",
                defeatLine = "Cancel my subscription... to consciousness...",
                signatureMove = "Front Page Haymaker",
                vulnerabilityHint = "Guards his face but forgets his belly. When he rears back for the Front Page Haymaker, slip it and he's wide open.",
            ),
            OpponentBehavior(
                id = "gus_pemberton", maxHealth = 100f,
                attacks = listOf(
                    jab(LEFT, 750, 4f, name = "Rolled-Up Jab"),
                    hook(LEFT, 1000, 8f, name = "Paper Route Hook"),
                    hook(RIGHT, 1000, 8f, name = "Delivery Hook"),
                    body(RIGHT, 950, 7f, name = "Doorstep Dig"),
                    signature(overhead(RIGHT, 1100, 12f), "front_page", "Front Page Haymaker", telegraphMs = 1500, damage = 18f, recoveryMs = 1800),
                ),
                patterns = listOf(
                    pat("jab", "jab_l", weight = 3),
                    pat("jab_hook", "jab_l", "hook_r", weight = 3),
                    pat("hook", "hook_l", weight = 2),
                    pat("dig", "body_r", weight = 2),
                    pat("headline", "front_page", weight = 2, maxHealth = 0.75f),
                    pat("double", "jab_l", "~hook_l", "hook_r", min = Difficulty.HARD),
                    pat("comeback", "hook_l", "hook_r", "front_page", afterKd = true, weight = 2),
                ),
                idleMinMs = 1300, idleMaxMs = 2300,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.55f, blockUnguarded = 0f, dodge = 0.03f, flurryLimit = 4),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.3f),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "biff_lowry", name = "Biff Lowry", nickname = "The Influencer",
                hometown = "Clout County",
                bio = "Biff has 4 million followers and 0 completed rounds. He livestreams every fight and stops " +
                    "mid-bout to ask chat to like and subscribe. His ring light gets its own entrance music.",
                style = "Flashy jab-jab-pose combos. Takes selfies constantly — and every selfie is a free shot.",
                look = look(BodyType.ATHLETIC, 0xFFD9A47A, HairStyle.POMPADOUR, 0xFFF5D76E, FacialHair.NONE, 0xFFFF4FA3, 0xFF00E5FF,
                    0xFF00E5FF, 0xFFFFFFFF, Accessory.SUNGLASSES, 0xFF101010, sig = "phone"),
                arena = ArenaStyle.CLUB, league = 0, difficultyRating = 2,
                introLine = "What's up fight fam! Smash that bell!",
                taunts = listOf("Hold on, I'm going live.", "Say 'cheese'! ...You look tired.", "Chat says you're mid.", "This is gonna go SO viral."),
                victoryLine = "Clip it! CLIP IT!",
                defeatLine = "Don't... forget... to subscribe...",
                signatureMove = "Viral Double Jab",
                vulnerabilityHint = "Punish every selfie. He taunts after you miss — so don't swing wild, just wait for the pose.",
            ),
            OpponentBehavior(
                id = "biff_lowry", maxHealth = 105f,
                attacks = listOf(
                    jab(LEFT, 680, 4f, name = "Swipe Jab"),
                    jab(RIGHT, 680, 4f, name = "Swipe Jab"),
                    straight(RIGHT, 820, 7f, name = "Hashtag Cross"),
                    signature(jab(LEFT, 700, 6f), "viral", "Viral Double Jab", telegraphMs = 1200, damage = 12f, recoveryMs = 1400),
                ),
                patterns = listOf(
                    pat("jab_jab", "jab_l", "jab_r", weight = 3, gap = 180),
                    pat("cross", "straight_r", weight = 2),
                    pat("one_two", "jab_l", "straight_r", weight = 2),
                    pat("viral", "viral", "jab_r", weight = 1, maxHealth = 0.8f),
                    pat("content", "jab_l", "~jab_r", "straight_r", "jab_l", min = Difficulty.HARD),
                ),
                idleMinMs = 1100, idleMaxMs = 2000,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.4f, blockUnguarded = 0.1f, dodge = 0.12f, flurryLimit = 3),
                taunt = TauntProfile(chancePerSec = 0.18f, durationMs = 1600, onPlayerWhiff = 0.6f),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "doughboy_delgado", name = "Ramon Delgado", nickname = "Doughboy",
                hometown = "Crustbury",
                bio = "A third-generation baker who kneads 400 pounds of dough every morning. Insists carbs are a " +
                    "performance enhancer. Gets winded climbing into the ring but punches like a rolling pin.",
                style = "Heavy body shots that drain him fast. Push him and he runs out of gas — then he's dough.",
                look = look(BodyType.HEAVY, 0xFFC68642, HairStyle.BALD, 0xFF000000, FacialHair.MUSTACHE, 0xFFFFFFFF, 0xFFE8A33D,
                    0xFFF5DEB3, 0xFF5A3A1A, Accessory.CHEF_HAT, 0xFFFFFFFF, sig = "flour"),
                arena = ArenaStyle.GYM, league = 0, difficultyRating = 2,
                introLine = "Fresh out of the oven and ready to rise!",
                taunts = listOf("You're half-baked!", "I knead a nap... after I flatten you.", "Smells like burnt toast in here. It's you.", "Proof's in the pudding!"),
                victoryLine = "Another one bites the crust!",
                defeatLine = "I think... I'm... overproofed...",
                signatureMove = "Rolling Pin Combo",
                vulnerabilityHint = "Every punch costs him. Block the body shots, survive the Rolling Pin, then feast while he's winded.",
            ),
            OpponentBehavior(
                id = "doughboy_delgado", maxHealth = 120f,
                attacks = listOf(
                    body(LEFT, 900, 8f, name = "Dough Punch"),
                    body(RIGHT, 900, 8f, name = "Dough Punch"),
                    hook(RIGHT, 1050, 10f, name = "Baguette Hook"),
                    signature(body(LEFT, 1000, 9f), "rolling_pin", "Rolling Pin Combo", telegraphMs = 1400, damage = 16f, recoveryMs = 1600),
                ),
                patterns = listOf(
                    pat("body_l", "body_l", weight = 3),
                    pat("body_r", "body_r", weight = 3),
                    pat("two_body", "body_l", "body_r", weight = 2),
                    pat("baguette", "body_r", "hook_r", weight = 2),
                    pat("rolling", "rolling_pin", "body_r", weight = 1, maxHealth = 0.85f),
                    pat("batch", "body_l", "body_r", "body_l", "hook_r", min = Difficulty.NORMAL),
                ),
                idleMinMs = 1000, idleMaxMs = 1800,
                defense = DefenseProfile(GuardStance.LOW, blockGuarded = 0.6f, blockUnguarded = 0.05f, dodge = 0f, flurryLimit = 5),
                stamina = StaminaProfile(max = 60f, regenPerSec = 4f, tiredMs = 3500),
                taunt = TauntProfile(chancePerSec = 0.03f, onPlayerWhiff = 0.15f),
                gimmicks = setOf(Gimmick.STAMINA_HOG),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "percival_knuckles", name = "Percival Knuckles", nickname = "The Professor",
                hometown = "Upper Tweedington",
                bio = "Holds a PhD in Theoretical Pugilism and has never been hit, mostly because he's never been in a " +
                    "fight. He switches guard every few seconds 'to keep the data unbiased'.",
                style = "Alternates high and low guard on a strict schedule. Watch his hands and hit whatever he isn't covering.",
                look = look(BodyType.SKINNY, 0xFFFFE0C4, HairStyle.BALD, 0xFF999999, FacialHair.GOATEE, 0xFF5B3A29, 0xFFC0A060,
                    0xFF7A4E2D, 0xFF2B1B0E, Accessory.SUNGLASSES, 0xFFC0C0C0, sig = "glasses"),
                arena = ArenaStyle.CLUB, league = 0, difficultyRating = 3,
                introLine = "According to my calculations, you will lose in 3.2 rounds.",
                taunts = listOf("Fascinating. Your form is... wrong.", "I've peer-reviewed sturdier jaws.", "Pop quiz! What's an uppercut? Too late.", "Hypothesis: you're out of shape."),
                victoryLine = "As predicted. Please cite me.",
                defeatLine = "This... requires further research...",
                signatureMove = "Pop Quiz Uppercut",
                vulnerabilityHint = "He swaps guard high/low every few seconds like clockwork. Hit the open zone. Slip — don't duck — the Pop Quiz.",
            ),
            OpponentBehavior(
                id = "percival_knuckles", maxHealth = 110f,
                attacks = listOf(
                    jab(LEFT, 700, 5f, name = "Footnote Jab"),
                    straight(RIGHT, 850, 8f, name = "Thesis Cross"),
                    body(LEFT, 850, 7f, name = "Appendix Jab"),
                    signature(uppercut(RIGHT, 1000, 12f), "pop_quiz", "Pop Quiz Uppercut", telegraphMs = 1350, damage = 17f, recoveryMs = 1500),
                ),
                patterns = listOf(
                    pat("jab", "jab_l", weight = 2),
                    pat("lecture", "jab_l", "straight_r", weight = 3),
                    pat("appendix", "body_l", "straight_r", weight = 2),
                    pat("quiz", "pop_quiz", weight = 2, maxHealth = 0.9f),
                    pat("seminar", "jab_l", "body_l", "~straight_r", "pop_quiz", min = Difficulty.HARD),
                ),
                idleMinMs = 1200, idleMaxMs = 2100,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.85f, blockUnguarded = 0f, dodge = 0.02f, flurryLimit = 4, stanceSwitchMs = 3500),
                taunt = TauntProfile(chancePerSec = 0.04f, onPlayerWhiff = 0.35f),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "lil_tank", name = "Tiny Tremblay", nickname = "Lil' Tank",
                hometown = "Short Hills Trailer Park",
                bio = "Four foot eleven of pure grudge. Former mascot for a minor-league hockey team that fired him for " +
                    "'excessive enthusiasm'. Rookie Circuit champion by default after the last champ moved away.",
                style = "Keeps his guard low and launches uppercuts from the basement. Title holder of the Rookie Circuit.",
                look = look(BodyType.SHORT, 0xFF8D5524, HairStyle.MOHAWK, 0xFF22CC44, FacialHair.SIDEBURNS, 0xFF111111, 0xFF22CC44,
                    0xFF22CC44, 0xFF111111, Accessory.HEADGEAR, 0xFF22CC44, sig = "mascot"),
                arena = ArenaStyle.ARENA, league = 0, difficultyRating = 3,
                introLine = "Look down here, chump! No — further down!",
                taunts = listOf("Big guys fall harder!", "I'll punch your kneecaps' kneecaps.", "Get down here and say that!", "Short fuse, long memory!"),
                victoryLine = "Who's short now?! ...Still me. But you're DOWN.",
                defeatLine = "I... was... robbed... of height...",
                signatureMove = "Basement Rocket",
                vulnerabilityHint = "His guard is always low — headshots land. Never duck his uppercuts; slip to the side.",
            ),
            OpponentBehavior(
                id = "lil_tank", maxHealth = 125f,
                attacks = listOf(
                    uppercut(LEFT, 900, 11f, name = "Hop Uppercut"),
                    uppercut(RIGHT, 900, 11f, name = "Hop Uppercut"),
                    body(LEFT, 800, 7f, name = "Shin Dig"),
                    signature(uppercut(RIGHT, 1100, 14f), "basement_rocket", "Basement Rocket", telegraphMs = 1450, damage = 20f, recoveryMs = 1700),
                ),
                patterns = listOf(
                    pat("up_l", "upper_l", weight = 3),
                    pat("up_r", "upper_r", weight = 3),
                    pat("dig_up", "body_l", "upper_r", weight = 2),
                    pat("rocket", "basement_rocket", weight = 2, maxHealth = 0.8f),
                    pat("elevator", "upper_l", "upper_r", weight = 1, min = Difficulty.NORMAL),
                    pat("launch", "body_l", "~upper_l", "upper_r", "basement_rocket", min = Difficulty.EXPERT),
                ),
                idleMinMs = 1100, idleMaxMs = 1900,
                defense = DefenseProfile(GuardStance.LOW, blockGuarded = 0.75f, blockUnguarded = 0.05f, dodge = 0.06f, flurryLimit = 4),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.3f),
                gimmicks = setOf(Gimmick.ENRAGE),
                getUps = 2,
            ),
        ),

        // ======================================================================= LEAGUE 1
        RosterEntry(
            OpponentProfile(
                id = "marvelous_mortimer", name = "Mortimer Vance", nickname = "The Marvelous",
                hometown = "Prestidigitation Pier",
                bio = "A carnival magician whose only working trick is making his opponents' confidence disappear. " +
                    "He fakes punches the way he fakes card tricks: constantly and with jazz hands.",
                style = "Feints galore. Half of what he starts never arrives — learn the tell of the real thing.",
                look = look(BodyType.SKINNY, 0xFFEEDDCC, HairStyle.LONG, 0xFF1B1B1B, FacialHair.HANDLEBAR, 0xFF5A0F8A, 0xFFFFD700,
                    0xFF5A0F8A, 0xFF101010, Accessory.TOP_HAT, 0xFF151515, eye = 0xFF7A1FA2, sig = "magician"),
                arena = ArenaStyle.CARNIVAL, league = 1, difficultyRating = 4,
                introLine = "Pick a card! Any card! ...It's the K.O. card.",
                taunts = listOf("Is THIS your jaw?", "Ta-da! You missed!", "Nothing up my sleeves... except PAIN.", "For my next trick: your nap!"),
                victoryLine = "And for my final trick... you vanish from the rankings!",
                defeatLine = "The... rabbit... was supposed to... help...",
                signatureMove = "Now You See It",
                vulnerabilityHint = "Most of his wind-ups are fakes. Don't flinch early. His sweeping 'Now You See It' must be ducked.",
            ),
            OpponentBehavior(
                id = "marvelous_mortimer", maxHealth = 130f,
                attacks = listOf(
                    jab(LEFT, 650, 5f, name = "Sleight Jab"),
                    hook(RIGHT, 900, 10f, name = "Card Flick Hook"),
                    hook(LEFT, 900, 10f, name = "Card Flick Hook"),
                    signature(sweep(1200, 14f), "now_you_see_it", "Now You See It", telegraphMs = 1500, damage = 20f, recoveryMs = 1800),
                ),
                patterns = listOf(
                    pat("fake_jab", "~jab_l", "hook_r", weight = 3),
                    pat("fake_hook", "~hook_l", "jab_l", weight = 2),
                    pat("honest", "hook_l", weight = 2),
                    pat("vanish", "~hook_r", "now_you_see_it", weight = 2, maxHealth = 0.85f),
                    pat("illusion", "~jab_l", "~hook_r", "hook_l", "~jab_l", "hook_r", min = Difficulty.HARD),
                ),
                idleMinMs = 1000, idleMaxMs = 1800,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.5f, blockUnguarded = 0.1f, dodge = 0.22f, flurryLimit = 3),
                taunt = TauntProfile(chancePerSec = 0.06f, onPlayerWhiff = 0.5f),
                feintTendency = 2.0f,
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "sgt_klaxx", name = "Bruno Klaxx", nickname = "The Drill Sergeant",
                hometown = "Fort Yellsworth",
                bio = "Retired from the army after his voice registered on seismographs. Counts every punch out loud. " +
                    "Each round he picks up the tempo because 'the enemy will not wait for you, maggot'.",
                style = "Metronome 1-2 rhythms that speed up every round. Learn the cadence.",
                look = look(BodyType.ATHLETIC, 0xFF6B4226, HairStyle.BUZZ, 0xFF202020, FacialHair.NONE, 0xFF4B5320, 0xFF8F9779,
                    0xFF4B5320, 0xFF000000, Accessory.BANDANA, 0xFF4B5320, sig = "dogtags"),
                arena = ArenaStyle.GYM, league = 1, difficultyRating = 4,
                introLine = "DROP AND GIVE ME TEN... ROUNDS!",
                taunts = listOf("ONE! TWO! YOU'RE THROUGH!", "Is that a guard or a SALUTE?", "My grandma punches harder and she's a TANK commander!", "LEFT! RIGHT! GOODNIGHT!"),
                victoryLine = "DISMISSED!",
                defeatLine = "Permission... to... lie down...",
                signatureMove = "Boot Camp Barrage",
                vulnerabilityHint = "Always 1-2, 1-2. He speeds up every round, but the rhythm never changes. Counter on the 'two'.",
            ),
            OpponentBehavior(
                id = "sgt_klaxx", maxHealth = 135f,
                attacks = listOf(
                    jab(LEFT, 600, 5f, name = "Cadence Jab"),
                    straight(RIGHT, 700, 8f, name = "Cadence Cross"),
                    body(LEFT, 750, 7f, name = "Push-Up Dig"),
                    signature(straight(RIGHT, 900, 10f), "boot_camp", "Boot Camp Barrage", telegraphMs = 1300, damage = 16f, recoveryMs = 1500),
                ),
                patterns = listOf(
                    pat("one_two", "jab_l", "straight_r", weight = 4, gap = 200),
                    pat("one_two_body", "jab_l", "straight_r", "body_l", weight = 2, gap = 200),
                    pat("barrage", "jab_l", "boot_camp", weight = 2, maxHealth = 0.8f, gap = 200),
                    pat("double_time", "jab_l", "straight_r", "jab_l", "straight_r", min = Difficulty.NORMAL, gap = 200),
                ),
                idleMinMs = 1000, idleMaxMs = 1600,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.65f, blockUnguarded = 0.15f, dodge = 0.05f, flurryLimit = 3),
                taunt = TauntProfile(chancePerSec = 0.04f, onPlayerWhiff = 0.2f),
                gimmicks = setOf(Gimmick.ESCALATES),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "chef_boulette", name = "Ramone Boulette", nickname = "Chef Flambé",
                hometown = "Petit Saucepan",
                bio = "A celebrity chef banned from 14 cooking shows for setting the judges' eyebrows on fire. He " +
                    "treats every opponent like an undercooked soufflé: with contempt and excessive heat.",
                style = "Simmers patiently, then boils over when hurt — faster and angrier below a third of his health.",
                look = look(BodyType.HEAVY, 0xFFF1C27D, HairStyle.PONYTAIL, 0xFF3B2314, FacialHair.HANDLEBAR, 0xFFFFFFFF, 0xFFD62828,
                    0xFFD62828, 0xFF222222, Accessory.CHEF_HAT, 0xFFFFFFFF, sig = "apron"),
                arena = ArenaStyle.CASINO, league = 1, difficultyRating = 5,
                introLine = "Tonight's special: knuckle sandwich, served RARE!",
                taunts = listOf("Your technique is... how you say... raw.", "Back to the kitchen with you!", "Needs more salt. And more SKILL.", "Mise en place? More like mise en FACE."),
                victoryLine = "Chef's kiss! Mwah!",
                defeatLine = "Mon dieu... the soufflé... has fallen...",
                signatureMove = "Flambé Flurry",
                vulnerabilityHint = "Calm at first. When he's hurt he boils over — faster, but sloppier recoveries. Keep your guard up for the flurry.",
            ),
            OpponentBehavior(
                id = "chef_boulette", maxHealth = 140f,
                attacks = listOf(
                    jab(RIGHT, 650, 5f, name = "Whisk Jab"),
                    hook(LEFT, 850, 10f, name = "Skillet Hook"),
                    body(RIGHT, 800, 8f, name = "Tenderizer"),
                    signature(hook(RIGHT, 900, 9f), "flambe", "Flambé Flurry", telegraphMs = 1250, damage = 15f, recoveryMs = 1700),
                ),
                patterns = listOf(
                    pat("simmer", "jab_r", weight = 2, minHealth = 0.35f),
                    pat("saute", "jab_r", "hook_l", weight = 3),
                    pat("tenderize", "body_r", "body_r", weight = 2, gap = 300),
                    pat("flambe", "jab_r", "flambe", weight = 2, maxHealth = 0.7f),
                    pat("boil", "hook_l", "body_r", "flambe", maxHealth = 0.35f, weight = 3, min = Difficulty.NORMAL),
                    pat("boil_easy", "hook_l", "flambe", maxHealth = 0.35f, weight = 2),
                ),
                idleMinMs = 1300, idleMaxMs = 2200,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.6f, blockUnguarded = 0.15f, dodge = 0.05f, flurryLimit = 4),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.3f),
                gimmicks = setOf(Gimmick.ENRAGE),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "duke_fitzsmythe", name = "Wellington Fitz-Smythe III", nickname = "The Duke",
                hometown = "Snobsbury Manor",
                bio = "Inherited a castle, three yachts and a boxing title he bought at auction. Refuses to be touched " +
                    "by 'commoners' and keeps his gloves glued to his face until it's time for the Monocle Drop.",
                style = "An impenetrable shell. He only opens up after his signature Monocle Drop — punish that window.",
                look = look(BodyType.ATHLETIC, 0xFFFFE3D0, HairStyle.POMPADOUR, 0xFFE8E0C8, FacialHair.MUSTACHE, 0xFF0B3D91, 0xFFFFD700,
                    0xFFFFFFFF, 0xFF000000, Accessory.TOP_HAT, 0xFF0B3D91, eye = 0xFF2E5EAA, sig = "monocle"),
                arena = ArenaStyle.CHAMPIONSHIP, league = 1, difficultyRating = 5,
                introLine = "I say, does the help usually enter through the front ropes?",
                taunts = listOf("Do refrain from sweating near me.", "My butler hits harder. He's 90.", "How quaint, a peasant with gloves!", "Tally-ho, toodle-oo, you're through!"),
                victoryLine = "Do show yourself out, there's a good chap.",
                defeatLine = "Fetch... my... fainting couch...",
                signatureMove = "Monocle Drop",
                vulnerabilityHint = "Don't waste punches on his shell. Dodge the Monocle Drop and unload — that's the only time his guard comes down. Brings a counter if you pester him.",
            ),
            OpponentBehavior(
                id = "duke_fitzsmythe", maxHealth = 120f,
                attacks = listOf(
                    jab(LEFT, 650, 5f, name = "Polite Jab"),
                    straight(RIGHT, 800, 9f, name = "Aristocratic Cross"),
                    signature(overhead(LEFT, 1100, 13f), "monocle_drop", "Monocle Drop", telegraphMs = 1400, damage = 18f, recoveryMs = 1600),
                ),
                patterns = listOf(
                    pat("manners", "jab_l", "straight_r", weight = 2),
                    pat("drop", "monocle_drop", weight = 3),
                    pat("tea_time", "jab_l", "monocle_drop", weight = 2),
                    pat("riposte", "straight_r"),
                    pat("garden_party", "jab_l", "~straight_r", "jab_l", "monocle_drop", min = Difficulty.HARD),
                ),
                idleMinMs = 1400, idleMaxMs = 2400,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.95f, blockUnguarded = 0.95f, dodge = 0.05f, flurryLimit = 3,
                    counterPunch = 0.35f, counterPatternId = "riposte", shellInNeutral = true),
                taunt = TauntProfile(chancePerSec = 0.03f, onPlayerWhiff = 0.4f),
                gimmicks = setOf(Gimmick.OPENS_AFTER_SIGNATURE),
                openWindowMs = 3000,
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "mabel_brickhouse", name = "Mabel Brickhouse", nickname = "Bingo",
                hometown = "Sunny Acres Retirement Village",
                bio = "Seventy-eight years young, Mabel has won the Sunny Acres bingo hall title 41 years running and " +
                    "decided she needed a new challenge. Starts slow, gets a second wind from pure spite. Regional champion.",
                style = "Dozy first round, then relentless. When you think she's done, she catches a second wind.",
                look = look(BodyType.SHORT, 0xFFF0D5BE, HairStyle.TOPKNOT, 0xFFE6E6FA, FacialHair.NONE, 0xFFB565A7, 0xFFFFFFFF,
                    0xFFFF69B4, 0xFFF5F5DC, Accessory.CHAIN, 0xFFFFD700, eye = 0xFF4A6FA5, sig = "pearls"),
                arena = ArenaStyle.CASINO, league = 1, difficultyRating = 6,
                introLine = "B-4 you know it, you'll be on the floor, dearie.",
                taunts = listOf("Back in my day we punched UPHILL.", "Eat your vegetables, then come back.", "Bingo! That's you, dazed.", "I've got dentures tougher than you."),
                victoryLine = "Now help me find my reading glasses.",
                defeatLine = "I'll... be telling your mother...",
                signatureMove = "Handbag Haymaker",
                vulnerabilityHint = "Round 1 she's half asleep — bank damage early. She gets one second wind, so save something for it.",
            ),
            OpponentBehavior(
                id = "mabel_brickhouse", maxHealth = 145f,
                attacks = listOf(
                    jab(LEFT, 700, 5f, name = "Cane Poke"),
                    hook(RIGHT, 900, 11f, name = "Purse Swing"),
                    body(LEFT, 850, 8f, name = "Knitting Needle"),
                    uppercut(LEFT, 950, 12f, name = "Denture Rattler"),
                    signature(hook(RIGHT, 1000, 12f), "handbag", "Handbag Haymaker", telegraphMs = 1350, damage = 19f, recoveryMs = 1600),
                ),
                patterns = listOf(
                    pat("poke", "jab_l", weight = 2, rounds = 1..1),
                    pat("swing", "hook_r", weight = 2),
                    pat("needle", "body_l", "hook_r", weight = 2, rounds = 2..99),
                    pat("rattle", "jab_l", "upper_l", weight = 2, rounds = 2..99),
                    pat("handbag", "handbag", weight = 2, maxHealth = 0.75f),
                    pat("spite", "body_l", "upper_l", "handbag", afterKd = true, weight = 3),
                    pat("bingo", "jab_l", "body_l", "~hook_r", "upper_l", min = Difficulty.HARD),
                ),
                idleMinMs = 1100, idleMaxMs = 2000,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.6f, blockUnguarded = 0.2f, dodge = 0.08f, flurryLimit = 4),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.3f),
                gimmicks = setOf(Gimmick.SLOW_STARTER, Gimmick.SECOND_WIND),
                getUps = 3,
            ),
        ),

        // ======================================================================= LEAGUE 2
        RosterEntry(
            OpponentProfile(
                id = "ledger_lindqvist", name = "Lars Lindqvist", nickname = "The Auditor",
                hometown = "Spreadsheet Springs",
                bio = "A forensic accountant who reviews tape of your last 300 punches before every fight. He doesn't " +
                    "hate you; he just finds your habits 'statistically exploitable'. Bills by the round.",
                style = "Mirrors your favourite punch right back at you. Vary your attacks or get audited.",
                look = look(BodyType.ATHLETIC, 0xFFFFE6CC, HairStyle.BUZZ, 0xFFDDC27A, FacialHair.NONE, 0xFF7F8C8D, 0xFF2C3E50,
                    0xFF2C3E50, 0xFF2C3E50, Accessory.SUNGLASSES, 0xFF2C3E50, eye = 0xFF3B83BD, sig = "calculator"),
                arena = ArenaStyle.ARENA, league = 2, difficultyRating = 5,
                introLine = "I've reviewed your file. It's... concerning.",
                taunts = listOf("You've thrown that hook 14 times. I counted.", "Your defense has a deficit.", "Line item: one beating.", "Let's reconcile your account."),
                victoryLine = "Balanced. As all books should be.",
                defeatLine = "There must be... an error... in the spreadsheet...",
                signatureMove = "Tax Season",
                vulnerabilityHint = "He copies whatever you throw most. Spam one punch and you'll see it coming back. Mix it up and he's lost.",
            ),
            OpponentBehavior(
                id = "ledger_lindqvist", maxHealth = 150f,
                attacks = listOf(
                    jab(LEFT, 620, 5f, name = "Itemized Jab"),
                    straight(RIGHT, 780, 9f, name = "Compound Cross"),
                    hook(LEFT, 850, 10f, name = "Write-Off Hook"),
                    uppercut(RIGHT, 900, 12f, name = "Depreciation Upper"),
                    body(RIGHT, 800, 8f, name = "Liability Dig"),
                    signature(straight(LEFT, 900, 10f), "tax_season", "Tax Season", telegraphMs = 1300, damage = 18f, recoveryMs = 1500),
                ),
                patterns = listOf(
                    pat("standard", "jab_l", "straight_r", weight = 3),
                    pat("deduct", "body_r", "hook_l", weight = 2),
                    pat("depreciate", "upper_r", weight = 2),
                    pat("audit", "jab_l", "tax_season", weight = 2, maxHealth = 0.8f),
                    pat("fiscal_year", "jab_l", "body_r", "~hook_l", "upper_r", min = Difficulty.HARD),
                ),
                idleMinMs = 1000, idleMaxMs = 1800,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.65f, blockUnguarded = 0.25f, dodge = 0.1f, flurryLimit = 3, adaptAfter = 4),
                taunt = TauntProfile(chancePerSec = 0.04f, onPlayerWhiff = 0.3f),
                gimmicks = setOf(Gimmick.MIMIC),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "kip_turbo", name = "Kip Takahashi", nickname = "Turbo",
                hometown = "Neon Bypass",
                bio = "A former bike messenger who has never once stopped moving. Drinks seven energy drinks before " +
                    "breakfast and narrates his own fights like a racing commentator.",
                style = "Lightning jabs in long strings and slippery head movement. Fragile if you actually catch him.",
                look = look(BodyType.SKINNY, 0xFFE8B98A, HairStyle.SPIKY, 0xFFFF6F00, FacialHair.NONE, 0xFFFFEA00, 0xFF000000,
                    0xFFFFEA00, 0xFFFF6F00, Accessory.HEADBAND, 0xFFFF1744, sig = "speedlines"),
                arena = ArenaStyle.ROOFTOP, league = 2, difficultyRating = 6,
                introLine = "Zero to sixty in point-four! Try to keep up!",
                taunts = listOf("Vroom vroom!", "You're stuck in first gear!", "Catch me if you... nope, you can't.", "Pit stop's over there, slowpoke!"),
                victoryLine = "Checkered flag! Turbo takes it!",
                defeatLine = "Engine... light... is on...",
                signatureMove = "Nitro Rush",
                vulnerabilityHint = "He slips a lot of punches but takes extra damage when you land clean, especially to the head. Survive the jab strings and counter the Nitro Rush.",
            ),
            OpponentBehavior(
                id = "kip_turbo", maxHealth = 115f,
                attacks = listOf(
                    jab(LEFT, 520, 4f, name = "Turbo Jab"),
                    jab(RIGHT, 520, 4f, name = "Turbo Jab"),
                    hook(LEFT, 750, 8f, name = "Drift Hook"),
                    signature(jab(RIGHT, 600, 6f), "nitro_rush", "Nitro Rush", telegraphMs = 1000, damage = 14f, recoveryMs = 1400),
                ),
                patterns = listOf(
                    pat("triple", "jab_l", "jab_r", "jab_l", weight = 3, gap = 150),
                    pat("drift", "jab_l", "hook_l", weight = 2, gap = 150),
                    pat("nitro", "jab_r", "nitro_rush", weight = 2, maxHealth = 0.85f, gap = 150),
                    pat("lap", "jab_l", "jab_r", "jab_l", "jab_r", "hook_l", "nitro_rush", min = Difficulty.HARD, gap = 150),
                ),
                idleMinMs = 800, idleMaxMs = 1500,
                defense = DefenseProfile(GuardStance.NONE, blockGuarded = 0f, blockUnguarded = 0.1f, dodge = 0.35f, flurryLimit = 3),
                stamina = StaminaProfile(max = 120f, regenPerSec = 10f, tiredMs = 2000),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.4f),
                targetDamageTaken = mapOf(PunchTarget.HEAD to 1.3f),
                getUps = 1,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "barry_boulder", name = "Barry Boulder", nickname = "Big Barry",
                hometown = "Quarry Gulch",
                bio = "Barry was quarried, not born. Possibly. Doctors are unsure. He once lost a staring contest to a " +
                    "mountain and has been angry about it for nine years.",
                style = "Giant, slow, and armored — punches during his wind-up don't stop him. Body shots barely tickle.",
                look = look(BodyType.GIANT, 0xFFA1887F, HairStyle.BALD, 0xFF000000, FacialHair.BEARD, 0xFF6D4C41, 0xFFBCAAA4,
                    0xFF5D4037, 0xFF3E2723, Accessory.NONE, 0xFF000000, sig = "rock"),
                arena = ArenaStyle.STADIUM, league = 2, difficultyRating = 6,
                introLine = "Barry... smash... small loud person.",
                taunts = listOf("Barry is mountain.", "Tiny fists. Tiny tickles.", "You hit like pebble.", "Barry nap now? No. Barry PUNCH now."),
                victoryLine = "Barry win. Barry want sandwich.",
                defeatLine = "Timber...",
                signatureMove = "Landslide",
                vulnerabilityHint = "Armored: counters won't interrupt him, so dodge first and punish his very long recoveries. Aim for the head — the body is solid rock.",
            ),
            OpponentBehavior(
                id = "barry_boulder", maxHealth = 190f,
                attacks = listOf(
                    hook(LEFT, 1150, 14f, name = "Boulder Hook"),
                    hook(RIGHT, 1150, 14f, name = "Boulder Hook"),
                    overhead(RIGHT, 1250, 17f, name = "Pile Driver"),
                    signature(sweep(1300, 16f), "landslide", "Landslide", telegraphMs = 1600, damage = 24f, recoveryMs = 2400),
                ).map { it.copy(recoveryMs = it.recoveryMs + 400) },
                patterns = listOf(
                    pat("hook_l", "hook_l", weight = 3),
                    pat("hook_r", "hook_r", weight = 3),
                    pat("pile", "overhand_r", weight = 2),
                    pat("landslide", "landslide", weight = 2, maxHealth = 0.75f),
                    pat("avalanche", "hook_l", "hook_r", "landslide", min = Difficulty.NORMAL),
                ),
                idleMinMs = 1500, idleMaxMs = 2600,
                defense = DefenseProfile(GuardStance.LOW, blockGuarded = 0.5f, blockUnguarded = 0.05f, dodge = 0f, flurryLimit = 6),
                stamina = StaminaProfile(max = 140f, regenPerSec = 6f, tiredMs = 3000),
                taunt = TauntProfile(chancePerSec = 0.03f, onPlayerWhiff = 0.2f),
                gimmicks = setOf(Gimmick.SUPER_ARMOR),
                damageTaken = mapOf(PunchType.BODY to 0.5f),
                targetDamageTaken = mapOf(PunchTarget.HEAD to 1.15f),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "dj_decibel", name = "Dante Okafor", nickname = "DJ Decibel",
                hometown = "Subwoofer City",
                bio = "A club DJ who fights to his own beats, literally — he wears headphones in the ring and refuses to " +
                    "take them off. Every punch lands on the downbeat. Every round, he drops the bass. And the tempo.",
                style = "Strict rhythmic patterns with fixed gaps, faster each round. Feel the beat and the dodge is automatic.",
                look = look(BodyType.ATHLETIC, 0xFF5C3A21, HairStyle.AFRO, 0xFF120A05, FacialHair.GOATEE, 0xFF00BFA5, 0xFFFF4081,
                    0xFFFF4081, 0xFFFFFFFF, Accessory.HEADPHONES, 0xFF00BFA5, sig = "equalizer"),
                arena = ArenaStyle.CLUB, league = 2, difficultyRating = 6,
                introLine = "Is this thing on? Let's DROP THE BEAT... on your face.",
                taunts = listOf("You're off-beat, baby!", "Request denied!", "Wait for it... wait for it...", "This one's a remix of your loss!"),
                victoryLine = "And that's a wrap! Encore? No? Okay.",
                defeatLine = "Record... scratch...",
                signatureMove = "Bass Drop",
                vulnerabilityHint = "His attacks are on a strict beat. Body guard the low verses, slip the hooks, and when he crouches for the Bass Drop — slip, don't duck.",
            ),
            OpponentBehavior(
                id = "dj_decibel", maxHealth = 155f,
                attacks = listOf(
                    jab(LEFT, 600, 5f, name = "Kick Drum Jab"),
                    body(RIGHT, 600, 7f, name = "Snare Dig"),
                    hook(LEFT, 750, 9f, name = "Hi-Hat Hook"),
                    signature(uppercut(RIGHT, 1000, 13f), "bass_drop", "Bass Drop", telegraphMs = 1300, damage = 19f, recoveryMs = 1700),
                ),
                patterns = listOf(
                    pat("verse", "jab_l", "body_r", "jab_l", "body_r", weight = 3, gap = 400),
                    pat("chorus", "hook_l", "hook_l", weight = 2, gap = 400),
                    pat("drop", "jab_l", "jab_l", "bass_drop", weight = 2, maxHealth = 0.9f, gap = 400),
                    pat("remix", "body_r", "~hook_l", "hook_l", "jab_l", "bass_drop", min = Difficulty.HARD, gap = 300),
                ),
                idleMinMs = 1600, idleMaxMs = 1600,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.6f, blockUnguarded = 0.2f, dodge = 0.12f, flurryLimit = 4),
                taunt = TauntProfile(chancePerSec = 0.04f, onPlayerWhiff = 0.3f),
                gimmicks = setOf(Gimmick.ESCALATES),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "nimbus_nakamura", name = "Nimbus Nakamura", nickname = "The Weatherman",
                hometown = "Channel 7 Studios",
                bio = "The nation's most beloved TV meteorologist has a 12% forecasting accuracy and a 100% knockout " +
                    "rate. He announces his punches like a forecast. He is usually lying. National champion.",
                style = "Alternates high and low fronts. Switches guard high/low and mixes body and head storms.",
                look = look(BodyType.ATHLETIC, 0xFFF3D2B3, HairStyle.POMPADOUR, 0xFF0D0D0D, FacialHair.NONE, 0xFF1565C0, 0xFFFFFFFF,
                    0xFF90CAF9, 0xFF0D47A1, Accessory.NONE, 0xFF000000, sig = "tie"),
                arena = ArenaStyle.STADIUM, league = 2, difficultyRating = 7,
                introLine = "Today's forecast: cloudy with a 100% chance of PAIN.",
                taunts = listOf("Low pressure system incoming!", "Expect scattered bruises!", "A cold front... to your face!", "Tomorrow: more of this."),
                victoryLine = "Back to you in the studio, folks!",
                defeatLine = "Unexpected... storm... system...",
                signatureMove = "Category Five",
                vulnerabilityHint = "His guard shifts every few seconds. When his hands drop low, go upstairs. Category Five comes high-low-high — guard accordingly.",
            ),
            OpponentBehavior(
                id = "nimbus_nakamura", maxHealth = 165f,
                attacks = listOf(
                    jab(RIGHT, 600, 5f, name = "Drizzle Jab"),
                    body(LEFT, 700, 8f, name = "Low Front"),
                    body(RIGHT, 700, 8f, name = "Low Front"),
                    hook(RIGHT, 800, 10f, name = "Cold Snap"),
                    signature(hook(LEFT, 950, 11f), "category_five", "Category Five", telegraphMs = 1250, damage = 18f, recoveryMs = 1600),
                ),
                patterns = listOf(
                    pat("front", "body_l", "hook_r", weight = 3),
                    pat("drizzle", "jab_r", "body_r", weight = 2),
                    pat("storm", "body_l", "body_r", "hook_r", weight = 2, min = Difficulty.NORMAL),
                    pat("cat5", "hook_r", "body_l", "category_five", weight = 2, maxHealth = 0.8f),
                    pat("hurricane", "jab_r", "~body_l", "body_r", "hook_r", "category_five", min = Difficulty.EXPERT),
                ),
                idleMinMs = 1000, idleMaxMs = 1900,
                defense = DefenseProfile(GuardStance.LOW, blockGuarded = 0.8f, blockUnguarded = 0.1f, dodge = 0.08f, flurryLimit = 4, stanceSwitchMs = 4000, adaptAfter = 4),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.3f),
                getUps = 2,
            ),
        ),

        // ======================================================================= LEAGUE 3
        RosterEntry(
            OpponentProfile(
                id = "count_rollo", name = "Vincenzo Rollo", nickname = "The Count of Casino",
                hometown = "Las Vagabond",
                bio = "A high roller who bets on himself, against himself, and occasionally on the ring announcer. He " +
                    "picks his combos by spinning a tiny roulette wheel in his glove. Somehow, the house always wins.",
                style = "Random-looking combos from a big pattern pool, with a double-or-nothing jackpot that leaves him broke.",
                look = look(BodyType.HEAVY, 0xFFE0AC69, HairStyle.POMPADOUR, 0xFF111111, FacialHair.MUSTACHE, 0xFF000000, 0xFFD4AF37,
                    0xFFD4AF37, 0xFF8B0000, Accessory.CHAIN, 0xFFD4AF37, sig = "dice"),
                arena = ArenaStyle.CASINO, league = 3, difficultyRating = 7,
                introLine = "Place your bets! Spoiler: bet on me.",
                taunts = listOf("The house always wins, baby.", "Snake eyes for you!", "Double or nothing? You've got nothing.", "Feeling lucky? You shouldn't."),
                victoryLine = "Cash me out!",
                defeatLine = "I'm... bankrupt...",
                signatureMove = "Jackpot",
                vulnerabilityHint = "Lots of different combos — but the Jackpot leaves him gasping for ages. Dodge it and cash in.",
            ),
            OpponentBehavior(
                id = "count_rollo", maxHealth = 175f,
                attacks = listOf(
                    jab(LEFT, 580, 5f, name = "Ante Jab"),
                    straight(RIGHT, 720, 9f, name = "Raise"),
                    hook(LEFT, 800, 11f, name = "Roulette Hook"),
                    body(RIGHT, 720, 8f, name = "Blackjack Body"),
                    uppercut(LEFT, 900, 13f, name = "Slot Lever"),
                    signature(overhead(RIGHT, 1100, 14f), "jackpot", "Jackpot", telegraphMs = 1350, damage = 22f, recoveryMs = 2600),
                ),
                patterns = listOf(
                    pat("ante", "jab_l", "straight_r"),
                    pat("red", "hook_l", "body_r"),
                    pat("black", "body_r", "upper_l"),
                    pat("split", "jab_l", "hook_l"),
                    pat("raise", "straight_r", "hook_l", "body_r", min = Difficulty.NORMAL),
                    pat("jackpot", "jackpot", weight = 2, maxHealth = 0.85f),
                    pat("all_in", "jab_l", "~straight_r", "upper_l", "body_r", "jackpot", min = Difficulty.HARD),
                ),
                idleMinMs = 900, idleMaxMs = 1900,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.7f, blockUnguarded = 0.2f, dodge = 0.1f, flurryLimit = 4, adaptAfter = 3),
                stamina = StaminaProfile(max = 110f, regenPerSec = 7f, tiredMs = 2500),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.3f),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "helga_fjordsen", name = "Helga Fjordsen", nickname = "The Glacier",
                hometown = "Frostvik Fjord",
                bio = "Helga rows across the North Sea every morning for warm-up and once headbutted an iceberg to save " +
                    "a ferry. She doesn't sweat. Scientists believe she may simply be too cold.",
                style = "Slow, crushing, unstoppable combos. Exhausts herself into long, frozen pauses.",
                look = look(BodyType.GIANT, 0xFFFFEFE0, HairStyle.LONG, 0xFFFFF59D, FacialHair.NONE, 0xFF37474F, 0xFF90A4AE,
                    0xFF90A4AE, 0xFF263238, Accessory.VIKING_HELMET, 0xFFB0BEC5, eye = 0xFF4FC3F7, sig = "braids"),
                arena = ArenaStyle.STADIUM, league = 3, difficultyRating = 7,
                introLine = "In my village, this is called 'a light breeze'.",
                taunts = listOf("You are melting, little one.", "Ice age is coming. For you.", "Winter has arrived. It's me.", "Hah! Warm-blooded weakling."),
                victoryLine = "Skål! To the glacier!",
                defeatLine = "The thaw... has come...",
                signatureMove = "Avalanche Combo",
                vulnerabilityHint = "Long combos burn her stamina fast. Survive the Avalanche and she freezes up — that's your moment.",
            ),
            OpponentBehavior(
                id = "helga_fjordsen", maxHealth = 200f,
                attacks = listOf(
                    straight(LEFT, 850, 11f, name = "Iceberg Straight"),
                    hook(RIGHT, 950, 13f, name = "Oar Hook"),
                    body(LEFT, 850, 10f, name = "Fjord Dig"),
                    overhead(LEFT, 1150, 16f, name = "Hammer of the North"),
                    signature(hook(LEFT, 1000, 12f), "avalanche", "Avalanche Combo", telegraphMs = 1300, damage = 20f, recoveryMs = 2000),
                ),
                patterns = listOf(
                    pat("row", "straight_l", "hook_r", weight = 3),
                    pat("dig", "body_l", "hook_r", weight = 2),
                    pat("hammer", "overhand_l", weight = 2),
                    pat("avalanche", "straight_l", "body_l", "hook_r", "avalanche", weight = 2, maxHealth = 0.85f),
                    pat("blizzard", "straight_l", "hook_r", "body_l", "~hook_r", "overhand_l", "avalanche", min = Difficulty.EXPERT),
                ),
                idleMinMs = 1400, idleMaxMs = 2300,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.75f, blockUnguarded = 0.25f, dodge = 0.02f, flurryLimit = 5),
                stamina = StaminaProfile(max = 90f, regenPerSec = 5f, tiredMs = 4000),
                taunt = TauntProfile(chancePerSec = 0.03f, onPlayerWhiff = 0.2f),
                gimmicks = setOf(Gimmick.STAMINA_HOG, Gimmick.SUPER_ARMOR),
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "mr_mainframe", name = "MX-9000", nickname = "Mr. Mainframe",
                hometown = "Server Farm 404",
                bio = "A decommissioned customer-service robot that escaped its call center by rebooting into 'boxing " +
                    "mode'. Its guard is mathematically perfect until it runs its signature subroutine, then it needs to defragment.",
                style = "Perfect shell guard and machine-precise patterns. Opens only after its Blue Screen uppercut.",
                look = look(BodyType.ATHLETIC, 0xFFB0BEC5, HairStyle.BALD, 0xFF000000, FacialHair.NONE, 0xFF263238, 0xFF00E676,
                    0xFF00E676, 0xFF37474F, Accessory.HEADGEAR, 0xFF607D8B, eye = 0xFFFF1744, sig = "robot"),
                arena = ArenaStyle.ROOFTOP, league = 3, difficultyRating = 8,
                introLine = "YOUR CALL IS IMPORTANT TO US. PLEASE HOLD... STILL.",
                taunts = listOf("PRESS 1 TO SURRENDER.", "ERROR: OPPONENT NOT FOUND.", "UPDATING... YOUR DEFEAT.", "BEEP BOOP. THAT WAS A PUNCH."),
                victoryLine = "TICKET CLOSED. THANK YOU FOR YOUR PATIENCE.",
                defeatLine = "SEGMENTATION... FAULT...",
                signatureMove = "Blue Screen of Death",
                vulnerabilityHint = "Don't bother hitting the shell. Slip the Blue Screen uppercut and it has to reboot — that's your only window.",
            ),
            OpponentBehavior(
                id = "mr_mainframe", maxHealth = 160f,
                attacks = listOf(
                    jab(LEFT, 560, 6f, name = "Ping"),
                    jab(RIGHT, 560, 6f, name = "Ping"),
                    straight(LEFT, 700, 10f, name = "Packet Burst"),
                    body(RIGHT, 700, 9f, name = "Firewall Dig"),
                    signature(uppercut(LEFT, 1000, 14f), "blue_screen", "Blue Screen of Death", telegraphMs = 1300, damage = 21f, recoveryMs = 1400),
                ),
                patterns = listOf(
                    pat("ping", "jab_l", "jab_r", "straight_l", weight = 2, gap = 220),
                    pat("firewall", "body_r", "straight_l", weight = 2, gap = 220),
                    pat("bsod", "jab_l", "blue_screen", weight = 3, gap = 220),
                    pat("ddos", "jab_l", "jab_r", "jab_l", "body_r", "blue_screen", min = Difficulty.HARD, gap = 200),
                ),
                idleMinMs = 1200, idleMaxMs = 1200,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 1f, blockUnguarded = 1f, dodge = 0f, flurryLimit = 5, shellInNeutral = true),
                stamina = StaminaProfile(max = 999f, regenPerSec = 50f, tiredMs = 1000),
                taunt = TauntProfile(chancePerSec = 0.02f, onPlayerWhiff = 0.2f),
                gimmicks = setOf(Gimmick.OPENS_AFTER_SIGNATURE),
                openWindowMs = 3500,
                feintTendency = 0f,
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "el_fantasma", name = "El Fantasma Rojo", nickname = "The Red Phantom",
                hometown = "Ciudad Trampolín",
                bio = "A masked wrestler who wandered into the wrong ring 11 years ago and was too polite to leave. " +
                    "Nobody has seen his face. Nobody has landed a clean punch either. He counters everything.",
                style = "Ghostly head movement and sharp counter-punches whenever you pester his guard.",
                look = look(BodyType.ATHLETIC, 0xFFC68642, HairStyle.BALD, 0xFF000000, FacialHair.NONE, 0xFFD50000, 0xFFFFD600,
                    0xFFD50000, 0xFFFFD600, Accessory.MASK, 0xFFD50000, sig = "luchador"),
                arena = ArenaStyle.ARENA, league = 3, difficultyRating = 8,
                introLine = "¡Boo! ...Did I scare you? I will.",
                taunts = listOf("Over here! No, over HERE!", "You punch ghosts? Ha!", "The mask stays on. Your dignity doesn't.", "Too slow, amigo!"),
                victoryLine = "¡Adiós! *vanishes dramatically*",
                defeatLine = "The phantom... rests...",
                signatureMove = "Phantom Cyclone",
                vulnerabilityHint = "Swinging at him in neutral just feeds his counters. Let him come to you, dodge, and punish the recovery.",
            ),
            OpponentBehavior(
                id = "el_fantasma", maxHealth = 165f,
                attacks = listOf(
                    jab(LEFT, 560, 6f, name = "Specter Jab"),
                    hook(RIGHT, 760, 11f, name = "Spirit Hook"),
                    hook(LEFT, 760, 11f, name = "Spirit Hook"),
                    uppercut(RIGHT, 850, 13f, name = "Poltergeist"),
                    signature(sweep(1150, 15f), "phantom_cyclone", "Phantom Cyclone", telegraphMs = 1300, damage = 21f, recoveryMs = 1800),
                ),
                patterns = listOf(
                    pat("haunt", "jab_l", "hook_r", weight = 3),
                    pat("possess", "hook_l", "upper_r", weight = 2),
                    pat("counter", "hook_r"),
                    pat("cyclone", "jab_l", "phantom_cyclone", weight = 2, maxHealth = 0.85f),
                    pat("seance", "~jab_l", "hook_l", "~hook_r", "upper_r", "phantom_cyclone", min = Difficulty.HARD),
                ),
                idleMinMs = 1000, idleMaxMs = 1900,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.6f, blockUnguarded = 0.3f, dodge = 0.4f, flurryLimit = 2,
                    counterPunch = 0.6f, counterPatternId = "counter", adaptAfter = 3),
                taunt = TauntProfile(chancePerSec = 0.05f, onPlayerWhiff = 0.5f),
                feintTendency = 1.5f,
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "rex_royale", name = "Rex Royale", nickname = "The Franchise",
                hometown = "Hollywood Hills Gated Community",
                bio = "World champion, action-movie star, and owner of 17 signature colognes. Rex has never read a " +
                    "script or a scouting report. His cape costs more than your house. World Circuit champion.",
                style = "A complete champion: switches game plans as he gets hurt and gets furious at low health.",
                look = look(BodyType.ATHLETIC, 0xFF8D5524, HairStyle.LONG, 0xFFFFD54F, FacialHair.SIDEBURNS, 0xFFFFD700, 0xFFB71C1C,
                    0xFFFFD700, 0xFFFFFFFF, Accessory.CAPE, 0xFFB71C1C, sig = "champion"),
                arena = ArenaStyle.CHAMPIONSHIP, league = 3, difficultyRating = 9,
                introLine = "Lights! Camera! Your demise!",
                taunts = listOf("Make sure they get my good side.", "This is the part where you lose.", "I do my own stunts. You do your own falling.", "Autographs after the knockout."),
                victoryLine = "That's a wrap! Sequel's already greenlit.",
                defeatLine = "Cut... cut... CUT...",
                signatureMove = "Box Office Smash",
                vulnerabilityHint = "Three game plans: jabs when fresh, body work when hurt, and pure fury when nearly finished. Read which movie he's in.",
            ),
            OpponentBehavior(
                id = "rex_royale", maxHealth = 210f,
                attacks = listOf(
                    jab(LEFT, 560, 6f, name = "Red Carpet Jab"),
                    straight(RIGHT, 700, 10f, name = "Premiere Cross"),
                    hook(LEFT, 780, 12f, name = "Plot Twist Hook"),
                    body(RIGHT, 720, 9f, name = "Sponsorship Dig"),
                    uppercut(RIGHT, 880, 14f, name = "Sequel Uppercut"),
                    signature(overhead(RIGHT, 1050, 15f), "box_office", "Box Office Smash", telegraphMs = 1250, damage = 23f, recoveryMs = 1800),
                ),
                patterns = listOf(
                    pat("act1", "jab_l", "jab_l", "straight_r", weight = 3, minHealth = 0.6f),
                    pat("act1b", "jab_l", "hook_l", weight = 2, minHealth = 0.6f),
                    pat("act2", "body_r", "hook_l", weight = 3, maxHealth = 0.6f),
                    pat("act2b", "body_r", "body_r", "upper_r", weight = 2, maxHealth = 0.6f, min = Difficulty.NORMAL),
                    pat("finale", "straight_r", "hook_l", "box_office", weight = 3, maxHealth = 0.3f),
                    pat("premiere", "box_office", weight = 1),
                    pat("blockbuster", "jab_l", "~straight_r", "hook_l", "upper_r", "box_office", min = Difficulty.EXPERT),
                ),
                idleMinMs = 1000, idleMaxMs = 1800,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.75f, blockUnguarded = 0.3f, dodge = 0.15f, flurryLimit = 3,
                    counterPunch = 0.3f, counterPatternId = "act1b", adaptAfter = 3),
                taunt = TauntProfile(chancePerSec = 0.04f, onPlayerWhiff = 0.4f),
                gimmicks = setOf(Gimmick.ENRAGE),
                getUps = 3,
            ),
        ),

        // ======================================================================= LEAGUE 4
        RosterEntry(
            OpponentProfile(
                id = "thaddeus_grit", name = "Thaddeus Grit", nickname = "Old Man Grit",
                hometown = "Rustbelt Ridge",
                bio = "Has been 'one fight from retirement' since 1971. Remembers every punch ever thrown at him and " +
                    "has a counter for all of them. Drinks raw eggs, chews gravel, complains about the music.",
                style = "Pure defense and counters. Barely leads — he waits for you to make mistakes.",
                look = look(BodyType.HEAVY, 0xFFD7A77A, HairStyle.BUZZ, 0xFFEEEEEE, FacialHair.BEARD, 0xFF4E342E, 0xFFFFFFFF,
                    0xFF8D6E63, 0xFF3E2723, Accessory.BANDANA, 0xFF9E9E9E, sig = "scars"),
                arena = ArenaStyle.GYM, league = 4, difficultyRating = 9,
                introLine = "I was knocking people out before your parents met. Sit down.",
                taunts = listOf("Back in my day, we fought bears.", "Kids these days. All flash.", "I've had naps tougher than you.", "Get off my lawn. And my ring."),
                victoryLine = "Now that's how it's done. Now where's my chair?",
                defeatLine = "Well... I'll be... retired...",
                signatureMove = "Grandfather Clock",
                vulnerabilityHint = "Swinging first gets you countered. Wait. When he finally attacks, make him miss and punish. He's got one more second wind in him.",
            ),
            OpponentBehavior(
                id = "thaddeus_grit", maxHealth = 200f,
                attacks = listOf(
                    jab(LEFT, 600, 7f, name = "Old School Jab"),
                    hook(LEFT, 780, 13f, name = "Rust Belt Hook"),
                    straight(RIGHT, 720, 11f, name = "Vintage Cross"),
                    uppercut(RIGHT, 880, 15f, name = "Gravel Gargle"),
                    signature(hook(RIGHT, 1000, 14f), "grandfather_clock", "Grandfather Clock", telegraphMs = 1250, damage = 24f, recoveryMs = 1700),
                ),
                patterns = listOf(
                    pat("probe", "jab_l", weight = 2),
                    pat("counter", "straight_r", "hook_l"),
                    pat("clock", "jab_l", "grandfather_clock", weight = 2, maxHealth = 0.9f),
                    pat("lesson", "jab_l", "upper_r", weight = 2),
                    pat("history", "jab_l", "~straight_r", "hook_l", "upper_r", "grandfather_clock", min = Difficulty.HARD),
                ),
                idleMinMs = 1800, idleMaxMs = 2800,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.9f, blockUnguarded = 0.5f, dodge = 0.2f, flurryLimit = 2,
                    counterPunch = 0.75f, counterPatternId = "counter", adaptAfter = 2),
                taunt = TauntProfile(chancePerSec = 0.03f, onPlayerWhiff = 0.4f),
                gimmicks = setOf(Gimmick.SECOND_WIND),
                getUps = 3,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "lucinda_thorn", name = "Lady Lucinda Thorn", nickname = "The Rapier",
                hometown = "Thornwood Abbey",
                bio = "Olympic fencing gold medalist who switched sports because 'swords felt too easy'. Insists on " +
                    "bowing before every punch and writing thank-you notes to everyone she flattens.",
                style = "Precise, quick lunging straights with fake-outs. Taunts by bowing — and heals during the bow if you don't punish it.",
                look = look(BodyType.SKINNY, 0xFFFFDBAC, HairStyle.PONYTAIL, 0xFF8B0000, FacialHair.NONE, 0xFFFFFFFF, 0xFF8B0000,
                    0xFFFFFFFF, 0xFFEEEEEE, Accessory.EYEPATCH, 0xFF101010, eye = 0xFF2E7D32, sig = "fencer"),
                arena = ArenaStyle.CHAMPIONSHIP, league = 4, difficultyRating = 9,
                introLine = "En garde. This will be brief and elegant.",
                taunts = listOf("Touché. Again.", "Your footwork is... a crime.", "*curtsies condescendingly*", "Lunge, parry, nap time."),
                victoryLine = "A thank-you note is in the mail.",
                defeatLine = "Splendid... bout... *thud*",
                signatureMove = "Fleche Fury",
                vulnerabilityHint = "Her bows restore her health — punch every bow. Her lunges are fast but she can't duck: watch for fakes.",
            ),
            OpponentBehavior(
                id = "lucinda_thorn", maxHealth = 180f,
                attacks = listOf(
                    straight(LEFT, 560, 9f, name = "Lunge"),
                    straight(RIGHT, 560, 9f, name = "Lunge"),
                    jab(LEFT, 500, 6f, name = "Parry Jab"),
                    body(LEFT, 620, 8f, name = "Low Riposte"),
                    signature(straight(RIGHT, 800, 12f), "fleche", "Fleche Fury", telegraphMs = 1100, damage = 21f, recoveryMs = 1600),
                ),
                patterns = listOf(
                    pat("lunge", "~jab_l", "straight_l", weight = 3),
                    pat("riposte", "jab_l", "body_l", "straight_r", weight = 2),
                    pat("fleche", "~straight_l", "fleche", weight = 2, maxHealth = 0.85f),
                    pat("bout", "jab_l", "~straight_r", "straight_l", "~body_l", "body_l", "fleche", min = Difficulty.HARD),
                ),
                idleMinMs = 1100, idleMaxMs = 1900,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.7f, blockUnguarded = 0.35f, dodge = 0.25f, flurryLimit = 3, adaptAfter = 3),
                taunt = TauntProfile(chancePerSec = 0.08f, durationMs = 1600, onPlayerWhiff = 0.4f, heal = 8f),
                gimmicks = setOf(Gimmick.HEAL_ON_TAUNT),
                feintTendency = 1.6f,
                getUps = 2,
            ),
        ),
        RosterEntry(
            OpponentProfile(
                id = "goliath_kingsley", name = "Goliath Kingsley", nickname = "The Undisputed",
                hometown = "The Penthouse Above All Penthouses",
                bio = "Champion of everything, owner of the league, the arena, the broadcast network and — by a legal " +
                    "loophole — the concept of Tuesdays. He has never been knocked down. He has also never been told no.",
                style = "Final boss. A new game plan every round, rising speed, a second wind, and a crown full of tricks.",
                look = look(BodyType.GIANT, 0xFF4A2C1A, HairStyle.TOPKNOT, 0xFF0A0A0A, FacialHair.HANDLEBAR, 0xFF4A148C, 0xFFFFD700,
                    0xFFFFD700, 0xFF4A148C, Accessory.CROWN, 0xFFFFD700, eye = 0xFFFFC107, sig = "king"),
                arena = ArenaStyle.CHAMPIONSHIP, league = 4, difficultyRating = 10,
                introLine = "Kneel. Or don't. You'll be horizontal either way.",
                taunts = listOf("I own this ring. And that one. And yours.", "Bow before the crown!", "Your career was a nice little hobby.", "I've bought tougher men than you."),
                victoryLine = "Long live the king. Me. I'm the king.",
                defeatLine = "Impossible... I... I bought... the referee...",
                signatureMove = "Royal Decree",
                vulnerabilityHint = "Round 1: heavy hooks — slip and punish. Round 2: body blitz — body guard. Round 3+: everything, faster. The Royal Decree must be ducked.",
                isBoss = true,
            ),
            OpponentBehavior(
                id = "goliath_kingsley", maxHealth = 240f,
                attacks = listOf(
                    jab(LEFT, 580, 7f, name = "Scepter Jab"),
                    hook(LEFT, 850, 14f, name = "Throne Hook"),
                    hook(RIGHT, 850, 14f, name = "Throne Hook"),
                    body(LEFT, 720, 10f, name = "Tax Collector"),
                    body(RIGHT, 720, 10f, name = "Tax Collector"),
                    uppercut(RIGHT, 900, 16f, name = "Coronation Upper"),
                    signature(sweep(1150, 17f), "royal_decree", "Royal Decree", telegraphMs = 1350, damage = 25f, recoveryMs = 2000),
                ),
                patterns = listOf(
                    pat("r1_hooks", "hook_l", "hook_r", weight = 3, rounds = 1..1),
                    pat("r1_jab", "jab_l", "hook_r", weight = 2, rounds = 1..1),
                    pat("r2_body", "body_l", "body_r", "body_l", weight = 3, rounds = 2..2),
                    pat("r2_mix", "body_r", "upper_r", weight = 2, rounds = 2..2),
                    pat("r3_all", "jab_l", "hook_l", "body_r", "upper_r", weight = 3, rounds = 3..99),
                    pat("r3_mix", "body_l", "~hook_r", "hook_r", weight = 2, rounds = 3..99),
                    pat("decree", "royal_decree", weight = 2, maxHealth = 0.8f),
                    pat("usurped", "hook_l", "body_r", "upper_r", "royal_decree", afterKd = true, weight = 3),
                    pat("tyranny", "jab_l", "~hook_l", "hook_r", "body_l", "upper_r", "royal_decree", min = Difficulty.EXPERT),
                ),
                idleMinMs = 1000, idleMaxMs = 1800,
                defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.8f, blockUnguarded = 0.3f, dodge = 0.15f, flurryLimit = 3,
                    counterPunch = 0.4f, counterPatternId = "r1_jab", stanceSwitchMs = 6000, adaptAfter = 3),
                stamina = StaminaProfile(max = 150f, regenPerSec = 8f, tiredMs = 2500),
                taunt = TauntProfile(chancePerSec = 0.04f, onPlayerWhiff = 0.4f),
                gimmicks = setOf(Gimmick.ESCALATES, Gimmick.ENRAGE, Gimmick.SECOND_WIND),
                getUps = 3,
            ),
        ),
    ).let { list -> finalize(list) }

    /** Global tuning knob: health values above are relative; this sets fight length. */
    const val HEALTH_SCALE = 2.2f

    /** Marks each league's last fighter as its title holder (boss music, belt fight) and applies [HEALTH_SCALE]. */
    private fun finalize(list: List<RosterEntry>): List<RosterEntry> {
        val lastIds = list.groupBy { it.profile.league }.values.map { it.last().profile.id }.toSet()
        return list.map {
            val e = if (it.profile.id in lastIds) it.copy(profile = it.profile.copy(isBoss = true)) else it
            e.copy(behavior = e.behavior.copy(maxHealth = e.behavior.maxHealth * HEALTH_SCALE))
        }
    }

    val profiles: List<OpponentProfile> get() = entries.map { it.profile }

    fun byId(id: String): RosterEntry? = entries.firstOrNull { it.profile.id == id }

    fun inLeague(league: Int): List<OpponentProfile> = profiles.filter { it.league == league }

    /** Behavior for a profile; unknown profiles get a generic behavior scaled from difficultyRating. */
    fun behaviorFor(profile: OpponentProfile): OpponentBehavior = byId(profile.id)?.behavior ?: genericBehavior(profile)

    fun genericBehavior(profile: OpponentProfile): OpponentBehavior {
        val r = profile.difficultyRating.coerceIn(1, 10)
        val speed = 1f - (r - 1) * 0.035f
        return OpponentBehavior(
            id = profile.id, maxHealth = 90f + r * 12f,
            attacks = listOf(
                jab(LEFT, (700 * speed).toLong(), 4f + r * 0.4f),
                hook(RIGHT, (950 * speed).toLong(), 8f + r * 0.6f),
                body(LEFT, (900 * speed).toLong(), 7f + r * 0.4f),
                signature(hook(LEFT, (1000 * speed).toLong(), 10f + r * 0.6f), "generic_sig", profile.signatureMove.ifBlank { "Signature" }),
            ),
            patterns = listOf(
                pat("a", "jab_l", weight = 2), pat("b", "jab_l", "hook_r", weight = 2), pat("c", "body_l"),
                pat("sig", "generic_sig", maxHealth = 0.8f),
            ),
            defense = DefenseProfile(GuardStance.HIGH, blockGuarded = 0.4f + r * 0.04f, blockUnguarded = r * 0.02f, dodge = r * 0.02f),
        )
    }

    /** Distinct-content check used by tests: each fighter's combat logic fingerprint. */
    fun fingerprint(b: OpponentBehavior): String = buildString {
        append(b.attacks.joinToString(",") { "${it.kind}/${it.side}/${it.low}/${it.signature}/${it.telegraphMs}" })
        append("|")
        append(b.patterns.joinToString(",") { p -> p.steps.joinToString("-") { (if (it.feint) "~" else "") + it.attackId } })
        append("|${b.defense}|${b.gimmicks.sorted()}|${b.stamina}")
    }
}
