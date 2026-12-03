package com.aoclinic.ui.components.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aoclinic.ui.theme.v2.AoTheme
import com.aoclinic.domain.model.v2.PatientAvatarType
import com.aoclinic.domain.model.v2.PatientGender

@Composable
fun PatientAvatar(
    gender: PatientGender,
    ageYears: Int,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    childCutoffAge: Int = 12
) {
    val avatarType = PatientAvatarType.resolve(gender, ageYears, childCutoffAge)
    PatientAvatarByType(
        type = avatarType,
        modifier = modifier,
        size = size
    )
}

@Composable
fun PatientAvatarByType(
    type: PatientAvatarType,
    modifier: Modifier = Modifier,
    size: Dp = 48.dp
) {
    val isDark = AoTheme.colors.isDark

    val (bgColor, skinColor, hairColor, clothesColor) = when (type) {
        PatientAvatarType.MAN -> AvatarPalette(
            bg = if (isDark) Color(0xFF16324A) else Color(0xFFE3EDF7),
            skin = Color(0xFFF3C7A8),
            hair = if (isDark) Color(0xFF1E262C) else Color(0xFF2E241E),
            clothes = if (isDark) Color(0xFF2E6B9E) else Color(0xFF2C6CA4)
        )
        PatientAvatarType.WOMAN -> AvatarPalette(
            bg = if (isDark) Color(0xFF421E32) else Color(0xFFFCE7F1),
            skin = Color(0xFFF7D1BA),
            hair = if (isDark) Color(0xFF2E1C24) else Color(0xFF42261D),
            clothes = if (isDark) Color(0xFFB54E82) else Color(0xFFD65D98)
        )
        PatientAvatarType.BOY -> AvatarPalette(
            bg = if (isDark) Color(0xFF133636) else Color(0xFFE2F4F2),
            skin = Color(0xFFF7D1BA),
            hair = if (isDark) Color(0xFF2C3E3A) else Color(0xFF473627),
            clothes = if (isDark) Color(0xFF259489) else Color(0xFF1B8A7E)
        )
        PatientAvatarType.GIRL -> AvatarPalette(
            bg = if (isDark) Color(0xFF442A16) else Color(0xFFFEEFE3),
            skin = Color(0xFFF9D8C4),
            hair = if (isDark) Color(0xFF382319) else Color(0xFF5A3620),
            clothes = if (isDark) Color(0xFFD97226) else Color(0xFFEB7F32)
        )
    }

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size)) {
            val w = this.size.width
            val h = this.size.height

            // 1. Circle Background
            drawCircle(
                color = bgColor,
                radius = w / 2f,
                center = Offset(w / 2f, h / 2f)
            )

            when (type) {
                PatientAvatarType.MAN -> drawMan(w, h, skinColor, hairColor, clothesColor)
                PatientAvatarType.WOMAN -> drawWoman(w, h, skinColor, hairColor, clothesColor)
                PatientAvatarType.BOY -> drawBoy(w, h, skinColor, hairColor, clothesColor)
                PatientAvatarType.GIRL -> drawGirl(w, h, skinColor, hairColor, clothesColor)
            }
        }
    }
}

private data class AvatarPalette(
    val bg: Color,
    val skin: Color,
    val hair: Color,
    val clothes: Color
)

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMan(
    w: Float,
    h: Float,
    skin: Color,
    hair: Color,
    clothes: Color
) {
    // Broad shoulders at the bottom
    val shoulderPath = Path().apply {
        moveTo(w * 0.12f, h)
        cubicTo(w * 0.15f, h * 0.70f, w * 0.30f, h * 0.64f, w * 0.50f, h * 0.66f)
        cubicTo(w * 0.70f, h * 0.64f, w * 0.85f, h * 0.70f, w * 0.88f, h)
        close()
    }
    drawPath(shoulderPath, color = clothes)

    // Neck
    drawRect(
        color = skin,
        topLeft = Offset(w * 0.44f, h * 0.52f),
        size = Size(w * 0.12f, h * 0.16f)
    )

    // Head
    drawCircle(
        color = skin,
        radius = w * 0.22f,
        center = Offset(w * 0.50f, h * 0.40f)
    )

    // Short hair on top
    val hairPath = Path().apply {
        moveTo(w * 0.28f, h * 0.40f)
        cubicTo(w * 0.28f, h * 0.18f, w * 0.72f, h * 0.18f, w * 0.72f, h * 0.40f)
        cubicTo(w * 0.66f, h * 0.28f, w * 0.34f, h * 0.28f, w * 0.28f, h * 0.40f)
        close()
    }
    drawPath(hairPath, color = hair)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWoman(
    w: Float,
    h: Float,
    skin: Color,
    hair: Color,
    clothes: Color
) {
    // Long hair in the back
    val backHairPath = Path().apply {
        moveTo(w * 0.24f, h * 0.38f)
        cubicTo(w * 0.20f, h * 0.55f, w * 0.22f, h * 0.82f, w * 0.32f, h * 0.90f)
        lineTo(w * 0.68f, h * 0.90f)
        cubicTo(w * 0.78f, h * 0.82f, w * 0.80f, h * 0.55f, w * 0.76f, h * 0.38f)
        close()
    }
    drawPath(backHairPath, color = hair)

    // Narrower/softer shoulders
    val shoulderPath = Path().apply {
        moveTo(w * 0.18f, h)
        cubicTo(w * 0.22f, h * 0.73f, w * 0.34f, h * 0.68f, w * 0.50f, h * 0.69f)
        cubicTo(w * 0.66f, h * 0.68f, w * 0.78f, h * 0.73f, w * 0.82f, h)
        close()
    }
    drawPath(shoulderPath, color = clothes)

    // Neck
    drawRect(
        color = skin,
        topLeft = Offset(w * 0.45f, h * 0.52f),
        size = Size(w * 0.10f, h * 0.15f)
    )

    // Head
    drawCircle(
        color = skin,
        radius = w * 0.21f,
        center = Offset(w * 0.50f, h * 0.40f)
    )

    // Front hair framing face
    val frontHairPath = Path().apply {
        moveTo(w * 0.26f, h * 0.42f)
        cubicTo(w * 0.28f, h * 0.18f, w * 0.72f, h * 0.18f, w * 0.74f, h * 0.42f)
        cubicTo(w * 0.68f, h * 0.26f, w * 0.58f, h * 0.28f, w * 0.50f, h * 0.32f)
        cubicTo(w * 0.42f, h * 0.28f, w * 0.32f, h * 0.26f, w * 0.26f, h * 0.42f)
        close()
    }
    drawPath(frontHairPath, color = hair)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawBoy(
    w: Float,
    h: Float,
    skin: Color,
    hair: Color,
    clothes: Color
) {
    // Smaller shoulders (child proportion)
    val shoulderPath = Path().apply {
        moveTo(w * 0.20f, h)
        cubicTo(w * 0.24f, h * 0.75f, w * 0.35f, h * 0.70f, w * 0.50f, h * 0.71f)
        cubicTo(w * 0.65f, h * 0.70f, w * 0.76f, h * 0.75f, w * 0.80f, h)
        close()
    }
    drawPath(shoulderPath, color = clothes)

    // Neck
    drawRect(
        color = skin,
        topLeft = Offset(w * 0.45f, h * 0.54f),
        size = Size(w * 0.10f, h * 0.12f)
    )

    // Larger head relative to body (child-like)
    drawCircle(
        color = skin,
        radius = w * 0.24f,
        center = Offset(w * 0.50f, h * 0.38f)
    )

    // Boy's messy hair with a tuft/strand on top
    val hairPath = Path().apply {
        moveTo(w * 0.24f, h * 0.38f)
        cubicTo(w * 0.24f, h * 0.14f, w * 0.45f, h * 0.10f, w * 0.50f, h * 0.08f) // tuft
        cubicTo(w * 0.55f, h * 0.12f, w * 0.76f, h * 0.14f, w * 0.76f, h * 0.38f)
        cubicTo(w * 0.68f, h * 0.26f, w * 0.32f, h * 0.26f, w * 0.24f, h * 0.38f)
        close()
    }
    drawPath(hairPath, color = hair)
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawGirl(
    w: Float,
    h: Float,
    skin: Color,
    hair: Color,
    clothes: Color
) {
    // Left pigtail
    drawCircle(
        color = hair,
        radius = w * 0.11f,
        center = Offset(w * 0.18f, h * 0.40f)
    )
    // Right pigtail
    drawCircle(
        color = hair,
        radius = w * 0.11f,
        center = Offset(w * 0.82f, h * 0.40f)
    )

    // Small shoulders
    val shoulderPath = Path().apply {
        moveTo(w * 0.22f, h)
        cubicTo(w * 0.26f, h * 0.76f, w * 0.36f, h * 0.71f, w * 0.50f, h * 0.72f)
        cubicTo(w * 0.64f, h * 0.71f, w * 0.74f, h * 0.76f, w * 0.78f, h)
        close()
    }
    drawPath(shoulderPath, color = clothes)

    // Neck
    drawRect(
        color = skin,
        topLeft = Offset(w * 0.45f, h * 0.55f),
        size = Size(w * 0.10f, h * 0.12f)
    )

    // Larger head relative to body (child-like)
    drawCircle(
        color = skin,
        radius = w * 0.24f,
        center = Offset(w * 0.50f, h * 0.38f)
    )

    // Hair with bangs
    val hairPath = Path().apply {
        moveTo(w * 0.26f, h * 0.38f)
        cubicTo(w * 0.26f, h * 0.14f, w * 0.74f, h * 0.14f, w * 0.74f, h * 0.38f)
        cubicTo(w * 0.65f, h * 0.28f, w * 0.35f, h * 0.28f, w * 0.26f, h * 0.38f)
        close()
    }
    drawPath(hairPath, color = hair)
}
