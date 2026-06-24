package com.weressobach.app.model

import kotlinx.serialization.Serializable

@Serializable
data class GolfTee(
    val id: String,
    val venueId: String,
    val color: String,
    val courseRating: Double? = null,
    val slope: Int? = null,
    val par1: Int = 4, val par2: Int = 4, val par3: Int = 4,
    val par4: Int = 4, val par5: Int = 4, val par6: Int = 4,
    val par7: Int = 4, val par8: Int = 4, val par9: Int = 4,
    val par10: Int = 4, val par11: Int = 4, val par12: Int = 4,
    val par13: Int = 4, val par14: Int = 4, val par15: Int = 4,
    val par16: Int = 4, val par17: Int = 4, val par18: Int = 4,
    val si1: Int? = null, val si2: Int? = null, val si3: Int? = null,
    val si4: Int? = null, val si5: Int? = null, val si6: Int? = null,
    val si7: Int? = null, val si8: Int? = null, val si9: Int? = null,
    val si10: Int? = null, val si11: Int? = null, val si12: Int? = null,
    val si13: Int? = null, val si14: Int? = null, val si15: Int? = null,
    val si16: Int? = null, val si17: Int? = null, val si18: Int? = null,
) {
    fun parForHole(hole: Int): Int = when (hole) {
        1 -> par1; 2 -> par2; 3 -> par3; 4 -> par4; 5 -> par5; 6 -> par6
        7 -> par7; 8 -> par8; 9 -> par9; 10 -> par10; 11 -> par11; 12 -> par12
        13 -> par13; 14 -> par14; 15 -> par15; 16 -> par16; 17 -> par17; 18 -> par18
        else -> 4
    }

    fun siForHole(hole: Int): Int? = when (hole) {
        1 -> si1; 2 -> si2; 3 -> si3; 4 -> si4; 5 -> si5; 6 -> si6
        7 -> si7; 8 -> si8; 9 -> si9; 10 -> si10; 11 -> si11; 12 -> si12
        13 -> si13; 14 -> si14; 15 -> si15; 16 -> si16; 17 -> si17; 18 -> si18
        else -> null
    }

    fun totalPar(): Int = (1..18).sumOf { parForHole(it) }
}
