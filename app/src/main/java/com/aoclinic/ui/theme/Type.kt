package com.aoclinic.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.aoclinic.R

val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

// Arabic → Tajawal | English → Inter
val TajawalFont = FontFamily(Font(googleFont = GoogleFont("Tajawal"), fontProvider = provider))
val InterFont   = FontFamily(Font(googleFont = GoogleFont("Inter"),   fontProvider = provider))
val CairoFont   = TajawalFont // Alias Cairo to Tajawal for compatibility

// Monospace for numbers (both languages)
val SpaceMonoFont = FontFamily(Font(googleFont = GoogleFont("Space Mono"), fontProvider = provider))

@Composable
fun getAppTypography(isArabic: Boolean): Typography {
    val f = if (isArabic) TajawalFont else InterFont
    return Typography(
        displayLarge  = TextStyle(fontFamily = f, fontWeight = FontWeight.Black,     fontSize = 36.sp, letterSpacing = (-1.5).sp),
        displayMedium = TextStyle(fontFamily = f, fontWeight = FontWeight.Black,     fontSize = 30.sp, letterSpacing = (-1).sp),
        headlineLarge = TextStyle(fontFamily = f, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, letterSpacing = (-.8).sp),
        headlineMedium= TextStyle(fontFamily = f, fontWeight = FontWeight.ExtraBold, fontSize = 22.sp, letterSpacing = (-.5).sp),
        titleLarge    = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold,      fontSize = 18.sp, letterSpacing = (-.3).sp),
        titleMedium   = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold,  fontSize = 16.sp),
        titleSmall    = TextStyle(fontFamily = f, fontWeight = FontWeight.SemiBold,  fontSize = 14.sp),
        bodyLarge     = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal,    fontSize = 16.sp, lineHeight = 26.sp),
        bodyMedium    = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal,    fontSize = 14.sp, lineHeight = 22.sp),
        bodySmall     = TextStyle(fontFamily = f, fontWeight = FontWeight.Normal,    fontSize = 12.sp, lineHeight = 18.sp),
        labelLarge    = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold,      fontSize = 13.sp),
        labelMedium   = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold,      fontSize = 11.sp, letterSpacing = .3.sp),
        labelSmall    = TextStyle(fontFamily = f, fontWeight = FontWeight.Bold,      fontSize = 10.sp, letterSpacing = .5.sp)
    )
}

// Mono style for financial numbers
val MonoStyle @Composable get() = TextStyle(
    fontFamily = SpaceMonoFont,
    fontWeight = FontWeight.Bold,
    letterSpacing = (-0.5).sp
)

val Typography = Typography()
