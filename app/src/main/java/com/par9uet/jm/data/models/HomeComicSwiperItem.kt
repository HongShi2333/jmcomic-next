package com.par9uet.jm.data.models

data class HomeComicSwiperItem(
    val id: String,
    val title: String,
    val list: List<Comic>,
    val isLoading: Boolean = false,
)
