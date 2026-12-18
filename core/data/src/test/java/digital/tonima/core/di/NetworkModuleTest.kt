package digital.tonima.core.di

import android.content.Context
import android.content.pm.ApplicationInfo
import io.mockk.every
import io.mockk.mockk
import okhttp3.logging.HttpLoggingInterceptor
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NetworkModuleTest {
    @Test
    fun `non-debuggable context omits body logging interceptor`() {
        val appInfo = ApplicationInfo().apply { flags = 0 }
        val context = mockk<Context> { every { applicationInfo } returns appInfo }

        val client = NetworkModule.provideOkHttpClient(context)

        assertFalse(
            client.interceptors.any {
                it is HttpLoggingInterceptor && it.level == HttpLoggingInterceptor.Level.BODY
            },
        )
    }

    @Test
    fun `debuggable context attaches body logging interceptor`() {
        val appInfo = ApplicationInfo().apply { flags = ApplicationInfo.FLAG_DEBUGGABLE }
        val context = mockk<Context> { every { applicationInfo } returns appInfo }

        val client = NetworkModule.provideOkHttpClient(context)

        assertTrue(
            client.interceptors.any {
                it is HttpLoggingInterceptor && it.level == HttpLoggingInterceptor.Level.BODY
            },
        )
    }
}
