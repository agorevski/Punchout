package com.agorevski.haymaker.game

import com.agorevski.haymaker.pixelart.Accessory
import com.agorevski.haymaker.pixelart.BodyType
import com.agorevski.haymaker.pixelart.BoxerLook
import com.agorevski.haymaker.pixelart.FacialHair
import com.agorevski.haymaker.pixelart.HairStyle

/** Original player archetypes. Purely cosmetic: every archetype fights identically. */
object PlayerArchetypes {
    val all: List<PlayerArchetype> = listOf(
        PlayerArchetype("brawler", "The Brawler", "Grew up settling arguments behind the bowling alley. All heart, mostly eyebrows.",
            BoxerLook(BodyType.HEAVY, 0xFFE0A070.toInt(), HairStyle.BUZZ, 0xFF3B2314.toInt(), FacialHair.BEARD,
                0xFFC62828.toInt(), 0xFFFFFFFF.toInt(), 0xFFC62828.toInt(), 0xFF212121.toInt(), Accessory.NONE, signature = "player")),
        PlayerArchetype("technician", "The Technician", "Watches fight tape at 0.25x speed and takes notes in three colors of pen.",
            BoxerLook(BodyType.ATHLETIC, 0xFFF1C27D.toInt(), HairStyle.PONYTAIL, 0xFF1A1A1A.toInt(), FacialHair.NONE,
                0xFF1565C0.toInt(), 0xFFFFFFFF.toInt(), 0xFF1565C0.toInt(), 0xFFFFFFFF.toInt(), Accessory.HEADBAND, 0xFFFFFFFF.toInt(), signature = "player")),
        PlayerArchetype("showboat", "The Showboat", "Has an entrance routine longer than most fights. Owns sequined socks.",
            BoxerLook(BodyType.ATHLETIC, 0xFF8D5524.toInt(), HairStyle.POMPADOUR, 0xFFFFD54F.toInt(), FacialHair.NONE,
                0xFFFFD700.toInt(), 0xFF7B1FA2.toInt(), 0xFF7B1FA2.toInt(), 0xFFFFD700.toInt(), Accessory.SUNGLASSES, 0xFF101010.toInt(), signature = "player")),
        PlayerArchetype("underdog", "The Underdog", "Works two jobs, trains at 5 AM, and believes in themselves more than anyone else does.",
            BoxerLook(BodyType.SKINNY, 0xFFFFDBAC.toInt(), HairStyle.SPIKY, 0xFF8B4513.toInt(), FacialHair.NONE,
                0xFF2E7D32.toInt(), 0xFFFFFFFF.toInt(), 0xFF2E7D32.toInt(), 0xFF5D4037.toInt(), Accessory.BANDANA, 0xFF2E7D32.toInt(), signature = "player")),
        PlayerArchetype("veteran", "The Veteran", "Retired twice, un-retired three times. Knees make sound effects.",
            BoxerLook(BodyType.HEAVY, 0xFF6B4226.toInt(), HairStyle.BALD, 0xFF000000.toInt(), FacialHair.GOATEE,
                0xFF424242.toInt(), 0xFFFF6F00.toInt(), 0xFFFF6F00.toInt(), 0xFF212121.toInt(), Accessory.NONE, signature = "player")),
        PlayerArchetype("speedster", "The Speedster", "Arrives before the bell. Leaves before the replay. Lives on bananas.",
            BoxerLook(BodyType.SKINNY, 0xFFC68642.toInt(), HairStyle.AFRO, 0xFF120A05.toInt(), FacialHair.NONE,
                0xFF00ACC1.toInt(), 0xFFFFEB3B.toInt(), 0xFFFFEB3B.toInt(), 0xFF00ACC1.toInt(), Accessory.HEADPHONES, 0xFF00ACC1.toInt(), signature = "player")),
    )

    fun byId(id: String): PlayerArchetype = all.firstOrNull { it.id == id } ?: all.first()
}

enum class CosmeticSlot { GLOVES, TRUNKS, TRUNK_STRIPE, SHOES, ACCESSORY, HAIR, HAIR_COLOR, FACIAL_HAIR, ENTRANCE }

/** How a cosmetic is earned. Rewards are cosmetic only; nothing can be bought. */
sealed interface UnlockCondition {
    data object Default : UnlockCondition
    data class DefeatOpponent(val opponentId: String) : UnlockCondition
    data class ClearLeague(val league: Int) : UnlockCondition
    data class AchievementEarned(val achievementId: String) : UnlockCondition
    data class ArcadeScore(val score: Long) : UnlockCondition
    data class ArcadeStreak(val wins: Int) : UnlockCondition
    data class TrainingSessions(val count: Int) : UnlockCondition
    data class CareerWins(val wins: Int) : UnlockCondition

    fun describe(): String = when (this) {
        Default -> "Available from the start"
        is DefeatOpponent -> "Defeat ${OpponentRoster.byId(opponentId)?.profile?.name ?: opponentId} in Career"
        is ClearLeague -> "Win the ${OpponentRoster.leagues.getOrNull(league)?.beltName ?: "league belt"}"
        is AchievementEarned -> "Achievement: ${Achievements.byId(achievementId)?.name ?: achievementId}"
        is ArcadeScore -> "Score $score in a single Arcade run"
        is ArcadeStreak -> "Win $wins Arcade fights in a row"
        is TrainingSessions -> "Complete $count Training Gym drills"
        is CareerWins -> "Win $wins Career fights"
    }
}

data class CosmeticItem(
    val id: String,
    val slot: CosmeticSlot,
    val name: String,
    val description: String,
    val unlock: UnlockCondition,
    val color: Int? = null,
    val accessory: Accessory? = null,
    val hair: HairStyle? = null,
    val facialHair: FacialHair? = null,
)

/** Entrance animation (rendered by :app from [id]). */
data class Entrance(val id: String, val name: String, val description: String)

object Cosmetics {
    val entrances: List<Entrance> = listOf(
        Entrance("entrance_walk", "Classic Walkout", "A confident stroll to the ring."),
        Entrance("entrance_shadowbox", "Shadowbox", "Throws a flurry at nobody in particular."),
        Entrance("entrance_flex", "Double Flex", "Shows off both biceps. The crowd is mildly impressed."),
        Entrance("entrance_moonwalk", "Moonwalk", "Glides backwards into the ring. Somehow."),
        Entrance("entrance_confetti", "Confetti Cannon", "Arrives in a burst of cheap confetti."),
        Entrance("entrance_fireworks", "Pyrotechnics", "Indoor fireworks. The fire marshal has notes."),
        Entrance("entrance_throne", "Royal Procession", "Carried in on a throne by four very tired interns."),
    )

    private fun c(v: Long) = v.toInt()

    val all: List<CosmeticItem> = buildList {
        // Gloves
        add(CosmeticItem("gloves_red", CosmeticSlot.GLOVES, "Classic Red", "Old reliable.", UnlockCondition.Default, c(0xFFD02020)))
        add(CosmeticItem("gloves_blue", CosmeticSlot.GLOVES, "Royal Blue", "Cool, calm, punchy.", UnlockCondition.Default, c(0xFF1565C0)))
        add(CosmeticItem("gloves_black", CosmeticSlot.GLOVES, "Midnight", "For mysterious types.", UnlockCondition.Default, c(0xFF1A1A1A)))
        add(CosmeticItem("gloves_newsprint", CosmeticSlot.GLOVES, "Newsprint", "Gus's spare pair. Smudges a bit.", UnlockCondition.DefeatOpponent("gus_pemberton"), c(0xFFE8E4D8)))
        add(CosmeticItem("gloves_neon", CosmeticSlot.GLOVES, "Ring Light Neon", "Optimised for the algorithm.", UnlockCondition.DefeatOpponent("biff_lowry"), c(0xFF00E5FF)))
        add(CosmeticItem("gloves_dough", CosmeticSlot.GLOVES, "Proofed Dough", "Smells amazing.", UnlockCondition.DefeatOpponent("doughboy_delgado"), c(0xFFF5DEB3)))
        add(CosmeticItem("gloves_tin", CosmeticSlot.GLOVES, "Tin Can", "Rookie Circuit champion issue.", UnlockCondition.ClearLeague(0), c(0xFFB0B0B0)))
        add(CosmeticItem("gloves_brass", CosmeticSlot.GLOVES, "Brass", "Regional bragging rights.", UnlockCondition.ClearLeague(1), c(0xFFB5A642)))
        add(CosmeticItem("gloves_gold", CosmeticSlot.GLOVES, "Solid Gold*", "*Gold-coloured. National champion issue.", UnlockCondition.ClearLeague(2), c(0xFFFFD700)))
        add(CosmeticItem("gloves_platinum", CosmeticSlot.GLOVES, "Platinum", "World Circuit champion issue.", UnlockCondition.ClearLeague(3), c(0xFFE5E4E2)))
        add(CosmeticItem("gloves_crown", CosmeticSlot.GLOVES, "Undisputed", "Royal purple. You earned it.", UnlockCondition.ClearLeague(4), c(0xFF6A1B9A)))
        add(CosmeticItem("gloves_arcade", CosmeticSlot.GLOVES, "Hi-Score Pink", "For arcade legends.", UnlockCondition.ArcadeScore(50_000), c(0xFFFF4FA3)))
        add(CosmeticItem("gloves_robot", CosmeticSlot.GLOVES, "Chrome Fists", "Salvaged from a certain mainframe.", UnlockCondition.DefeatOpponent("mr_mainframe"), c(0xFF90A4AE)))
        // Trunks
        add(CosmeticItem("trunks_blue", CosmeticSlot.TRUNKS, "Blue Trunks", "Standard issue.", UnlockCondition.Default, c(0xFF2040C0)))
        add(CosmeticItem("trunks_red", CosmeticSlot.TRUNKS, "Red Trunks", "Faster? Probably not.", UnlockCondition.Default, c(0xFFC62828)))
        add(CosmeticItem("trunks_black", CosmeticSlot.TRUNKS, "Black Trunks", "Timeless.", UnlockCondition.Default, c(0xFF212121)))
        add(CosmeticItem("trunks_camo", CosmeticSlot.TRUNKS, "Drill Camo", "Sir, yes sir.", UnlockCondition.DefeatOpponent("sgt_klaxx"), c(0xFF4B5320)))
        add(CosmeticItem("trunks_chef", CosmeticSlot.TRUNKS, "Chef Whites", "Pristine. For now.", UnlockCondition.DefeatOpponent("chef_boulette"), c(0xFFFFFFFF)))
        add(CosmeticItem("trunks_velvet", CosmeticSlot.TRUNKS, "Ducal Velvet", "Terribly posh.", UnlockCondition.DefeatOpponent("duke_fitzsmythe"), c(0xFF0B3D91)))
        add(CosmeticItem("trunks_luchador", CosmeticSlot.TRUNKS, "Phantom Red", "Ghostly fast. Allegedly.", UnlockCondition.DefeatOpponent("el_fantasma"), c(0xFFD50000)))
        add(CosmeticItem("trunks_gold", CosmeticSlot.TRUNKS, "Franchise Gold", "Box office material.", UnlockCondition.DefeatOpponent("rex_royale"), c(0xFFFFD700)))
        add(CosmeticItem("trunks_streak", CosmeticSlot.TRUNKS, "Streaker Stripes", "Ten wins in a row in Arcade.", UnlockCondition.ArcadeStreak(10), c(0xFF00E676)))
        // Stripes
        add(CosmeticItem("stripe_white", CosmeticSlot.TRUNK_STRIPE, "White Stripe", "Clean.", UnlockCondition.Default, c(0xFFFFFFFF)))
        add(CosmeticItem("stripe_gold", CosmeticSlot.TRUNK_STRIPE, "Gold Stripe", "Fancy.", UnlockCondition.CareerWins(5), c(0xFFFFD700)))
        add(CosmeticItem("stripe_ice", CosmeticSlot.TRUNK_STRIPE, "Glacier Stripe", "Frosty trim.", UnlockCondition.DefeatOpponent("helga_fjordsen"), c(0xFF4FC3F7)))
        // Shoes
        add(CosmeticItem("shoes_black", CosmeticSlot.SHOES, "Black Boots", "Standard.", UnlockCondition.Default, c(0xFF202020)))
        add(CosmeticItem("shoes_white", CosmeticSlot.SHOES, "White Boots", "Squeaky.", UnlockCondition.Default, c(0xFFF5F5F5)))
        add(CosmeticItem("shoes_turbo", CosmeticSlot.SHOES, "Turbo Kicks", "Flame decals included.", UnlockCondition.DefeatOpponent("kip_turbo"), c(0xFFFF6F00)))
        add(CosmeticItem("shoes_gym", CosmeticSlot.SHOES, "Gym Rat High-Tops", "Twenty drills worn in.", UnlockCondition.TrainingSessions(20), c(0xFF8E24AA)))
        // Accessories
        add(CosmeticItem("acc_none", CosmeticSlot.ACCESSORY, "None", "Au naturel.", UnlockCondition.Default, accessory = Accessory.NONE))
        add(CosmeticItem("acc_headband", CosmeticSlot.ACCESSORY, "Headband", "Sweat management.", UnlockCondition.Default, accessory = Accessory.HEADBAND))
        add(CosmeticItem("acc_headgear", CosmeticSlot.ACCESSORY, "Sparring Headgear", "Safety first.", UnlockCondition.TrainingSessions(5), accessory = Accessory.HEADGEAR))
        add(CosmeticItem("acc_sunglasses", CosmeticSlot.ACCESSORY, "Shades", "Influencer-grade.", UnlockCondition.DefeatOpponent("biff_lowry"), accessory = Accessory.SUNGLASSES))
        add(CosmeticItem("acc_chef_hat", CosmeticSlot.ACCESSORY, "Toque", "Very tall. Very French.", UnlockCondition.DefeatOpponent("chef_boulette"), accessory = Accessory.CHEF_HAT))
        add(CosmeticItem("acc_top_hat", CosmeticSlot.ACCESSORY, "Top Hat", "Pilfered from a magician.", UnlockCondition.DefeatOpponent("marvelous_mortimer"), accessory = Accessory.TOP_HAT))
        add(CosmeticItem("acc_headphones", CosmeticSlot.ACCESSORY, "Studio Cans", "Bass boosted.", UnlockCondition.DefeatOpponent("dj_decibel"), accessory = Accessory.HEADPHONES))
        add(CosmeticItem("acc_chain", CosmeticSlot.ACCESSORY, "High-Roller Chain", "Definitely real gold.", UnlockCondition.DefeatOpponent("count_rollo"), accessory = Accessory.CHAIN))
        add(CosmeticItem("acc_viking", CosmeticSlot.ACCESSORY, "Viking Helm", "Horns are decorative.", UnlockCondition.DefeatOpponent("helga_fjordsen"), accessory = Accessory.VIKING_HELMET))
        add(CosmeticItem("acc_mask", CosmeticSlot.ACCESSORY, "Phantom Mask", "Mystery included.", UnlockCondition.AchievementEarned("untouchable"), accessory = Accessory.MASK))
        add(CosmeticItem("acc_eyepatch", CosmeticSlot.ACCESSORY, "Duelist's Patch", "Purely for drama.", UnlockCondition.DefeatOpponent("lucinda_thorn"), accessory = Accessory.EYEPATCH))
        add(CosmeticItem("acc_cape", CosmeticSlot.ACCESSORY, "Champion's Cape", "Swishy.", UnlockCondition.ClearLeague(3), accessory = Accessory.CAPE))
        add(CosmeticItem("acc_crown", CosmeticSlot.ACCESSORY, "The Crown", "Heavy is the head.", UnlockCondition.ClearLeague(4), accessory = Accessory.CROWN))
        // Hair
        add(CosmeticItem("hair_buzz", CosmeticSlot.HAIR, "Buzz Cut", "Low maintenance.", UnlockCondition.Default, hair = HairStyle.BUZZ))
        add(CosmeticItem("hair_bald", CosmeticSlot.HAIR, "Clean Dome", "Aerodynamic.", UnlockCondition.Default, hair = HairStyle.BALD))
        add(CosmeticItem("hair_ponytail", CosmeticSlot.HAIR, "Ponytail", "Swingy.", UnlockCondition.Default, hair = HairStyle.PONYTAIL))
        add(CosmeticItem("hair_afro", CosmeticSlot.HAIR, "Afro", "Volume.", UnlockCondition.Default, hair = HairStyle.AFRO))
        add(CosmeticItem("hair_spiky", CosmeticSlot.HAIR, "Spikes", "Gel-powered.", UnlockCondition.Default, hair = HairStyle.SPIKY))
        add(CosmeticItem("hair_long", CosmeticSlot.HAIR, "Flowing Locks", "Wind machine sold separately.", UnlockCondition.Default, hair = HairStyle.LONG))
        add(CosmeticItem("hair_mullet", CosmeticSlot.HAIR, "Paperboy Mullet", "Business up front.", UnlockCondition.DefeatOpponent("gus_pemberton"), hair = HairStyle.MULLET))
        add(CosmeticItem("hair_mohawk", CosmeticSlot.HAIR, "Lil' Mohawk", "Tall where it counts.", UnlockCondition.DefeatOpponent("lil_tank"), hair = HairStyle.MOHAWK))
        add(CosmeticItem("hair_pompadour", CosmeticSlot.HAIR, "Pompadour", "Requires a whole can of spray.", UnlockCondition.CareerWins(3), hair = HairStyle.POMPADOUR))
        add(CosmeticItem("hair_topknot", CosmeticSlot.HAIR, "Topknot", "Kingly.", UnlockCondition.DefeatOpponent("goliath_kingsley"), hair = HairStyle.TOPKNOT))
        add(CosmeticItem("haircolor_black", CosmeticSlot.HAIR_COLOR, "Black", "Classic.", UnlockCondition.Default, c(0xFF1A1A1A)))
        add(CosmeticItem("haircolor_brown", CosmeticSlot.HAIR_COLOR, "Brown", "Earthy.", UnlockCondition.Default, c(0xFF5D3A1A)))
        add(CosmeticItem("haircolor_blonde", CosmeticSlot.HAIR_COLOR, "Blonde", "Sunny.", UnlockCondition.Default, c(0xFFF5D76E)))
        add(CosmeticItem("haircolor_red", CosmeticSlot.HAIR_COLOR, "Ginger", "Fiery.", UnlockCondition.Default, c(0xFFB5651D)))
        add(CosmeticItem("haircolor_silver", CosmeticSlot.HAIR_COLOR, "Silver Fox", "Distinguished.", UnlockCondition.DefeatOpponent("thaddeus_grit"), c(0xFFDDDDDD)))
        add(CosmeticItem("haircolor_neon", CosmeticSlot.HAIR_COLOR, "Neon Green", "Visible from space.", UnlockCondition.ArcadeScore(20_000), c(0xFF22CC44)))
        // Facial hair
        add(CosmeticItem("face_none", CosmeticSlot.FACIAL_HAIR, "Clean Shaven", "Smooth.", UnlockCondition.Default, facialHair = FacialHair.NONE))
        add(CosmeticItem("face_beard", CosmeticSlot.FACIAL_HAIR, "Beard", "Rugged.", UnlockCondition.Default, facialHair = FacialHair.BEARD))
        add(CosmeticItem("face_goatee", CosmeticSlot.FACIAL_HAIR, "Goatee", "Scholarly.", UnlockCondition.DefeatOpponent("percival_knuckles"), facialHair = FacialHair.GOATEE))
        add(CosmeticItem("face_mustache", CosmeticSlot.FACIAL_HAIR, "Baker's Mustache", "Holds flour well.", UnlockCondition.DefeatOpponent("doughboy_delgado"), facialHair = FacialHair.MUSTACHE))
        add(CosmeticItem("face_handlebar", CosmeticSlot.FACIAL_HAIR, "Handlebar", "Twirl-ready.", UnlockCondition.DefeatOpponent("marvelous_mortimer"), facialHair = FacialHair.HANDLEBAR))
        add(CosmeticItem("face_sideburns", CosmeticSlot.FACIAL_HAIR, "Mutton Chops", "Vintage.", UnlockCondition.AchievementEarned("comeback_kid"), facialHair = FacialHair.SIDEBURNS))
        // Entrances
        add(CosmeticItem("entrance_walk", CosmeticSlot.ENTRANCE, "Classic Walkout", entrances[0].description, UnlockCondition.Default))
        add(CosmeticItem("entrance_shadowbox", CosmeticSlot.ENTRANCE, "Shadowbox", entrances[1].description, UnlockCondition.TrainingSessions(1)))
        add(CosmeticItem("entrance_flex", CosmeticSlot.ENTRANCE, "Double Flex", entrances[2].description, UnlockCondition.AchievementEarned("first_ko")))
        add(CosmeticItem("entrance_moonwalk", CosmeticSlot.ENTRANCE, "Moonwalk", entrances[3].description, UnlockCondition.DefeatOpponent("dj_decibel")))
        add(CosmeticItem("entrance_confetti", CosmeticSlot.ENTRANCE, "Confetti Cannon", entrances[4].description, UnlockCondition.ClearLeague(1)))
        add(CosmeticItem("entrance_fireworks", CosmeticSlot.ENTRANCE, "Pyrotechnics", entrances[5].description, UnlockCondition.ArcadeStreak(5)))
        add(CosmeticItem("entrance_throne", CosmeticSlot.ENTRANCE, "Royal Procession", entrances[6].description, UnlockCondition.ClearLeague(4)))
    }

    fun byId(id: String?): CosmeticItem? = id?.let { i -> all.firstOrNull { it.id == i } }

    fun bySlot(slot: CosmeticSlot): List<CosmeticItem> = all.filter { it.slot == slot }

    val defaults: Set<String> get() = all.filter { it.unlock == UnlockCondition.Default }.map { it.id }.toSet()

    fun isSatisfied(cond: UnlockCondition, p: PlayerProfile): Boolean = when (cond) {
        UnlockCondition.Default -> true
        is UnlockCondition.DefeatOpponent -> cond.opponentId in p.career.defeated
        is UnlockCondition.ClearLeague -> Career.isLeagueCleared(p.career, cond.league)
        is UnlockCondition.AchievementEarned -> cond.achievementId in p.achievements
        is UnlockCondition.ArcadeScore -> p.arcade.bestScore >= cond.score
        is UnlockCondition.ArcadeStreak -> p.arcade.bestStreak >= cond.wins
        is UnlockCondition.TrainingSessions -> p.training.values.sumOf { it.sessions } >= cond.count
        is UnlockCondition.CareerWins -> p.career.wins >= cond.wins
    }

    /** All items the profile qualifies for (already-unlocked items stay unlocked). */
    fun unlockedIds(p: PlayerProfile): Set<String> = p.unlockedCosmetics + all.filter { isSatisfied(it.unlock, p) }.map { it.id }

    /** Applies equipped (and unlocked) cosmetics on top of the archetype's base look. */
    fun applyTo(base: BoxerLook, c: Customization, unlocked: Set<String>? = null): BoxerLook {
        fun item(id: String?, slot: CosmeticSlot) = byId(id)?.takeIf { it.slot == slot && (unlocked == null || it.id in unlocked) }
        var look = base
        item(c.gloves, CosmeticSlot.GLOVES)?.color?.let { look = look.copy(gloves = it) }
        item(c.trunks, CosmeticSlot.TRUNKS)?.color?.let { look = look.copy(trunks = it) }
        item(c.trunkStripe, CosmeticSlot.TRUNK_STRIPE)?.color?.let { look = look.copy(trunkStripe = it) }
        item(c.shoes, CosmeticSlot.SHOES)?.color?.let { look = look.copy(shoes = it) }
        item(c.accessory, CosmeticSlot.ACCESSORY)?.accessory?.let { look = look.copy(accessory = it) }
        item(c.hair, CosmeticSlot.HAIR)?.hair?.let { look = look.copy(hair = it) }
        item(c.hairColor, CosmeticSlot.HAIR_COLOR)?.color?.let { look = look.copy(hairColor = it) }
        item(c.facialHair, CosmeticSlot.FACIAL_HAIR)?.facialHair?.let { look = look.copy(facialHair = it) }
        c.skinTone?.let { look = look.copy(skin = it) }
        return look
    }

    /** The player's in-fight look for a profile. */
    fun lookFor(p: PlayerProfile): BoxerLook =
        applyTo(PlayerArchetypes.byId(p.archetypeId).look, p.customization, unlockedIds(p))
}
