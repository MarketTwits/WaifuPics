package com.markettwits.waifupics.gallery.common

import com.markettwits.cache.image.ImageFavoriteCache
import com.markettwits.waifupics.gallery.items.model.ImageFavoriteUi
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import kotlinx.datetime.format
import kotlinx.datetime.format.FormatStringsInDatetimeFormats
import kotlinx.datetime.format.byUnicodePattern
import kotlinx.datetime.toLocalDateTime
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

interface FavoriteImageCacheToUiMapper {

    fun map(item: ImageFavoriteCache): ImageFavoriteUi

    fun mapAll(items: List<ImageFavoriteCache>): MutableList<ImageFavoriteUi>

    class Base : FavoriteImageCacheToUiMapper {
        override fun map(item: ImageFavoriteCache): ImageFavoriteUi =
            map(item, localTime(item.created, TimeZoneContext.System.currentTimeZone()).format(formatter))

        override fun mapAll(items: List<ImageFavoriteCache>): MutableList<ImageFavoriteUi> {
            // Resolve the time zone once for this emission. Adjacent favorites often share a
            // calendar date, but not necessarily a UTC day or a UTC offset.
            val zone = TimeZoneContext.System.currentTimeZone()
            var previous: LocalDate? = null
            var label = ""
            return items.mapTo(ArrayList(items.size)) { item ->
                val local = localTime(item.created, zone)
                if (previous != local.date) {
                    previous = local.date
                    label = local.format(formatter)
                }
                map(item, label)
            }
        }

        private fun map(item: ImageFavoriteCache, date: String): ImageFavoriteUi {
            return if (item.protected) {
                ImageFavoriteUi.Protected(
                    id = item.id,
                    imageUrl = item.netUrl,
                    height = item.height,
                    width = item.width,
                    protected = item.protected,
                    created = date,
                    savedAt = item.created,
                    metadata = item.metadata
                )
            } else {
                ImageFavoriteUi.Base(
                    id = item.id,
                    imageUrl = item.netUrl,
                    height = item.height,
                    width = item.width,
                    protected = item.protected,
                    created = date,
                    savedAt = item.created,
                    metadata = item.metadata
                )
            }
        }

        @OptIn(ExperimentalTime::class)
        private fun localTime(time: Long, zone: TimeZone): LocalDateTime =
            Instant.fromEpochMilliseconds(time).toLocalDateTime(zone)
    }

    companion object {
        @OptIn(FormatStringsInDatetimeFormats::class)
        private val formatter = LocalDateTime.Format { byUnicodePattern(DATA_FORMAT) }
        const val DATA_FORMAT = "dd.MM.yyyy"
    }
}
