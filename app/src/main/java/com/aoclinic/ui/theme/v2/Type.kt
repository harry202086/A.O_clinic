package com.aoclinic.ui.theme.v2

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.aoclinic.R

val IbmPlexSansArabic = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_sans_arabic_bold, FontWeight.Bold)
)

val AoDisplayStyle = TextStyle(
    fontFamily = IbmPlexSansArabic,
    fontWeight = FontWeight.Bold,
    fontSize = 28.sp,
    lineHeight = 42.sp
)

val AoTitleStyle = TextStyle(
    fontFamily = IbmPlexSansArabic,
    fontWeight = FontWeight.Bold,
    fontSize = 22.sp,
    lineHeight = 33.sp
)

val AoSectionStyle = TextStyle(
    fontFamily = IbmPlexSansArabic,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 24.sp
)

val AoBodyStyle = TextStyle(
    fontFamily = IbmPlexSansArabic,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
    lineHeight = 24.sp
)

val AoLabelStyle = TextStyle(
    fontFamily = IbmPlexSansArabic,
    fontWeight = FontWeight.Medium,
    fontSize = 13.sp,
    lineHeight = 20.sp
)

val AoCaptionStyle = TextStyle(
    fontFamily = IbmPlexSansArabic,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 18.sp
)

val MaterialTypography = Typography(
    displayLarge = AoDisplayStyle,
    displayMedium = AoDisplayStyle,
    displaySmall = AoDisplayStyle,
    headlineLarge = AoDisplayStyle,
    headlineMedium = AoTitleStyle,
    headlineSmall = AoTitleStyle,
    titleLarge = AoTitleStyle,
    titleMedium = AoSectionStyle,
    titleSmall = AoSectionStyle,
    bodyLarge = AoBodyStyle,
    bodyMedium = AoBodyStyle,
    bodySmall = AoCaptionStyle,
    labelLarge = AoSectionStyle,
    labelMedium = AoLabelStyle,
    labelSmall = AoCaptionStyle
)
