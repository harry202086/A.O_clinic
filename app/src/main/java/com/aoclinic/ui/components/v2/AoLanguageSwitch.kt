package com.aoclinic.ui.components.v2

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.aoclinic.LocalAppLanguage
import com.aoclinic.LocalLanguageSetter
import com.aoclinic.ui.theme.v2.AoLabelStyle
import com.aoclinic.ui.theme.v2.AoTheme
import com.aoclinic.ui.theme.v2.AppLanguage
import com.aoclinic.ui.theme.v2.resolveIsArabic

@Composable
fun AoLanguageSwitch(
    modifier: Modifier = Modifier,
    inHeader: Boolean = false
) {
    val deviceLang = LocalConfiguration.current.locales[0].language
    val isArabic = resolveIsArabic(LocalAppLanguage.current, deviceLang)
    val langSetter = LocalLanguageSetter.current

    val trackBg = if (inHeader) Color.White.copy(alpha = 0.16f) else AoTheme.colors.surface2
    val activeBg = if (inHeader) Color.White else AoTheme.colors.surface
    val activeTextColor = if (inHeader) Color(0xFF0A5C5B) else AoTheme.colors.primary
    val inactiveTextColor = if (inHeader) Color.White else AoTheme.colors.muted

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(trackBg)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Arabic Option
        val arBg = if (isArabic) activeBg else Color.Transparent
        val arText = if (isArabic) activeTextColor else inactiveTextColor
        Text(
            text = "عربي",
            style = AoLabelStyle,
            color = arText,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(arBg)
                .clickable { langSetter(AppLanguage.AR) }
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )

        // English Option
        val enBg = if (!isArabic) activeBg else Color.Transparent
        val enText = if (!isArabic) activeTextColor else inactiveTextColor
        Text(
            text = "EN",
            style = AoLabelStyle,
            color = enText,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(enBg)
                .clickable { langSetter(AppLanguage.EN) }
                .padding(horizontal = 12.dp, vertical = 6.dp)
        )
    }
}
