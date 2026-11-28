package com.aoclinic.data.repo

import com.aoclinic.data.db.MemoDao
import com.aoclinic.data.db.MemoEntity
import com.aoclinic.system.ClockProvider
import com.aoclinic.system.SyncManager
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MemoRepositoryImpl @Inject constructor(
    private val memoDao: MemoDao,
    private val syncManagerLazy: dagger.Lazy<SyncManager>,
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
        syncManager.pushMemo(m)
    }

    override suspend fun deleteMemo(memoId: String) {
        memoDao.delete(memoId)
        syncManager.deleteMemo(memoId)
    }

    override suspend fun upsertMemoLocallyOnly(memo: MemoEntity) {
        memoDao.upsert(memo)
    }

    override suspend fun deleteMemoLocallyOnly(memoId: String) {
        memoDao.delete(memoId)
    }
}
