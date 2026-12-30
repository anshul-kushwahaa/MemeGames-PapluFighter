package com.paplu.fighter.game

enum class Weapon(val extraReach: Float, val damageScale: Float) {
    NONE(0f, 1f),
    STAFF(45f, 1.1f),
    SWORD(35f, 1.2f),
}

enum class World(val title: String) {
    DOJO("Dojo"),
    ROOFTOP("Rooftops"),
    FOREST("Bamboo Forest"),
    VOLCANO("Volcano"),
    TEMPLE("Shadow Temple"),
}

data class LevelConfig(
    val number: Int,
    val enemyName: String,
    val world: World,
    val enemyColor: Int,
    val hp: Float,
    /** Multiplier on the damage the enemy deals. */
    val power: Float,
    /** Walk speed in world units per tick. */
    val speed: Float,
    /** Ticks between AI decisions; lower is sharper. */
    val reaction: Int,
    val aggression: Float,
    val blockChance: Float,
    val comboChance: Float,
    val weapon: Weapon = Weapon.NONE,
    val size: Float = 1f,
    val boss: Boolean = false,
    /** Bosses with armor do not flinch from light hits. */
    val armor: Boolean = false,
    val canBlast: Boolean = false,
    val canTeleport: Boolean = false,
    val canSlam: Boolean = false,
)

object Levels {
    private fun level(
        n: Int,
        name: String,
        color: Long,
        weapon: Weapon = Weapon.NONE,
        size: Float = 1f,
        armor: Boolean = false,
        canBlast: Boolean = false,
        canTeleport: Boolean = false,
        canSlam: Boolean = false,
    ): LevelConfig {
        // t runs from 0 (level 1) to 1 (level 20) and drives the difficulty curve.
        val t = (n - 1) / 19f
        val boss = n % 4 == 0
        return LevelConfig(
            number = n,
            enemyName = name,
            world = World.entries[(n - 1) / 4],
            enemyColor = color.toInt(),
            hp = 60f + 80f * t + if (boss) 25f else 0f,
            power = 0.65f + 0.7f * t,
            speed = 3.2f + 2.4f * t,
            reaction = (34 - 24 * t).toInt(),
            aggression = 0.30f + 0.55f * t,
            blockChance = 0.05f + 0.55f * t,
            comboChance = 0.10f + 0.75f * t,
            weapon = weapon,
            size = size,
            boss = boss,
            armor = armor,
            canBlast = canBlast,
            canTeleport = canTeleport,
            canSlam = canSlam,
        )
    }

    val all: List<LevelConfig> = listOf(
        level(1, "Rookie", 0xFF78909C),
        level(2, "Brawler", 0xFF8D6E63),
        level(3, "Kicker", 0xFF26A69A),
        level(4, "BIG BRUNO", 0xFFEF6C00, size = 1.3f, armor = true, canSlam = true),

        level(5, "Runner", 0xFF42A5F5),
        level(6, "Thug", 0xFF7E57C2),
        level(7, "Stick Monk", 0xFFFFB300, weapon = Weapon.STAFF),
        level(8, "MASTER BO", 0xFFFDD835, weapon = Weapon.STAFF, size = 1.12f, canSlam = true),

        level(9, "Scout", 0xFF66BB6A),
        level(10, "Ronin", 0xFF9CCC65, weapon = Weapon.SWORD),
        level(11, "Shadow Step", 0xFF26C6DA),
        level(12, "THE PHANTOM", 0xFFAB47BC, size = 1.08f, canTeleport = true),

        level(13, "Ember", 0xFFFF7043, canBlast = true),
        level(14, "Ash Guard", 0xFFBDBDBD, weapon = Weapon.STAFF),
        level(15, "Blade Dancer", 0xFFEC407A, weapon = Weapon.SWORD),
        level(16, "INFERNO", 0xFFFF3D00, size = 1.2f, armor = true, canBlast = true, canSlam = true),

        level(17, "Acolyte", 0xFF5C6BC0, canBlast = true),
        level(18, "Night Blade", 0xFF90A4AE, weapon = Weapon.SWORD, canTeleport = true),
        level(19, "Elder", 0xFFD4E157, weapon = Weapon.STAFF, canBlast = true),
        level(
            20, "SHADOW KING", 0xFFD50000, weapon = Weapon.SWORD, size = 1.25f,
            armor = true, canBlast = true, canTeleport = true, canSlam = true,
        ),
    )

    fun get(number: Int): LevelConfig = all[number - 1]
}
