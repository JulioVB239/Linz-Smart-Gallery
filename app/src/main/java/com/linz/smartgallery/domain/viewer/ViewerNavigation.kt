package com.linz.smartgallery.domain.viewer

fun adjacentViewerIndex(currentIndex: Int, delta: Int, itemCount: Int): Int? {
    if (itemCount <= 0 || currentIndex !in 0 until itemCount) return null
    return (currentIndex + delta).takeIf { it in 0 until itemCount }
}
