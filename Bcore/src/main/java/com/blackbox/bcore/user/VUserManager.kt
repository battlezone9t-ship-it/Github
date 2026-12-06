package com.blackbox.bcore.user

import com.blackbox.bcore.core.IEngineLogger
import com.blackbox.bcore.core.IVUserManager
import com.blackbox.bcore.data.VirtualProfileDao
import com.blackbox.bcore.data.VirtualProfileEntity
import com.blackbox.bcore.data.VirtualSessionDao
import com.blackbox.bcore.storage.VStorageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

/**
 * Manages virtual user profiles (User 0, User 1, ...) with isolated sandboxes and Room metadata.
 */
class VUserManager(
  private val profileDao: VirtualProfileDao,
  private val sessionDao: VirtualSessionDao,
  private val storageManager: VStorageManager,
  private val logger: IEngineLogger,
) : IVUserManager {

  override fun observeProfiles(): Flow<List<VirtualProfileEntity>> = profileDao.observeProfiles()

  override suspend fun ensureDefaultProfile(): VirtualProfileEntity =
    withContext(Dispatchers.IO) {
      val existing = profileDao.getProfilesOnce()
      if (existing.isNotEmpty()) {
        return@withContext existing.first()
      }
      val primary =
        VirtualProfileEntity(
          userId = 0,
          name = "Primary Space",
          badgeColorHex = "#38BDF8",
          isDefault = true,
        )
      val id = profileDao.insertProfile(primary)
      storageManager.getUserRoot(0).mkdirs()
      val saved = primary.copy(id = id)
      logger.log("INFO", "VUserManager", "Initialized default profile: Primary Space (uid=0)", id)
      saved
    }

  override suspend fun createProfile(
    name: String,
    badgeColorHex: String,
  ): Result<VirtualProfileEntity> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotBlank()) { "Profile name cannot be empty." }
        require(trimmed.length <= 32) { "Profile name must be 32 characters or fewer." }
        val nextUserId = (profileDao.getMaxUserId() ?: -1) + 1
        val entity =
          VirtualProfileEntity(
            userId = nextUserId,
            name = trimmed,
            badgeColorHex = badgeColorHex,
            isDefault = false,
          )
        val id = profileDao.insertProfile(entity)
        storageManager.getUserRoot(nextUserId).mkdirs()
        val created = entity.copy(id = id)
        logger.log(
          "INFO",
          "VUserManager",
          "Created virtual profile '${created.name}' (uid=${created.userId})",
          id,
        )
        created
      }
    }

  override suspend fun renameProfile(profileId: Long, newName: String): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val trimmed = newName.trim()
        require(trimmed.isNotBlank()) { "Profile name cannot be empty." }
        require(trimmed.length <= 32) { "Profile name must be 32 characters or fewer." }
        val current =
          profileDao.getProfileById(profileId)
            ?: throw IllegalStateException("Profile not found.")
        profileDao.updateProfile(current.copy(name = trimmed))
        logger.log(
          "INFO",
          "VUserManager",
          "Renamed profile uid=${current.userId} to '$trimmed'",
          profileId,
        )
      }
    }

  override suspend fun deleteProfile(profileId: Long): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val profiles = profileDao.getProfilesOnce()
        if (profiles.size <= 1) {
          throw IllegalStateException("At least one virtual profile must remain active.")
        }
        val target =
          profiles.firstOrNull { it.id == profileId }
            ?: throw IllegalStateException("Profile not found.")
        sessionDao.deleteSessionsForProfile(profileId)
        profileDao.deleteProfileById(profileId)
        storageManager.wipeUserSandbox(target.userId)
        logger.log(
          "WARN",
          "VUserManager",
          "Deleted profile '${target.name}' (uid=${target.userId}) and wiped sandbox.",
          profileId,
        )
      }
    }
}
