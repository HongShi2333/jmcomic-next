package com.par9uet.jm.data.models

/** 阅读器合并分页：正文图片页或章节之间的过渡页。 */
sealed interface ReaderPageItem {
    val chapterId: Int

    data class Image(
        val state: ComicPicImageState,
        override val chapterId: Int,
        val pageIndexInChapter: Int,
        val chapterPageCount: Int,
        val chapterName: String,
    ) : ReaderPageItem

    data class ChapterGap(
        val finishedChapterId: Int,
        val finishedLabel: String,
        val nextChapterId: Int,
        val nextLabel: String,
    ) : ReaderPageItem {
        override val chapterId: Int get() = finishedChapterId
    }
}
