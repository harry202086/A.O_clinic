package com.aoclinic.domain.anatomy

import com.aoclinic.ui.components.map.ToothAnatomyType
import com.aoclinic.ui.components.map.ToothOrientation

data class ToothAnatomySpec(
    val toothNumber: Int,
    val anatomyType: ToothAnatomyType,
    val orientation: ToothOrientation,
    val quadrant: Int,
    val nameEn: String,
    val isDeciduous: Boolean
)

object FdiAnatomyRegistry {
    private val specs = mapOf(
        // Q1: Upper Right Permanent (11-18)
        18 to ToothAnatomySpec(18, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right Third Molar", false),
        17 to ToothAnatomySpec(17, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right Second Molar", false),
        16 to ToothAnatomySpec(16, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right First Molar", false),
        15 to ToothAnatomySpec(15, ToothAnatomyType.PREMOLAR, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right Second Premolar", false),
        14 to ToothAnatomySpec(14, ToothAnatomyType.PREMOLAR, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right First Premolar", false),
        13 to ToothAnatomySpec(13, ToothAnatomyType.CANINE, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right Canine", false),
        12 to ToothAnatomySpec(12, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right Lateral Incisor", false),
        11 to ToothAnatomySpec(11, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 1, "Upper Right Central Incisor", false),

        // Q2: Upper Left Permanent (21-28)
        21 to ToothAnatomySpec(21, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left Central Incisor", false),
        22 to ToothAnatomySpec(22, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left Lateral Incisor", false),
        23 to ToothAnatomySpec(23, ToothAnatomyType.CANINE, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left Canine", false),
        24 to ToothAnatomySpec(24, ToothAnatomyType.PREMOLAR, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left First Premolar", false),
        25 to ToothAnatomySpec(25, ToothAnatomyType.PREMOLAR, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left Second Premolar", false),
        26 to ToothAnatomySpec(26, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left First Molar", false),
        27 to ToothAnatomySpec(27, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left Second Molar", false),
        28 to ToothAnatomySpec(28, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 2, "Upper Left Third Molar", false),

        // Q3: Lower Left Permanent (31-38)
        31 to ToothAnatomySpec(31, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left Central Incisor", false),
        32 to ToothAnatomySpec(32, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left Lateral Incisor", false),
        33 to ToothAnatomySpec(33, ToothAnatomyType.CANINE, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left Canine", false),
        34 to ToothAnatomySpec(34, ToothAnatomyType.PREMOLAR, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left First Premolar", false),
        35 to ToothAnatomySpec(35, ToothAnatomyType.PREMOLAR, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left Second Premolar", false),
        36 to ToothAnatomySpec(36, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left First Molar", false),
        37 to ToothAnatomySpec(37, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left Second Molar", false),
        38 to ToothAnatomySpec(38, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 3, "Lower Left Third Molar", false),

        // Q4: Lower Right Permanent (41-48)
        41 to ToothAnatomySpec(41, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right Central Incisor", false),
        42 to ToothAnatomySpec(42, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right Lateral Incisor", false),
        43 to ToothAnatomySpec(43, ToothAnatomyType.CANINE, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right Canine", false),
        44 to ToothAnatomySpec(44, ToothAnatomyType.PREMOLAR, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right First Premolar", false),
        45 to ToothAnatomySpec(45, ToothAnatomyType.PREMOLAR, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right Second Premolar", false),
        46 to ToothAnatomySpec(46, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right First Molar", false),
        47 to ToothAnatomySpec(47, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right Second Molar", false),
        48 to ToothAnatomySpec(48, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 4, "Lower Right Third Molar", false),

        // Deciduous Upper Right (51-55)
        55 to ToothAnatomySpec(55, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 5, "Upper Right Second Deciduous Molar", true),
        54 to ToothAnatomySpec(54, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 5, "Upper Right First Deciduous Molar", true),
        53 to ToothAnatomySpec(53, ToothAnatomyType.CANINE, ToothOrientation.MAXILLARY_UPPER, 5, "Upper Right Deciduous Canine", true),
        52 to ToothAnatomySpec(52, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 5, "Upper Right Deciduous Lateral Incisor", true),
        51 to ToothAnatomySpec(51, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 5, "Upper Right Deciduous Central Incisor", true),

        // Deciduous Upper Left (61-65)
        61 to ToothAnatomySpec(61, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 6, "Upper Left Deciduous Central Incisor", true),
        62 to ToothAnatomySpec(62, ToothAnatomyType.INCISOR, ToothOrientation.MAXILLARY_UPPER, 6, "Upper Left Deciduous Lateral Incisor", true),
        63 to ToothAnatomySpec(63, ToothAnatomyType.CANINE, ToothOrientation.MAXILLARY_UPPER, 6, "Upper Left Deciduous Canine", true),
        64 to ToothAnatomySpec(64, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 6, "Upper Left First Deciduous Molar", true),
        65 to ToothAnatomySpec(65, ToothAnatomyType.MOLAR, ToothOrientation.MAXILLARY_UPPER, 6, "Upper Left Second Deciduous Molar", true),

        // Deciduous Lower Left (71-75)
        71 to ToothAnatomySpec(71, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 7, "Lower Left Deciduous Central Incisor", true),
        72 to ToothAnatomySpec(72, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 7, "Lower Left Deciduous Lateral Incisor", true),
        73 to ToothAnatomySpec(73, ToothAnatomyType.CANINE, ToothOrientation.MANDIBULAR_LOWER, 7, "Lower Left Deciduous Canine", true),
        74 to ToothAnatomySpec(74, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 7, "Lower Left First Deciduous Molar", true),
        75 to ToothAnatomySpec(75, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 7, "Lower Left Second Deciduous Molar", true),

        // Deciduous Lower Right (81-85)
        81 to ToothAnatomySpec(81, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 8, "Lower Right Deciduous Central Incisor", true),
        82 to ToothAnatomySpec(82, ToothAnatomyType.INCISOR, ToothOrientation.MANDIBULAR_LOWER, 8, "Lower Right Deciduous Lateral Incisor", true),
        83 to ToothAnatomySpec(83, ToothAnatomyType.CANINE, ToothOrientation.MANDIBULAR_LOWER, 8, "Lower Right Deciduous Canine", true),
        84 to ToothAnatomySpec(84, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 8, "Lower Right First Deciduous Molar", true),
        85 to ToothAnatomySpec(85, ToothAnatomyType.MOLAR, ToothOrientation.MANDIBULAR_LOWER, 8, "Lower Right Second Deciduous Molar", true)
    )

    fun getSpec(toothNumber: Int): ToothAnatomySpec {
        return specs[toothNumber] ?: ToothAnatomySpec(
            toothNumber = toothNumber,
            anatomyType = ToothAnatomyType.MOLAR,
            orientation = if (toothNumber / 10 in listOf(3, 4, 7, 8)) ToothOrientation.MANDIBULAR_LOWER else ToothOrientation.MAXILLARY_UPPER,
            quadrant = toothNumber / 10,
            nameEn = "Tooth #$toothNumber",
            isDeciduous = toothNumber > 50
        )
    }
}
