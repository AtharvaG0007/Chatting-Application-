package com.example.feature.games

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.firebase.AppNotice
import com.example.core.firebase.friendlyUserMessage
import com.example.data.model.GameMatch
import com.example.data.model.GameType
import com.example.data.model.PublicProfile
import com.example.data.model.UiState
import com.example.data.repository.GameRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class GamesHubSnapshot(
    val matches: List<GameMatch> = emptyList(),
    val incomingInvites: List<GameMatch> = emptyList(),
    val activeMatches: List<GameMatch> = emptyList(),
    val finishedMatches: List<GameMatch> = emptyList(),
    val wins: Int = 0
)

class GamesViewModel(
    private val currentUserId: String,
    private val gameRepository: GameRepository
) : ViewModel() {

    private val _notice = MutableStateFlow<AppNotice?>(null)
    val notice: StateFlow<AppNotice?> = _notice.asStateFlow()

    private val _creating = MutableStateFlow(false)
    val creating: StateFlow<Boolean> = _creating.asStateFlow()

    val hubState: StateFlow<UiState<GamesHubSnapshot>> = gameRepository.observeMyGames(currentUserId)
        .map<List<GameMatch>, UiState<GamesHubSnapshot>> { list ->
            val incoming = list.filter { it.status == "invited" && it.guestUid == currentUserId }
            val active = list.filter {
                it.status == "active" || (it.status == "invited" && it.hostUid == currentUserId)
            }
            val finished = list.filter { it.status == "finished" }
            val wins = finished.count { it.winnerUid == currentUserId }
            UiState.Success(
                GamesHubSnapshot(
                    matches = list,
                    incomingInvites = incoming,
                    activeMatches = active,
                    finishedMatches = finished,
                    wins = wins
                )
            )
        }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            Log.w(TAG, "Error loading games", fsError ?: error)
            emit(
                UiState.Error(
                    friendlyUserMessage(
                        fsError ?: error,
                        "Couldn't load your games. Check your internet connection."
                    )
                )
            )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    fun observeSingleMatch(gameId: String) = gameRepository.observeGame(gameId, currentUserId)

    fun clearNotice() {
        _notice.value = null
    }

    fun sendGameInvite(
        gameType: GameType,
        hostProfile: PublicProfile,
        friendProfile: PublicProfile,
        onCreated: (String) -> Unit
    ) {
        if (_creating.value) return
        _creating.value = true
        viewModelScope.launch {
            val res = gameRepository.createInvite(
                gameType = gameType,
                hostProfile = hostProfile,
                guestProfile = friendProfile,
                initialStateJson = initialStateJsonFor(gameType)
            )
            _creating.value = false
            res.onSuccess { gameId ->
                _notice.value = AppNotice("Invited ${friendProfile.displayName} to ${gameType.title}!")
                onCreated(gameId)
            }.onFailure { err ->
                _notice.value = AppNotice(
                    friendlyUserMessage(err, "Couldn't send game invite. Please try again."),
                    isError = true
                )
            }
        }
    }

    fun acceptInvite(match: GameMatch, myAvatarConfig: String?, onAccepted: (String) -> Unit) {
        viewModelScope.launch {
            val res = gameRepository.acceptInvite(match.id, myAvatarConfig)
            res.onSuccess {
                onAccepted(match.id)
            }.onFailure { err ->
                _notice.value = AppNotice(
                    friendlyUserMessage(err, "Couldn't join that match. Please try again."),
                    isError = true
                )
            }
        }
    }

    fun declineInvite(matchId: String) {
        viewModelScope.launch {
            gameRepository.declineInvite(matchId)
                .onSuccess { _notice.value = AppNotice("Game invite declined") }
                .onFailure { err ->
                    _notice.value = AppNotice(
                        friendlyUserMessage(err, "Couldn't decline invite. Please try again."),
                        isError = true
                    )
                }
        }
    }

    fun deleteMatch(matchId: String) {
        viewModelScope.launch {
            gameRepository.deleteMatch(matchId)
                .onFailure { err ->
                    _notice.value = AppNotice(
                        friendlyUserMessage(err, "Couldn't remove match. Please try again."),
                        isError = true
                    )
                }
        }
    }

    private var lastSubmittedStateByGame = mutableMapOf<String, String>()

    fun pushMatchState(
        gameId: String,
        status: String? = null,
        currentTurnUid: String? = null,
        winnerUid: String? = null,
        round: Int? = null,
        hostScore: Int? = null,
        guestScore: Int? = null,
        stateJson: String
    ) {
        val signature = "${status.orEmpty()}|${currentTurnUid.orEmpty()}|${winnerUid.orEmpty()}|$stateJson"
        if (lastSubmittedStateByGame[gameId] == signature) return
        lastSubmittedStateByGame[gameId] = signature

        viewModelScope.launch {
            gameRepository.updateMatchState(
                gameId = gameId,
                status = status,
                currentTurnUid = currentTurnUid,
                winnerUid = winnerUid,
                round = round,
                hostScore = hostScore,
                guestScore = guestScore,
                stateJson = stateJson
            ).onFailure { err ->
                lastSubmittedStateByGame.remove(gameId)
                _notice.value = AppNotice(
                    friendlyUserMessage(err, "Connection hiccup while updating game."),
                    isError = true
                )
            }
        }
    }

    fun pushTugOfWarDelta(gameId: String, isHost: Boolean, deltaPulls: Int) {
        if (deltaPulls <= 0) return
        viewModelScope.launch {
            gameRepository.commitTugOfWarDelta(gameId, isHost, deltaPulls)
                .onFailure { err ->
                    _notice.value = AppNotice(
                        friendlyUserMessage(err, "Connection hiccup while syncing pulls."),
                        isError = true
                    )
                }
        }
    }

    private companion object {
        const val TAG = "GamesVM"
    }
}
