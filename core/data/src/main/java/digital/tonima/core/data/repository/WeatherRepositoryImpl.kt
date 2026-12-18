package digital.tonima.core.data.repository

import com.paulrybitskyi.hiltbinder.BindType
import digital.tonima.kairos.core.BuildConfig
import digital.tonima.kairos.core.model.Weather
import kotlinx.coroutines.CancellationException
import logcat.LogPriority
import logcat.logcat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

@BindType(installIn = BindType.Component.SINGLETON, to = WeatherRepository::class)
@Singleton
class WeatherRepositoryImpl
    @Inject
    constructor(
        private val service: OpenWeatherService,
    ) : WeatherRepository {
        private data class CachedWeather(
            val weather: Weather,
            val fetchedAtMs: Long,
        )

        private val coordCache = ConcurrentHashMap<String, CachedWeather>()

        override suspend fun getWeather(
            city: String,
            isCelsius: Boolean,
            lang: String,
        ): Weather? {
            if (BuildConfig.OPENWEATHER_API_KEY.isEmpty()) return null
            val units = if (isCelsius) "metric" else "imperial"
            return try {
                val response = service.getCurrentWeatherByCity(city, BuildConfig.OPENWEATHER_API_KEY, units, lang)
                Weather(
                    temperature = response.main.temp,
                    description = response.weather.firstOrNull()?.description ?: "",
                    icon = response.weather.firstOrNull()?.icon ?: "",
                    city = response.name,
                    conditionCode = response.weather.firstOrNull()?.id ?: 800,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN) { "Weather request failed: ${e.message}" }
                null
            }
        }

        override suspend fun getWeather(
            lat: Double,
            lon: Double,
            isCelsius: Boolean,
            lang: String,
        ): Weather? {
            if (BuildConfig.OPENWEATHER_API_KEY.isEmpty()) return null
            val units = if (isCelsius) "metric" else "imperial"
            val cacheKey = "${(lat * 100).roundToInt()}_${(lon * 100).roundToInt()}_${units}_$lang"
            val now = System.currentTimeMillis()
            coordCache[cacheKey]?.let { cached ->
                if (now - cached.fetchedAtMs < CACHE_TTL_MS) {
                    return cached.weather
                }
            }
            return try {
                val response = service.getCurrentWeatherByCoords(lat, lon, BuildConfig.OPENWEATHER_API_KEY, units, lang)
                Weather(
                    temperature = response.main.temp,
                    description = response.weather.firstOrNull()?.description ?: "",
                    icon = response.weather.firstOrNull()?.icon ?: "",
                    city = response.name,
                    conditionCode = response.weather.firstOrNull()?.id ?: 800,
                ).also { coordCache[cacheKey] = CachedWeather(it, now) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logcat(LogPriority.WARN) { "Weather request failed: ${e.message}" }
                null
            }
        }

        private companion object {
            val CACHE_TTL_MS = TimeUnit.MINUTES.toMillis(10)
        }
    }
