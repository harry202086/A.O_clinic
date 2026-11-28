package com.aoclinic.data.repo

import com.aoclinic.data.db.NoteTemplateDao
import com.aoclinic.data.db.NoteTemplateEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ClinicalTemplateRepository @Inject constructor(
    private val noteDao: NoteTemplateDao
) {
    fun allNoteTemplatesFlow(): Flow<List<NoteTemplateEntity>> = noteDao.all()
    suspend fun getAllNoteTemplatesOnce(): List<NoteTemplateEntity> = noteDao.getAllOnce()
    suspend fun upsertNoteTemplate(t: NoteTemplateEntity) = noteDao.upsert(t)
    suspend fun deleteNoteTemplate(id: String) = noteDao.delete(id)
}
