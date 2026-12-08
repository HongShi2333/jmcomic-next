package com.par9uet.jm.data.models

const val MAX_RECOMMENDATION_TAG_COUNT = 5

data class ReadingPreferenceProfile(
    val orderedTags: List<String> = emptyList(),
    val excludedTags: Set<String> = emptySet(),
    val displayTagCount: Int = 50,
    // Persist the last full favorite-tag statistics for an immediate
    // proportion-weighted recommendation on cold start.
    val favoriteTagCounts: Map<String, Int> = emptyMap(),
    val favoriteTagStatsInitialized: Boolean = false,
    val recommendationTagCount: Int = 3,
)

/** Match the user's edited priority order, including tags below the chart cutoff. */
internal fun ReadingPreferenceProfile.recommendationTags(): List<String> {
    val excluded = excludedTags.map { it.trim().lowercase() }.toSet()
    return orderedTags.asSequence()
        .map(String::trim)
        .filter { it.isNotEmpty() && it.lowercase() !in excluded }
        .distinctBy(String::lowercase)
        .take(recommendationTagCount.coerceIn(0, MAX_RECOMMENDATION_TAG_COUNT))
        .toList()
}
