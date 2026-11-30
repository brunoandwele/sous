package br.com.andwele.sous.gateway.search

import br.com.andwele.sous.core.domain.FailureReason
import br.com.andwele.sous.core.domain.Outcome
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class PhotoLoaderTest {
    @get:Rule
    val cFolder = TemporaryFolder()

    private val cOffline = OkHttpClient.Builder().addInterceptor { throw IOException("no network here") }.build()

    @Test
    fun aMalformedAddressFromTheSearchIsAFailureNotACrash() = runBlocking {
        val cLoader = PhotoLoader(cCacheDir = cFolder.root)

        assertEquals(Outcome.Failure(FailureReason.UNKNOWN), cLoader.load("not a valid url"))
    }

    @Test
    fun aSizeThatCannotBeAPhotoIsRefusedBeforeDownloading() = runBlocking {
        val cLoader = PhotoLoader(cCacheDir = cFolder.root, cClient = cOffline)

        assertEquals(Outcome.Failure(FailureReason.UNKNOWN), cLoader.load("https://example.com/a.jpg", iMaxSide = 0))
    }
}
