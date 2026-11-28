package com.aoclinic.ui.screens

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.compose.viewModel

@Composable
fun PatientGalleryFullScreen(
    patientId: String,
    onBack: () -> Unit,
    onOpenMedia: (String) -> Unit = {}
) {
    // نستخدم نفس الشاشة الموجودة أصلاً لأنها مجهزة بالفعل لتعمل كشاشة كاملة
    PatientGalleryScreen(patientId, onBack, onOpenMedia)
}
