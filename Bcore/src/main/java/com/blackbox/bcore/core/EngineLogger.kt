package com.blackbox.bcore.core

import com.blackbox.bcore.data.EngineLogDao
import com.blackbox.bcore.data.EngineLogEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class EngineLogger(private val logDao: EngineLogDao) : IEngineLogger {

  override fun observeLogs(): Flow<List<EngineLogEntity>> = logDao.observeRecentLogs()

  override suspend fun log(
    level: String,
    tag: String,
    message: String,
    profileId: Long?,
    packageName: String?,
  ) {
    withContext(Dispatchers.IO) {
      logDao.insertLog(
        EngineLogEntity(
          timestamp = System.currentTimeMillis(),
          level = level,
          tag = tag,
          message = message,
          profileId = profileId,
          packageName = packageName,
        )
      )
    }
  }

  override suspend fun clearLogs() {
    withContext(Dispatchers.IO) { logDao.clearLogs() }
  }
}
