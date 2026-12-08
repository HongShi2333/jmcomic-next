package com.par9uet.jm.storage

import com.google.gson.reflect.TypeToken
import com.par9uet.jm.data.models.MAX_RECOMMENDATION_TAG_COUNT
import com.par9uet.jm.data.models.ReadingPreferenceProfile

class ReadingPreferenceStorage(
    private val secureStorage: SecureStorage,
) {
    fun get(userId: Int): ReadingPreferenceProfile =
        if (userId > 0) {
            secureStorage.get<ReadingPreferenceProfile>(
                key(userId),
                object : TypeToken<ReadingPreferenceProfile>() {}.type,
            )?.let { profile ->
                profile.copy(
                    recommendationTagCount = profile.recommendationTagCount.coerceIn(0, MAX_RECOMMENDATION_TAG_COUNT),
                    displayTagCount = profile.displayTagCount
                        .takeIf { it in 5..100 } ?: 50,
                    favoriteTagCounts = runCatching { profile.favoriteTagCounts }
                        .getOrNull()
                        .orEmpty()
                        .mapNotNull { (tag, count) ->
                            tag.trim().takeIf { it.isNotBlank() && count > 0 }?.let { it to count }
                        }
                        .toMap(),
                )
            } ?: ReadingPreferenceProfile()
        } else {
            ReadingPreferenceProfile()
        }

    fun set(userId: Int, profile: ReadingPreferenceProfile) {
        if (userId > 0) {
            secureStorage.set(
                key(userId),
                profile.copy(
                    recommendationTagCount = profile.recommendationTagCount.coerceIn(0, MAX_RECOMMENDATION_TAG_COUNT),
                    displayTagCount = profile.displayTagCount
                        .takeIf { it in 5..100 } ?: 50,
                    favoriteTagCounts = runCatching { profile.favoriteTagCounts }
                        .getOrNull()
                        .orEmpty()
                        .mapNotNull { (tag, count) ->
                            tag.trim().takeIf { it.isNotBlank() && count > 0 }?.let { it to count }
                        }
                        .toMap(),
                ),
            )
        }
    }

    private fun key(userId: Int) = "reading_preference_$userId"
}
