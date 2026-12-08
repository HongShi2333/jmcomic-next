package com.par9uet.jm.repository

import com.par9uet.jm.data.models.Comic
import com.par9uet.jm.data.models.HomeComicSwiperItem
import com.par9uet.jm.data.models.RecommendationFeedback
import com.par9uet.jm.data.models.ReadingPreferenceProfile
import com.par9uet.jm.retrofit.model.HomeSwiperComicListItemResponse
import com.par9uet.jm.utils.orderHomeCategories

/**
 * Interleaves category sources so a general recommendation tab does not inherit
 * the site's current long-form Korean ranking bias.
 */
internal fun buildDiverseHomeCategory(
    categories: List<HomeSwiperComicListItemResponse>,
    maxItems: Int = 40,
): HomeSwiperComicListItemResponse? {
    val preferredIds = listOf(
        "builtin_doujin",
        "builtin_single",
        "builtin_short",
        "builtin_cosplay",
        "builtin_3d",
        "builtin_american",
        "builtin_korean",
        "builtin_random",
        "builtin_latest",
    )
    val buckets = preferredIds.mapNotNull { id ->
        categories.firstOrNull { it.id == id }?.content?.let { id to it }
    }
    if (buckets.isEmpty()) return null
    val cursors = buckets.associate { it.first to 0 }.toMutableMap()
    val selected = LinkedHashMap<String, HomeSwiperComicListItemResponse.ListItem>()
    var progress = true
    while (selected.size < maxItems && progress) {
        progress = false
        for ((id, items) in buckets) {
            val cursor = cursors.getValue(id)
            val item = items.getOrNull(cursor)
            if (item != null) {
                cursors[id] = cursor + 1
                if (selected.putIfAbsent(item.id, item) == null) progress = true
                if (selected.size >= maxItems) break
            }
        }
    }
    if (selected.isEmpty()) return null
    return HomeSwiperComicListItemResponse(
        id = "builtin_diverse",
        title = "精选推荐",
        slug = "builtin_diverse",
        type = "builtin",
        filter_val = "",
        content = selected.values.toList(),
    )
}

internal fun calculateReadingPreferenceWeights(
    favoriteTagCounts: Map<String, Int>,
    feedback: Map<Int, RecommendationFeedback>,
    preference: ReadingPreferenceProfile,
): Map<String, Float> {
    val excluded = preference.excludedTags.map(String::normalizedRecommendationTag).toSet()
    val effectiveFavoriteCounts = if (favoriteTagCounts.isEmpty()) {
        preference.favoriteTagCounts
    } else {
        favoriteTagCounts
    }
    val counts = effectiveFavoriteCounts.entries
        .mapNotNull { (tag, count) ->
            val normalized = tag.normalizedRecommendationTag()
            if (normalized.isBlank() || normalized in excluded || count <= 0) null
            else normalized to count.toFloat()
        }.toMap()

    val voteAdjustments = mutableMapOf<String, Float>()
    feedback.values.forEach { vote ->
        val tags = vote.tags.map(String::normalizedRecommendationTag)
            .filter(String::isNotBlank)
            .filterNot { it in excluded }
            .distinct()
        if (tags.isNotEmpty()) {
            val adjustment = if (vote.vote > 0) 1.5f else -3f
            tags.forEach { tag ->
                voteAdjustments[tag] = (voteAdjustments[tag] ?: 0f) + adjustment / tags.size
            }
        }
    }

    val order = preference.orderedTags.asSequence()
        .map(String::normalizedRecommendationTag)
        .filter { it.isNotBlank() && it !in excluded }
        .distinct()
        .withIndex()
        .associate { it.value to it.index }
    val candidateTags = counts.keys + voteAdjustments.keys + order.keys
    if (candidateTags.isEmpty()) return emptyMap()
    val scores = candidateTags.associateWith { tag ->
        // When a profile was just created and no favorite recount has arrived
        // yet, preserve its explicit manual tag order as a small bootstrap
        // prior. Persisted/current favorite proportions replace this baseline.
        val count = counts[tag] ?: if (tag in order) 1f else 0f
        val priority = order[tag] ?: order.size
        val priorityMultiplier = 1f / (priority + 1f)
        (count + (voteAdjustments[tag] ?: 0f)).coerceAtLeast(0f) * priorityMultiplier
    }.filterValues { it > 0f }
    val total = scores.values.sum()
    if (total <= 0f) return emptyMap()
    return scores.mapValues { it.value / total }
}

/**
 * Merge per-tag result pages using favorite-share/manual-priority weights.
 * The number of distinct matches wins, with tag weights breaking ties.
 */
internal fun rankPersonalizedTagResults(
    tagResults: List<Pair<String, List<Comic>>>,
    maxItems: Int = 60,
    tagWeights: Map<String, Float> = emptyMap(),
): List<Comic> {
    data class Candidate(val comic: Comic, val matches: Set<String>, val score: Float, val priority: Int)

    val tagOrder = tagResults.map { it.first.normalizedRecommendationTag() }.distinct()
    val priorities = tagOrder.withIndex().associate { it.value to it.index }
    val weights = tagWeights.mapKeys { it.key.normalizedRecommendationTag() }
    val comicsById = linkedMapOf<Int, Comic>()
    tagResults.forEach { (tag, comics) ->
        comics.forEach { comic ->
            val existing = comicsById[comic.id]
            val allTags = existing?.tagList.orEmpty() + comic.tagList + tag
            comicsById[comic.id] = (existing ?: comic).copy(
                tagList = allTags.distinctBy(String::normalizedRecommendationTag),
            )
        }
    }
    return comicsById.values.map { comic ->
        val matches = comic.tagList.map(String::normalizedRecommendationTag)
            .filterTo(linkedSetOf()) { it in priorities }
        val score = matches.sumOf { tag ->
            (weights[tag] ?: 1f / (priorities.getValue(tag) + 1)).toDouble()
        }.toFloat()
        Candidate(comic, matches, score, matches.minOf(priorities::getValue))
    }.sortedWith(
        compareByDescending<Candidate> { it.matches.size }
            .thenByDescending { it.score }
            .thenBy { it.priority },
    ).take(maxItems.coerceAtLeast(0)).map { it.comic }
}

data class ReadingPreferenceRoleRank(
    val role: String,
    val favoriteCount: Int,
    val likedCount: Int,
) {
    val totalCount: Int get() = favoriteCount + likedCount
}

fun rankReadingPreferenceRoles(
    favoriteRoleCounts: Map<String, Int>,
    feedback: Map<Int, RecommendationFeedback>,
): List<ReadingPreferenceRoleRank> {
    val likedRoleCounts = mutableMapOf<String, Int>()
    feedback.values
        .asSequence()
        .filter { it.vote > 0 }
        .forEach { item ->
            item.roles.orEmpty().map(String::trim)
                .filter(String::isNotBlank)
                .distinctBy(String::lowercase)
                .forEach { role -> likedRoleCounts[role] = (likedRoleCounts[role] ?: 0) + 1 }
        }

    return (favoriteRoleCounts.keys + likedRoleCounts.keys)
        .distinctBy(String::lowercase)
        .map { role ->
            val favoriteCount = favoriteRoleCounts.entries
                .firstOrNull { it.key.equals(role, ignoreCase = true) }?.value ?: 0
            val likedCount = likedRoleCounts.entries
                .firstOrNull { it.key.equals(role, ignoreCase = true) }?.value ?: 0
            ReadingPreferenceRoleRank(role, favoriteCount, likedCount)
        }
        .filter { it.totalCount > 0 }
        .sortedWith(
            compareByDescending<ReadingPreferenceRoleRank> { it.totalCount }
                .thenByDescending { it.likedCount }
                .thenBy { it.role.lowercase() }
        )
}

internal fun organizeHomeCategories(
    categories: List<HomeComicSwiperItem>,
    savedOrder: List<String>,
    personalizedEnabled: Boolean,
    loggedIn: Boolean,
    waitingForPreferences: Boolean = false,
): List<HomeComicSwiperItem> {
    val ordered = orderHomeCategories(categories, savedOrder)

    fun findWeek() = ordered.firstOrNull {
        it.id == "builtin_week_hot" || it.title.contains("本周热门") || it.title.contains("周热门")
    }
    fun findMonth() = ordered.firstOrNull {
        it.id == "builtin_month_hot" || it.title.contains("本月热门") || it.title.contains("月热门")
    }
    fun isFeatured(category: HomeComicSwiperItem) =
        category.id in setOf("builtin_diverse", "personalized_featured") ||
            category.title == "精选推荐"

    val week = findWeek()
    val month = findMonth()
    val existingFeatured = ordered.firstOrNull {
        it.id != "personalized_featured" && isFeatured(it) && it.list.isNotEmpty()
    }
    val remotePersonalizedFeatured = ordered.firstOrNull { it.id == "personalized_featured" }
    val generalCandidates = ordered.filterNot { category ->
        category.id == week?.id || category.id == month?.id || isFeatured(category)
    }
    // The hot lists usually arrive before the general recommendation sources.
    val generalFeatured = existingFeatured
        ?: buildDiverseHomeComicCategory(generalCandidates)
        ?: buildDiverseHomeComicCategory(listOfNotNull(week, month))
        ?: HomeComicSwiperItem("builtin_diverse", "精选推荐", emptyList())
    val featured = if (personalizedEnabled && loggedIn) {
        remotePersonalizedFeatured?.takeIf { it.list.isNotEmpty() } ?: generalFeatured.copy(
            id = "personalized_featured",
            isLoading = remotePersonalizedFeatured?.isLoading ?: waitingForPreferences,
        )
    } else {
        generalFeatured
    }

    // The personalized/featured destination is the primary Home tab now.
    // Keep the two hot lists directly behind it for quick fallback browsing.
    val pinned = listOfNotNull(featured, week, month).distinctBy { it.id }
    val pinnedIds = pinned.mapTo(mutableSetOf()) { it.id }
    return pinned + ordered.filterNot { it.id in pinnedIds || isFeatured(it) }
}

private fun buildDiverseHomeComicCategory(
    categories: List<HomeComicSwiperItem>,
    maxItems: Int = 40,
): HomeComicSwiperItem? {
    if (categories.isEmpty()) return null
    val cursors = IntArray(categories.size)
    val selected = LinkedHashMap<Int, Comic>()
    var progressed = true
    while (selected.size < maxItems && progressed) {
        progressed = false
        categories.forEachIndexed { index, category ->
            val comic = category.list.getOrNull(cursors[index])
            if (comic != null && selected.size < maxItems) {
                cursors[index]++
                progressed = true
                selected.putIfAbsent(comic.id, comic)
            }
        }
    }
    return selected.values.toList().takeIf { it.isNotEmpty() }?.let { comics ->
        HomeComicSwiperItem("builtin_diverse", "精选推荐", comics)
    }
}

private fun String.normalizedRecommendationTag(): String = trim().lowercase()
