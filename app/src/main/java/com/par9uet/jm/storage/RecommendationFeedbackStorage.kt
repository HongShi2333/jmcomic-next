package com.par9uet.jm.storage

import com.google.gson.reflect.TypeToken
import com.par9uet.jm.data.models.RecommendationFeedback

class RecommendationFeedbackStorage(
    private val secureStorage: SecureStorage,
) {
    fun get(userId: Int): Map<Int, RecommendationFeedback> {
        if (userId <= 0) return emptyMap()
        val saved = secureStorage.get<Map<String, RecommendationFeedback>>(
            key(userId),
            object : TypeToken<Map<String, RecommendationFeedback>>() {}.type,
        ).orEmpty()
        return saved.mapNotNull { (id, feedback) ->
            id.toIntOrNull()?.takeIf { it > 0 }?.let { it to feedback }
        }.toMap()
    }

    fun set(
        userId: Int,
        comicId: Int,
        vote: Int,
        tags: List<String>,
        roles: List<String>,
        comicName: String,
        coverUrl: String,
    ): Map<Int, RecommendationFeedback> {
        if (userId <= 0 || comicId <= 0) return emptyMap()
        val updated = get(userId).toMutableMap()
        if (vote == 0) {
            updated.remove(comicId)
        } else {
            updated[comicId] = RecommendationFeedback(
                comicId = comicId,
                vote = vote.coerceIn(-1, 1),
                tags = tags.map(String::trim).filter(String::isNotBlank).distinct(),
                roles = roles.map(String::trim).filter(String::isNotBlank).distinct(),
                comicName = comicName,
                coverUrl = coverUrl,
                updatedAt = System.currentTimeMillis(),
            )
        }
        secureStorage.set(key(userId), updated.mapKeys { (id, _) -> id.toString() })
        return updated
    }

    private fun key(userId: Int) = "recommendation_feedback_$userId"
}
