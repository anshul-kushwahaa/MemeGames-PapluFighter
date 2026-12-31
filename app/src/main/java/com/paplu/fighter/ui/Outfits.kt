package com.paplu.fighter.ui

enum class Top { BARE, TSHIRT, TANK, JACKET, VEST, ROBE, GI, ARMOR }

enum class Bottom { SHORTS, PANTS, DHOTI, SKIRT }

enum class Head {
    SHORT_HAIR, BALD, CAP, HEADBAND, HOOD, MASK, TOPKNOT, STRAW_HAT, HELMET, HORNS, CROWN, PONYTAIL, FLAME_HAIR
}

enum class Beard { NONE, STUBBLE, MOUSTACHE, LONG_WHITE }

/** Colours are ARGB; zero means "not worn". */
class Outfit(
    val top: Top,
    val topColor: Int,
    val bottom: Bottom,
    val bottomColor: Int,
    val head: Head,
    val headColor: Int,
    val belt: Int = 0,
    val shoes: Int = 0,
    val gloves: Int = 0,
    val cape: Int = 0,
    val beard: Beard = Beard.NONE,
    val skin: Int = 0xFFD9A06B.toInt(),
    val eyes: Int = 0xFF1B1B1B.toInt(),
    val tikka: Boolean = false,
    val scar: Boolean = false,
)

object Outfits {
    private fun c(value: Long) = value.toInt()

    private const val PALE = 0xFFF1C8A0.toInt()
    private const val TAN = 0xFFC68642.toInt()
    private const val BROWN = 0xFF9C6B43.toInt()

    /** The player: a dhoti, a tikka and nothing else. */
    val paplu = Outfit(
        top = Top.BARE, topColor = 0,
        bottom = Bottom.DHOTI, bottomColor = c(0xFFFFF3DC),
        head = Head.SHORT_HAIR, headColor = c(0xFF1C120C),
        skin = c(0xFFC98B55), tikka = true,
    )

    private val enemies = listOf(
        // 1 Rookie
        Outfit(Top.TSHIRT, c(0xFFECEFF1), Bottom.SHORTS, c(0xFF3949AB), Head.CAP, c(0xFFE53935), shoes = c(0xFFEEEEEE), skin = PALE),
        // 2 Brawler
        Outfit(Top.TANK, c(0xFFC62828), Bottom.PANTS, c(0xFF37577A), Head.SHORT_HAIR, c(0xFF3E2723), belt = c(0xFF4E342E),
            shoes = c(0xFF5D4037), beard = Beard.STUBBLE, skin = TAN),
        // 3 Kicker
        Outfit(Top.TSHIRT, c(0xFF00897B), Bottom.SHORTS, c(0xFF004D40), Head.HEADBAND, c(0xFFFFEB3B), shoes = c(0xFFFF7043)),
        // 4 Big Bruno
        Outfit(Top.VEST, c(0xFF5D4037), Bottom.PANTS, c(0xFF263238), Head.BALD, 0, belt = c(0xFFFFC107), shoes = c(0xFF212121),
            gloves = c(0xFF6D4C41), beard = Beard.MOUSTACHE, skin = TAN, scar = true),
        // 5 Runner
        Outfit(Top.JACKET, c(0xFF1E88E5), Bottom.PANTS, c(0xFF1565C0), Head.HEADBAND, c(0xFFFFFFFF), shoes = c(0xFFFFFFFF)),
        // 6 Thug
        Outfit(Top.JACKET, c(0xFF212121), Bottom.PANTS, c(0xFF455A64), Head.HOOD, c(0xFF4527A0), shoes = c(0xFF111111),
            beard = Beard.STUBBLE, skin = BROWN, scar = true),
        // 7 Stick Monk
        Outfit(Top.ROBE, c(0xFFEF6C00), Bottom.SKIRT, c(0xFFEF6C00), Head.BALD, 0, belt = c(0xFF8D3B00), skin = TAN),
        // 8 Master Bo
        Outfit(Top.ROBE, c(0xFFFBC02D), Bottom.SKIRT, c(0xFFF9A825), Head.TOPKNOT, c(0xFFEEEEEE), belt = c(0xFFB71C1C),
            shoes = c(0xFF212121), beard = Beard.LONG_WHITE),
        // 9 Scout
        Outfit(Top.TSHIRT, c(0xFF558B2F), Bottom.PANTS, c(0xFF795548), Head.HOOD, c(0xFF33691E), belt = c(0xFF3E2723),
            shoes = c(0xFF4E342E), skin = PALE),
        // 10 Ronin
        Outfit(Top.GI, c(0xFF546E7A), Bottom.SKIRT, c(0xFF263238), Head.STRAW_HAT, c(0xFFD7B56D), belt = c(0xFF8D6E63),
            beard = Beard.STUBBLE),
        // 11 Shadow Step
        Outfit(Top.GI, c(0xFF00363A), Bottom.PANTS, c(0xFF00252A), Head.MASK, c(0xFF006064), belt = c(0xFF26C6DA),
            shoes = c(0xFF001012), gloves = c(0xFF00252A)),
        // 12 The Phantom
        Outfit(Top.ROBE, c(0xFF4A148C), Bottom.PANTS, c(0xFF1A0033), Head.HOOD, c(0xFF311B92), shoes = c(0xFF12002B),
            gloves = c(0xFFD1C4E9), cape = c(0xFF6A1B9A), skin = c(0xFFCFC4DE), eyes = c(0xFFE040FB)),
        // 13 Ember
        Outfit(Top.GI, c(0xFFE64A19), Bottom.PANTS, c(0xFF8D1F00), Head.FLAME_HAIR, c(0xFFFF9100), belt = c(0xFFFFD54F),
            shoes = c(0xFF3E1A00)),
        // 14 Ash Guard
        Outfit(Top.ARMOR, c(0xFF9E9E9E), Bottom.PANTS, c(0xFF424242), Head.HELMET, c(0xFFB0BEC5), belt = c(0xFF5D4037),
            shoes = c(0xFF616161), gloves = c(0xFF757575), skin = BROWN),
        // 15 Blade Dancer
        Outfit(Top.TANK, c(0xFFD81B60), Bottom.SKIRT, c(0xFFEC407A), Head.PONYTAIL, c(0xFF1A0F14), belt = c(0xFFFFD700),
            shoes = c(0xFF880E4F), skin = PALE),
        // 16 Inferno
        Outfit(Top.ARMOR, c(0xFF8E1600), Bottom.PANTS, c(0xFF1C0A00), Head.HORNS, c(0xFFFF6D00), belt = c(0xFFFF9100),
            shoes = c(0xFF2B0D00), gloves = c(0xFFFF3D00), cape = c(0xFF3E0B00), skin = c(0xFFB5503A), eyes = c(0xFFFFEA00)),
        // 17 Acolyte
        Outfit(Top.ROBE, c(0xFF283593), Bottom.SKIRT, c(0xFF1A237E), Head.HOOD, c(0xFF303F9F), belt = c(0xFF9FA8DA), skin = PALE),
        // 18 Night Blade
        Outfit(Top.GI, c(0xFF17191C), Bottom.PANTS, c(0xFF0D0E10), Head.MASK, c(0xFF23262B), belt = c(0xFFB0BEC5),
            shoes = c(0xFF000000), gloves = c(0xFF111111), cape = c(0xFFB71C1C)),
        // 19 Elder
        Outfit(Top.ROBE, c(0xFF33691E), Bottom.SKIRT, c(0xFF1B5E20), Head.BALD, 0, belt = c(0xFFD4AF37), shoes = c(0xFF3E2723),
            beard = Beard.LONG_WHITE, skin = BROWN),
        // 20 Shadow King
        Outfit(Top.ARMOR, c(0xFF141018), Bottom.PANTS, c(0xFF0B080E), Head.CROWN, c(0xFFFFC400), belt = c(0xFFD50000),
            shoes = c(0xFF000000), gloves = c(0xFF5B0000), cape = c(0xFF9B0000), beard = Beard.MOUSTACHE,
            skin = c(0xFF8D7B8F), eyes = c(0xFFFF1744)),
    )

    fun enemy(level: Int): Outfit = enemies[level - 1]
}
