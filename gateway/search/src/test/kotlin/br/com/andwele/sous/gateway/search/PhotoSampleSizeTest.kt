package br.com.andwele.sous.gateway.search

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoSampleSizeTest {

    @Test
    fun bigPhotosShrinkByPowersOfTwoWithoutGoingBelowTheTarget() {
        assertEquals(4, sampleSize(iWidth = 4000, iHeight = 3000, iMaxSide = 640))
        assertEquals(2, sampleSize(iWidth = 1920, iHeight = 1280, iMaxSide = 640))
    }

    @Test
    fun smallPhotosDecodeWhole() {
        assertEquals(1, sampleSize(iWidth = 800, iHeight = 600, iMaxSide = 640))
        assertEquals(1, sampleSize(iWidth = 300, iHeight = 200, iMaxSide = 640))
    }
}
