package dev.jdtech.jellyfin.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Update
import dev.jdtech.jellyfin.models.FindroidEpisodeDto
import dev.jdtech.jellyfin.models.FindroidMediaStreamDto
import dev.jdtech.jellyfin.models.FindroidMovieDto
import dev.jdtech.jellyfin.models.FindroidPartDto
import dev.jdtech.jellyfin.models.FindroidSeasonDto
import dev.jdtech.jellyfin.models.FindroidSegmentDto
import dev.jdtech.jellyfin.models.FindroidShowDto
import dev.jdtech.jellyfin.models.FindroidShowWithEpisodes
import dev.jdtech.jellyfin.models.FindroidSourceDto
import dev.jdtech.jellyfin.models.FindroidTrickplayInfoDto
import dev.jdtech.jellyfin.models.FindroidUserDataDto
import dev.jdtech.jellyfin.models.Server
import dev.jdtech.jellyfin.models.ServerAddress
import dev.jdtech.jellyfin.models.ServerWithAddressAndUser
import dev.jdtech.jellyfin.models.ServerWithAddresses
import dev.jdtech.jellyfin.models.ServerWithAddressesAndUsers
import dev.jdtech.jellyfin.models.User
import dev.jdtech.jellyfin.models.UserDownloadDto
import kotlin.time.Clock
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow

@Dao
interface ServerDatabaseDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertServer(server: Server)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertServerAddress(address: ServerAddress)

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertUser(user: User)

    @Update suspend fun updateServer(server: Server)

    @Query("SELECT * FROM servers WHERE id = :id") suspend fun getServer(id: String): Server?

    @Query("SELECT * FROM users WHERE id = :id") suspend fun getUser(id: Uuid): User?

    @Query("SELECT * FROM users WHERE id = :id") fun observeUser(id: Uuid): Flow<User?>

    @Query(
        "UPDATE users SET name = :name, primaryImageTag = :primaryImageTag WHERE id = :userId",
    )
    suspend fun updateUserProfile(userId: Uuid, name: String, primaryImageTag: String?)

    @Query("UPDATE users SET accessToken = :accessToken WHERE id = :userId")
    suspend fun updateUserAccessToken(userId: Uuid, accessToken: String)

    @Query(
        "UPDATE users SET lockType = :lockType, lockHash = :lockHash, lockSalt = :lockSalt, biometricEnabled = :biometricEnabled, lockTimeout = :lockTimeout, failedUnlockAttempts = 0, lockoutUntilEpochMs = 0 WHERE id = :userId",
    )
    suspend fun updateUserSecurity(
        userId: Uuid,
        lockType: String,
        lockHash: String?,
        lockSalt: String?,
        biometricEnabled: Boolean,
        lockTimeout: String,
    )

    @Query("UPDATE users SET biometricEnabled = :biometricEnabled WHERE id = :userId")
    suspend fun updateUserBiometric(userId: Uuid, biometricEnabled: Boolean)

    @Query("UPDATE users SET lockTimeout = :lockTimeout WHERE id = :userId")
    suspend fun updateUserLockTimeout(userId: Uuid, lockTimeout: String)

    @Query(
        "UPDATE users SET failedUnlockAttempts = :failedAttempts, lockoutUntilEpochMs = :lockoutUntilEpochMs WHERE id = :userId",
    )
    suspend fun updateUserLockout(userId: Uuid, failedAttempts: Int, lockoutUntilEpochMs: Long)

    @Transaction
    @Query("SELECT * FROM servers WHERE id = :id")
    suspend fun getServerWithAddresses(id: String): ServerWithAddresses

    @Query("SELECT * FROM serverAddresses WHERE id = :id")
    suspend fun getAddress(id: Uuid): ServerAddress

    @Query("SELECT * FROM users WHERE serverId = :serverId")
    suspend fun getUsers(serverId: String): List<User>

    @Transaction
    @Query("SELECT * FROM servers WHERE id = :id")
    suspend fun getServerWithAddressesAndUsers(id: String): ServerWithAddressesAndUsers?

    @Transaction
    @Query("SELECT * FROM servers WHERE id = :id")
    suspend fun getServerWithAddressAndUser(id: String): ServerWithAddressAndUser?

    @Transaction
    @Query("SELECT * FROM servers")
    suspend fun getServersWithAddresses(): List<ServerWithAddresses>

    @Query("SELECT * FROM servers") suspend fun getServers(): List<Server>

    @Query("SELECT COUNT(*) FROM servers") suspend fun getServersCount(): Int

    @Query("SELECT COUNT(*) FROM servers") fun observeServersCount(): Flow<Int>

    @Query("SELECT * FROM servers WHERE id = :id") fun observeServer(id: String): Flow<Server?>

    @Query("SELECT currentUserId FROM servers WHERE id = :id")
    fun observeServerCurrentUserId(id: String): Flow<Uuid?>

    @Query("SELECT COUNT(*) FROM users WHERE serverId = :serverId")
    fun observeUsersCount(serverId: String): Flow<Int>

    @Query("DELETE FROM servers WHERE id = :id") suspend fun deleteServer(id: String)

    @Query("DELETE FROM users WHERE id = :id") suspend fun deleteUser(id: Uuid)

    @Query("UPDATE servers SET currentUserId = NULL WHERE currentUserId = :userId")
    suspend fun clearServerCurrentUserByUserId(userId: Uuid)

    @Transaction
    suspend fun deleteUserAndClearServer(userId: Uuid) {
        clearServerCurrentUserByUserId(userId)
        deleteUser(userId)
    }

    @Query("DELETE FROM serverAddresses WHERE id = :id") suspend fun deleteServerAddress(id: Uuid)

    @Query("UPDATE servers SET currentUserId = :userId WHERE id = :serverId")
    suspend fun updateServerCurrentUser(serverId: String, userId: Uuid)

    @Query(
        "SELECT * FROM users WHERE id = (SELECT currentUserId FROM servers WHERE id = :serverId)",
    )
    suspend fun getServerCurrentUser(serverId: String): User?

    @Query(
        "SELECT * FROM serverAddresses WHERE id = (SELECT currentServerAddressId FROM servers WHERE id = :serverId)",
    )
    suspend fun getServerCurrentAddress(serverId: String): ServerAddress?

    @Query(
        "SELECT * FROM serverAddresses WHERE serverId = :serverId ORDER BY isLocal DESC, priority ASC",
    )
    fun observeServerAddresses(serverId: String): Flow<List<ServerAddress>>

    @Update suspend fun updateServerAddress(address: ServerAddress)

    @Update suspend fun updateServerAddresses(addresses: List<ServerAddress>)

    @Query("UPDATE servers SET autoSwitchEnabled = :enabled WHERE id = :serverId")
    suspend fun updateServerAutoSwitch(serverId: String, enabled: Boolean)

    @Query("UPDATE servers SET currentServerAddressId = :addressId WHERE id = :serverId")
    suspend fun updateServerCurrentAddress(serverId: String, addressId: Uuid)

    @Query("UPDATE serverAddresses SET isLocal = 0 WHERE serverId = :serverId")
    suspend fun clearLocalAddresses(serverId: String)

    @Query(
        "SELECT * FROM serverAddresses WHERE serverId = :serverId ORDER BY isLocal DESC, priority ASC",
    )
    suspend fun getServerAddressesOrdered(serverId: String): List<ServerAddress>

    @Transaction
    suspend fun setLocalServerAddress(serverId: String, addressUrl: String): ServerAddress {
        val normalized = addressUrl.trim().trimEnd('/')
        val existing = getServerAddressesOrdered(serverId)
        val currentLocal = existing.firstOrNull { it.isLocal }
        val matchingOther = existing.firstOrNull {
            !it.isLocal && it.address.equals(normalized, ignoreCase = true)
        }

        clearLocalAddresses(serverId)
        return when {
            matchingOther != null -> {
                val updated = matchingOther.copy(address = normalized, isLocal = true, priority = 0)
                updateServerAddress(updated)
                updated
            }
            currentLocal != null -> {
                val updated = currentLocal.copy(address = normalized, isLocal = true, priority = 0)
                updateServerAddress(updated)
                updated
            }
            else -> {
                val created =
                    ServerAddress(
                        id = Uuid.random(),
                        serverId = serverId,
                        address = normalized,
                        isLocal = true,
                        priority = 0,
                    )
                insertServerAddress(created)
                created
            }
        }
    }

    @Transaction
    suspend fun reorderExternalAddresses(serverId: String, orderedIds: List<Uuid>) {
        val existing =
            getServerAddressesOrdered(serverId).filter { !it.isLocal }.associateBy { it.id }
        val updated = orderedIds.mapIndexedNotNull { index, id ->
            existing[id]?.copy(priority = index)
        }
        if (updated.isNotEmpty()) {
            updateServerAddresses(updated)
        }
    }

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertMovie(movie: FindroidMovieDto)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSource(source: FindroidSourceDto)

    @Query("SELECT * FROM movies WHERE id = :id") suspend fun getMovie(id: Uuid): FindroidMovieDto

    @Query("SELECT * FROM sources WHERE itemId = :itemId")
    suspend fun getSources(itemId: Uuid): List<FindroidSourceDto>

    @Query("SELECT * FROM sources") suspend fun getAllSources(): List<FindroidSourceDto>

    @Query("SELECT * FROM sources WHERE downloadId = :downloadId")
    suspend fun getSourceByDownloadId(downloadId: Long): FindroidSourceDto?

    @Query("SELECT * FROM sources WHERE downloadId IS NOT NULL AND path LIKE '%.download'")
    suspend fun getIncompleteSources(): List<FindroidSourceDto>

    @Query("UPDATE sources SET downloadId = :downloadId WHERE id = :id")
    suspend fun setSourceDownloadId(id: String, downloadId: Long)

    @Query("UPDATE sources SET path = :path WHERE id = :id")
    suspend fun setSourcePath(id: String, path: String)

    @Query("DELETE FROM sources WHERE id = :id") suspend fun deleteSource(id: String)

    @Query("DELETE FROM movies WHERE id = :id") suspend fun deleteMovie(id: Uuid)

    @Query(
        "UPDATE userdata SET playbackPositionTicks = :playbackPositionTicks WHERE itemId = :itemId AND userid = :userId",
    )
    suspend fun setPlaybackPositionTicks(itemId: Uuid, userId: Uuid, playbackPositionTicks: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMediaStream(mediaStream: FindroidMediaStreamDto)

    @Query("SELECT * FROM mediastreams WHERE sourceId = :sourceId")
    suspend fun getMediaStreamsBySourceId(sourceId: String): List<FindroidMediaStreamDto>

    @Query("SELECT * FROM mediastreams WHERE downloadId = :downloadId")
    suspend fun getMediaStreamByDownloadId(downloadId: Long): FindroidMediaStreamDto?

    @Query("UPDATE mediastreams SET downloadId = :downloadId WHERE id = :id")
    suspend fun setMediaStreamDownloadId(id: Uuid, downloadId: Long)

    @Query("UPDATE mediastreams SET path = :path WHERE id = :id")
    suspend fun setMediaStreamPath(id: Uuid, path: String)

    @Query("DELETE FROM mediastreams WHERE id = :id") suspend fun deleteMediaStream(id: Uuid)

    @Query("DELETE FROM mediastreams WHERE sourceId = :sourceId")
    suspend fun deleteMediaStreamsBySourceId(sourceId: String)

    @Query("UPDATE userdata SET played = :played WHERE userId = :userId AND itemId = :itemId")
    suspend fun setPlayed(userId: Uuid, itemId: Uuid, played: Boolean)

    @Query("UPDATE userdata SET favorite = :favorite WHERE userId = :userId AND itemId = :itemId")
    suspend fun setFavorite(userId: Uuid, itemId: Uuid, favorite: Boolean)

    @Query("SELECT * FROM movies ORDER BY name ASC") suspend fun getMovies(): List<FindroidMovieDto>

    @Query("SELECT * FROM movies WHERE serverId = :serverId ORDER BY name ASC")
    suspend fun getMoviesByServerId(serverId: String): List<FindroidMovieDto>

    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertShow(show: FindroidShowDto)

    @Query("SELECT * FROM shows WHERE id = :id") suspend fun getShow(id: Uuid): FindroidShowDto

    @Query("SELECT * FROM shows ORDER BY name ASC") suspend fun getShows(): List<FindroidShowDto>

    @Query("SELECT * FROM shows WHERE serverId = :serverId ORDER BY name ASC")
    suspend fun getShowsByServerId(serverId: String): List<FindroidShowDto>

    @Transaction
    @Query("SELECT * FROM shows WHERE serverId = :serverId ORDER BY name ASC")
    suspend fun getDownloadedShowsWithEpisodes(serverId: String): List<FindroidShowWithEpisodes>

    @Query("DELETE FROM shows WHERE id = :id") suspend fun deleteShow(id: Uuid)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertSeason(show: FindroidSeasonDto)

    @Query("SELECT * FROM seasons WHERE id = :id")
    suspend fun getSeason(id: Uuid): FindroidSeasonDto

    @Query("SELECT * FROM seasons WHERE seriesId = :seriesId ORDER BY indexNumber ASC")
    suspend fun getSeasonsByShowId(seriesId: Uuid): List<FindroidSeasonDto>

    @Query("DELETE FROM seasons WHERE id = :id") suspend fun deleteSeason(id: Uuid)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertEpisode(episode: FindroidEpisodeDto)

    @Query("SELECT * FROM episodes WHERE id = :id")
    suspend fun getEpisode(id: Uuid): FindroidEpisodeDto

    @Query(
        "SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY parentIndexNumber ASC, indexNumber ASC",
    )
    suspend fun getEpisodesByShowId(seriesId: Uuid): List<FindroidEpisodeDto>

    @Query(
        "SELECT * FROM episodes WHERE seriesId = :seriesId ORDER BY parentIndexNumber ASC, indexNumber ASC",
    )
    fun getDownloadedEpisodesByShowId(seriesId: Uuid): Flow<List<FindroidEpisodeDto>>

    @Query("SELECT * FROM episodes WHERE seasonId = :seasonId ORDER BY indexNumber ASC")
    suspend fun getEpisodesBySeasonId(seasonId: Uuid): List<FindroidEpisodeDto>

    @Query(
        "SELECT * FROM episodes WHERE serverId = :serverId ORDER BY seriesName ASC, parentIndexNumber ASC, indexNumber ASC",
    )
    suspend fun getEpisodesByServerId(serverId: String): List<FindroidEpisodeDto>

    @Query(
        "SELECT episodes.* FROM episodes INNER JOIN userdata ON episodes.id = userdata.itemId WHERE serverId = :serverId AND playbackPositionTicks > 0 ORDER BY episodes.parentIndexNumber ASC, episodes.indexNumber ASC",
    )
    suspend fun getEpisodeResumeItems(serverId: String): List<FindroidEpisodeDto>

    @Query("DELETE FROM episodes WHERE id = :id") suspend fun deleteEpisode(id: Uuid)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegment(segment: FindroidSegmentDto)

    @Query("SELECT * FROM segments WHERE itemId = :itemId")
    suspend fun getSegments(itemId: Uuid): List<FindroidSegmentDto>

    @Query("SELECT * FROM seasons") suspend fun getSeasons(): List<FindroidSeasonDto>

    @Query("SELECT * FROM episodes") suspend fun getEpisodes(): List<FindroidEpisodeDto>

    @Query("SELECT * FROM userdata WHERE itemId = :itemId AND userId = :userId")
    suspend fun getUserData(itemId: Uuid, userId: Uuid): FindroidUserDataDto?

    @Transaction
    suspend fun getUserDataOrCreateNew(itemId: Uuid, userId: Uuid): FindroidUserDataDto {
        var userData = getUserData(itemId, userId)

        // Create user data when there is none
        if (userData == null) {
            userData =
                FindroidUserDataDto(
                    userId = userId,
                    itemId = itemId,
                    played = false,
                    favorite = false,
                    playbackPositionTicks = 0L,
                )
            insertUserData(userData)
        }

        return userData
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserData(userData: FindroidUserDataDto)

    @Query("DELETE FROM userdata WHERE itemId = :itemId") suspend fun deleteUserData(itemId: Uuid)

    @Query("SELECT * FROM userdata WHERE userId = :userId AND itemId = :itemId AND toBeSynced = 1")
    suspend fun getUserDataToBeSynced(userId: Uuid, itemId: Uuid): FindroidUserDataDto?

    @Query("SELECT * FROM userdata WHERE userId = :userId AND toBeSynced = 1")
    suspend fun getAllUserDataToBeSynced(userId: Uuid): List<FindroidUserDataDto>

    @Query("SELECT COUNT(*) FROM userdata WHERE itemId = :itemId AND toBeSynced = 1")
    suspend fun countUserDataToBeSynced(itemId: Uuid): Int

    @Query(
        "UPDATE userdata SET toBeSynced = :toBeSynced WHERE itemId = :itemId AND userId = :userId",
    )
    suspend fun setUserDataToBeSynced(userId: Uuid, itemId: Uuid, toBeSynced: Boolean)

    @Query("SELECT * FROM movies WHERE serverId = :serverId AND name LIKE '%' || :name || '%'")
    suspend fun searchMovies(serverId: String, name: String): List<FindroidMovieDto>

    @Query("SELECT * FROM shows WHERE serverId = :serverId AND name LIKE '%' || :name || '%'")
    suspend fun searchShows(serverId: String, name: String): List<FindroidShowDto>

    @Query("SELECT * FROM episodes WHERE serverId = :serverId AND name LIKE '%' || :name || '%'")
    suspend fun searchEpisodes(serverId: String, name: String): List<FindroidEpisodeDto>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrickplayInfo(trickplayInfoDto: FindroidTrickplayInfoDto)

    @Query("SELECT * FROM trickplayInfos WHERE sourceId = :sourceId")
    suspend fun getTrickplayInfo(sourceId: String): FindroidTrickplayInfoDto?

    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertPart(part: FindroidPartDto)

    @Query("SELECT * FROM parts WHERE id IN (:ids)")
    suspend fun getParts(ids: List<Uuid>): List<FindroidPartDto>

    @Query("DELETE FROM parts WHERE id = :id") suspend fun deletePart(id: Uuid)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertUserDownload(userDownload: UserDownloadDto)

    @Query("DELETE FROM user_downloads WHERE userId = :userId AND itemId = :itemId")
    suspend fun deleteUserDownload(userId: Uuid, itemId: Uuid)

    @Query("DELETE FROM user_downloads WHERE itemId = :itemId")
    suspend fun deleteUserDownloadsByItemId(itemId: Uuid)

    @Query("SELECT COUNT(*) FROM user_downloads WHERE itemId = :itemId")
    suspend fun countUserDownloads(itemId: Uuid): Int

    @Query(
        "SELECT EXISTS(SELECT 1 FROM user_downloads WHERE userId = :userId AND itemId = :itemId)",
    )
    suspend fun isItemDownloadedForUser(userId: Uuid, itemId: Uuid): Boolean

    @Query(
        "SELECT movies.* FROM movies INNER JOIN user_downloads ON movies.id = user_downloads.itemId WHERE user_downloads.userId = :userId ORDER BY movies.name ASC",
    )
    suspend fun getDownloadedMoviesByUser(userId: Uuid): List<FindroidMovieDto>

    @Query(
        "SELECT movies.* FROM movies INNER JOIN user_downloads ON movies.id = user_downloads.itemId WHERE movies.serverId = :serverId AND user_downloads.userId = :userId ORDER BY movies.name ASC",
    )
    suspend fun getDownloadedMoviesByServerAndUser(
        serverId: String,
        userId: Uuid,
    ): List<FindroidMovieDto>

    @Query(
        "SELECT DISTINCT shows.* FROM shows INNER JOIN episodes ON shows.id = episodes.seriesId INNER JOIN user_downloads ON episodes.id = user_downloads.itemId WHERE user_downloads.userId = :userId ORDER BY shows.name ASC",
    )
    suspend fun getDownloadedShowsByUser(userId: Uuid): List<FindroidShowDto>

    @Query(
        "SELECT DISTINCT shows.* FROM shows INNER JOIN episodes ON shows.id = episodes.seriesId INNER JOIN user_downloads ON episodes.id = user_downloads.itemId WHERE shows.serverId = :serverId AND user_downloads.userId = :userId ORDER BY shows.name ASC",
    )
    suspend fun getDownloadedShowsByServerAndUser(
        serverId: String,
        userId: Uuid,
    ): List<FindroidShowDto>

    @Query(
        "SELECT episodes.* FROM episodes INNER JOIN user_downloads ON episodes.id = user_downloads.itemId WHERE episodes.seriesId = :seriesId AND user_downloads.userId = :userId ORDER BY episodes.parentIndexNumber ASC, episodes.indexNumber ASC",
    )
    suspend fun getDownloadedEpisodesByShowAndUser(
        seriesId: Uuid,
        userId: Uuid,
    ): List<FindroidEpisodeDto>

    @Query(
        "SELECT episodes.* FROM episodes INNER JOIN user_downloads ON episodes.id = user_downloads.itemId WHERE episodes.seasonId = :seasonId AND user_downloads.userId = :userId ORDER BY episodes.indexNumber ASC",
    )
    suspend fun getDownloadedEpisodesBySeasonAndUser(
        seasonId: Uuid,
        userId: Uuid,
    ): List<FindroidEpisodeDto>

    @Query(
        "SELECT episodes.* FROM episodes INNER JOIN user_downloads ON episodes.id = user_downloads.itemId WHERE episodes.serverId = :serverId AND user_downloads.userId = :userId ORDER BY episodes.seriesName ASC, episodes.parentIndexNumber ASC, episodes.indexNumber ASC",
    )
    suspend fun getDownloadedEpisodesByServerAndUser(
        serverId: String,
        userId: Uuid,
    ): List<FindroidEpisodeDto>

    @Query(
        "SELECT movies.* FROM movies INNER JOIN user_downloads ON movies.id = user_downloads.itemId WHERE movies.serverId = :serverId AND user_downloads.userId = :userId AND movies.name LIKE '%' || :name || '%' ORDER BY movies.name ASC",
    )
    suspend fun searchDownloadedMovies(
        serverId: String,
        userId: Uuid,
        name: String,
    ): List<FindroidMovieDto>

    @Query(
        "SELECT DISTINCT shows.* FROM shows INNER JOIN episodes ON shows.id = episodes.seriesId INNER JOIN user_downloads ON episodes.id = user_downloads.itemId WHERE shows.serverId = :serverId AND user_downloads.userId = :userId AND shows.name LIKE '%' || :name || '%' ORDER BY shows.name ASC",
    )
    suspend fun searchDownloadedShows(
        serverId: String,
        userId: Uuid,
        name: String,
    ): List<FindroidShowDto>

    @Query(
        "SELECT episodes.* FROM episodes INNER JOIN user_downloads ON episodes.id = user_downloads.itemId WHERE episodes.serverId = :serverId AND user_downloads.userId = :userId AND episodes.name LIKE '%' || :name || '%' ORDER BY episodes.seriesName ASC, episodes.parentIndexNumber ASC, episodes.indexNumber ASC",
    )
    suspend fun searchDownloadedEpisodes(
        serverId: String,
        userId: Uuid,
        name: String,
    ): List<FindroidEpisodeDto>

    @Transaction
    suspend fun linkServerDownloadsToUser(serverId: String, userId: Uuid) {
        val movies = getMoviesByServerId(serverId)
        val now = Clock.System.now().toEpochMilliseconds()
        for (movie in movies) {
            insertUserDownload(
                UserDownloadDto(userId = userId, itemId = movie.id, downloadedAt = now),
            )
        }
        val episodes = getEpisodesByServerId(serverId)
        for (episode in episodes) {
            insertUserDownload(
                UserDownloadDto(userId = userId, itemId = episode.id, downloadedAt = now),
            )
        }
    }
}
