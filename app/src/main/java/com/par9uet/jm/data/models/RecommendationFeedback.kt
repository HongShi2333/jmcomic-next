package com.par9uet.jm.data.models

data class RecommendationFeedback(
    val comicId: Int,
    val vote: Int,
    val tags: List<String> = emptyList(),
    val roles: List<String>? = emptyList(),
    val comicName: String? = null,
    val coverUrl: String? = null,
    val updatedAt: Long = 0L,
)
