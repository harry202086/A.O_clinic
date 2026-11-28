package com.aoclinic.data.repo

import com.aoclinic.data.db.MemoEntity
import kotlinx.coroutines.flow.Flow

interface MemoRepository {
    fun allMemosFlow(): Flow<List<MemoEntity>>
    suspend fun getAllMemosOnce(): List<MemoEntity>
    suspend fun getMemoByIdOnce(id: String): MemoEntity?
    suspend fun upsertMemo(memo: MemoEntity)
    suspend fun deleteMemo(memoId: String)
    suspend fun upsertMemoLocallyOnly(memo: MemoEntity)
    suspend fun deleteMemoLocallyOnly(memoId: String)
}
