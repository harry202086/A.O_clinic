package com.aoclinic.data.repo

import com.aoclinic.data.db.MemoDao
import com.aoclinic.data.db.MemoEntity
import com.aoclinic.data.db.PendingPushDao
import com.aoclinic.data.db.PendingPushEntity
import com.aoclinic.system.ClockProvider
import com.aoclinic.system.SessionManager
import com.aoclinic.system.SyncManager
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MemoRepositoryImpl @Inject constructor(
    private val memoDao: MemoDao,
    private val pendingPushDao: PendingPushDao,
    private val syncManagerLazy: dagger.Lazy<SyncManager>,
    private val sessionManager: SessionManager,
    private val clock: ClockProvider
) : MemoRepository {

    private val syncManager get() = syncManagerLazy.get()

    override fun allMemosFlow(): Flow<List<MemoEntity>> = memoDao.allFlow()
    override suspend fun getAllMemosOnce(): List<MemoEntity> = memoDao.getAllOnce()
    override suspend fun getMemoByIdOnce(id: String): MemoEntity? = memoDao.getByIdOnce(id)

    override suspend fun upsertMemo(memo: MemoEntity) {
        val m = memo.copy(
            lastModifiedBy = syncManager.deviceId,
            updatedAt = clock.now(),
            version = memo.version + 1
        )
        memoDao.upsert(m)
        pendingPushDao.insert(
            PendingPushEntity(
                id = m.id,
                collection = "memos",
                documentId = m.id,
                clinicId = sessionManager.session.value.activeClinicId,
                dataJson = "",
                createdAt = clock.now(),
                isDelete = false
            )
        )
        try { syncManager.pushMemo(m) } catch (_: Exception) {}
    }

    override suspend fun deleteMemo(memoId: String) {
        val existing = memoDao.getAnyByIdOnce(memoId) ?: return
        val now = clock.now()
        val userId = sessionManager.session.value.uid
        val updated = existing.copy(
            isDeleted = true,
            deletedAt = now,
            deletedBy = userId,
            updatedAt = now,
            version = existing.version + 1
        )
        memoDao.upsert(updated)
        pendingPushDao.insert(
            PendingPushEntity(
                id = memoId,
                collection = "memos",
                documentId = memoId,
                clinicId = sessionManager.session.value.activeClinicId,
                dataJson = "",
                createdAt = now,
                isDelete = false
            )
        )
        try { syncManager.pushMemo(updated) } catch (_: Exception) {}
    }

    override suspend fun upsertMemoLocallyOnly(memo: MemoEntity) {
        memoDao.upsert(memo)
    }

    override suspend fun deleteMemoLocallyOnly(memoId: String) {
        memoDao.delete(memoId)
    }
}
