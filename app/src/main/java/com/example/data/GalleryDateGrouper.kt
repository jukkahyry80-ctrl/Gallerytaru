package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import com.example.R
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Immutable
data class IndexedPhoto(
    val flatIndex: Int,
    val photo: DevicePhoto
)

@Immutable
data class GalleryDateSection(
    val dateKey: String,
    val timestampSeconds: Long,
    val items: List<IndexedPhoto>
)

@Immutable
data class FormattedSectionDate(
    val primaryLabel: String,
    val secondaryDateLabel: String,
    val compactPillPrimary: String,
    val compactPillSecondary: String
)

object GalleryDateGrouper {

    private val finnishLocale = Locale.forLanguageTag("fi-FI")

    fun sortPhotosByDateDescending(photos: List<DevicePhoto>): List<DevicePhoto> {
        if (photos.size <= 1) return photos
        return photos.sortedWith(
            compareByDescending<DevicePhoto> { it.displayDateSeconds }
                .thenByDescending { it.dateModifiedSeconds }
                .thenByDescending { it.id }
        )
    }

    /**
     * Groups an already date-sorted list of photos by local calendar day,
     * preserving each photo's exact index in [photos] so clicks and fullscreen paging
     * remain aligned across all preview modes.
     */
    fun groupByDate(
        photos: List<DevicePhoto>,
        timeZone: TimeZone = TimeZone.getDefault()
    ): List<GalleryDateSection> {
        if (photos.isEmpty()) return emptyList()

        val calendar = Calendar.getInstance(timeZone)
        val sections = mutableListOf<GalleryDateSection>()
        var currentKey: String? = null
        var currentTimestamp = 0L
        var currentItems = mutableListOf<IndexedPhoto>()

        photos.forEachIndexed { index, photo ->
            val ts = photo.displayDateSeconds
            val key = dayKey(ts, calendar)
            if (key != currentKey) {
                val activeKey = currentKey
                if (activeKey != null && currentItems.isNotEmpty()) {
                    sections.add(
                        GalleryDateSection(
                            dateKey = activeKey,
                            timestampSeconds = currentTimestamp,
                            items = currentItems
                        )
                    )
                }
                currentKey = key
                currentTimestamp = ts
                currentItems = mutableListOf()
            }
            currentItems.add(IndexedPhoto(flatIndex = index, photo = photo))
        }

        val finalKey = currentKey
        if (finalKey != null && currentItems.isNotEmpty()) {
            sections.add(
                GalleryDateSection(
                    dateKey = finalKey,
                    timestampSeconds = currentTimestamp,
                    items = currentItems
                )
            )
        }

        return sections
    }

    fun formatSectionHeader(
        context: Context,
        timestampSeconds: Long,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): FormattedSectionDate {
        return formatSectionHeader(
            timestampSeconds = timestampSeconds,
            todayLabel = context.getString(R.string.date_header_today),
            yesterdayLabel = context.getString(R.string.date_header_yesterday),
            unknownLabel = context.getString(R.string.date_header_unknown),
            nowMillis = nowMillis,
            timeZone = timeZone
        )
    }

    fun formatSectionHeader(
        timestampSeconds: Long,
        todayLabel: String,
        yesterdayLabel: String,
        unknownLabel: String,
        nowMillis: Long = System.currentTimeMillis(),
        timeZone: TimeZone = TimeZone.getDefault()
    ): FormattedSectionDate {
        if (timestampSeconds <= 0L) {
            return FormattedSectionDate(
                primaryLabel = unknownLabel,
                secondaryDateLabel = "",
                compactPillPrimary = "?",
                compactPillSecondary = ""
            )
        }

        val targetCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = timestampSeconds * 1000L
        }
        val todayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
        }
        val yesterdayCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = nowMillis
            add(Calendar.DAY_OF_YEAR, -1)
        }

        val targetDate = Date(timestampSeconds * 1000L)
        val numericDate = SimpleDateFormat("d.M.yyyy", finnishLocale).apply {
            this.timeZone = timeZone
        }.format(targetDate)
        val shortDayMonth = SimpleDateFormat("d.M.", finnishLocale).apply {
            this.timeZone = timeZone
        }.format(targetDate)

        val isToday = isSameDay(targetCal, todayCal)
        val isYesterday = isSameDay(targetCal, yesterdayCal)
        val isSameYear = targetCal.get(Calendar.YEAR) == todayCal.get(Calendar.YEAR)

        return when {
            isToday -> {
                FormattedSectionDate(
                    primaryLabel = todayLabel,
                    secondaryDateLabel = numericDate,
                    compactPillPrimary = todayLabel,
                    compactPillSecondary = shortDayMonth
                )
            }
            isYesterday -> {
                FormattedSectionDate(
                    primaryLabel = yesterdayLabel,
                    secondaryDateLabel = numericDate,
                    compactPillPrimary = yesterdayLabel,
                    compactPillSecondary = shortDayMonth
                )
            }
            isSameYear -> {
                val pattern = SimpleDateFormat("EEE d. MMMM", finnishLocale).apply {
                    this.timeZone = timeZone
                }
                val formatted = pattern.format(targetDate).replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(finnishLocale) else it.toString()
                }
                val weekday = SimpleDateFormat("EEE", finnishLocale).apply {
                    this.timeZone = timeZone
                }.format(targetDate).replaceFirstChar {
                    if (it.isLowerCase()) it.titlecase(finnishLocale) else it.toString()
                }
                FormattedSectionDate(
                    primaryLabel = formatted,
                    secondaryDateLabel = numericDate,
                    compactPillPrimary = shortDayMonth,
                    compactPillSecondary = weekday
                )
            }
            else -> {
                val pattern = SimpleDateFormat("d. MMMM yyyy", finnishLocale).apply {
                    this.timeZone = timeZone
                }
                val formatted = pattern.format(targetDate)
                FormattedSectionDate(
                    primaryLabel = formatted,
                    secondaryDateLabel = "",
                    compactPillPrimary = shortDayMonth,
                    compactPillSecondary = targetCal.get(Calendar.YEAR).toString()
                )
            }
        }
    }

    private fun dayKey(timestampSeconds: Long, calendar: Calendar): String {
        if (timestampSeconds <= 0L) return "unknown"
        calendar.timeInMillis = timestampSeconds * 1000L
        val year = calendar.get(Calendar.YEAR)
        val month = calendar.get(Calendar.MONTH) + 1
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
    }

    private fun isSameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
